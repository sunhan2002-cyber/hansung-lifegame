package com.example.lifegame.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.MainActivity
import com.example.lifegame.ui.screens.TAP_GUARD_MILLIS
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 7주차 v4 흐름: 홈 → 프로필 만들기 → (새 인생 프롤로그 → 돌잡이 고르기) → 장 표지(초점) → 자동 진행 → 결정 · 돌발 → 결과.
 * 실제 Activity와 assets 데이터를 쓴다. 화면 캡처는 앱 외부 파일 폴더의 week7-frontend에 남긴다.
 */
@RunWith(AndroidJUnit4::class)
class Week7FlowSmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeProfileChapterAutoProgressAndDecisionAreConnected() {
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        saveScreenshot("01_home.png")

        composeRule.onNodeWithText("새 인생 살기").performClick()
        if (composeRule.onAllNodes(hasText("새로 시작")).fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("새로 시작").performClick()
        }
        waitForAny("profile_content")
        composeRule.onNodeWithText("남").performClick()
        composeRule.onNodeWithTag("dice_roll").performScrollTo().performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("dice_tendency").fetchSemanticsNodes().isNotEmpty() }
        // 새 인생은 프롤로그 → 돌잡이 고르기(첫 사건)로 시작한다(2026-12-03). 프롤로그는 움직임을 허용하면 저절로 흘러가서
        // 시계가 저절로 가면 기다리는 동안 끝까지 넘어가 버린다. 이 구간만 시계를 멈추고 직접 넘긴다.
        composeRule.mainClock.autoAdvance = false
        try {
            composeRule.onNodeWithText("이 인생 시작하기").performClick()
            skipThePrologueAndPickTheFirstItem()
        } finally {
            composeRule.mainClock.autoAdvance = true
        }
        composeRule.onNodeWithText("계속하기").performScrollTo().performClick()

        // 영아기는 초점 없이 바로 진행되고(매해 사건 보장), 첫 장 표지는 유년기에 나온다.
        // 결정 화면과 장 표지를 한 번씩 볼 때까지 진행한다.
        var sawChapter = false
        var sawDecision = false
        var sawAuto = false
        var sawEnding = false
        for (action in 0 until 150) {
            when (waitForAny("decision_content", "chapter_content", "auto_progress_content", "recap_screen", "run_end_content")) {
                "chapter_content" -> {
                    chooseFirstFocus(screenshot = if (sawChapter) null else "02_chapter.png")
                    sawChapter = true
                }
                "auto_progress_content" -> {
                    if (!sawAuto) {
                        // 10주차: 초점 요약 박스 대신 상단 캐릭터 · 건강바와 하단 시기선
                        composeRule.onNodeWithTag("play_top_bar").assertIsDisplayed()
                        composeRule.onNodeWithTag("period_track").assertIsDisplayed()
                        saveScreenshot("03_auto_progress.png")
                        sawAuto = true
                    }
                    composeRule.onNodeWithText("다음 결정까지 ›").performClick()
                }
                "decision_content" -> {
                    resolveDecision(screenshot = !sawDecision)
                    sawDecision = true
                }
                "recap_screen" -> {
                    // 10주차 종료 흐름: 주마등 → 미래 모습 → 인생기록증
                    saveScreenshot("07_recap.png")
                    composeRule.onNodeWithTag("recap_skip").performClick()
                    waitForAny("future_next")
                    composeRule.onNodeWithTag("future_next").performScrollTo().performClick()
                    waitForAny("certificate")
                    composeRule.onNodeWithText("인생기록증").assertIsDisplayed()
                    saveScreenshot("08_certificate.png")
                    sawEnding = true
                    break
                }
                "run_end_content" -> {
                    composeRule.onNodeWithText("인생 요약").performScrollTo().assertIsDisplayed()
                    saveScreenshot("07_ending.png")
                    sawEnding = true
                    break
                }
            }
        }
        assertTrue("결정 화면에 닿지 못했다", sawDecision)
        assertTrue("장 표지에 닿지 못했다", sawChapter)
        assertTrue("한 판이 결말까지 완료돼야 한다", sawEnding)
    }

    /** 시계를 멈춘 채 [tag]가 나타날 때까지 실제 시간을 조금씩 흘리며 한 프레임씩 넘긴다(그림 읽기 · 화면 이동). */
    private fun awaitTagFrameByFrame(tag: String, timeoutMs: Long = 20_000) {
        val end = System.currentTimeMillis() + timeoutMs
        while (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < end) { "$tag 화면이 나타나지 않았다" }
            Thread.sleep(10)
            composeRule.mainClock.advanceTimeByFrame()
        }
    }

    private fun advanceClock(millis: Long) {
        composeRule.mainClock.advanceTimeBy(millis)
        composeRule.mainClock.advanceTimeByFrame()
    }

    /**
     * 시계를 멈춘 상태에서: 프롤로그를 건너뛰고, 돌잡이 그림에서 첫 물건(피아노 장난감)을 골라 확인한 뒤 결과가 뜰 때까지 넘긴다.
     * 결과 화면의 '계속하기'는 시계를 다시 흘린 뒤 누른다.
     */
    private fun skipThePrologueAndPickTheFirstItem() {
        awaitTagFrameByFrame("life_prologue")
        // 화면이 바뀐 직후 0.3초는 앞 화면 연타가 새 버튼을 누르지 않게 터치를 막는다(2026-11-09). 사람처럼 그 뒤에 누른다.
        advanceClock(TAP_GUARD_MILLIS + 50)
        saveScreenshot("04_prologue.png")
        composeRule.onNodeWithTag("prologue_skip").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        // 물건 자리는 돌상 그림을 다 읽은 뒤에 생긴다.
        awaitTagFrameByFrame("doljabi_item_A")
        advanceClock(TAP_GUARD_MILLIS + 50)
        saveScreenshot("04_doljabi_pick.png")
        composeRule.onNodeWithTag("doljabi_item_A").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("doljabi_confirm").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.mainClock.advanceTimeByFrame()
        awaitTagFrameByFrame("decision_outcome")
        advanceClock(TAP_GUARD_MILLIS + 50)
        saveScreenshot("04_doljabi_result.png")
    }

    /** 돌발이면 팝업을 닫고, 고를 수 있는 첫 선택지(A)를 고른 뒤 결과에서 계속한다. */
    private fun resolveDecision(screenshot: Boolean) {
        if (composeRule.onAllNodesWithTag("incident_popup").fetchSemanticsNodes().isNotEmpty()) {
            if (screenshot) saveScreenshot("04_incident_popup.png")
            composeRule.onNodeWithText("사건 보기").performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        // 그림 선노출 → 본문 → 선택지 (2026-11-13). 첫 사건(돌잡이)은 앞에서 프롤로그 · 돌잡이 고르기로 이미 지났다. 선노출이 뜨면 한 번 눌러 넘긴다.
        var sawPreview = false
        composeRule.waitUntil(timeoutMillis = 20_000) {
            if (composeRule.onAllNodesWithTag("scene_preview").fetchSemanticsNodes().isNotEmpty()) {
                if (screenshot && !sawPreview) saveScreenshot("05_scene_preview.png")
                sawPreview = true
                composeRule.onNodeWithTag("scene_preview").performClick()
            }
            composeRule.onAllNodesWithTag("decision_choice_A").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("decision_choice_A").performScrollTo().assertIsDisplayed()
        if (screenshot) {
            saveScreenshot("05_decision.png")
            // 숫자 확률과 이름 자리 표시는 어디에도 보이면 안 된다 (R-43).
            composeRule.onAllNodes(hasText("%", substring = true)).assertCountEquals(0)
            composeRule.onAllNodes(hasText("{name", substring = true)).assertCountEquals(0)
        }
        if (screenshot) {
            // 선택지가 막 나타난 직후 300ms는 터치를 삼킨다(본문 끝 순간 보호). 지난 뒤 누른다.
            composeRule.mainClock.advanceTimeBy(com.example.lifegame.ui.screens.TAP_GUARD_MILLIS + 50)
            composeRule.onNodeWithText("장면 보기").performScrollTo().performClick()
            composeRule.onNodeWithTag("decision_content").assertDoesNotExist()
            saveScreenshot("05_scene_only.png")
            composeRule.onRoot().performTouchInput { click(center) }
            composeRule.onNodeWithTag("decision_content").assertIsDisplayed()
        }
        // Wait for the reveal and choose an enabled option; A can legitimately be locked.
        composeRule.waitUntil(timeoutMillis = 20_000) {
            if (composeRule.onAllNodesWithTag("incident_popup").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithText("사건 보기").performScrollTo().performClick()
            }
            if (composeRule.onAllNodesWithTag("decision_outcome").fetchSemanticsNodes().isEmpty()) {
                val key = listOf("A", "B", "C").firstOrNull {
                    composeRule.onAllNodes(hasTestTag("decision_choice_$it") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                if (key != null) composeRule.onNodeWithTag("decision_choice_$key").performScrollTo().performClick()
            }
            composeRule.onAllNodesWithTag("decision_outcome").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("decision_outcome").performScrollTo().assertIsDisplayed()
        if (screenshot) saveScreenshot("06_outcome.png")
        val next = if (composeRule.onAllNodes(hasText("계속하기")).fetchSemanticsNodes().isNotEmpty()) "계속하기" else "인생 정리하기"
        composeRule.onNodeWithText(next).performScrollTo().performClick()
    }

    private fun chooseFirstFocus(screenshot: String?) {
        composeRule.onAllNodesWithTag("focus_option")[0].performScrollTo().performClick()
        if (screenshot != null) saveScreenshot(screenshot)
        composeRule.onNodeWithText("시작하기", substring = true).performClick()
    }

    /** 태그 중 하나가 화면에 나타날 때까지 기다리고, 나타난 태그를 돌려준다. */
    private fun waitForAny(vararg tags: String): String {
        var found: String? = null
        composeRule.waitUntil(timeoutMillis = 20_000) {
            found = tags.firstOrNull { tag ->
                composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            }
            found != null
        }
        // 화면이 바뀐 직후 0.3초는 앞 화면 연타가 새 버튼을 누르지 않게 터치를 막는다(2026-11-09). 사람처럼 그 뒤에 누른다.
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("screen_change_tap_guard").fetchSemanticsNodes().isEmpty() }
        return requireNotNull(found)
    }

    private fun saveScreenshot(fileName: String) {
        composeRule.waitForIdle()
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val directory = requireNotNull(
            InstrumentationRegistry.getInstrumentation().targetContext
                .getExternalFilesDir("week7-frontend"),
        ) { "화면 검증 이미지를 저장할 앱 외부 파일 경로가 없습니다." }
        assertTrue("화면 검증 디렉터리를 만들 수 없습니다.", directory.isDirectory || directory.mkdirs())
        File(directory, fileName).outputStream().use { stream ->
            assertTrue("화면 검증 이미지를 저장하지 못했습니다.", bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
    }
}
