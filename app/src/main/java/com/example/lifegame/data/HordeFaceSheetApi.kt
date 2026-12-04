package com.example.lifegame.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

/** Public anonymous API, not a private account credential. Images are shared by the provider. */
object HordePhotoPolicy {
    const val ENDPOINT = "https://aihorde.net/api/v2"
    const val MODEL = "AIO Pixel Art"
    const val CONSENT = "선택한 얼굴 사진을 AI Horde의 자원봉사 작업자에게 보내 도트 얼굴 6장을 만듭니다. " +
        "작업자는 사진과 요청 내용을 볼 수 있으며, 익명 API로 만든 결과는 LAION 데이터셋 공유 대상입니다. " +
        "외부 서버의 보관·삭제를 앱에서 보장할 수 없습니다. 본인이 사용·공유할 권한이 있는 사진만 골라 주세요. " +
        "앱은 사진을 축소하고 위치 등 메타데이터를 제거해 전송합니다. '사진 지우기'는 기기 안 참조와 사용 전 결과만 지우며 외부 자료를 회수하지 못합니다. " +
        "동의하지 않아도 기본 캐릭터로 플레이할 수 있습니다."
    val AGES = listOf("one year old baby", "eight year old child", "fifteen year old teenager",
        "twenty five year old adult", "fifty year old adult with visible wrinkles and some gray hair",
        "seventy five year old elder with gray hair, wrinkles and aged cheeks")

    fun payload(source: String, age: String): JSONObject = JSONObject().apply {
        put("prompt", "pixel art, head portrait of the same person as the source image, $age, " +
            "front view, preserve recognizable face shape, skin tone, eyes and hairstyle, head and hair only, " +
            "centered single head, empty white background, clean pixel edges, limited color palette " +
            "### text, watermark, multiple people, full body, shoulders, scenery, photorealistic")
        put("source_image", source)
        put("source_processing", "img2img")
        put("models", org.json.JSONArray().put(MODEL))
        put("params", JSONObject().put("width", 384).put("height", 384).put("steps", 20)
            .put("n", 1).put("sampler_name", "k_euler_a").put("cfg_scale", 7)
            .put("denoising_strength", 0.55))
        put("nsfw", false)
        put("censor_nsfw", true)
        put("trusted_workers", true)
        put("validated_backends", true)
        put("r2", false) // Base64 result: do not fetch arbitrary URLs returned by a worker.
        put("shared", true) // Anonymous requests cannot opt out. Disclosed BEFORE photo selection.
    }
}

data class HordeJobStatus(val done: Boolean, val faulted: Boolean)

interface HordePhotoApi {
    fun submit(source: String, age: String): String
    fun check(id: String): HordeJobStatus
    fun result(id: String): String
    fun delete(id: String)
    fun disconnect()
}

class HordeApiException(val userMessage: String, val retryable: Boolean = false) : IOException(userMessage)

/** Bounded HTTPS requests; no private keys, photo files, response bodies or prompts are logged. */
class HordeHttpPhotoApi : HordePhotoApi {
    private val active = AtomicReference<HttpURLConnection?>()

    override fun submit(source: String, age: String): String =
        request("POST", "/generate/async", HordePhotoPolicy.payload(source, age))
            .optString("id").takeIf { it.matches(Regex("[a-fA-F0-9-]{36}")) }
            ?: throw HordeApiException("사진 생성 요청을 접수하지 못했습니다.", true)

    override fun check(id: String): HordeJobStatus {
        val body = request("GET", "/generate/check/$id")
        return HordeJobStatus(body.optBoolean("done"), body.optBoolean("faulted"))
    }

    override fun result(id: String): String = parseResult(request("GET", "/generate/status/$id"))

    override fun delete(id: String) { runCatching { request("DELETE", "/generate/status/$id") } }
    override fun disconnect() { active.getAndSet(null)?.disconnect() }

    private fun request(method: String, path: String, body: JSONObject? = null): JSONObject {
        val connection = (URL(HordePhotoPolicy.ENDPOINT + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("apikey", "0000000000")
            setRequestProperty("Client-Agent", "LifeGame:0.2:https://github.com/sunhan2002-cyber/hansung-lifegame")
            setRequestProperty("User-Agent", "LifeGame/0.2")
            setRequestProperty("Accept", "application/json")
        }
        active.set(connection)
        return try {
            if (body != null) {
                val bytes = body.toString().toByteArray(Charsets.UTF_8)
                require(bytes.size <= 2_000_000)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val code = connection.responseCode
            if (code !in 200..299) throw errorFor(code)
            val out = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > 3_000_000) throw HordeApiException("생성 그림이 허용 크기를 넘었습니다.")
                    out.write(buffer, 0, count)
                }
            }
            JSONObject(out.toString("UTF-8"))
        } finally {
            active.compareAndSet(connection, null)
            connection.disconnect()
        }
    }

    companion object {
        fun errorFor(code: Int) = HordeApiException(when (code) {
            401, 403 -> "무료 익명 생성 요청이 거절되었습니다."
            429 -> "무료 생성 한도에 도달했습니다. 잠시 뒤 다시 시도해 주세요."
            400 -> "이 사진이나 생성 설정으로는 요청할 수 없습니다."
            else -> "무료 생성 서버에 연결하지 못했습니다."
        }, code == 429 || code >= 500)

        fun parseResult(body: JSONObject): String {
            val images = body.optJSONArray("generations")
            val image = if (images?.length() == 1) images.optJSONObject(0) else null
            if (image == null || image.optBoolean("censored") || image.optString("state") == "censored") {
                throw HordeApiException("사용할 수 있는 얼굴 그림이 생성되지 않았습니다.", true)
            }
            val b64 = image.optString("img")
            if (b64.isBlank() || b64.length > 2_800_000 || b64.contains(":") ||
                !b64.matches(Regex("[A-Za-z0-9+/=\\r\\n]+"))) {
                throw HordeApiException("생성 그림의 형식이 올바르지 않습니다.", true)
            }
            return b64
        }
    }
}
