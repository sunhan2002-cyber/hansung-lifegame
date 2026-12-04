package com.example.lifegame.data

import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class HordePhotoCancelled : IOException()
class HordePhotoTimedOut : IOException()

/** Six sequential img2img jobs respect anonymous concurrency limits. Never retry a submission. */
class HordeFaceSheetJob(
    private val api: HordePhotoApi,
    private val timeoutMillis: Long = 1_740_000,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
) {
    private val cancelled = AtomicBoolean(false)
    val isCancelled: Boolean get() = cancelled.get()

    fun cancel() { cancelled.set(true); api.disconnect() }

    fun execute(source: String, progress: (Int) -> Unit = {}): List<String> {
        val deadline = now() + timeoutMillis
        fun ensureActive() {
            if (cancelled.get() || Thread.currentThread().isInterrupted) throw HordePhotoCancelled()
            if (now() >= deadline) throw HordePhotoTimedOut()
        }
        return HordePhotoPolicy.AGES.mapIndexed { index, age ->
            ensureActive()
            val id = api.submit(source, age)
            try {
                while (true) {
                    ensureActive()
                    val status = api.check(id)
                    if (status.faulted) throw HordeApiException("무료 생성 작업자가 그림을 완성하지 못했습니다.", true)
                    if (status.done) break
                    pause(5_000)
                }
                ensureActive()
                val result = api.result(id)
                ensureActive()
                progress(index + 1)
                result
            } finally {
                // Best effort only: provider-side sharing/retention is not revoked by this call.
                api.delete(id)
            }
        }
    }
}
