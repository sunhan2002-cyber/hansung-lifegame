package com.example.lifegame.ui

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.data.HordeFaceSheetClient
import com.example.lifegame.data.FaceSheetClients
import com.example.lifegame.domain.generation.FaceSheetRequest
import com.example.lifegame.domain.generation.GenerationResult
import android.net.Uri
import com.example.lifegame.domain.model.LifePeriod
import com.example.lifegame.ui.avatar.AvatarLook
import com.example.lifegame.ui.avatar.PhotoFaceSheet
import com.example.lifegame.ui.avatar.PlayerAvatar
import java.io.File
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in live validation. livePhoto=true explicitly enables paid conversion; normal tests skip it. */
@RunWith(AndroidJUnit4::class)
class OpenAiLiveResultTest {
    @get:Rule val compose = createComposeRule()
    @Test fun generatedSixHeadsRenderOnEveryPeriodBody() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveResult") == "true")
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val person = InstrumentationRegistry.getArguments().getString("livePhoto") == "true"
        val folder = InstrumentationRegistry.getArguments().getString("photoFolder") ?: "openai_person_validation"
        require(folder.matches(Regex("openai_[a-z_]+validation")))
        val input = File(target.filesDir, if(person) folder else "openai_live_validation").apply { mkdirs() }
        val file: File
        if (person) {
            // Explicit paid-call opt-in only. Reuse a successful saved result on rendering retries.
            val ref = File(input,"generated-ref.txt")
            val source = File(input,"source.png")
            assertTrue("Supplied real photo must exist", source.isFile)
            val fingerprint = java.security.MessageDigest.getInstance("SHA-256").digest(source.readBytes()).joinToString("") { "%02x".format(it) }
            val hashFile = File(input,"source-sha256.txt")
            val existing = if(ref.isFile && hashFile.isFile && hashFile.readText()==fingerprint) PhotoFaceSheet.pathOf(ref.readText()) else null
            if(existing != null) file = File(existing)
            else {
                val result = FaceSheetClients.onlineClient(target)!!.createFaceSheet(
                    FaceSheetRequest("live-person-validation",Uri.fromFile(source).toString(),true))
                assertTrue("Actual app photo conversion: $result", result is GenerationResult.Success)
                val uri = (result as GenerationResult.Success<String>).value
                ref.writeText(uri)
                hashFile.writeText(fingerprint)
                file = File(PhotoFaceSheet.pathOf(uri)!!)
            }
        } else {
            val images = (0..5).map { Base64.encodeToString(File(input,"period-$it.png").readBytes(),Base64.NO_WRAP) }
            val sheet = HordeFaceSheetClient(target).makeSheet(images)
            assertEquals(1152,sheet.width);assertEquals(768,sheet.height)
            file = File(target.filesDir,"face_sheets/openai-live-validation.png").apply { parentFile!!.mkdirs() }
            file.outputStream().use { assertTrue(sheet.compress(Bitmap.CompressFormat.PNG,100,it)) }
            sheet.recycle()
        }
        LifePeriod.entries.forEach { period ->
            val rendered = PhotoFaceSheet.compose(target, AvatarLook(period=period), file.path)
            assertNotNull("Actual generated result must render: $period", rendered)
            File(input,"body-${period.name.lowercase()}.png").outputStream().use {
                assertTrue(rendered!!.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        }
        val labels = listOf("영아", "유년", "청소년", "청년", "중년", "노년")
        compose.setContent {
            Column(Modifier.background(Color(0xFFF4F1EA)).padding(8.dp)) {
                Text(if(person) "첨부 사진 → OpenAI 도트 캐릭터 실제 변환" else "OpenAI 실제 생성 결과 · 기존 캐릭터 그림 입력")
                (0..1).forEach { row ->
                    Row {
                        (0..2).forEach { col ->
                            val i=row*3+col
                            Column {
                                PlayerAvatar(AvatarLook(period=LifePeriod.entries[i], photoFaceSheet=file.path, usesPhotoFace=true), Modifier.size(112.dp,182.dp))
                                Text(labels[i])
                            }
                        }
                    }
                }
            }
        }
        compose.waitUntil(15000) {
            compose.onAllNodesWithTag("player_avatar_photo",useUnmergedTree=true).fetchSemanticsNodes().size==6
        }
        File(input,"emulator-render.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)
        }
    }
}
