package com.example.lifegame.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.data.V4ProgressStore
import com.example.lifegame.domain.model.CutsceneStatus
import com.example.lifegame.domain.model.LifePeriod
import com.example.lifegame.ui.avatar.AvatarLook
import com.example.lifegame.ui.screens.CharacterSelectScreen
import com.example.lifegame.ui.screens.DOLJABI_CONFIRM_RETRY_MILLIS
import com.example.lifegame.ui.screens.DOLJABI_EVENT_ID
import com.example.lifegame.ui.screens.DOLJABI_PICK_PROMPT
import com.example.lifegame.ui.screens.DoljabiPickScreen
import com.example.lifegame.ui.screens.DoljabiStage
import com.example.lifegame.ui.screens.EndingFlowScreen
import com.example.lifegame.ui.screens.EndingStep
import com.example.lifegame.ui.screens.LifePrologueScreen
import com.example.lifegame.ui.screens.PROLOGUE_BLINK_CLOSE_MILLIS
import com.example.lifegame.ui.screens.PROLOGUE_LINE_HOLD_MILLIS
import com.example.lifegame.ui.screens.PROLOGUE_SCENE_COUNT
import com.example.lifegame.ui.screens.PROLOGUE_TYPE_MILLIS_PER_CHAR
import com.example.lifegame.ui.screens.PROLOGUE_WAKE_MILLIS
import com.example.lifegame.ui.screens.PrologueLine
import com.example.lifegame.ui.screens.PrologueSceneUi
import com.example.lifegame.ui.screens.TAP_GUARD_MILLIS
import com.example.lifegame.ui.screens.TitleCollectionScreen
import com.example.lifegame.ui.screens.doljabiStageOf
import com.example.lifegame.ui.screens.prologueScenes
import com.example.lifegame.ui.screens.spoken
import com.example.lifegame.ui.theme.LifeGameTheme
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2026-11-13 김재겸 과제(화면 흐름 · 시연 조작 · 커스터마이징)의 기기 테스트.
 * 새 인생 프롤로그(장면 차례 · 이름 · 타자 · 터치 · 저절로 넘김 · 움직임 줄이기 / TalkBack의 "다음" · 건너뛰기 · 복원)와
 * 돌잡이 고르기(그림에서만 고름 · 확인 한 번 · 다시 누르기 · 화면 재생성), 2026-12-03 돌잡이 컷신을 바꿈.
 * 커스터마이징 선택값 저장 · 복원, 주사위 결과 줄, 도전 코드 입력 · 오류, 결말 계기 카드 · 회상 · 다시 만난 사람, 칭호 목표.
 * 실제 ViewModel을 쓰는 테스트는 테스트 전용 이름의 저장소를 쓰고 끝나면 지운다(실제 저장 파일은 건드리지 않음).
 */
@RunWith(AndroidJUnit4::class)
class Week13ScreenFlowTest {
    @get:Rule val compose = createComposeRule()

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefNames = mutableSetOf<String>()
    private val prefix = "week13_flow_${System.nanoTime()}_"
    private val app = object : Application() {
        init { attachBaseContext(base) }
        override fun getSharedPreferences(name: String, mode: Int) =
            base.getSharedPreferences(prefix + name, mode).also { prefNames += prefix + name }
    }

    @After fun cleanOnlyTestPreferences() {
        prefNames.forEach {
            base.getSharedPreferences(it, android.content.Context.MODE_PRIVATE).edit().clear().commit()
            base.deleteSharedPreferences(it)
        }
    }

    /**
     * [motion] · [touchExploration]이 null이 아니면 움직임 조건을 고정한다(PinnedMotion: 앱의 "화면 움직임" 설정과 TalkBack).
     * [host]를 주면 그 위에 올려 화면을 버렸다가 저장된 상태로 다시 만들 수 있다(회전 · 다크 모드 전환 같은 화면 재생성).
     */
    private fun setScreen(
        fontScale: Float = 1f,
        width: Int = 360,
        height: Int = 740,
        motion: Boolean? = null,
        touchExploration: Boolean? = null,
        host: ManualRestoreHost? = null,
        content: @Composable () -> Unit,
    ) {
        val body: @Composable () -> Unit = {
            val deviceDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity, fontScale = fontScale)) {
                LifeGameTheme {
                    PinnedMotion(motion, touchExploration) {
                        Box(Modifier.requiredSize(width.dp, height.dp).clipToBounds()) { content() }
                    }
                }
            }
        }
        if (host != null) host.setContent(body) else compose.setContent(body)
    }

    private fun advance(millis: Long) {
        compose.mainClock.advanceTimeBy(millis)
        compose.mainClock.advanceTimeByFrame()
    }

    // ---- 새 인생 프롤로그 · 돌잡이 고르기 공통 ----
    // 프롤로그 · 돌잡이 테스트는 360×640dp 틀에 올린다(가로 360dp 기기에서도 위 · 아래 단추가 창 밖으로 나가지 않는 높이).
    // 모두 시계를 멈추고(mainClock.autoAdvance = false) 직접 넘긴다. 움직임을 허용한 프롤로그는 시계가 저절로 가면
    // 기다리는 동안 끝까지 흘러가 버린다. 시계를 멈춘 동안에는 performScrollTo를 쓰지 않는다(애니메이션이 끝나지 않아 멈춘다).

    private fun exists(tag: String, unmerged: Boolean = false) =
        compose.onAllNodes(hasTestTag(tag), useUnmergedTree = unmerged).fetchSemanticsNodes().isNotEmpty()

    /** 그림 읽기처럼 다른 스레드 일을 기다린다. 실제 시간을 조금씩 흘리며 시계는 한 프레임씩만 넘긴다. */
    private fun awaitTag(tag: String, timeoutMs: Long = 15_000) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!exists(tag)) {
            check(System.currentTimeMillis() < end) { "$tag 화면이 나타나지 않았다" }
            Thread.sleep(10)
            compose.mainClock.advanceTimeByFrame()
        }
    }

    /** 대화 상자가 TalkBack에 읽어 주는 지금 대사("말하는 사람: 대사"). 장면이 바뀌는 중이라 비어 있거나 프롤로그가 없으면 null. */
    private fun dialogue(): String? = compose.onAllNodes(hasTestTag("prologue_dialogue")).fetchSemanticsNodes()
        .singleOrNull()?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()?.takeIf { it.isNotEmpty() }

    /** 대사 끝 ▼: 움직임을 허용하고, 대사를 다 쳤고, 장면이 바뀌는 중이 아닐 때만 있다. */
    private fun caretShown() = exists("prologue_caret", unmerged = true)

    /** 지금 대사를 끝까지 칠 때까지(▼) 시계를 한 글자씩 넘긴다. 저절로 넘기기(1.3초)보다 훨씬 짧은 간격이라 대사를 놓치지 않는다. */
    private fun awaitCaret(timeoutMs: Long = 20_000) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!caretShown()) {
            check(System.currentTimeMillis() < end) { "대사를 끝까지 치지 않았다(지금 대사: ${dialogue()})" }
            advance(PROLOGUE_TYPE_MILLIS_PER_CHAR)
        }
    }

    /** 첫 장면이 다 열려(눈을 다 떠서) 대화 상자에 대사가 들어올 때까지 프레임을 넘긴다. */
    private fun awaitDialogue(timeoutMs: Long = 30_000) {
        val end = System.currentTimeMillis() + timeoutMs
        while (dialogue() == null) {
            check(System.currentTimeMillis() < end) { "대사가 나타나지 않았다" }
            // Poll opening in 64ms steps: per-frame semantics reads exhausted wall time on slow CI.
            advance(64)
        }
    }

    /** 프롤로그 화면 가운데를 한 번 누른다. */
    private fun tapPrologue() {
        compose.onNodeWithTag("life_prologue").performClick()
        compose.mainClock.advanceTimeByFrame()
    }

    /** [scenes]의 [sceneIndex]번째 장면에서 [line]을 보여 준다: 장면 · 장 번호 · 제목, 이름표 · 대사 글, TalkBack이 읽는 말. */
    private fun assertShowing(scenes: List<PrologueSceneUi>, sceneIndex: Int, line: PrologueLine) {
        val scene = scenes[sceneIndex]
        compose.onNodeWithTag("prologue_scene_${scene.key}").assertExists()
        compose.onNodeWithTag("prologue_chapter")
            .assertTextContains("PROLOGUE ${sceneIndex + 1} / $PROLOGUE_SCENE_COUNT")
            .assertTextContains(scene.title)
        assertEquals(line.spoken, dialogue())
        compose.onNodeWithTag("prologue_text", useUnmergedTree = true).assertTextEquals(line.text)
        val speaker = line.speaker
        if (speaker != null) {
            compose.onNodeWithTag("prologue_speaker", useUnmergedTree = true).assertTextEquals(speaker)
        } else {
            compose.onAllNodesWithTag("prologue_speaker", useUnmergedTree = true).assertCountEquals(0)
        }
    }

    /** 다른 스레드에서 읽는 그림이 화면에 들어올 실제 시간을 주되, 시계는 몇 프레임만 넘긴다(대사가 넘어가지 않게). */
    private fun settleImages() = repeat(4) {
        Thread.sleep(250)
        compose.mainClock.advanceTimeByFrame()
    }

    private fun bounds(tag: String, unmerged: Boolean = false): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNode().boundsInRoot

    /** [tag]가 [frame](화면 틀) 안에 있다(반올림 1px 허용). */
    private fun assertInside(tag: String, frame: Rect, unmerged: Boolean = false) {
        val box = bounds(tag, unmerged)
        assertTrue(
            "$tag 가 화면 밖으로 나간다: $box (화면 $frame)",
            box.left >= frame.left - 1 && box.top >= frame.top - 1 && box.right <= frame.right + 1 && box.bottom <= frame.bottom + 1,
        )
    }

    /** 실제 새 인생의 첫 결정(돌잡이). 이름이 들어간 사회자 대사와 일곱 선택지를 콘텐츠 그대로 쓴다. */
    private fun startDoljabiLife(name: String = "재겸", status: CutsceneStatus? = null): LifeGameViewModel {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile(name, Gender.FEMALE, null, runSeed = 20261203L))
            if (status != null) vm.setCutsceneStatus(status)
        }
        assertEquals(DOLJABI_EVENT_ID, vm.play?.decision?.eventId)
        return vm
    }

    // ---- 새 인생 프롤로그 ----

    /** 다섯 장면 · 모든 대사가 차례대로, 이름을 넣어 나온다. 화면을 누르면 넘어가고 마지막 대사 뒤에는 끝(완료)을 한 번만 알린다. */
    @Test
    fun prologueShowsEveryLineInOrderWithThePlayersNameAndTapsMoveItOn() {
        val finished = mutableListOf<CutsceneStatus>()
        var started = 0
        val scenes = prologueScenes("재겸")
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false) {
            LifePrologueScreen(playerName = "재겸", runKey = "run-order", onStart = { started++ }, onFinish = { finished += it })
        }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(1, started)
        // 첫 장면은 처음 눈을 뜨듯 열린다. 그동안 대화 상자는 비어 있고, 화면을 눌러도 넘어가지 않는다.
        compose.onNodeWithTag("prologue_scene_pregnant").assertExists()
        compose.onNodeWithTag("prologue_skip").assertIsDisplayed()
        assertNull(dialogue())
        tapPrologue()
        advance(PROLOGUE_WAKE_MILLIS / 2)
        assertNull("눈을 뜨는 동안에는 대사가 없다", dialogue())

        val spokenLines = mutableListOf<String>()
        scenes.forEachIndexed { sceneIndex, scene ->
            scene.lines.forEachIndexed { lineIndex, line ->
                awaitCaret()
                assertShowing(scenes, sceneIndex, line)
                spokenLines += requireNotNull(dialogue())
                if (lineIndex == 1 && scene.key in setOf("newborn", "dol_party")) {
                    settleImages()
                    save("w13_prologue_${scene.key}.png")
                }
                tapPrologue()
            }
        }
        // 눈을 뜨는 동안 누른 것은 첫 대사를 건너뛰게 하지 않았다: 본 대사가 대본 그대로다.
        assertEquals(scenes.flatMap { scene -> scene.lines.map { it.spoken } }, spokenLines)
        // 이름이 들어가는 대사(세상에 나온 날 · 돌잔치)
        assertTrue(spokenLines.contains("엄마: 재겸아, 만나서 반가워."))
        assertTrue(spokenLines.contains("아빠: 드디어 만났네, 우리 재겸."))
        assertTrue(spokenLines.contains("사회자: 오늘의 주인공 재겸 아기, 박수로 맞아 주세요!"))
        assertEquals(listOf(CutsceneStatus.COMPLETED), finished)
        // 끝난 뒤 터치 · 시간은 끝을 다시 알리지 않는다.
        tapPrologue()
        advance(PROLOGUE_LINE_HOLD_MILLIS * 3)
        assertEquals(listOf(CutsceneStatus.COMPLETED), finished)
        assertEquals(1, started)
    }

    /** 치는 중의 첫 터치는 대사를 다 보여 주기만 하고, 다음 터치에 넘어간다. 장면이 바뀌는(눈을 감았다 뜨는) 중의 터치는 듣지 않는다. */
    @Test
    fun aTapFirstShowsTheWholeLineThenMovesOnAndTapsDuringABlinkAreIgnored() {
        val finished = mutableListOf<CutsceneStatus>()
        val scenes = prologueScenes("재겸")
        val first = scenes[0].lines
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false) {
            LifePrologueScreen(playerName = "재겸", runKey = "run-tap", onStart = {}, onFinish = { finished += it })
        }
        compose.mainClock.advanceTimeByFrame()
        awaitDialogue()
        advance(PROLOGUE_TYPE_MILLIS_PER_CHAR * 3)
        assertFalse("아직 치는 중이다", caretShown())
        assertEquals("치는 중에도 TalkBack은 대사 전체를 읽는다", first[0].spoken, dialogue())
        compose.onNodeWithTag("prologue_text", useUnmergedTree = true).assertTextEquals(first[0].text)

        // 첫 터치: 대사를 다 보여 주기만 한다.
        tapPrologue()
        compose.mainClock.advanceTimeByFrame()
        assertTrue("대사를 다 보여 준다", caretShown())
        assertEquals(first[0].spoken, dialogue())
        // 다음 터치: 다음 대사를 처음부터 친다.
        tapPrologue()
        assertEquals(first[1].spoken, dialogue())
        assertFalse(caretShown())
        awaitCaret()
        tapPrologue()
        awaitCaret()
        assertEquals(first[2].spoken, dialogue())

        // 장면의 마지막 대사 뒤 터치: 눈을 감았다 뜨는 동안 대화 상자가 비고, 그 사이 터치는 듣지 않는다.
        tapPrologue()
        assertNull("장면이 바뀌는 동안 대화 상자는 빈다", dialogue())
        advance(PROLOGUE_BLINK_CLOSE_MILLIS)
        tapPrologue()
        awaitCaret()
        compose.onNodeWithTag("prologue_scene_newborn").assertExists()
        assertEquals("전환 중 터치로 새 장면의 첫 대사를 건너뛰지 않는다", scenes[1].lines[0].spoken, dialogue())
        assertTrue(finished.isEmpty())
    }

    /**
     * 가만히 두면 대사마다 끝까지 친 뒤 1.3초 머물고 저절로 넘어가, 다섯 장면의 모든 대사(16줄)를 지나 끝(완료)난다.
     * 실제 플레이 화면에서는 그다음이 돌잡이 고르기다. 프롤로그는 능력치를 바꾸지 않는다.
     */
    @Test
    fun leftAloneThePrologueTypesHoldsAndAdvancesEveryLineThenLandsOnThePick() {
        val vm = startDoljabiLife()
        val play = requireNotNull(vm.play)
        val expected = prologueScenes(play.playerName).flatMap { scene -> scene.lines.map { scene.key to it.spoken } }
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        awaitTag("life_prologue")
        expected.forEachIndexed { index, (key, spoken) ->
            awaitCaret()
            compose.onNodeWithTag("prologue_scene_$key").assertExists()
            assertEquals("${index + 1}번째 대사", spoken, dialogue())
            // 다 친 대사는 머무는 동안 그대로다.
            advance(PROLOGUE_LINE_HOLD_MILLIS - 200)
            assertEquals("${index + 1}번째 대사가 머무는 동안 넘어가지 않는다", spoken, dialogue())
            assertTrue(caretShown())
            // 그 뒤 누르지 않아도 넘어간다(다음 대사를 치기 시작하거나, 장면이 바뀌거나, 끝난다).
            var waited = 0L
            while (caretShown() && !exists("doljabi_pick")) {
                check(waited < 1_000) { "${index + 1}번째 대사가 저절로 넘어가지 않았다" }
                advance(16)
                waited += 32
            }
        }
        awaitTag("doljabi_pick")
        compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
        assertEquals(CutsceneStatus.COMPLETED, requireNotNull(vm.play).presentation.cutscene)
        assertEquals(CutsceneStatus.COMPLETED, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        assertEquals("프롤로그는 능력치를 바꾸지 않는다", play.stats, requireNotNull(vm.play).stats)
        assertNull("돌잡이는 아직 고르지 않았다", vm.play?.outcome)
    }

    /** 건너뛰기는 눈을 뜨는 중에도 곧바로 끝(건너뜀)내고 한 번만 알린다. 그 뒤 터치 · 저절로 넘기기는 끝을 다시 알리지 않는다. */
    @Test
    fun skipEndsThePrologueAtOnceAndNothingEndsItAgain() {
        val finished = mutableListOf<CutsceneStatus>()
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false) {
            LifePrologueScreen(playerName = "", runKey = "run-skip", onStart = {}, onFinish = { finished += it })
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("prologue_skip").assertIsDisplayed().assertContentDescriptionEquals("건너뛰기").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf(CutsceneStatus.SKIPPED), finished)
        compose.onNodeWithTag("prologue_skip").performClick()
        tapPrologue()
        advance(PROLOGUE_WAKE_MILLIS + PROLOGUE_LINE_HOLD_MILLIS * 4)
        assertEquals("건너뛴 뒤 터치 · 저절로 넘기기가 끝을 다시 알리지 않는다", listOf(CutsceneStatus.SKIPPED), finished)
    }

    /** 움직임 줄이기(앱의 "화면 움직임" 끔), 360×640dp · 글자 200%: 대사를 처음부터 다 보여 주고 "다음 ▶" · 화면 터치로만 넘긴다. */
    @Test
    fun reducedMotionShowsWholeLinesThatOnlyNextOrATapMoveOn() =
        stepThroughWithoutMotion(touchExploration = false, fontScale = 2f)

    /** TalkBack(터치 탐색): 움직임 설정과 상관없이 대사를 다 보여 주고, 대화 상자를 두 번 탭하거나 "다음 ▶"으로 넘긴다. */
    @Test
    fun talkBackShowsWholeLinesAndTheDialogueIsItsOwnNextButton() =
        stepThroughWithoutMotion(touchExploration = true, fontScale = 1f)

    private fun stepThroughWithoutMotion(touchExploration: Boolean, fontScale: Float) {
        val finished = mutableListOf<CutsceneStatus>()
        val scenes = prologueScenes("재겸")
        compose.mainClock.autoAdvance = false
        // 움직임 줄이기는 앱 설정(LocalExperiencePreferences)으로 끄고, TalkBack은 터치 탐색(LocalTouchExploration)만 켠다.
        setScreen(fontScale = fontScale, height = 640, motion = touchExploration, touchExploration = touchExploration) {
            LifePrologueScreen(playerName = "재겸", runKey = "run-still", onStart = {}, onFinish = { finished += it })
        }
        compose.mainClock.advanceTimeByFrame()
        val frame = bounds("life_prologue")
        var step = 0
        scenes.forEachIndexed { sceneIndex, scene ->
            scene.lines.forEach { line ->
                // 넘긴 다음 프레임에 대사 전체가 보인다(한 글자씩 치지 않고, 장면도 눈꺼풀 · 흰 빛 없이 바로 바뀐다).
                assertShowing(scenes, sceneIndex, line)
                compose.onAllNodesWithTag("prologue_caret", useUnmergedTree = true).assertCountEquals(0)
                compose.onNodeWithTag("prologue_next").assertIsDisplayed().assertContentDescriptionEquals("다음")
                assertInside("prologue_next", frame)
                assertInside("prologue_dialogue", frame)
                assertInside("prologue_skip", frame)
                compose.onNodeWithTag("prologue_dialogue")
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
                    .assert(SemanticsMatcher("두 번 탭하면 '다음'") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "다음" })
                if (step == 0) {
                    // 기다려도 저절로 넘어가지 않는다.
                    advance(PROLOGUE_WAKE_MILLIS + PROLOGUE_LINE_HOLD_MILLIS * 5)
                    assertShowing(scenes, sceneIndex, line)
                    save(if (touchExploration) "w13_prologue_talkback.png" else "w13_prologue_reduced_360x640_200.png")
                }
                when {
                    touchExploration && step % 2 == 1 ->
                        compose.onNodeWithTag("prologue_dialogue").performSemanticsAction(SemanticsActions.OnClick)
                    !touchExploration && step % 3 == 2 -> compose.onNodeWithTag("life_prologue").performClick()
                    else -> compose.onNodeWithTag("prologue_next").performClick()
                }
                compose.mainClock.advanceTimeByFrame()
                step++
            }
        }
        assertEquals(scenes.sumOf { it.lines.size }, step)
        assertEquals(listOf(CutsceneStatus.COMPLETED), finished)
    }

    /** 화면이 다시 만들어져도(회전 · 다크 모드 전환) 처음 눈을 뜨는 연출을 다시 하지 않고 같은 장면 · 같은 대사에서 이어 간다. */
    @Test
    fun thePrologueKeepsItsSceneAndLineWhenTheScreenIsRecreated() {
        val finished = mutableListOf<CutsceneStatus>()
        val scenes = prologueScenes("재겸")
        val host = ManualRestoreHost(compose)
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false, host = host) {
            LifePrologueScreen(playerName = "재겸", runKey = "run-restore", onStart = {}, onFinish = { finished += it })
        }
        compose.mainClock.advanceTimeByFrame()
        // 첫 장면 세 줄과 둘째 장면 첫 줄을 넘겨 둘째 장면의 둘째 대사까지 간다.
        repeat(scenes[0].lines.size + 1) {
            awaitCaret()
            tapPrologue()
        }
        awaitCaret()
        assertEquals(scenes[1].lines[1].spoken, dialogue())

        host.recreate()
        assertEquals(1, host.recreations)
        compose.onNodeWithTag("prologue_scene_newborn").assertExists()
        assertEquals("눈을 다시 뜨지 않고 바로 같은 대사", scenes[1].lines[1].spoken, dialogue())
        awaitCaret()
        assertEquals(scenes[1].lines[1].spoken, dialogue())
        tapPrologue()
        awaitCaret()
        assertEquals(scenes[1].lines[2].spoken, dialogue())
        assertTrue(finished.isEmpty())
    }

    /**
     * 새 인생 → 첫 결정(돌잡이) 앞에서 프롤로그 → 건너뛰기 → 돌잡이 고르기(같은 그림을 결정 화면 선노출로 다시 보여 주지 않음).
     * 프롤로그 상태는 저장되고, 앱을 다시 열어 이어하면 프롤로그를 다시 보여 주지 않는다. 프롤로그는 능력치를 바꾸지 않는다.
     */
    @Test
    fun newLifeShowsThePrologueBeforeTheDoljabiPickAndRestoresItsState() {
        val vm = startDoljabiLife()
        val play = requireNotNull(vm.play)
        assertEquals(PlayPhase.DECISION, play.phase)
        assertEquals(CutsceneStatus.NOT_STARTED, play.presentation.cutscene)
        val statsBefore = play.stats
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        advance(TAP_GUARD_MILLIS + 100) // 화면 전환 직후 터치 보호
        compose.onNodeWithTag("life_prologue").assertIsDisplayed()
        compose.onAllNodesWithTag("doljabi_pick").assertCountEquals(0)
        assertEquals(CutsceneStatus.PLAYING, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        compose.onNodeWithTag("prologue_skip").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(vm.play).presentation.cutscene)
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        assertEquals("프롤로그는 능력치를 바꾸지 않는다", statsBefore, requireNotNull(vm.play).stats)
        // 건너뛰면 곧바로 돌잡이 고르기. 같은 돌상 그림을 결정 화면의 선노출 · 본문으로 다시 보여 주지 않는다.
        awaitTag("doljabi_pick")
        compose.onAllNodesWithTag("scene_preview").assertCountEquals(0)
        compose.onAllNodesWithTag("decision_body").assertCountEquals(0)
        assertNull("돌잡이 고르기는 건너뛰지 않는다", vm.play?.outcome)

        // 앱을 다시 열어 이어하면 프롤로그 없이 돌잡이 고르기.
        lateinit var restarted: LifeGameViewModel
        compose.runOnUiThread { restarted = LifeGameViewModel(app).apply { continueLife() } }
        val again = requireNotNull(restarted.play)
        assertEquals(CutsceneStatus.SKIPPED, again.presentation.cutscene)
        assertEquals(DoljabiStage.PICK, doljabiStageOf(again.decision?.eventId, again.outcome != null, again.presentation.cutscene))
    }

    /** 이어하기: 재생 중에 꺼진 프롤로그는 첫 장면부터 다시, 끝까지 봤거나 건너뛴 프롤로그는 다시 없이 돌잡이 고르기. */
    @Test
    fun aRestoredLifeReplaysAnUnfinishedPrologueFromTheStartAndAFinishedOneGoesToThePick() {
        var current by mutableStateOf<LifeGameViewModel?>(null)
        var generation by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        // generation이 바뀌면 새 composition 그룹이 되어 rememberSaveable이 되살아나지 않는다(프로세스 종료와 같음).
        setScreen(height = 640, motion = true, touchExploration = false) {
            key(generation) { current?.let { PlayHost(gameViewModel = it, onGoHome = {}) } }
        }
        val firstLine = prologueScenes("재겸")[0].lines[0].spoken
        for (status in listOf(CutsceneStatus.PLAYING, CutsceneStatus.COMPLETED, CutsceneStatus.SKIPPED)) {
            startDoljabiLife(status = status)
            lateinit var restored: LifeGameViewModel
            compose.runOnUiThread {
                restored = LifeGameViewModel(app).apply { continueLife() }
                current = restored
                generation++
            }
            assertEquals(status, requireNotNull(restored.play).presentation.cutscene)
            compose.mainClock.advanceTimeByFrame()
            if (status == CutsceneStatus.PLAYING) {
                awaitTag("life_prologue")
                compose.onNodeWithTag("prologue_scene_pregnant").assertExists()
                compose.onAllNodesWithTag("doljabi_pick").assertCountEquals(0)
                awaitCaret()
                assertEquals("$status: 첫 장면 첫 대사부터", firstLine, dialogue())
            } else {
                awaitTag("doljabi_pick")
                compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
                compose.onAllNodesWithTag("decision_body").assertCountEquals(0)
                assertEquals(status, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
            }
        }
    }

    // ---- 돌잡이 고르기 ----

    /**
     * 그림에서만 고른다: 고르기 전에는 안내가 떠 있고 확인이 눌리지 않는다. 일곱 물건(A~G)을 그림 위 자리를 눌러 하나씩 바꿔 고를 수
     * 있고, 고르면 안내가 사라진다. 확인은 연타해도 한 번만 보내고, 반영되지 않은 채 화면이 그대로면 잠시 뒤 다시 누를 수 있다.
     */
    @Test
    fun theDoljabiIsPickedOnlyInThePictureAndEveryItemCanBeChosenThere() {
        val decision = requireNotNull(startDoljabiLife().play?.decision)
        val ids = listOf("A", "B", "C", "D", "E", "F", "G")
        assertEquals(ids, decision.choices.map { it.choiceId })
        val confirms = mutableListOf<String>()
        val shown = mutableListOf<String>()
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false) {
            DoljabiPickScreen(decision = decision, runKey = "run-pick", onConfirm = { confirms += it }, onImageShown = { shown += it })
        }
        // 물건 자리는 그림을 다 읽은 뒤에 생긴다.
        awaitTag("doljabi_item_A")
        compose.mainClock.advanceTimeByFrame()
        assertEquals("그림을 본 것으로 한 번 알린다", listOf(DOLJABI_EVENT_ID), shown)
        compose.onNodeWithTag("doljabi_pick_prompt").assertIsDisplayed().assertTextEquals(DOLJABI_PICK_PROMPT)
        compose.onNodeWithTag("doljabi_host_line").assertContentDescriptionEquals("사회자: 자~ 재겸 아기, 무엇을 잡을까요~?")
        compose.onNodeWithTag("doljabi_selected_label").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
        ids.forEach { id ->
            val choice = decision.choices.single { it.choiceId == id }
            compose.onNodeWithTag("doljabi_item_$id")
                .assertIsNotSelected()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assert(hasContentDescription(choice.label, substring = true))
        }
        // 물건 단추(칩)는 없고, 그림을 읽었으니 대신 쓰는 목록도 없다.
        compose.onAllNodesWithTag("doljabi_pick_fallback").assertCountEquals(0)
        // 고르기 전 확인은 눌리지 않는다.
        compose.onNodeWithTag("doljabi_confirm").assertIsDisplayed().assertIsNotEnabled().performClick()
        compose.mainClock.advanceTimeByFrame()
        assertTrue(confirms.isEmpty())
        save("w13_doljabi_pick_prompt.png")

        // 그림 위 물건 자리를 누르면 그 물건을 고른다. A → G 차례로 누르며 고른 것을 바꾼다.
        ids.forEach { id ->
            compose.onNodeWithTag("doljabi_item_$id").performClick()
            compose.mainClock.advanceTimeByFrame()
            ids.forEach { other ->
                val item = compose.onNodeWithTag("doljabi_item_$other")
                if (other == id) item.assertIsSelected() else item.assertIsNotSelected()
            }
            compose.onNodeWithTag("doljabi_selected_label").assertTextContains(decision.choices.single { it.choiceId == id }.label)
            compose.onAllNodesWithTag("doljabi_pick_prompt").assertCountEquals(0)
            compose.onNodeWithTag("doljabi_confirm").assertIsEnabled()
        }
        // 물건이 없는 곳(그림 위쪽)을 누르면 고른 것이 그대로다.
        compose.onNodeWithTag("doljabi_pick_image").performTouchInput { click(Offset(width * 0.5f, height * 0.12f)) }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("doljabi_item_G").assertIsSelected()
        // TalkBack은 물건 자리마다 놓인 투명한 라디오 버튼으로 고른다.
        compose.onNodeWithTag("doljabi_item_D").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("doljabi_item_D").assertIsSelected()
        compose.onNodeWithTag("doljabi_item_G").assertIsNotSelected()
        assertTrue("고르기만 해서는 보내지 않는다", confirms.isEmpty())
        save("w13_doljabi_pick_selected.png")

        // 확인을 빠르게 두 번 눌러도 한 번만 보낸다.
        compose.onNodeWithTag("doljabi_confirm").performTouchInput {
            click(center)
            click(center)
        }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("D"), confirms)
        compose.onNodeWithTag("doljabi_confirm").assertIsNotEnabled()
        // 저장 실패처럼 선택이 반영되지 않아 화면이 그대로면, 잠시 뒤 다시 누를 수 있다.
        advance(DOLJABI_CONFIRM_RETRY_MILLIS + 50)
        compose.onNodeWithTag("doljabi_confirm").assertIsEnabled().performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(listOf("D", "D"), confirms)
        assertEquals(listOf(DOLJABI_EVENT_ID), shown)
    }

    /** 고른 물건은 화면이 다시 만들어져도(회전 · 다크 모드 전환) 남고, 그대로 확인하면 그 선택지가 반영된다. */
    @Test
    fun theChosenItemSurvivesRecreatingThePickScreen() {
        val vm = startDoljabiLife(status = CutsceneStatus.SKIPPED)
        val label = requireNotNull(vm.play?.decision).choices.single { it.choiceId == "F" }.label
        val host = ManualRestoreHost(compose)
        compose.mainClock.autoAdvance = false
        setScreen(height = 640, motion = true, touchExploration = false, host = host) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        awaitTag("doljabi_item_F")
        advance(TAP_GUARD_MILLIS + 50)
        compose.onNodeWithTag("doljabi_item_F").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("doljabi_item_F").assertIsSelected()

        host.recreate()
        assertEquals(1, host.recreations)
        awaitTag("doljabi_item_F")
        compose.onNodeWithTag("doljabi_item_F").assertIsSelected()
        compose.onNodeWithTag("doljabi_selected_label").assertTextContains(label)
        compose.onAllNodesWithTag("doljabi_pick_prompt").assertCountEquals(0)
        compose.onNodeWithTag("doljabi_confirm").assertIsEnabled()
        assertNull("고르기만으로는 결정이 나지 않는다", vm.play?.outcome)
        assertTrue(requireNotNull(V4ProgressStore(app).load()).choices.isEmpty())

        advance(TAP_GUARD_MILLIS + 50)
        compose.onNodeWithTag("doljabi_confirm").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        awaitTag("outcome_text")
        val saved = requireNotNull(V4ProgressStore(app).load())
        assertEquals("F", saved.pendingOutcome?.choiceId)
        assertEquals(1, saved.choices.size)
    }

    // ---- 캐릭터 선택: 주사위 계산식 · 도전 코드 · 커스터마이징 ----

    /** 도전 코드로 주사위를 정해 첫 줄(운동능력)이 눈 1 · 눈 3이 되게 한다. 나머지는 3 · 4(합 7, 보정 0). */
    private val fixedRoll = "1,3,3,4,3,4,1,4,3,4,3,4"
    private val fixedCode = ChallengeCode.encode(ChallengeStart(Gender.FEMALE, fixedRoll, seed = 20261113L))

    /** Finish the IME resize before finding the button's touch coordinates. Never bypass onApply. */
    private fun enterCodeAndTapApply(code: String) {
        compose.onNodeWithTag("challenge_input").performScrollTo().performTextInput(code)
        compose.onNodeWithTag("challenge_input").assertTextContains(code, substring = false)
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithTag("challenge_apply").performScrollTo().assertIsDisplayed()
        compose.waitForIdle()
        compose.onNodeWithTag("challenge_apply").performTouchInput { click() }
    }

    private fun applyFixedChallengeCode() {
        enterCodeAndTapApply(fixedCode)
        // A missed tap must fail here, before later appearance or dice assertions mask its cause.
        compose.onNodeWithTag("challenge_message").assertTextContains("도전 코드의 출발선", substring = true)
    }

    @Test
    fun diceRowsLinkEachStatToItsEyesSumIncreaseAndFinalValue() {
        compose.mainClock.autoAdvance = true
        setScreen { CharacterSelectScreen(starters = emptyList(), onStart = {}) }
        applyFixedChallengeCode()
        compose.onNodeWithTag("challenge_message").assertExists()
        val rows = startingStatRows(checkNotNull(StartingRoll.decode(fixedRoll)))
        val wealth = rows.single { it.label == "경제력" }
        assertEquals(listOf(1, 4, 5, 5, 55), listOf(wealth.first, wealth.second, wealth.sum, wealth.increase, wealth.finalValue))
        compose.onNodeWithTag("dice_rule").performScrollTo().assertIsDisplayed()
        rows.forEach { expected ->
            val row = compose.onNodeWithTag("dice_row_${expected.label}").performScrollTo()
            row.assertIsDisplayed()
            val spoken = row.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()
            assertEquals(expected.speech, spoken)
            compose.onNodeWithTag("dice_formula_${expected.label}", useUnmergedTree = true).assertTextEquals(expected.formula)
        }
        // 3D 위에는 지금 보이는 눈의 능력치 이름이 붙고(처음은 운동능력), 줄을 누르면 그 능력치의 눈으로 바뀐다.
        compose.onNodeWithTag("dice_3d_label").performScrollTo().assertTextEquals("운동능력의 두 눈")
        compose.onNodeWithTag("dice_3d_stage").assertContentDescriptionEquals("운동능력: 주사위 1, 주사위 3, 합계 4")
        compose.onNodeWithTag("dice_row_지력").performScrollTo().performClick()
        compose.onNodeWithTag("dice_3d_label").performScrollTo().assertTextEquals("지력의 두 눈")
        compose.onNodeWithTag("dice_3d_stage").assertContentDescriptionEquals("지력: 주사위 3, 주사위 4, 합계 7")
        compose.onNodeWithTag("dice_row_지력").assertIsSelected()
        compose.onNodeWithTag("dice_row_운동능력").assertIsNotSelected()
        // 줄을 눌러도 다시 굴리지 않는다: 코드로 정한 출발선은 그대로이고 재굴림 버튼도 생기지 않는다.
        compose.onNodeWithTag("dice_no_reroll").assertExists()
        compose.onNodeWithTag("dice_formula_운동능력", useUnmergedTree = true).assertTextEquals(rows.first().formula)
        save("w13_dice_values.png")
    }

    @Test
    fun aWrongChallengeCodeShowsAnErrorAndKeepsTheScreen() {
        compose.mainClock.autoAdvance = true
        setScreen { CharacterSelectScreen(starters = emptyList(), onStart = {}) }
        compose.onNodeWithTag("challenge_apply").performScrollTo().performClick()
        compose.onNodeWithTag("challenge_error").assertTextContains("코드를 입력해 주세요.")
        val broken = fixedCode.dropLast(1) + if (fixedCode.last() == 'A') "B" else "A"
        enterCodeAndTapApply(broken)
        compose.onNodeWithTag("challenge_error").assertTextContains("코드 일부가 틀렸습니다", substring = true)
        compose.onAllNodesWithTag("dice_row_운동능력").assertCountEquals(0)
    }

    @Test
    fun chosenHairAndOutfitColorsGoIntoTheNewLifeAndSurviveTheSave() {
        var started: NewLifeProfile? = null
        compose.mainClock.autoAdvance = true
        setScreen { CharacterSelectScreen(starters = emptyList(), onStart = { started = it }) }
        applyFixedChallengeCode()
        compose.onNodeWithTag("option_hair_color_blond").performScrollTo().performClick()
        compose.onNodeWithTag("option_outfit_green").performScrollTo().performClick()
        // 미리보기 세 장(영아 · 청소년 · 중년)에 같은 설명이 붙고, 노년은 흰머리라 염색 표시가 없다.
        assertEquals(3, compose.onAllNodes(hasContentDescription("금발 염색", substring = true)).fetchSemanticsNodes().size)
        assertEquals(4, compose.onAllNodes(hasContentDescription("초록 옷", substring = true)).fetchSemanticsNodes().size)
        compose.onNodeWithTag("appearance_preview").performScrollTo()
        Thread.sleep(300) // 레이어 그림을 읽고 색을 입히는 시간
        compose.waitForIdle()
        save("w13_customization.png")
        compose.onNodeWithText("이 인생 시작하기").performClick()
        val profile = requireNotNull(started)
        assertEquals("hair_color_blond", profile.avatar.hairColorId)
        assertEquals("outfit_green", profile.avatar.outfitColorId)
        assertEquals(20261113L, profile.runSeed)

        // 실제 ViewModel로 시작해 저장한 뒤 다시 열어도 같은 외형 · 같은 시드다.
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(profile)
        }
        val saved = requireNotNull(V4ProgressStore(app).load())
        assertEquals("hair_color_blond", saved.avatar.hairColorId)
        assertEquals("outfit_green", saved.avatar.outfitColorId)
        assertEquals(20261113L, saved.state.runSeed)
        assertEquals(55, saved.state.stats.wealth)
        assertEquals(DiceRule.SUM_LG2.name, saved.startingDiceRule)
        lateinit var restarted: LifeGameViewModel
        compose.runOnUiThread { restarted = LifeGameViewModel(app).apply { continueLife() } }
        val look = requireNotNull(restarted.play).avatar
        assertEquals("hair_color_blond", look.hairColorId)
        assertEquals("outfit_green", look.outfitColorId)
        assertEquals(55, requireNotNull(restarted.play).stats.wealth)
    }

    @Test
    fun aLegacyChallengeKeepsItsRuleInPlayAndInTheSavedShareCode() {
        var started: NewLifeProfile? = null
        compose.mainClock.autoAdvance = true
        setScreen { CharacterSelectScreen(starters = emptyList(), onStart = { started = it }) }
        val legacy = ChallengeStart(Gender.FEMALE, fixedRoll, 20261113L, DiceRule.LEGACY_LG1)
        val code = ChallengeCode.encode(legacy)
        enterCodeAndTapApply(code)
        compose.onNodeWithTag("challenge_message").assertTextContains("도전 코드의 출발선", substring = true)
        compose.onNodeWithText("이 인생 시작하기").performClick()
        compose.runOnUiThread { LifeGameViewModel(app).startNewLife(requireNotNull(started)) }

        val saved = requireNotNull(V4ProgressStore(app).load())
        assertEquals(46, saved.state.stats.wealth)
        assertEquals(DiceRule.LEGACY_LG1.name, saved.startingDiceRule)
        assertEquals(code, saved.extensionState.challengeCode.input)
    }

    @Test
    fun characterScreenFitsASmallScreenWithLargeText() {
        compose.mainClock.autoAdvance = true
        setScreen(fontScale = 2.0f, width = 360, height = 640) { CharacterSelectScreen(starters = emptyList(), onStart = {}) }
        applyFixedChallengeCode()
        val rootWidth = compose.onRoot().fetchSemanticsNode().size.width
        listOf("dice_row_운동능력", "dice_row_운", "option_outfit_purple", "option_hair_color_ash", "challenge_code").forEach { tag ->
            val node = compose.onNodeWithTag(tag).performScrollTo().fetchSemanticsNode()
            val right = node.positionInRoot.x + node.size.width
            assertTrue("$tag 가 화면 오른쪽 밖으로 나간다: $right > $rootWidth", right <= rootWidth + 1)
        }
        compose.onNodeWithTag("dice_row_운동능력").performScrollTo().assertIsDisplayed()
        save("w13_character_small_200.png")
    }

    // ---- 결말 · 칭호 확장 ----

    private fun recordWith(
        recalls: List<RecallLine> = emptyList(),
        turningPoints: List<TurningPointUi> = emptyList(),
        npcs: List<NpcReturnUi> = emptyList(),
    ): LifeRecordUi = LifeRecordUi(
        runId = "run-ext",
        playerName = "재겸",
        title = null,
        summary = EndingSummaryUi(
            headline = "평범하게 빛난 사람",
            endingSummary = "요약",
            pathLine = "사람과 함께한 삶 · 사회성 80",
            lifeLine = "재겸 · 사람과 함께한 삶",
            death = null,
            endedAt = "노년기 5번째 해",
            educationCareer = emptyList(),
            familyLife = emptyList(),
            achievements = emptyList(),
            topStats = emptyList(),
            choices = emptyList(),
        ),
        avatar = AvatarLook(period = LifePeriod.OLD_AGE),
        finalPeriodName = "노년기",
        recap = emptyList(),
        backdrop = emptyList(),
        pathTitle = "사람과 함께한 삶",
        usesPhotoFace = false,
        recalls = recalls,
        turningPoints = turningPoints,
        npcsMetAgain = npcs,
    )

    @Test
    fun certificateShowsTurningPointsRecallsAndPeopleOnlyFromTheRecord() {
        val record = recordWith(
            recalls = listOf(RecallLine("recall_dol_music", "돌잡이 때 피아노 장난감을 꼭 쥐던 그 손이었다.")),
            turningPoints = listOf(
                TurningPointUi("tp_edu_high_school", "교육", "teen_019", "고등학교 원서", "청소년기", 2, "인문계", "열여섯 살, 원서 칸에 '인문계'를 적었다."),
                TurningPointUi("tp_family_proposal", "가족", "love_marriage_talk_01", "결혼이라는 단어", "청년기", 4, "결혼한다", "'우리도 결혼 생각해 볼까?'라는 말에 '결혼한다'."),
            ),
            npcs = listOf(NpcReturnUi("npc_transfer_child", "급식실 전학생", "혼자 밥 먹는 전학생", "유년기", listOf("동창회"))),
        )
        compose.mainClock.autoAdvance = true
        setScreen { EndingFlowScreen(record = record, futureLook = null, onRequestFuture = {}, onCancelFuture = {}, onDone = {}, initialStep = EndingStep.CERTIFICATE) }
        compose.onNodeWithTag("certificate_turning_points").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("turning_point_tp_edu_high_school").assertTextContains("인문계", substring = true)
        compose.onNodeWithTag("certificate_recall_recall_dol_music").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("certificate_npc_npc_transfer_child").performScrollTo()
            .assertTextContains("급식실 전학생: 유년기 「혼자 밥 먹는 전학생」에서 만나 「동창회」에서 다시 만났다")
        save("w13_certificate_extensions.png")
    }

    @Test
    fun certificateDrawsNoExtensionWithoutRecords() {
        compose.mainClock.autoAdvance = true
        setScreen { EndingFlowScreen(record = recordWith(), futureLook = null, onRequestFuture = {}, onCancelFuture = {}, onDone = {}, initialStep = EndingStep.CERTIFICATE) }
        compose.onNodeWithTag("certificate").assertExists()
        compose.onAllNodesWithTag("certificate_turning_points").assertCountEquals(0)
        compose.onAllNodesWithTag("certificate_recalls").assertCountEquals(0)
        compose.onAllNodesWithTag("certificate_npcs").assertCountEquals(0)
    }

    @Test
    fun lockedTitlesShowAHintAndCanBeTargetedForTheNextLife() {
        val collection = TitleCollectionUi(
            listOf(
                TitleEntryUi("title_a", "끝까지 궁금했던 사람", "질문을 멈추지 않았다", earned = true, earnedBy = listOf("재겸")),
                TitleEntryUi("title_b", "칠각형 인간", "숨김", earned = false, earnedBy = emptyList(), goal = "일곱 능력치를 고르게 65 이상", hint = "어느 하나 포기하지 않은 사람만 닿는 모양이 있다."),
            ),
        )
        var target: String? = null
        var targetSet = 0
        compose.mainClock.autoAdvance = true
        setScreen {
            TitleCollectionScreen(
                collection = collection,
                onBack = {},
                targetTitleId = target,
                onSetTarget = { target = it; targetSet++ },
            )
        }
        compose.onNodeWithTag("title_entry_title_b").assertTextContains("힌트 · 어느 하나 포기하지 않은 사람만 닿는 모양이 있다.", substring = true)
        compose.onAllNodesWithTag("title_target_title_a").assertCountEquals(0)
        compose.onNodeWithTag("title_target_title_b").performClick()
        assertEquals(1, targetSet)
        assertEquals("title_b", target)
        save("w13_title_goals.png")
    }

    private fun save(fileName: String) {
        compose.mainClock.advanceTimeByFrame()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val directory = requireNotNull(base.getExternalFilesDir("week13-jaegyeom"))
        assertTrue(directory.isDirectory || directory.mkdirs())
        File(directory, fileName).outputStream().use { stream -> assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) }
        assertNotNull(bitmap)
    }
}
