package com.example.lifegame.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.domain.generation.FaceSheetRequest
import com.example.lifegame.domain.generation.GenerationResult
import com.example.lifegame.domain.model.LifePeriod
import com.example.lifegame.ui.avatar.PhotoFaceSheet
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HordePhotoClientTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun portrait(color: Int): String {
        val bitmap = Bitmap.createBitmap(384, 384, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawRect(100f, 60f, 284f, 324f, Paint().apply { this.color = color })
        }
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        bitmap.recycle()
        return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }

    @Test fun noConsentNeverReadsPhotoOrConstructsAnApi() {
        var called = false
        val client = HordeFaceSheetClient(context, apiFactory = { called = true; error("must not create") })
        assertTrue(client.createFaceSheet(FaceSheetRequest("no-consent", "content://unreadable", false)) is GenerationResult.Failure)
        assertFalse(called)
    }

    @Test fun sixImagesKeepPeriodOrderAndCanBeCroppedByExistingRenderer() {
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.CYAN, Color.MAGENTA, Color.YELLOW)
        val sheet = HordeFaceSheetClient(context).makeSheet(colors.map(::portrait))
        try {
            assertEquals(1152, sheet.width)
            assertEquals(768, sheet.height)
            LifePeriod.entries.forEachIndexed { index, period ->
                val tile = PhotoFaceSheet.headTile(sheet, PhotoFaceSheet.cellOf(period))!!
                assertEquals(colors[index], tile.getPixel(tile.width / 2, tile.height / 2))
                tile.recycle()
            }
        } finally { sheet.recycle() }
    }

    @Test fun incompleteOrEmptyResultsCannotBecomeASheet() {
        val client = HordeFaceSheetClient(context)
        assertThrows(IllegalArgumentException::class.java) { client.makeSheet(List(5) { portrait(Color.RED) }) }
        assertThrows(Exception::class.java) { client.makeSheet(List(6) { "bm90YW5pbWFnZQ==" }) }
        assertThrows(Exception::class.java) { client.makeSheet(List(6) { portrait(Color.WHITE) }) }
    }
}
