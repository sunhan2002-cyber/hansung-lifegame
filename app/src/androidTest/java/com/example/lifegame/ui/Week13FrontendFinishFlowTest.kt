package com.example.lifegame.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.data.ContentRepository
import com.example.lifegame.data.V4ProgressStore
import com.example.lifegame.domain.model.CutsceneStatus
import com.example.lifegame.ui.images.ImageCandidate
import com.example.lifegame.ui.images.PixelAssetLoader
import com.example.lifegame.ui.images.ScenePresentation
import com.example.lifegame.ui.images.coverPlacement
import com.example.lifegame.ui.screens.CHANGE_HOLD_MILLIS
import com.example.lifegame.ui.screens.DOLJABI_EVENT_ID
import com.example.lifegame.ui.screens.DOLJABI_IMAGE_DESCRIPTION
import com.example.lifegame.ui.screens.DoljabiSpots
import com.example.lifegame.ui.screens.DoljabiTable
import com.example.lifegame.ui.screens.PROLOGUE_LINE_HOLD_MILLIS
import com.example.lifegame.ui.screens.PROLOGUE_TYPE_MILLIS_PER_CHAR
import com.example.lifegame.ui.screens.PROLOGUE_WAKE_MILLIS
import com.example.lifegame.ui.screens.TAP_GUARD_MILLIS
import com.example.lifegame.ui.screens.prologueScenes
import com.example.lifegame.ui.screens.spoken
import com.example.lifegame.ui.theme.LifeGamePicture
import com.example.lifegame.ui.theme.LifeGameTheme
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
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
 * 2026-11-16 프론트엔드 마무리 과제의 기기 테스트(2026-12-03 돌잡이 컷신을 새 인생 프롤로그 · 돌잡이 고르기로 바꿈).
 * - 과제 4: 실제 첫 화면 → 새 인생 → 프로필 "이 인생 시작하기" → 프롤로그 → 돌잡이 고르기 → 첫 사건(돌잡이) 결과.
 *   돌잡이 그림(고르기 전 · 결과 · 복원), 새 물건(실 · 연필 · 마이크 · 청진기)의 결과, 확인 연타, 건너뛰기 · 뒤로가기 ·
 *   재생 중 종료 복원.
 * - 과제 2: 실제 ViewModel로 진행해 자동 사건 카드(능력치 변화 / 기록만)가 자동 진행 화면에 보이고, 이어하기에서 다시 적용되지 않는다.
 * - 과제 5: 360×640dp · 글자 200%에서 프롤로그 · 돌잡이 고르기 · 자동 사건 카드가 잘리지 않는다.
 * 실제 ViewModel은 테스트 전용 이름의 저장소를 쓰고 끝나면 지운다(에뮬레이터의 실제 저장은 건드리지 않음).
 * 프롤로그는 움직임을 허용하면 저절로 흘러가므로(시계가 저절로 가면 기다리는 동안 끝까지 넘어간다) 시계를 멈추고 직접 넘긴다.
 * 시계를 멈춘 동안에는 performScrollTo를 쓰지 않는다(스크롤 애니메이션이 끝나지 않아 멈춘다). 스크롤이 필요하면 잠깐 시계를 흘린다.
 */
@RunWith(AndroidJUnit4::class)
class Week13FrontendFinishFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val base = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefNames = mutableSetOf<String>()
    private val prefix = "week13_finish_${System.nanoTime()}_"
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

    /** 첫 줄(운동능력) 눈 1 · 3, 나머지 3 · 4. 같은 시드라 매번 같은 인생이 된다. */
    private val code = ChallengeCode.encode(ChallengeStart(Gender.FEMALE, "1,3,3,4,3,4,3,4,3,4,3,4", seed = 20261116L))

    /** 돌상 그림(아직 아무것도 잡지 않은 일곱 물건). 판사봉(B)을 고른 결과만 판사봉을 잡은 그림이다. */
    private val tableId = "img_infant_doljabi_table_001"
    private val tablePath = "followup_20261203/img_infant_doljabi_table_001.png"
    private val graspId = "img_doljabi_grasp_001"
    private val graspPath = "cutscenes/week11/img_doljabi_grasp_001.png"

    private fun advance(millis: Long) {
        compose.mainClock.advanceTimeBy(millis)
        compose.mainClock.advanceTimeByFrame()
    }

    private fun count(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun exists(tag: String, unmerged: Boolean = false) =
        compose.onAllNodes(hasTestTag(tag), useUnmergedTree = unmerged).fetchSemanticsNodes().isNotEmpty()

    private fun mark(text: String) = android.util.Log.d("FinishFlow", text)

    private fun awaitTag(tag: String, timeoutMs: Long = 8_000) {
        val end = System.currentTimeMillis() + timeoutMs
        mark("await $tag")
        var loops = 0
        while (count(tag) == 0) {
            if (loops++ % 20 == 0) mark("await $tag loop $loops")
            check(System.currentTimeMillis() < end) { "$tag 화면이 나타나지 않았다" }
            Thread.sleep(10)
            compose.mainClock.advanceTimeByFrame()
        }
        mark("await $tag done")
    }

    /** 돌잡이 물건 자리는 돌상 그림을 다 읽은 뒤에 생긴다(다른 스레드에서 읽으므로 넉넉히 기다린다). */
    private fun awaitPickReady(id: String = "A") = awaitTag("doljabi_item_$id", timeoutMs = 15_000)

    private fun small(fontScale: Float, width: Int, height: Int, motion: Boolean? = null, content: @Composable () -> Unit) {
        compose.setContent {
            val deviceDensity = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(deviceDensity, fontScale = fontScale)) {
                LifeGameTheme {
                    PinnedMotion(motion) { Box(Modifier.requiredSize(width.dp, height.dp).clipToBounds()) { content() } }
                }
            }
        }
    }

    private fun SemanticsNodeInteraction.assertInsideWidth(label: String): SemanticsNodeInteraction {
        val rootWidth = compose.onRoot().fetchSemanticsNode().size.width
        val node = fetchSemanticsNode()
        val right = node.positionInRoot.x + node.size.width
        assertTrue("$label 가 화면 오른쪽 밖으로 나간다: $right > $rootWidth", node.positionInRoot.x >= -1 && right <= rootWidth + 1)
        return this
    }

    /**
     * 스크롤하지 않아도 화면 안에서 시작한다(윗부분이 보인다). 시계를 멈춘 테스트에서 performScrollTo는 스크롤 애니메이션이
     * 끝나지 않아 멈추므로 위치로 확인한다.
     */
    private fun SemanticsNodeInteraction.assertStartsOnScreen(label: String): SemanticsNodeInteraction {
        val rootHeight = compose.onRoot().fetchSemanticsNode().size.height
        val top = fetchSemanticsNode().positionInRoot.y
        assertTrue("$label 가 스크롤해야 보인다: top=$top, 화면 높이=$rootHeight", top >= 0 && top < rootHeight)
        return this
    }

    /** [tag]가 [frame](360×640dp 같은 화면 틀) 안에 있다(반올림 1px 허용). 창이 틀보다 넓어도 틀 밖으로 나가면 실패한다. */
    private fun assertInsideFrame(tag: String, frame: Rect, label: String, unmerged: Boolean = false) {
        val box = compose.onNodeWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "$label 가 화면 밖으로 나간다: $box (화면 $frame)",
            box.left >= frame.left - 1 && box.top >= frame.top - 1 && box.right <= frame.right + 1 && box.bottom <= frame.bottom + 1,
        )
    }

    // ---- 프롤로그 조작 ----

    /** 대화 상자가 TalkBack에 읽어 주는 지금 대사("말하는 사람: 대사"). 장면이 바뀌는 중이라 비어 있거나 프롤로그가 없으면 null. */
    private fun dialogue(): String? = compose.onAllNodes(hasTestTag("prologue_dialogue")).fetchSemanticsNodes()
        .singleOrNull()?.config?.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()?.takeIf { it.isNotEmpty() }

    /**
     * 지금 대사가 다 보일 때까지 시계를 한 글자씩 넘긴다. 움직임을 허용하면 끝까지 친 대사에 ▼가 붙고, 움직임 줄이기 · TalkBack이면
     * 대사가 처음부터 다 보이고 "다음 ▶"이 있다(기기 설정을 그대로 따르는 실제 앱 화면에서도 쓸 수 있게 둘 다 본다).
     */
    private fun awaitWholeLine(timeoutMs: Long = 20_000) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!exists("prologue_caret", unmerged = true) && !(exists("prologue_next") && dialogue() != null)) {
            check(System.currentTimeMillis() < end) { "대사가 다 보이지 않았다(지금 대사: ${dialogue()})" }
            advance(PROLOGUE_TYPE_MILLIS_PER_CHAR)
        }
    }

    private fun tapPrologue() {
        compose.onNodeWithTag("life_prologue").performClick()
        compose.mainClock.advanceTimeByFrame()
    }

    /** 대사 [lines]줄을 하나씩 다 본 뒤 화면을 눌러 넘긴다. 본 대사를 차례대로 돌려준다. 마지막 대사 뒤 누르면 끝(완료)이다. */
    private fun tapThroughThePrologue(lines: Int): List<String> = List(lines) {
        awaitWholeLine()
        val spoken = requireNotNull(dialogue())
        tapPrologue()
        spoken
    }

    // ---- 과제 4: 새 게임 → 프롤로그 → 돌잡이 고르기 → 첫 사건 결과 ----

    @Test
    fun newGameFromTheHomeScreenPlaysThePrologueThenTheDoljabiPick() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread { vm = LifeGameViewModel(app) }
        compose.setContent { LifeGameApp(gameViewModel = vm) }
        compose.onNodeWithText("새 인생 살기").performClick()
        // 도전 코드는 입력 칸에 포커스를 주지 않고(키보드 없이) 넣는다. 늦게 뜬 키보드가 화면을 밀어 적용 단추 터치가 빗나갔다(CI).
        compose.onNodeWithTag("challenge_input").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(code)) }
        compose.onNodeWithTag("challenge_input").assertTextContains(code)
        compose.onNodeWithTag("challenge_apply").performScrollTo().performClick()
        compose.onNodeWithText("이 인생 시작하기").assertExists("도전 코드가 적용되지 않았다").assertIsDisplayed()
        // 시계를 멈춘 뒤 누른다(프롤로그가 저절로 넘어가기 전에 확인하려고). 시작 버튼은 스크롤 밖 아래에 붙어 있다.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("이 인생 시작하기").performClick()
        awaitTag("life_prologue")
        compose.mainClock.advanceTimeByFrame()

        // 새 인생의 첫 화면이 프롤로그이고, 그 뒤에 기다리는 첫 사건이 돌잡이다.
        val play = requireNotNull(vm.play)
        assertEquals(DOLJABI_EVENT_ID, play.decision?.eventId)
        assertEquals(1, play.yearInPeriod)
        assertEquals(CutsceneStatus.PLAYING, requireNotNull(vm.play).presentation.cutscene)
        assertEquals(CutsceneStatus.PLAYING, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        compose.onNodeWithTag("prologue_scene_pregnant").assertExists()
        compose.onAllNodesWithTag("doljabi_pick").assertCountEquals(0)
        compose.onAllNodesWithTag("decision_body").assertCountEquals(0)
        val statsBefore = play.stats

        // 완료: 대사를 끝까지 눌러 넘기면 돌잡이 고르기. 화면 이동(0.7초 나타남)과 연타 보호가 끝난 뒤 누른다.
        val script = prologueScenes(play.playerName).flatMap { scene -> scene.lines.map { it.spoken } }
        advance(800)
        assertEquals(script, tapThroughThePrologue(script.size))
        awaitTag("doljabi_pick")
        assertEquals(CutsceneStatus.COMPLETED, requireNotNull(vm.play).presentation.cutscene)
        assertEquals(CutsceneStatus.COMPLETED, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
        compose.onAllNodesWithTag("scene_preview").assertCountEquals(0)
        compose.onAllNodesWithTag("decision_body").assertCountEquals(0)
        awaitPickReady()
        assertEquals(1, compose.onAllNodes(hasContentDescription(DOLJABI_IMAGE_DESCRIPTION)).fetchSemanticsNodes().size)
        listOf("A", "B", "C", "D", "E", "F", "G").forEach { compose.onNodeWithTag("doljabi_item_$it").assertExists() }
        compose.onNodeWithTag("doljabi_confirm").assertIsNotEnabled()
        assertEquals("프롤로그는 능력치를 바꾸지 않는다", statsBefore, requireNotNull(vm.play).stats)
        save("finish_newgame_pick.png")

        // 그림에서 고르고 확인하면 첫 사건(돌잡이)의 결과. 선택은 한 번 반영된다.
        advance(TAP_GUARD_MILLIS + 50)
        compose.onNodeWithTag("doljabi_item_A").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("doljabi_item_A").assertIsSelected()
        compose.onNodeWithTag("doljabi_confirm").assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        awaitTag("outcome_text")
        val saved = requireNotNull(V4ProgressStore(app).load())
        assertEquals("A", saved.pendingOutcome?.choiceId)
        assertEquals(1, saved.choices.size)
        save("finish_newgame_first_event.png")
    }

    @Test
    fun doljabiPianoKeepsTheTableArtThroughTheChoiceAndRestoresIt() =
        verifyDoljabiChoiceArtwork("A")

    @Test
    fun doljabiGavelShowsTheGraspOnlyAfterChoosingItAndRestoresIt() =
        verifyDoljabiChoiceArtwork("B")

    @Test
    fun doljabiBanknoteKeepsTheTableArtThroughTheChoiceAndRestoresIt() =
        verifyDoljabiChoiceArtwork("C")

    /**
     * Actual new-life state, native taps and fresh ViewModels, including pre-image-snapshot saves and saves made before the
     * seven-item table (img_infant_toys_001). Motion is pinned off so the pick's dots and the result stay still for the pixel checks.
     */
    private fun verifyDoljabiChoiceArtwork(choiceId: String) {
        val previousTableId = "img_infant_toys_001"
        val expectedId = if (choiceId == "B") graspId else tableId
        val expectedPath = if (choiceId == "B") graspPath else tablePath
        lateinit var first: LifeGameViewModel
        compose.runOnUiThread {
            first = LifeGameViewModel(app)
            first.startNewLife(NewLifeProfile("검증", Gender.FEMALE, null, runSeed = 20261116L))
        }
        var current by mutableStateOf(first)
        var generation by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LifeGameTheme {
                PinnedMotion(motion = false) {
                    key(generation) { PlayHost(gameViewModel = current, onGoHome = {}) }
                }
            }
        }
        val store = V4ProgressStore(app)
        val before = requireNotNull(first.play).stats
        awaitTag("life_prologue")
        advance(TAP_GUARD_MILLIS + 50)
        tapDoljabiNode("prologue_skip")
        awaitTag("doljabi_pick")
        awaitPickReady(choiceId)
        advance(TAP_GUARD_MILLIS + 50)
        // 고르기 전 그림은 아직 아무것도 잡지 않은 돌상이다(위쪽 안내 말풍선 · 물건 가운데 점은 빼고 비교).
        assertDoljabiPixels("doljabi_pick_image", tablePath, fill = false, presentation = ScenePresentation.EMPTY, skip = pickOverlay())
        save("doljabi_${choiceId}_pick.png")
        assertEquals(before, requireNotNull(first.play).stats)
        assertTrue(requireNotNull(store.load()).choices.isEmpty())
        assertDoljabiRoute(first, tableId, tablePath)
        tapDoljabiNode("doljabi_item_$choiceId")
        compose.onNodeWithTag("doljabi_item_$choiceId").assertIsSelected()
        assertTrue("고르기만으로는 선택이 반영되지 않는다", requireNotNull(store.load()).choices.isEmpty())
        save("doljabi_${choiceId}_choice.png")
        scrollDoljabiNode("doljabi_confirm")
        tapDoljabiNode("doljabi_confirm")
        awaitTag("outcome_text")
        advance(CHANGE_HOLD_MILLIS + TAP_GUARD_MILLIS + 50)
        assertDoljabiRoute(first, expectedId, expectedPath)
        val chosen = requireNotNull(store.load())
        assertEquals(1, chosen.choices.size)
        assertEquals(choiceId, chosen.pendingOutcome?.choiceId)
        assertEquals(expectedId, chosen.pendingOutcome?.eventImageId)
        assertEquals(expectedId, chosen.choices.single().eventImageId)
        save("doljabi_${choiceId}_result.png")
        inspectDoljabiScene(expectedPath, "doljabi_${choiceId}_scene.png")

        fun restoreAndInspect(fileName: String?) {
            lateinit var restored: LifeGameViewModel
            compose.runOnUiThread {
                restored = LifeGameViewModel(app).apply { continueLife() }
                current = restored
                generation++
            }
            advance(TAP_GUARD_MILLIS + 50)
            awaitTag("outcome_text")
            compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
            compose.onAllNodesWithTag("doljabi_pick").assertCountEquals(0)
            assertDoljabiRoute(restored, expectedId, expectedPath)
            assertEquals(chosen.state.stats, requireNotNull(restored.play).stats)
            assertEquals(requireNotNull(first.play).outcome, restored.play?.outcome)
            assertEquals(1, requireNotNull(store.load()).choices.size)
            inspectDoljabiScene(expectedPath, fileName)
        }

        assertTrue(store.awaitDurable().get(10, TimeUnit.SECONDS))
        restoreAndInspect("doljabi_${choiceId}_resumed.png")
        for (oldImageId in listOf(null, previousTableId, tableId, graspId)) {
            val legacy = chosen.copy(
                pendingOutcome = requireNotNull(chosen.pendingOutcome).copy(eventImageId = oldImageId),
                choices = chosen.choices.map { it.copy(eventImageId = oldImageId) },
            )
            assertTrue(store.save(legacy))
            assertTrue(store.awaitDurable().get(10, TimeUnit.SECONDS))
            restoreAndInspect(null)
        }
    }

    /** 돌잡이 고르기 그림 위에 겹쳐 그리는 것: 위쪽 안내 말풍선(그림 높이의 32%까지)과 고를 수 있는 물건 가운데마다 찍힌 점. */
    private fun pickOverlay(): (x: Int, y: Int, width: Int, height: Int) -> Boolean {
        val dotReach = with(compose.density) { 12.dp.toPx() }
        return { x, y, width, height ->
            y < height * 0.32f || DoljabiSpots.any { spot ->
                (DoljabiTable.objectRect(spot, width.toFloat(), height.toFloat()).center - Offset(x.toFloat(), y.toFloat()))
                    .getDistance() < dotReach
            }
        }
    }

    private fun tapDoljabiNode(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performTouchInput { click(center) }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun scrollDoljabiNode(tag: String) {
        compose.mainClock.autoAdvance = true
        try {
            compose.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = false
        }
        advance(TAP_GUARD_MILLIS + 50)
    }

    private fun inspectDoljabiScene(expectedPath: String, fileName: String? = null) {
        scrollDoljabiNode("scene_view_button")
        tapDoljabiNode("scene_view_button")
        awaitTag("scene_only")
        assertDoljabiPixels("scene_clear", expectedPath, fill = true)
        if (fileName != null) save(fileName)
        tapDoljabiNode("scene_only")
        advance(TAP_GUARD_MILLIS + 50)
    }

    private fun assertDoljabiRoute(vm: LifeGameViewModel, expectedId: String, expectedPath: String) {
        val decision = requireNotNull(vm.play?.decision)
        assertEquals(DOLJABI_EVENT_ID, decision.eventId)
        assertEquals(expectedId, decision.imageId)
        val loaded = requireNotNull(PixelAssetLoader.load(base, decision.images, 720, 1480))
        assertEquals(expectedId, loaded.candidate.imageId)
        assertEquals(expectedPath, loaded.candidate.path)
    }

    /**
     * Compare the visible raster against a literal approved asset, independent of the model's selected path.
     * [presentation] is what the screen loads with (the pick's whole picture uses ScenePresentation.EMPTY). Sample points for
     * which [skip] (x, y, width, height in px) is true are drawn over by the screen on purpose and are not compared.
     */
    private fun assertDoljabiPixels(
        tag: String,
        expectedPath: String,
        fill: Boolean,
        presentation: ScenePresentation? = null,
        skip: (x: Int, y: Int, width: Int, height: Int) -> Boolean = { _, _, _, _ -> false },
    ) {
        val node = compose.onNodeWithTag(tag)
        val size = node.fetchSemanticsNode().size
        // The native loader may sample the 1448x1086 master to 724x543 for a small picture.
        // Resize that decoded raster, as the screen does, while keeping the expected path literal.
        val loaded = requireNotNull(PixelAssetLoader.load(
            base,
            listOf(ImageCandidate(
                imageId = expectedPath.substringAfterLast('/').removeSuffix(".png"),
                path = expectedPath,
                usage = "scene",
            )),
            size.width,
            size.height,
            presentation,
        ))
        assertEquals(expectedPath, loaded.candidate.path)
        val source = loaded.bitmap
        val expected = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        val placement = if (fill) coverPlacement(source.width, source.height, size.width, size.height, loaded.focal) else null
        val scale = min(size.width / source.width.toFloat(), size.height / source.height.toFloat())
        val drawnWidth = placement?.width ?: source.width * scale
        val drawnHeight = placement?.height ?: source.height * scale
        val left = placement?.left ?: (size.width - drawnWidth) / 2f
        val top = placement?.top ?: (size.height - drawnHeight) / 2f
        Canvas(expected).apply {
            drawColor(LifeGamePicture.toArgb())
            drawBitmap(source, null, RectF(left, top, left + drawnWidth, top + drawnHeight),
                Paint().apply { isFilterBitmap = false; isDither = false })
        }
        mark("$tag reference=$expectedPath decoded=${source.width}x${source.height} viewport=${size.width}x${size.height} fill=$fill")
        var best = 0f
        var lastActual: Bitmap? = null
        try {
            repeat(60) {
                lastActual?.recycle()
                val actual = node.captureToImage().asAndroidBitmap()
                lastActual = actual
                var matching = 0
                var sampled = 0
                for (row in 1 until 48) for (column in 1 until 24) {
                    val x = size.width * column / 24
                    val y = size.height * row / 48
                    if (skip(x, y, size.width, size.height)) continue
                    val a = expected.getPixel(x, y)
                    val b = actual.getPixel(x, y)
                    if (abs(AndroidColor.red(a) - AndroidColor.red(b)) <= 12 &&
                        abs(AndroidColor.green(a) - AndroidColor.green(b)) <= 12 &&
                        abs(AndroidColor.blue(a) - AndroidColor.blue(b)) <= 12) matching++
                    sampled++
                }
                assertTrue("$tag: no sample point left to compare", sampled > 0)
                best = max(best, matching / sampled.toFloat())
                if (best >= 0.95f) return
                Thread.sleep(25)
                compose.mainClock.advanceTimeByFrame()
            }
            val directory = requireNotNull(base.getExternalFilesDir("week13-finish"))
            assertTrue(directory.isDirectory || directory.mkdirs())
            val name = "doljabi_reference_${tag}_${expectedPath.substringAfterLast('/').removeSuffix(".png")}"
            for ((suffix, bitmap) in listOf("expected" to expected, "actual" to requireNotNull(lastActual))) {
                File(directory, "${name}_${suffix}.png").outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            }
            assertTrue("$tag differs from $expectedPath (pixel match $best)", best >= 0.95f)
        } finally {
            expected.recycle()
            lastActual?.recycle()
            // PixelAssetLoader owns and caches source; it must stay alive for the native screen.
        }
    }

    /** 새로 놓인 네 물건(실 · 연필 · 마이크 · 청진기)도 그림에서 골라 확인하면 저마다의 결과 문장과 표식을 남긴다. 그림은 돌상 그대로다. */
    @Test
    fun theFourNewDoljabiItemsEachShowTheirOwnResult() {
        val event = ContentRepository(base).loadDecisionEvents().single { it.eventId == DOLJABI_EVENT_ID }
        var current by mutableStateOf<LifeGameViewModel?>(null)
        var generation by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LifeGameTheme {
                PinnedMotion(motion = true, touchExploration = false) {
                    key(generation) { current?.let { PlayHost(gameViewModel = it, onGoHome = {}) } }
                }
            }
        }
        for (id in listOf("D", "E", "F", "G")) {
            val outcome = event.choices.single { it.choiceId == id }.outcomes.single()
            lateinit var vm: LifeGameViewModel
            compose.runOnUiThread {
                vm = LifeGameViewModel(app)
                vm.startNewLife(NewLifeProfile("재겸", Gender.MALE, null, runSeed = 20261203L))
                vm.setCutsceneStatus(CutsceneStatus.SKIPPED)
                current = vm
                generation++
            }
            awaitPickReady(id)
            advance(TAP_GUARD_MILLIS + 50)
            tapDoljabiNode("doljabi_item_$id")
            compose.onNodeWithTag("doljabi_item_$id").assertIsSelected()
            compose.onNodeWithTag("doljabi_confirm").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeByFrame()
            awaitTag("outcome_text")
            compose.onNodeWithTag("outcome_text").assertTextEquals(outcome.resultText)
            assertEquals(outcome.resultText, vm.play?.outcome?.text)
            assertEquals(tableId, vm.play?.decision?.imageId)
            val saved = requireNotNull(V4ProgressStore(app).load())
            assertEquals(id, saved.pendingOutcome?.choiceId)
            assertEquals(1, saved.choices.size)
            assertTrue("$id: ${outcome.addFlags}", saved.state.flags.containsAll(outcome.addFlags))
            save("doljabi_${id}_result.png")
        }
    }

    /**
     * 확인을 빠르게 두 번 눌러도 선택은 한 번만 반영된다. 결과가 같은 자리에 곧바로 들어서도, 이어진 터치가 막 나타난 결과의
     * '계속하기'를 누르지 않는다(화면이 바뀐 직후의 연타 보호가 돌잡이 화면 단계도 본다). 보호가 지나면 '계속하기'는 정상으로 눌린다.
     */
    @Test
    fun confirmingTwiceAppliesTheDoljabiChoiceOnceAndDoesNotPressContinue() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("재겸", Gender.FEMALE, null, runSeed = 20261203L))
            vm.setCutsceneStatus(CutsceneStatus.SKIPPED)
        }
        val store = V4ProgressStore(app)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LifeGameTheme { PinnedMotion(motion = true, touchExploration = false) { PlayHost(gameViewModel = vm, onGoHome = {}) } }
        }
        awaitPickReady("E")
        advance(TAP_GUARD_MILLIS + 50)
        tapDoljabiNode("doljabi_item_E")
        val confirm = compose.onNodeWithTag("doljabi_confirm").assertIsDisplayed().assertIsEnabled()
        val confirmCenter = confirm.fetchSemanticsNode().boundsInRoot.center
        // 두 번째 터치는 첫 터치로 화면이 바뀌기 전에 같은 단추에 닿는다.
        confirm.performTouchInput {
            click(center)
            click(center)
        }
        compose.mainClock.advanceTimeByFrame()
        val outcome = requireNotNull(vm.play?.outcome)
        assertEquals("선택 기록은 한 번", 1, requireNotNull(store.load()).choices.size)
        assertEquals("E", store.load()?.pendingOutcome?.choiceId)
        compose.onAllNodesWithTag("doljabi_pick").assertCountEquals(0)
        compose.onNodeWithTag("outcome_text").assertExists()
        // 결과가 막 들어선 순간: 같은 자리 · '계속하기'를 눌러도 넘어가지 않는다.
        compose.onNodeWithTag("screen_change_tap_guard").assertExists()
        compose.onRoot().performTouchInput { click(confirmCenter) }
        compose.onNodeWithText("계속하기").performTouchInput { click(center) }
        compose.mainClock.advanceTimeByFrame()
        assertEquals(outcome, vm.play?.outcome)
        advance(TAP_GUARD_MILLIS + CHANGE_HOLD_MILLIS + 100)
        compose.onAllNodesWithTag("screen_change_tap_guard").assertCountEquals(0)
        assertEquals("결과는 그대로", outcome, vm.play?.outcome)
        assertEquals(PlayPhase.DECISION, vm.play?.phase)
        assertEquals(1, requireNotNull(store.load()).choices.size)
        // 보호가 지나면 '계속하기'는 정상으로 눌린다.
        compose.mainClock.autoAdvance = true
        try {
            compose.onNodeWithText("계속하기").performScrollTo().assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = false
        }
        compose.onNodeWithText("계속하기").performTouchInput { click(center) }
        compose.mainClock.advanceTimeByFrame()
        assertNull(vm.play?.outcome)
        assertEquals(1, requireNotNull(store.load()).choices.size)
    }

    @Test
    fun backDuringThePrologueSkipsItAndLandsOnTheDoljabiPick() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("재겸", Gender.MALE, null))
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            LifeGameTheme {
                PinnedMotion(motion = true, touchExploration = false) {
                    PlayHost(gameViewModel = vm, onGoHome = { error("뒤로가기가 홈으로 나가면 안 된다") })
                }
            }
        }
        awaitTag("life_prologue")
        // 첫 장면이 열리는(눈을 뜨는) 중에 뒤로가기 → 곧바로 건너뜀.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(vm.play).presentation.cutscene)
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        assertEquals(DOLJABI_EVENT_ID, vm.play?.decision?.eventId)
        awaitTag("doljabi_pick")
        compose.onAllNodesWithTag("scene_preview").assertCountEquals(0)
        compose.onAllNodesWithTag("decision_body").assertCountEquals(0)
        assertNull("돌잡이 고르기는 건너뛰지 않는다", vm.play?.outcome)
        // 끝난 프롤로그는 다시 바뀌지 않는다(뒤로가기 뒤 대사가 저절로 넘어갈 시간이 지나도 SKIPPED, 고르기 그대로).
        advance(PROLOGUE_WAKE_MILLIS + PROLOGUE_LINE_HOLD_MILLIS * 4)
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(vm.play).presentation.cutscene)
        compose.onNodeWithTag("doljabi_pick").assertExists()
        compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
    }

    @Test
    fun closingTheAppDuringThePrologueReplaysItFromTheStartAndOnceDoneNeverAgain() {
        lateinit var first: LifeGameViewModel
        compose.runOnUiThread {
            first = LifeGameViewModel(app)
            first.startNewLife(NewLifeProfile("재겸", Gender.FEMALE, null))
        }
        val scenes = prologueScenes(requireNotNull(first.play).playerName)
        var current by mutableStateOf(first)
        var generation by mutableStateOf(0)
        compose.mainClock.autoAdvance = false
        // generation이 바뀌면 새 composition 그룹이 되어 rememberSaveable이 되살아나지 않는다(프로세스 종료와 같음).
        compose.setContent {
            LifeGameTheme {
                PinnedMotion(motion = true, touchExploration = false) {
                    key(generation) { PlayHost(gameViewModel = current, onGoHome = {}) }
                }
            }
        }
        awaitTag("life_prologue")
        compose.mainClock.advanceTimeByFrame()
        assertEquals(CutsceneStatus.PLAYING, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        // 첫 장면을 다 보고 둘째 장면까지 간다.
        tapThroughThePrologue(scenes[0].lines.size)
        awaitWholeLine()
        compose.onNodeWithTag("prologue_scene_newborn").assertExists()
        assertEquals(scenes[1].lines[0].spoken, dialogue())

        // 재생 중 종료 → 이어하기: 프롤로그를 첫 장면 첫 대사부터 다시 보여 준다.
        lateinit var second: LifeGameViewModel
        compose.runOnUiThread { second = LifeGameViewModel(app).apply { continueLife() } }
        assertEquals(CutsceneStatus.PLAYING, requireNotNull(second.play).presentation.cutscene)
        compose.runOnUiThread {
            current = second
            generation++
        }
        compose.mainClock.advanceTimeByFrame()
        awaitTag("life_prologue")
        compose.onNodeWithTag("prologue_scene_pregnant").assertExists()
        compose.onAllNodesWithTag("prologue_scene_newborn").assertCountEquals(0)
        awaitWholeLine()
        assertEquals(scenes[0].lines[0].spoken, dialogue())
        compose.onNodeWithTag("prologue_skip").performClick()
        compose.mainClock.advanceTimeByFrame()
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(V4ProgressStore(app).load()).presentation.cutscene)
        awaitTag("doljabi_pick")

        // 끝난 뒤 종료 → 이어하기: 프롤로그 없이 돌잡이 고르기.
        lateinit var third: LifeGameViewModel
        compose.runOnUiThread { third = LifeGameViewModel(app).apply { continueLife() } }
        assertEquals(CutsceneStatus.SKIPPED, requireNotNull(third.play).presentation.cutscene)
        compose.runOnUiThread {
            current = third
            generation++
        }
        compose.mainClock.advanceTimeByFrame()
        advance(TAP_GUARD_MILLIS + 50)
        compose.onAllNodesWithTag("life_prologue").assertCountEquals(0)
        awaitTag("doljabi_pick")
        assertEquals(DOLJABI_EVENT_ID, third.play?.decision?.eventId)
        assertNull(third.play?.outcome)
    }

    /**
     * 실제 Activity 재생성(회전 · 다크 모드 · 글자 크기 변경): 고른 물건이 저장 묶음(Bundle)을 거쳐 되살아나고 그대로 확인된다.
     * 그냥 ComponentActivity는 onCreate에서 화면을 만들지 않으므로, 다시 만들어진 Activity에 같은 화면을 다시 올린다
     * (ViewModel은 설정 변경에서 살아남으므로 같은 것을 쓴다).
     */
    @Test
    fun theChosenDoljabiItemSurvivesARealActivityRecreation() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("재겸", Gender.FEMALE, null, runSeed = 20261203L))
            vm.setCutsceneStatus(CutsceneStatus.SKIPPED)
        }
        val label = requireNotNull(vm.play?.decision).choices.single { it.choiceId == "C" }.label
        fun install() = compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                LifeGameTheme { PinnedMotion(motion = false) { PlayHost(gameViewModel = vm, onGoHome = {}) } }
            }
        }
        compose.mainClock.autoAdvance = false
        install()
        awaitPickReady("C")
        advance(TAP_GUARD_MILLIS + 50)
        tapDoljabiNode("doljabi_item_C")
        compose.onNodeWithTag("doljabi_item_C").assertIsSelected()

        compose.activityRule.scenario.recreate()
        install()
        awaitPickReady("C")
        compose.onNodeWithTag("doljabi_item_C").assertIsSelected()
        compose.onNodeWithTag("doljabi_selected_label").assertTextContains(label)
        compose.onAllNodesWithTag("doljabi_pick_prompt").assertCountEquals(0)
        compose.onNodeWithTag("doljabi_confirm").assertIsEnabled()
        assertNull("고르기만으로는 결정이 나지 않는다", vm.play?.outcome)
        assertTrue(requireNotNull(V4ProgressStore(app).load()).choices.isEmpty())
        compose.onNodeWithTag("doljabi_confirm").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeByFrame()
        awaitTag("outcome_text")
        val saved = requireNotNull(V4ProgressStore(app).load())
        assertEquals("C", saved.pendingOutcome?.choiceId)
        assertEquals(1, saved.choices.size)
    }

    // ---- 과제 2: 자동 사건이 실제 화면에 ----

    /** 실제 ViewModel로 앱 순서대로 진행한다. [until]을 만족하는 화면 상태가 나오면 멈춘다. */
    private fun driveUntil(vm: LifeGameViewModel, until: (PeriodPlayUiState) -> Boolean): PeriodPlayUiState {
        val started = System.currentTimeMillis()
        repeat(300) { index ->
            var p: PeriodPlayUiState? = null
            compose.runOnUiThread { p = vm.play }
            val play = requireNotNull(p)
            android.util.Log.d(
                "FinishFlow",
                "#$index ${play.phase} ${play.periodName} ${play.yearInPeriod} outcome=${play.outcome != null} " +
                    "decision=${play.decision?.eventId} auto=${play.automaticEvent?.eventId} t=${System.currentTimeMillis() - started}",
            )
            if (until(play)) return play
            check(System.currentTimeMillis() - started < 120_000) { "2분 안에 조건에 맞는 화면이 나오지 않았다(#$index)" }
            compose.runOnUiThread {
                when (play.phase) {
                    PlayPhase.DECISION -> if (play.outcome != null) vm.continueAfterOutcome()
                        else vm.chooseDecision(requireNotNull(play.decision).choices.first { it.available }.choiceId)
                    PlayPhase.CHAPTER -> vm.selectFocus(play.focusOptions.first().focusId)
                    PlayPhase.AUTO -> vm.advanceYear()
                    PlayPhase.ENDED -> error("조건에 맞는 화면 없이 인생이 끝났다")
                }
            }
        }
        error("조건에 맞는 화면이 나오지 않았다")
    }

    @Test
    fun theDoljabiPhotoAppearsAsARecordOnlyAutomaticEventRightAfterTheChoice() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("재겸", Gender.FEMALE, null, runSeed = 20261116L))
        }
        // 피아노 선택 → 결과 → 기록 전용 돌잡이 사진. 확장 회상은 콘텐츠 showIn에 등록된 후속 선택 사건에서만 나온다.
        compose.runOnUiThread { vm.chooseDecision("A") }
        assertNotNull(vm.play?.outcome)
        assertNull("결과를 보는 동안 자동 사건은 없다", vm.play?.automaticEvent)
        compose.runOnUiThread { vm.continueAfterOutcome() }
        assertNull("자동 진행 타이머가 돌기 전에는 자동 사건이 없다", vm.play?.automaticEvent)
        compose.runOnUiThread { vm.advanceYear() }
        val play = requireNotNull(vm.play)
        val event = requireNotNull(play.automaticEvent)
        assertEquals("auto_infant_dol_photo_music", event.eventId)
        assertTrue(event.recordOnly)
        assertNull("자동 사진은 확장 회상 showIn 대상이 아니다", event.recall)
        assertEquals(PlayPhase.AUTO, play.phase)

        compose.mainClock.autoAdvance = false
        small(fontScale = 2.0f, width = 360, height = 640) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        advance(400)
        awaitTag("auto_event_card")
        compose.onNodeWithTag("auto_event_card").assertInsideWidth("자동 사건 카드").assertStartsOnScreen("자동 사건 카드")
        compose.onNodeWithTag("auto_event_text", useUnmergedTree = true).assertTextContains(event.text)
            .assertInsideWidth("자동 사건 문장").assertStartsOnScreen("자동 사건 문장")
        compose.onNodeWithTag("auto_event_record_only", useUnmergedTree = true).assertIsDisplayed()
            .assertInsideWidth("기록 전용 안내").assertStartsOnScreen("기록 전용 안내")
        compose.onAllNodesWithTag("auto_event_changes", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("auto_event_recall", useUnmergedTree = true).assertCountEquals(0)
        save("finish_auto_record_only_360x640_200.png")

        // 자동 사건 카드는 한 해(3초)보다 길게, 읽을 시간만큼 머문다. 그 뒤 그해 결정(돌발)이 그대로 나온다.
        val hold = automaticEventHoldMillis(event)
        assertTrue(hold > YEAR_MILLIS_AT_1X)
        advance(YEAR_MILLIS_AT_1X + 100)
        assertEquals("읽는 동안에는 넘어가지 않는다", PlayPhase.AUTO, requireNotNull(vm.play).phase)
        advance(hold - YEAR_MILLIS_AT_1X)
        assertEquals(PlayPhase.DECISION, requireNotNull(vm.play).phase)
        assertNull(vm.play?.automaticEvent)
    }

    private fun recordOnlyAutomaticEvent(): LifeGameViewModel {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("재겸", Gender.FEMALE, null, runSeed = 20261116L))
            vm.chooseDecision("A")
            vm.continueAfterOutcome()
            vm.advanceYear()
        }
        assertEquals("auto_infant_dol_photo_music", vm.play?.automaticEvent?.eventId)
        return vm
    }

    @Test
    fun readingDetailsAtLargeTextPausesTheAutomaticEventUntilExplicitResume() {
        val vm = recordOnlyAutomaticEvent()
        val before = requireNotNull(vm.play)
        val event = requireNotNull(before.automaticEvent)
        val records = requireNotNull(V4ProgressStore(app).load()).state.automaticEventRecords
        val hold = automaticEventHoldMillis(event)
        compose.mainClock.autoAdvance = false
        small(fontScale = 2f, width = 360, height = 640) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        advance(400)
        awaitTag("auto_event_card")
        compose.onNodeWithTag("auto_event_record_only", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("player_avatar_button").assertIsDisplayed().performClick()
        awaitTag("life_facts_sheet")
        advance(400)
        assertFalse(requireNotNull(vm.play).autoPlaying)
        advance(hold * 2)
        assertEquals(before.yearInPeriod, vm.play?.yearInPeriod)
        assertEquals(event.eventId, vm.play?.automaticEvent?.eventId)
        assertEquals(before.stats, vm.play?.stats)
        assertEquals(records, requireNotNull(V4ProgressStore(app).load()).state.automaticEventRecords)

        // Use the sheet's own accessibility dismiss action, not the Activity's back dispatcher.
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
            .performSemanticsAction(SemanticsActions.Dismiss) { it() }
        advance(500)
        compose.onAllNodesWithTag("life_facts_sheet").assertCountEquals(0)
        assertFalse(requireNotNull(vm.play).autoPlaying)
        advance(hold + 100)
        assertEquals(event.eventId, vm.play?.automaticEvent?.eventId)
        compose.onNodeWithTag("play_pause").assertIsDisplayed().performClick()
        advance(64)
        assertTrue(requireNotNull(vm.play).autoPlaying)
        advance(hold + 100)
        assertEquals(PlayPhase.DECISION, vm.play?.phase)
        assertNull(vm.play?.automaticEvent)
        assertEquals(records, requireNotNull(V4ProgressStore(app).load()).state.automaticEventRecords)
    }

    @Test
    fun scrollingTheLargeAutomaticCardAlsoPausesUntilExplicitResume() {
        val vm = recordOnlyAutomaticEvent()
        val before = requireNotNull(vm.play)
        val event = requireNotNull(before.automaticEvent)
        val hold = automaticEventHoldMillis(event)
        compose.mainClock.autoAdvance = false
        small(fontScale = 2f, width = 360, height = 640) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        advance(400)
        awaitTag("auto_event_card")
        compose.onNodeWithTag("auto_progress_content").performTouchInput { swipeUp(durationMillis = 250) }
        advance(500)
        assertFalse(requireNotNull(vm.play).autoPlaying)
        advance(hold * 2)
        assertEquals(before.yearInPeriod, vm.play?.yearInPeriod)
        assertEquals(event.eventId, vm.play?.automaticEvent?.eventId)
        assertEquals(before.stats, vm.play?.stats)
        compose.onNodeWithTag("play_pause").assertIsDisplayed().performClick()
        advance(hold + 100)
        assertEquals(PlayPhase.DECISION, vm.play?.phase)
        assertNull(vm.play?.automaticEvent)
    }

    @Test
    fun aStatChangingAutomaticEventShowsItsChangesAndSurvivesRestoreWithoutReapplying() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("재겸", Gender.MALE, null, runSeed = 7L))
        }
        val shown = driveUntil(vm) { it.automaticEvent?.recordOnly == false }
        val event = requireNotNull(shown.automaticEvent)
        val savedState = requireNotNull(V4ProgressStore(app).load()).state
        val recordsBefore = savedState.automaticEventRecords.size
        assertEquals(event.eventId, savedState.automaticEventRecords.last().eventId)

        // 앱을 다시 열어 이어하면 같은 카드를 다시 보여 주고, 능력치 · 기록은 그대로(다시 적용하지 않음).
        lateinit var restored: LifeGameViewModel
        compose.runOnUiThread { restored = LifeGameViewModel(app).apply { continueLife() } }
        val again = requireNotNull(restored.play)
        assertEquals(event.eventId, again.automaticEvent?.eventId)
        assertEquals(event.changes, again.automaticEvent?.changes)
        assertEquals(shown.stats, again.stats)
        assertEquals(recordsBefore, requireNotNull(V4ProgressStore(app).load()).state.automaticEventRecords.size)

        mark("restored ${again.automaticEvent?.eventId}")
        compose.mainClock.autoAdvance = false
        small(fontScale = 2.0f, width = 360, height = 640) { PlayHost(gameViewModel = restored, onGoHome = {}) }
        mark("content set")
        advance(400)
        mark("advanced")
        awaitTag("auto_event_card")
        compose.onNodeWithTag("auto_event_card").assertInsideWidth("자동 사건 카드").assertStartsOnScreen("자동 사건 카드")
        val first = event.changes.first()
        compose.onNodeWithTag("auto_event_changes", useUnmergedTree = true).assertTextContains(first.name, substring = true)
        compose.onAllNodesWithTag("auto_event_record_only", useUnmergedTree = true).assertCountEquals(0)
        // 기록 줄에는 "자동" 표시가 붙고, 같은 문장이 카드와 기록에 두 번 보이지 않는다.
        assertEquals(0, compose.onAllNodesWithText(event.text).fetchSemanticsNodes().size - 1)
        save("finish_auto_stat_360x640_200.png")

        // 이어서 진행하면 다음 단계는 결정이고, 자동 사건 기록은 늘지 않았다.
        compose.runOnUiThread { restored.advanceYear() }
        assertEquals(PlayPhase.DECISION, requireNotNull(restored.play).phase)
        assertEquals(recordsBefore, requireNotNull(V4ProgressStore(app).load()).state.automaticEventRecords.size)
        assertFalse(restored.play?.automaticEvent != null)
    }

    // ---- 과제 5: 작은 화면 · 큰 글자 ----

    /**
     * 360×640dp · 글자 200% · 긴 이름(열 글자)에서 프롤로그의 모든 대사와 돌잡이 고르기가 화면 밖으로 나가지 않는다.
     * 대화 상자 · 장 제목 · 건너뛰기는 틀 안에 있고, 고르기의 그림 · 안내 · 물건 자리는 스크롤 없이 보이며, 글씨가 커서 아래로 밀린
     * 확인은 스크롤해 누를 수 있다.
     */
    @Test
    fun thePrologueAndThePickFitASmallScreenWithLargeText() {
        lateinit var vm: LifeGameViewModel
        compose.runOnUiThread {
            vm = LifeGameViewModel(app)
            vm.startNewLife(NewLifeProfile("가나다라마바사아자차", Gender.FEMALE, null))
        }
        val scenes = prologueScenes(requireNotNull(vm.play).playerName)
        compose.mainClock.autoAdvance = false
        small(fontScale = 2.0f, width = 360, height = 640, motion = true) { PlayHost(gameViewModel = vm, onGoHome = {}) }
        awaitTag("life_prologue")
        val frame = compose.onNodeWithTag("life_prologue").fetchSemanticsNode().boundsInRoot
        scenes.forEach { scene ->
            scene.lines.forEachIndexed { index, line ->
                awaitWholeLine()
                assertEquals(line.spoken, dialogue())
                compose.onNodeWithTag("prologue_skip").assertIsDisplayed()
                assertInsideFrame("prologue_skip", frame, "건너뛰기")
                assertInsideFrame("prologue_chapter", frame, "${scene.key} 장 제목")
                assertInsideFrame("prologue_dialogue", frame, "${scene.key} ${index + 1}번째 대화 상자")
                assertInsideFrame("prologue_text", frame, "${scene.key} ${index + 1}번째 대사", unmerged = true)
                if (line.speaker != null) assertInsideFrame("prologue_speaker", frame, "${scene.key} 이름표", unmerged = true)
                // 장 제목은 오른쪽 위 건너뛰기와 겹치지 않는다(큰 글씨면 제목이 줄을 바꾼다).
                val chapter = compose.onNodeWithTag("prologue_chapter").fetchSemanticsNode().boundsInRoot
                val skip = compose.onNodeWithTag("prologue_skip").fetchSemanticsNode().boundsInRoot
                assertTrue("장 제목이 건너뛰기 밑으로 들어간다: $chapter / $skip", chapter.right <= skip.left + 1)
                if (index == scene.lines.lastIndex && scene.key in setOf("newborn", "dol_party")) {
                    save("finish_prologue_${scene.key}_360x640_200.png")
                }
                tapPrologue()
            }
        }
        awaitTag("doljabi_pick")
        awaitPickReady()
        val pick = compose.onNodeWithTag("doljabi_pick").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("doljabi_pick_image").assertInsideWidth("돌상 그림").assertStartsOnScreen("돌상 그림")
        assertInsideFrame("doljabi_pick_image", pick, "돌상 그림")
        compose.onNodeWithTag("doljabi_pick_prompt").assertIsDisplayed()
        assertInsideFrame("doljabi_pick_prompt", pick, "그림에서 선택하세요")
        listOf("A", "B", "C", "D", "E", "F", "G").forEach {
            compose.onNodeWithTag("doljabi_item_$it").assertIsDisplayed()
            assertInsideFrame("doljabi_item_$it", pick, "물건 $it")
        }
        compose.onNodeWithTag("doljabi_host_line").assertInsideWidth("사회자 대사")
        save("finish_pick_360x640_200.png")

        advance(TAP_GUARD_MILLIS + 50)
        compose.onNodeWithTag("doljabi_item_G").performClick()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("doljabi_item_G").assertIsSelected()
        compose.onNodeWithTag("doljabi_selected_label").assertInsideWidth("고른 물건")
        // 글씨가 커서 아래로 밀린 확인은 스크롤해 닿는다(스크롤하는 동안만 시계를 흘린다).
        compose.mainClock.autoAdvance = true
        try {
            compose.onNodeWithTag("doljabi_confirm").performScrollTo().assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = false
        }
        compose.onNodeWithTag("doljabi_confirm").assertIsEnabled().assertInsideWidth("확인")
        assertInsideFrame("doljabi_confirm", pick, "확인")
        save("finish_pick_selected_360x640_200.png")
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onAllNodesWithText(text: String) =
        onAllNodes(androidx.compose.ui.test.hasText(text), useUnmergedTree = true)

    private fun save(fileName: String) {
        compose.mainClock.advanceTimeByFrame()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val directory = requireNotNull(base.getExternalFilesDir("week13-finish"))
        assertTrue(directory.isDirectory || directory.mkdirs())
        File(directory, fileName).outputStream().use { stream -> assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) }
    }
}
