package com.example.lifegame.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class HordeFaceSheetTest {
    private class Api : HordePhotoApi {
        val ages = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        var polls = 0
        var done = true
        var faulted = false
        var disconnected = false
        var afterSubmit: (() -> Unit)? = null
        override fun submit(source: String, age: String): String {
            ages += age
            afterSubmit?.invoke()
            return ages.size.toString()
        }
        override fun check(id: String) = HordeJobStatus(done, faulted).also { polls++ }
        override fun result(id: String) = "image-$id"
        override fun delete(id: String) { deleted += id }
        override fun disconnect() { disconnected = true }
    }

    @Test fun requestIsPhotoConditionedAndExplicitlySharedNotTextOnly() {
        val body = HordePhotoPolicy.payload("PHOTO_BYTES", HordePhotoPolicy.AGES.first())
        assertEquals("PHOTO_BYTES", body.getString("source_image"))
        assertEquals("img2img", body.getString("source_processing"))
        assertTrue(body.getBoolean("shared"))
        assertFalse(body.getBoolean("r2"))
        assertTrue(body.getBoolean("trusted_workers"))
        assertFalse(body.getBoolean("nsfw"))
        assertTrue(body.getBoolean("censor_nsfw"))
        assertEquals(1, body.getJSONObject("params").getInt("n"))
        assertEquals(HordePhotoPolicy.MODEL, body.getJSONArray("models").getString(0))
    }

    @Test fun sixActualJobsCompleteInAgeOrderAndCleanUp() {
        val api = Api()
        val progress = mutableListOf<Int>()
        val result = HordeFaceSheetJob(api).execute("photo") { progress += it }
        assertEquals(HordePhotoPolicy.AGES, api.ages)
        assertEquals((1..6).toList(), progress)
        assertEquals((1..6).map { "image-$it" }, result)
        assertEquals((1..6).map { it.toString() }, api.deleted)
    }

    @Test fun queuedRequestTimesOutAndCancelsRemoteJobWithoutPartialSuccess() {
        val api = Api().apply { done = false }
        var clock = 0L
        val job = HordeFaceSheetJob(api, 9_000, { clock }, { clock += it })
        assertThrows(HordePhotoTimedOut::class.java) { job.execute("photo") }
        assertEquals(1, api.ages.size)
        assertEquals(listOf("1"), api.deleted)
    }

    @Test fun cancellationAfterSubmitCleansUpBeforePollingOrMoreUploads() {
        val api = Api()
        val job = HordeFaceSheetJob(api)
        api.afterSubmit = { job.cancel() }
        assertThrows(HordePhotoCancelled::class.java) { job.execute("photo") }
        assertTrue(api.disconnected)
        assertEquals(0, api.polls)
        assertEquals(listOf("1"), api.deleted)
        assertEquals(1, api.ages.size)
    }

    @Test fun cancellationBeforeStartDoesNotUploadAnything() {
        val api = Api()
        val job = HordeFaceSheetJob(api)
        job.cancel()
        assertThrows(HordePhotoCancelled::class.java) { job.execute("photo") }
        assertTrue(api.ages.isEmpty())
    }

    @Test fun faultedWorkerDoesNotBecomeAReadySheet() {
        val api = Api().apply { faulted = true }
        assertThrows(HordeApiException::class.java) { HordeFaceSheetJob(api).execute("photo") }
        assertEquals(listOf("1"), api.deleted)
    }

    @Test fun partialCompletionDoesNotReturnSuccess() {
        val api = Api()
        var job: HordeFaceSheetJob? = null
        job = HordeFaceSheetJob(api)
        assertThrows(HordePhotoCancelled::class.java) {
            job!!.execute("photo") { if (it == 2) job!!.cancel() }
        }
        assertEquals(2, api.ages.size)
        assertEquals(listOf("1", "2"), api.deleted)
    }

    @Test fun urlResponsesEmptyCensoredAndMalformedResultsAreRejected() {
        for (image in listOf(JSONObject().put("img", "https://elsewhere.invalid/image"),
            JSONObject().put("img", "YWJj").put("censored", true),
            JSONObject().put("img", ""), JSONObject().put("img", "<html>"))) {
            assertThrows(HordeApiException::class.java) {
                HordeHttpPhotoApi.parseResult(JSONObject().put("generations", JSONArray().put(image)))
            }
        }
        assertThrows(HordeApiException::class.java) { HordeHttpPhotoApi.parseResult(JSONObject()) }
    }

    @Test fun validBase64PassesButQuotaDoesNotRetryAutomatically() {
        assertEquals("YWJj", HordeHttpPhotoApi.parseResult(JSONObject().put("generations",
            JSONArray().put(JSONObject().put("img", "YWJj")))))
        assertTrue(HordeHttpPhotoApi.errorFor(429).retryable)
        assertFalse(HordeHttpPhotoApi.errorFor(403).retryable)
        assertFalse(HordeHttpPhotoApi.errorFor(400).retryable)
    }
}
