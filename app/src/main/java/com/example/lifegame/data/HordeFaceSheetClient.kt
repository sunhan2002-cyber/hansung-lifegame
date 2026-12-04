package com.example.lifegame.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.media.ExifInterface
import android.media.FaceDetector
import android.net.Uri
import android.util.Base64
import com.example.lifegame.domain.generation.FaceSheetRequest
import com.example.lifegame.domain.generation.FutureLookRequest
import com.example.lifegame.domain.generation.GenerationClient
import com.example.lifegame.domain.generation.GenerationResult
import com.example.lifegame.domain.generation.RecapRequest
import com.example.lifegame.ui.avatar.PhotoFaceSheet
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Consent gates all I/O. No original, EXIF, private credential or partial sheet is persisted. */
class HordeFaceSheetClient(
    context: Context,
    private val apiFactory: () -> HordePhotoApi = { HordeHttpPhotoApi() },
    private val onProgress: (String, Int) -> Unit = { _, _ -> },
) : GenerationClient {
    private val app = context.applicationContext
    private val jobs = ConcurrentHashMap<String, HordeFaceSheetJob>()

    override fun createFaceSheet(request: FaceSheetRequest): GenerationResult<String> {
        if (!request.consent) return GenerationResult.Failure("사진 사용·외부 공유 동의가 필요합니다.")
        val job = HordeFaceSheetJob(apiFactory())
        if (jobs.putIfAbsent(request.runId, job) != null) {
            return GenerationResult.Failure("이미 얼굴을 만들고 있습니다.")
        }
        var saved: File? = null
        return try {
            val source = preparePhoto(Uri.parse(request.localPhotoRef))
            val images = job.execute(source) { onProgress(request.runId, it) }
            val sheet = makeSheet(images)
            val directory = File(app.filesDir, "face_sheets").apply { mkdirs() }
            val file = File(directory, "horde-${UUID.randomUUID()}.png")
            saved = file
            try {
                if (job.isCancelled) throw HordePhotoCancelled()
                file.outputStream().use { check(sheet.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                if (job.isCancelled) throw HordePhotoCancelled()
            }
            finally { sheet.recycle() }
            GenerationResult.Success(Uri.fromFile(file).toString())
        } catch (_: HordePhotoCancelled) {
            saved?.delete()
            GenerationResult.Cancelled
        } catch (_: HordePhotoTimedOut) {
            saved?.delete()
            GenerationResult.TimedOut
        } catch (_: SocketTimeoutException) {
            saved?.delete()
            GenerationResult.TimedOut
        } catch (error: HordeApiException) {
            saved?.delete()
            GenerationResult.Failure(error.userMessage, error.retryable)
        } catch (_: IOException) {
            saved?.delete()
            if (job.isCancelled) GenerationResult.Cancelled
            else GenerationResult.Failure("무료 생성 서버에 연결하지 못했습니다.", true)
        } catch (_: Exception) {
            saved?.delete()
            GenerationResult.Failure("사진이나 생성 그림을 읽지 못했습니다. 정면 사진으로 다시 시도해 주세요.")
        } finally {
            jobs.remove(request.runId, job)
        }
    }

    override fun cancel(runId: String) { jobs[runId]?.cancel() }
    override fun createFutureLook(request: FutureLookRequest): GenerationResult<String> =
        GenerationResult.Failure("이 연결은 프로필 얼굴 생성에만 사용합니다.")
    override fun createRecap(request: RecapRequest): GenerationResult<String> =
        GenerationResult.Failure("이 연결은 프로필 얼굴 생성에만 사용합니다.")

    internal fun preparePhoto(uri: Uri): String {
        require(uri.scheme in setOf("content", "file"))
        val resolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IOException("unreadable image")
        val orientation = resolver.openInputStream(uri)?.use {
            runCatching { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)
        } ?: 1
        val matrix = Matrix().apply {
            when (orientation) {
                2 -> setScale(-1f, 1f)
                3 -> setRotate(180f)
                4 -> setScale(1f, -1f)
                5 -> { setRotate(90f); postScale(-1f, 1f) }
                6 -> setRotate(90f)
                7 -> { setRotate(270f); postScale(-1f, 1f) }
                8 -> setRotate(270f)
            }
        }
        val oriented = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (oriented !== decoded) decoded.recycle()
        try {
            // Detect on-device, never send the full original or metadata. Require exactly one face.
            val detectorWidth = (oriented.width / 2 * 2).coerceAtLeast(2)
            val detectorBitmap = Bitmap.createBitmap(detectorWidth, oriented.height, Bitmap.Config.RGB_565)
            Canvas(detectorBitmap).drawBitmap(oriented, 0f, 0f, null)
            val faces = arrayOfNulls<FaceDetector.Face>(2)
            val count = try { FaceDetector(detectorWidth, oriented.height, 2).findFaces(detectorBitmap, faces) }
                finally { detectorBitmap.recycle() }
            if (count != 1) throw HordeApiException("정면 얼굴이 한 명만 나온 사진을 골라 주세요.")
            val face = faces[0] ?: throw HordeApiException("얼굴을 찾지 못했습니다.")
            val midpoint = PointF().also { face.getMidPoint(it) }
            val radius = face.eyesDistance() * 2.2f
            val side = (radius * 2).toInt().coerceIn(2, minOf(oriented.width, oriented.height))
            val left = (midpoint.x - side / 2).toInt().coerceIn(0, oriented.width - side)
            val top = (midpoint.y - side * 0.45f).toInt().coerceIn(0, oriented.height - side)
            val out = Bitmap.createBitmap(384, 384, Bitmap.Config.ARGB_8888)
            Canvas(out).apply {
                drawColor(android.graphics.Color.WHITE)
                drawBitmap(oriented, Rect(left, top, left + side, top + side), Rect(0, 0, 384, 384), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val bytes = ByteArrayOutputStream()
            try { check(out.compress(Bitmap.CompressFormat.WEBP, 90, bytes)) }
            finally { out.recycle() }
            return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        } finally { oriented.recycle() }
    }

    internal fun makeSheet(images: List<String>): Bitmap {
        require(images.size == 6)
        val out = Bitmap.createBitmap(384 * 3, 384 * 2, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(out)
            images.forEachIndexed { index, encoded ->
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                require(bytes.size <= 2_100_000)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                require(bounds.outWidth in 64..1024 && bounds.outHeight in 64..1024)
                require(bounds.outWidth == bounds.outHeight)
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("bad image")
                try {
                    val x = index % 3 * 384
                    val y = index / 3 * 384
                    canvas.drawBitmap(bitmap, null, Rect(x, y, x + 384, y + 384), Paint())
                } finally { bitmap.recycle() }
            }
            // Structural check only, not a claim of identity or semantic quality approval.
            for (index in 0..5) {
                val tile = PhotoFaceSheet.headTile(out, index) ?: error("empty cell")
                tile.recycle()
            }
            return out
        } catch (error: Exception) { out.recycle(); throw error }
    }
}
