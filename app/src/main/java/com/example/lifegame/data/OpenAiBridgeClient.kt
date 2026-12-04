package com.example.lifegame.data

import android.content.Context
import android.net.Uri
import com.example.lifegame.BuildConfig
import com.example.lifegame.domain.generation.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

object OpenAiPhotoPolicy {
    const val CONSENT = "선택한 얼굴 사진을 PC 중계 서버를 거쳐 OpenAI로 보내, 게임 화풍에 맞춘 시기별 도트 얼굴 6장을 만듭니다. " +
        "사진은 기기에서 얼굴 부분을 자르고 축소·재인코딩해 위치 등 원본 메타데이터를 제거합니다. " +
        "중계 서버는 사진과 결과를 파일로 저장하지 않으며, OpenAI에서는 계정 등급과 데이터 처리 약관에 따라 처리합니다. " +
        "생성에는 API 사용료가 발생할 수 있습니다. 취소하더라도 이미 접수된 OpenAI 요청에는 비용이 발생할 수 있습니다. " +
        "'사진 지우기'는 기기 안 참조와 사용 전 결과만 지우며 외부 서버의 자료를 회수하지 못합니다. 사진 없이도 기본 모습으로 플레이할 수 있습니다."
}

data class PhotoBridgeConfig(val endpoint: String, val token: String) {
    companion object {
        fun parse(text: String, debug: Boolean): PhotoBridgeConfig? = runCatching {
            val json = JSONObject(text)
            val endpoint = json.getString("endpoint").trimEnd('/')
            val uri = URI(endpoint)
            require(uri.userInfo == null && uri.query == null && uri.fragment == null)
            require(uri.path.isNullOrEmpty() || uri.path == "/")
            require(!uri.host.isNullOrBlank())
            require(uri.scheme == "https" || (debug && uri.scheme == "http" && uri.host == "127.0.0.1"))
            val token = json.getString("token")
            require(token.matches(Regex("[A-Za-z0-9_-]{32,128}")))
            PhotoBridgeConfig(endpoint, token)
        }.getOrNull()
    }
}

/** Only calls our paired bridge. Provider credentials never enter the Android process. */
class OpenAiBridgeClient(context: Context, private val config: PhotoBridgeConfig) : GenerationClient {
    private val app = context.applicationContext
    private class Running(val id: String) {
        val cancelled = AtomicBoolean(false)
        @Volatile var connection: HttpURLConnection? = null
    }
    private val running = ConcurrentHashMap<String, Running>()
    // Reuse local bitmap preparation/composition only; this helper never calls its Horde API here.
    private val images = HordeFaceSheetClient(app)

    override fun createFaceSheet(request: FaceSheetRequest): GenerationResult<String> {
        if (!request.consent) return GenerationResult.Failure("사진 외부 전송 동의가 필요합니다.")
        val state = Running(UUID.randomUUID().toString())
        if (running.putIfAbsent(request.runId, state) != null) return GenerationResult.Failure("얼굴 생성이 진행 중입니다.")
        var saved: File? = null
        return try {
            val photo = images.preparePhoto(Uri.parse(request.localPhotoRef))
            if (state.cancelled.get()) return GenerationResult.Cancelled
            val connection = open("/face-sheet", "POST").also { state.connection = it }
            if (state.cancelled.get()) return GenerationResult.Cancelled
            val body = JSONObject().put("id", state.id).put("photo", photo).put("consent", true).toString().toByteArray()
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val response = JSONObject(readBounded(if (code in 200..299) connection.inputStream else connection.errorStream))
            if (state.cancelled.get()) return GenerationResult.Cancelled
            if (code !in 200..299) return GenerationResult.Failure(errorMessage(code, response.optString("code")), code == 429 || code >= 500)
            val array = response.getJSONArray("images")
            require(array.length() == 6)
            val sheet = images.makeSheet((0..5).map { array.getString(it) })
            val file = File(app.filesDir, "face_sheets/openai-${UUID.randomUUID()}.png").apply { parentFile?.mkdirs() }
            saved = file
            try {
                if (state.cancelled.get()) return GenerationResult.Cancelled
                file.outputStream().use { check(sheet.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
                if (state.cancelled.get()) { file.delete(); return GenerationResult.Cancelled }
            } finally { sheet.recycle() }
            GenerationResult.Success(Uri.fromFile(file).toString())
        } catch (_: SocketTimeoutException) {
            saved?.delete()
            if (state.cancelled.get()) GenerationResult.Cancelled else GenerationResult.TimedOut
        } catch (error: HordeApiException) {
            GenerationResult.Failure(error.userMessage, error.retryable)
        } catch (_: IOException) {
            saved?.delete()
            if (state.cancelled.get()) GenerationResult.Cancelled
            else GenerationResult.Failure("PC의 사진 생성 서버에 연결하지 못했습니다. 서버와 USB 연결을 확인해 주세요.", true)
        } catch (_: Exception) {
            saved?.delete()
            GenerationResult.Failure("사진 또는 생성 그림의 형식이 올바르지 않습니다.")
        } finally {
            state.connection?.disconnect()
            running.remove(request.runId, state)
        }
    }

    override fun cancel(runId: String) {
        val state = running[runId] ?: return
        state.cancelled.set(true)
        state.connection?.disconnect()
        // Stop subsequent paid calls. A provider call already admitted cannot be undone.
        Thread({
            val connection = open("/face-sheet/${state.id}", "DELETE")
            try { connection.responseCode } catch (_: Exception) { } finally { connection.disconnect() }
        }, "photo-bridge-cancel").apply { isDaemon = true; start() }
    }

    private fun open(path: String, method: String) = (URL(config.endpoint + path).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        instanceFollowRedirects = false
        connectTimeout = 10_000
        readTimeout = if (method == "DELETE") 10_000 else 780_000
        setRequestProperty("Authorization", "Bearer ${config.token}")
        setRequestProperty("Accept", "application/json")
    }

    private fun readBounded(input: java.io.InputStream?): String {
        if (input == null) return "{}"
        return input.use {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                require(out.size() + count <= 4_000_000)
                out.write(buffer, 0, count)
            }
            out.toString("UTF-8")
        }
    }

    override fun createFutureLook(request: FutureLookRequest): GenerationResult<String> = GenerationResult.Failure("프로필 얼굴 생성 전용입니다.")
    override fun createRecap(request: RecapRequest): GenerationResult<String> = GenerationResult.Failure("프로필 얼굴 생성 전용입니다.")

    companion object {
        fun errorMessage(code: Int, reason: String): String = when {
            reason == "billing_required" -> "OpenAI API 크레딧과 결제 상태를 확인해 주세요."
            reason == "session_limit" -> "시연용 얼굴 생성 한도에 도달했습니다."
            reason == "provider_429" -> "OpenAI 이미지 생성 할당량이 없습니다. OpenAI 플랫폼의 결제·사용 한도를 확인해 주세요."
            reason == "provider_403" -> "OpenAI 이미지 모델 권한을 확인해 주세요."
            reason == "no_image" -> "OpenAI가 얼굴 그림을 반환하지 않았습니다."
            code == 401 -> "사진 생성 서버의 연결 인증을 확인해 주세요."
            code == 429 -> "다른 얼굴을 생성 중이거나 사용 한도에 도달했습니다."
            else -> "얼굴 생성에 실패했습니다. 기본 모습으로도 시작할 수 있습니다."
        }
    }
}
