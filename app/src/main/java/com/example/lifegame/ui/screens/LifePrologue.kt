package com.example.lifegame.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.lifegame.domain.model.CutsceneStatus
import com.example.lifegame.ui.DEFAULT_PLAYER_NAME
import com.example.lifegame.ui.components.LifePaperOnDark
import com.example.lifegame.ui.components.SceneImageStatus
import com.example.lifegame.ui.components.awaitFrameMillis
import com.example.lifegame.ui.components.rememberReduceMotion
import com.example.lifegame.ui.components.rememberTouchExploration
import com.example.lifegame.ui.components.safeCubicBezierEasing
import com.example.lifegame.ui.images.ImageCandidate
import com.example.lifegame.ui.images.PixelAssetLoader
import com.example.lifegame.ui.images.ScenePresentation
import com.example.lifegame.ui.nameCallOf
import com.example.lifegame.ui.theme.LifeGameGold
import com.example.lifegame.ui.theme.LifeGameInk
import com.example.lifegame.ui.theme.LifeGameSerif
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 새 인생의 첫 결정(돌잡이). 프롤로그 · 돌잡이 고르기는 연도가 아니라 이 사건 ID로 건다(신기훈 11/09 설계 4장). */
const val DOLJABI_EVENT_ID = "infant_007"

/** 돌잡이 그림(일곱 물건 돌상) 낭독 문구. 그림에 보이는 그대로 쓴다. */
const val DOLJABI_IMAGE_DESCRIPTION =
    "첫 생일 돌상에 피아노 장난감, 판사봉과 받침, 5만 원권, 실타래, 연필, 마이크, 청진기가 놓여 있다. " +
        "아직 아무 물건도 잡지 않았고, 뒤에서 한복 차림의 가족들이 웃으며 지켜본다."

/** 프롤로그 장면 수 */
internal const val PROLOGUE_SCENE_COUNT = 5

/** 대사가 한 글자씩 나타나는 간격(ms) */
internal const val PROLOGUE_TYPE_MILLIS_PER_CHAR = 32L

/** 대사가 다 나온 뒤 저절로 다음으로 넘어가기까지 머무는 시간(ms) */
internal const val PROLOGUE_LINE_HOLD_MILLIS = 1_300L

/** 장면 사이 눈 깜빡임: 감는 시간 · 감은 채 머무는 시간 · 뜨는 시간(ms) */
internal const val PROLOGUE_BLINK_CLOSE_MILLIS = 170L
internal const val PROLOGUE_BLINK_DARK_MILLIS = 110L
internal const val PROLOGUE_BLINK_OPEN_MILLIS = 320L

/** 흰 빛으로 들어오는 장면(세상에 나온 날)에서 흰 빛이 걷히는 시간(ms) */
internal const val PROLOGUE_LIGHT_MILLIS = 700L

// 첫 장면에서 처음 눈을 뜨는 연출: 감은 채 기다림 → 반쯤 뜸 → 다시 스르르 감길 듯 → 활짝 뜸
private const val PROLOGUE_WAKE_DARK_MILLIS = 250L
private const val PROLOGUE_WAKE_PEEK_MILLIS = 380L
private const val PROLOGUE_WAKE_DROOP_MILLIS = 160L
private const val PROLOGUE_WAKE_OPEN_MILLIS = 460L
private const val PROLOGUE_WAKE_PEEK_CLOSURE = 0.45f
private const val PROLOGUE_WAKE_DROOP_CLOSURE = 0.8f

/** 첫 장면이 열리는 연출 전체 길이(ms, 1_250). 이 동안은 대화 상자가 비어 있고 화면 터치로 넘기지 않는다. */
internal const val PROLOGUE_WAKE_MILLIS =
    PROLOGUE_WAKE_DARK_MILLIS + PROLOGUE_WAKE_PEEK_MILLIS + PROLOGUE_WAKE_DROOP_MILLIS + PROLOGUE_WAKE_OPEN_MILLIS

/** 그림이 천천히 흐르며 다가가는 시간(ms). 장면이 바뀌면 처음부터 다시. */
internal const val PROLOGUE_KEN_BURNS_MILLIS = 14_000L

/** 천천히 다가간 끝의 확대 배율 */
private const val PROLOGUE_KEN_BURNS_ZOOM = 1.06f

// 첫 "엄마"처럼 번쩍이는 대사: 40ms 만에 0.85까지 하얘졌다가 420ms 동안 걷힌다.
private const val PROLOGUE_LINE_FLASH_PEAK = 0.85f
private const val PROLOGUE_LINE_FLASH_IN_MILLIS = 40
private const val PROLOGUE_LINE_FLASH_OUT_MILLIS = 420

/** 장면 제목이 나타나는 시간(ms) */
private const val PROLOGUE_CHAPTER_FADE_MILLIS = 600

/** 대사 끝 ▼가 한 번 켜졌다 꺼지는 주기(ms). 반은 보이고 반은 숨는다. */
private const val PROLOGUE_CARET_BLINK_MILLIS = 900

// 눈꺼풀 모양(시안의 border-radius 50% / 22%): 화면 양옆으로 10%씩 넘치는 판이 다 감으면 화면 높이의 51%를 덮고,
// 안쪽 가장자리는 판 높이의 22%만큼 가운데 쪽으로 둥글게 휜다.
private const val PROLOGUE_LID_DEPTH = 0.51f
private const val PROLOGUE_LID_CURVE = 0.22f
private const val PROLOGUE_LID_OVERHANG = 0.1f

/** 위 그늘(검정 60% → 0)이 덮는 화면 높이 비율 · 아래 그늘(0 → 검정 82%)이 덮는 비율 */
private const val PROLOGUE_TOP_SHADE = 0.2f
private const val PROLOGUE_BOTTOM_SHADE = 0.46f

private val PrologueDialogueFill = Color(0xDB14110E)
private val PrologueFlashWhite = Color(0xFFFFFDF5)
private val PrologueChapterShadow = Shadow(color = Color.Black.copy(alpha = 0.5f), offset = Offset(0f, 1f), blurRadius = 6f)

/** 눈꺼풀 곡선(시안 cubic-bezier(.4, 0, .2, 1)) · 흰 빛(ease-out) · 장면 제목(ease) */
private val PrologueLidEasing = safeCubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val PrologueFlashEasing = safeCubicBezierEasing(0f, 0f, 0.58f, 1f)
private val PrologueFadeEasing = safeCubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/** 기다리는 결정이 돌잡이일 때 보여 줄 화면. 결과를 보는 중이거나 다른 사건이면 NONE(결정 화면 그대로). */
enum class DoljabiStage { NONE, PROLOGUE, PICK }

/**
 * 시작 전 · 재생 중(재생 중 앱이 꺼졌으면 처음부터 다시)이면 프롤로그, 끝까지 봤거나 건너뛰었으면 돌잡이 고르기.
 * 연출 상태는 저장되는 컷신 상태(CutsceneStatus)를 그대로 쓴다.
 */
fun doljabiStageOf(eventId: String?, hasOutcome: Boolean, status: CutsceneStatus): DoljabiStage = when {
    eventId != DOLJABI_EVENT_ID || hasOutcome -> DoljabiStage.NONE
    status == CutsceneStatus.NOT_STARTED || status == CutsceneStatus.PLAYING -> DoljabiStage.PROLOGUE
    else -> DoljabiStage.PICK
}

/** 프롤로그를 끝낸(완료 · 건너뜀) 뒤의 돌잡이 결정은 같은 그림을 선노출로 한 번 더 보여 주지 않는다(설계 2장 4번). */
fun doljabiPreviewAlreadyShown(eventId: String?, status: CutsceneStatus): Boolean =
    eventId == DOLJABI_EVENT_ID && (status == CutsceneStatus.COMPLETED || status == CutsceneStatus.SKIPPED)

/** 대사 한 줄. [speaker]가 null이면 내레이션(이름표 없이 흐린 글자). [flash]면 이 줄을 치기 시작할 때 화면이 하얗게 번쩍인다. */
data class PrologueLine(val speaker: String?, val text: String, val flash: Boolean = false)

/** 장면이 들어오는 방식: 처음 눈을 뜸(WAKE) · 흰 빛에서 밝아짐(LIGHT) · 눈 깜빡임(BLINK). */
enum class PrologueEntrance { WAKE, LIGHT, BLINK }

/**
 * 프롤로그 한 장면. 그림은 화면을 가득 덮도록 키우고, 넘치는 쪽으로 [panFrom] → [panTo](0 = 왼쪽 · 위 끝, 1 = 오른쪽 · 아래 끝)만큼
 * 천천히 흐른다. [imageRatio]는 그림의 가로 / 세로 비율로, 그림을 읽기 전에 읽을 크기를 정하는 데 쓴다.
 */
data class PrologueSceneUi(
    val key: String,
    val title: String,
    val image: ImageCandidate,
    val imageRatio: Float,
    val imageDescription: String,
    val panFrom: Float,
    val panTo: Float,
    val entrance: PrologueEntrance,
    val lines: List<PrologueLine>,
)

/** 돌잔치 장면 그림: 돌잡이 고르기와 같은 일곱 물건 돌상(4:3). 장면에서는 꽉 채워 가족 → 돌상으로 천천히 흐른다. */
internal val DolPartyImage: ImageCandidate =
    ImageCandidate("img_infant_doljabi_table_001", "followup_20261203/img_infant_doljabi_table_001.png", usage = "scene")

/** [DolPartyImage]의 낭독 문구. 그림에 보이는 그대로 쓴다. */
internal val DolPartyImageDescription =
    "돌상 위에 피아노 장난감, 판사봉, 5만 원권, 실, 연필, 마이크, 청진기가 두 줄로 놓여 있다. 한복 차림의 가족들이 웃으며 지켜본다."

/** 내레이션 · 장 번호 글자색: 시안의 밝은 회색(어두운 그림 위에서도 읽히게). */
private val PrologueMutedText = Color(0xFFCFC5B6)

/** TalkBack이 읽는 대사 한 줄: "말하는 사람: 대사". 내레이션은 대사만. */
internal val PrologueLine.spoken: String
    get() = speaker?.let { "$it: $text" } ?: text

/**
 * 프롤로그 대본(차례대로). 이름을 비워 두고 시작했으면(기본값 '플레이어') "우리 아기"로 부르고, 이름이 들어가는 대사는
 * 이름 없는 말로 바꾼다. 부르는 이름은 [nameCallOf](받침이 있으면 "아", 없으면 "야", 한글로 끝나지 않으면 그대로)를 쓴다.
 */
fun prologueScenes(playerName: String): List<PrologueSceneUi> {
    val name = playerName.trim()
    val unnamed = name.isEmpty() || name == DEFAULT_PLAYER_NAME
    val call = if (unnamed) "우리 아기" else nameCallOf(name)
    return listOf(
        PrologueSceneUi(
            key = "pregnant",
            title = "열 달의 기다림",
            image = ImageCandidate("img_prologue_pregnant_001", "prologue/img_prologue_pregnant_001.png", usage = "scene"),
            imageRatio = 4f / 3f,
            imageDescription = "햇살 드는 거실에서, 크림색 니트를 입은 만삭의 배를 엄마의 두 손이 위아래로 감싸고 남색 소매의 아빠 손이 옆에서 살며시 닿아 있다.",
            panFrom = 0.48f,
            panTo = 0.52f,
            entrance = PrologueEntrance.WAKE,
            lines = listOf(
                PrologueLine("아빠", "아가, 들리니? 아빠야."),
                PrologueLine("엄마", "방금 찼어! 대답하나 봐."),
                PrologueLine(null, "열 달 동안, 엄마 아빠는 매일 배 속의 나에게 말을 걸었다."),
            ),
        ),
        PrologueSceneUi(
            key = "newborn",
            title = "세상에 나온 날",
            image = ImageCandidate("img_love_first_child_01_001", "img_love_first_child_01_001.png", usage = "scene"),
            imageRatio = 941f / 1672f,
            imageDescription = "갓 태어난 아기가 아기 침대에서 어른의 손가락을 꼭 쥐고 잠들어 있다. 뒤에서 가족이 턱을 괴고 웃으며 바라본다.",
            panFrom = 0.5f,
            panTo = 0.5f,
            entrance = PrologueEntrance.LIGHT,
            lines = listOf(
                PrologueLine(null, "그리고 그날, 눈부신 빛 속에서 나는 세상에 나왔다."),
                PrologueLine("엄마", "$call, 만나서 반가워."),
                PrologueLine("아빠", if (unnamed) "드디어 만났구나." else "드디어 만났네, 우리 $name."),
                PrologueLine(
                    null,
                    if (unnamed) "엄마 아빠가 처음으로 나를 불러 주었다." else "엄마 아빠가 처음으로 내 이름을 불러 주었다.",
                ),
            ),
        ),
        PrologueSceneUi(
            key = "first_steps",
            title = "첫 걸음마",
            image = ImageCandidate("img_infant_first_steps_001", "followup_20261031/img_infant_first_steps_001.png", usage = "scene"),
            imageRatio = 4f / 3f,
            imageDescription = "거실에서 엄마가 두 팔을 벌리고 기다리고, 아빠가 휴대폰으로 찍는다. 아기는 소파를 붙잡고 서 있다.",
            panFrom = 0.28f,
            panTo = 0.64f,
            entrance = PrologueEntrance.BLINK,
            lines = listOf(
                PrologueLine("엄마", "$call, 이리 와! 엄마한테 와 봐!"),
                PrologueLine("아빠", "찍고 있어! 한 걸음만 더!"),
                PrologueLine(null, "한 걸음, 두 걸음. 엄마 품을 향해 첫 걸음마를 뗐다."),
            ),
        ),
        PrologueSceneUi(
            key = "first_word",
            title = "첫 마디",
            image = ImageCandidate("img_infant_first_word_001", "followup_20261031/img_infant_first_word_001.png", usage = "scene"),
            imageRatio = 4f / 3f,
            imageDescription = "엄마와 아빠가 아기 의자 앞에서 눈을 크게 뜨고 환호한다. 옆에서 강아지도 신이 났다.",
            panFrom = 0.16f,
            panTo = 0.80f,
            entrance = PrologueEntrance.BLINK,
            lines = listOf(
                PrologueLine("아빠", "자, 따라 해 봐. 아-빠!"),
                PrologueLine("엄마", "아니지, 엄마 먼저! 엄-마!"),
                PrologueLine("나", "……엄…마!", flash = true),
                PrologueLine(null, "처음으로 엄마를 불렀다. 엄마 아빠가 동시에 소리를 질렀다."),
            ),
        ),
        PrologueSceneUi(
            key = "dol_party",
            title = "돌잔치",
            image = DolPartyImage,
            imageRatio = 4f / 3f,
            imageDescription = DolPartyImageDescription,
            panFrom = 0.10f,
            panTo = 0.90f,
            entrance = PrologueEntrance.BLINK,
            lines = listOf(
                PrologueLine(null, "그리고 첫 생일, 돌잔치 날."),
                PrologueLine(
                    "사회자",
                    if (unnamed) "오늘의 주인공, 박수로 맞아 주세요!" else "오늘의 주인공 $name 아기, 박수로 맞아 주세요!",
                ),
            ),
        ),
    )
}

/**
 * 새 인생 프롤로그(2026-12-03 v2, 게임식): 열 달의 기다림 → 세상에 나온 날 → 첫 걸음마 → 첫 마디 → 돌잔치.
 * 장면마다 그림이 화면을 가득 채우고(도트 그대로, 14초 동안 천천히 흐르며 다가감) 아래 대화 상자에 대사가 한 글자씩 나온다.
 * - 화면을 누르면: 대사를 치는 중이면 그 대사를 다 보여 주고, 다 보였으면 다음 대사 → 장면의 마지막 대사 뒤에는 다음 장면 →
 *   마지막 장면의 마지막 대사 뒤에는 끝(완료). 가만히 두면 대사가 다 나오고 [PROLOGUE_LINE_HOLD_MILLIS] 뒤 저절로 넘어간다
 *   (화면이 멈춘 동안은 세지 않는다).
 * - 첫 장면은 처음 눈을 뜨듯 열리고([PROLOGUE_WAKE_MILLIS]), 장면 사이는 눈을 감았다 뜨며, 세상에 나온 날은 흰 빛에서 밝아진다.
 *   첫 "엄마"에서는 화면이 하얗게 번쩍인다. 전환 중에는 대화 상자를 비우고 화면 터치로 넘기지 않는다.
 * - 움직임 줄이기나 TalkBack(터치 탐색)이 켜져 있으면 대사를 한 번에 보여 주고, 저절로 넘기지 않으며, 눈꺼풀 · 번쩍임 · 흐름 없이
 *   바로 바꾼다. 대신 대화 상자 안에 "다음 ▶" 버튼을 둔다(화면을 눌러도 넘어간다).
 * - "건너뛰기"나 뒤로가기는 곧바로 건너뜀으로 끝낸다. 끝(완료 · 건너뜀)은 한 번만 알린다. 어느 쪽이든 다음은 돌잡이 고르기다.
 * - 지금 장면 · 대사는 화면이 다시 만들어져도(회전 등) 이어진다.
 * 연출 상태만 바꾸고 능력치 · 플래그 · 보상은 건드리지 않는다.
 */
@Composable
fun LifePrologueScreen(
    playerName: String,
    runKey: String,
    onStart: () -> Unit,
    onFinish: (CutsceneStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scenes = remember(playerName) { prologueScenes(playerName) }
    var sceneIndex by rememberSaveable(runKey) { mutableIntStateOf(0) }
    var lineIndex by rememberSaveable(runKey) { mutableIntStateOf(0) }
    // 첫 장면을 여는 연출(눈뜨기)을 이미 보여 줬는지. 회전해도 다시 감았다 뜨지 않는다.
    var opened by rememberSaveable(runKey) { mutableStateOf(false) }
    val current = sceneIndex.coerceIn(0, scenes.lastIndex)
    val scene = scenes[current]
    val lineAt = lineIndex.coerceIn(0, scene.lines.lastIndex)
    val line = scene.lines[lineAt]

    // 타자 · 저절로 넘기기 · 눈꺼풀 · 번쩍임 · 흐름은 움직임을 허용할 때만. 움직임 줄이기 · TalkBack이면 모두 끄고 바로 바꾼다.
    val motion = !rememberReduceMotion() && !rememberTouchExploration()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    // 눈꺼풀이 감긴 정도(0 = 뜸, 1 = 감음)와 흰 빛의 세기. 첫 화면부터 감긴 채(빛으로 여는 장면은 흰 채)로 그려 열린 장면이 비치지 않게 한다.
    val opening = motion && !opened
    val lids = remember { Animatable(if (opening && scene.entrance != PrologueEntrance.LIGHT) 1f else 0f) }
    val flash = remember { Animatable(if (opening && scene.entrance == PrologueEntrance.LIGHT) 1f else 0f) }
    // 대사의 번쩍임은 대사를 넘겨도 끝까지 걷히도록 화면에 묶인 범위에서 돌린다.
    val flashScope = rememberCoroutineScope()
    // 눈을 감았다 뜨며 넘어갈 장면. 전환 중에만 값이 있다.
    var pendingScene by remember { mutableStateOf<Int?>(null) }
    val busy = pendingScene != null || opening
    // 지금 대사에서 보이는 글자 수(코드 포인트). 대사가 바뀌면 0부터 다시 친다.
    val typed = remember { mutableIntStateOf(0) }
    val shown by remember(line, motion) {
        derivedStateOf { !motion || typed.intValue >= line.text.codePointCount(0, line.text.length) }
    }

    val currentFinish by rememberUpdatedState(onFinish)
    var finished by remember { mutableStateOf(false) }
    // 마지막 대사 · 건너뛰기 · 뒤로가기가 겹쳐도 한 번만 알린다.
    val finish: (CutsceneStatus) -> Unit = { status ->
        if (!finished) {
            finished = true
            currentFinish(status)
        }
    }
    // 한 걸음(화면 · 대화 상자 · "다음" · 저절로 넘기기). 상태는 부를 때의 값을 읽는다. 전환 중에는 듣지 않는다.
    val advance: () -> Unit = advance@{
        if (finished || pendingScene != null || (motion && !opened)) return@advance
        val at = sceneIndex.coerceIn(0, scenes.lastIndex)
        val lines = scenes[at].lines
        val index = lineIndex.coerceIn(0, lines.lastIndex)
        val text = lines[index].text
        val length = text.codePointCount(0, text.length)
        if (motion && typed.intValue < length) {
            typed.intValue = length
            return@advance
        }
        when {
            index < lines.lastIndex -> {
                lineIndex = index + 1
                typed.intValue = 0
            }
            at < scenes.lastIndex -> if (motion) {
                pendingScene = at + 1
            } else {
                sceneIndex = at + 1
                lineIndex = 0
                typed.intValue = 0
            }
            else -> finish(CutsceneStatus.COMPLETED)
        }
    }
    val currentAdvance by rememberUpdatedState(advance)

    LaunchedEffect(Unit) { onStart() }

    // 처음 들어올 때 지금 장면의 방식대로 연다(첫 장면은 눈을 처음 뜨듯이).
    LaunchedEffect(motion) {
        if (opened) return@LaunchedEffect
        if (motion) playPrologueEntrance(scenes[sceneIndex.coerceIn(0, scenes.lastIndex)].entrance, lids, flash)
        opened = true
    }
    // 움직임이 꺼지면(전환 · 번쩍임 도중이어도) 덮개를 모두 걷는다.
    LaunchedEffect(motion) {
        if (!motion) {
            lids.snapTo(0f)
            flash.snapTo(0f)
        }
    }
    // 장면 사이: 눈을 감고 잠깐 어둠 속에 있다가 장면을 바꾸고 새 장면의 방식대로 연다. 도중에 움직임이 꺼지면 바로 바꾼다.
    LaunchedEffect(pendingScene, motion) {
        val target = pendingScene ?: return@LaunchedEffect
        if (motion) {
            lids.animateTo(1f, tween(PROLOGUE_BLINK_CLOSE_MILLIS.toInt(), easing = PrologueLidEasing))
            awaitFrameMillis(PROLOGUE_BLINK_DARK_MILLIS)
        }
        sceneIndex = target
        lineIndex = 0
        typed.intValue = 0
        if (motion) playPrologueEntrance(scenes[target].entrance, lids, flash)
        pendingScene = null
    }
    // 대사를 한 글자씩 친다(프레임 시계 기준). 번쩍이는 대사는 치기 시작할 때 하얗게 번쩍인다.
    LaunchedEffect(line, current, lineAt, busy, motion) {
        if (busy) return@LaunchedEffect
        val length = line.text.codePointCount(0, line.text.length)
        if (!motion) {
            typed.intValue = length
            return@LaunchedEffect
        }
        if (line.flash) {
            flashScope.launch {
                flash.animateTo(PROLOGUE_LINE_FLASH_PEAK, tween(PROLOGUE_LINE_FLASH_IN_MILLIS, easing = PrologueFlashEasing))
                flash.animateTo(0f, tween(PROLOGUE_LINE_FLASH_OUT_MILLIS, easing = PrologueFlashEasing))
            }
        }
        val start = withFrameMillis { it } - typed.intValue * PROLOGUE_TYPE_MILLIS_PER_CHAR
        while (typed.intValue < length) {
            val due = ((withFrameMillis { it } - start) / PROLOGUE_TYPE_MILLIS_PER_CHAR).toInt().coerceAtMost(length)
            if (due > typed.intValue) typed.intValue = due
        }
    }
    // 대사가 다 나오면 잠시 머문 뒤 누른 것처럼 넘긴다. 화면이 멈춘(RESUMED가 아닌) 동안은 세지 않고, 돌아오면 다시 센다.
    LaunchedEffect(current, lineAt, shown, busy, motion, resumed, finished) {
        if (!motion || !resumed || busy || !shown || finished) return@LaunchedEffect
        awaitFrameMillis(PROLOGUE_LINE_HOLD_MILLIS)
        currentAdvance()
    }
    // 장면마다 그림이 천천히 흐르며 다가간다(1.0 → 1.06배). 값은 그리기 단계에서만 읽는다.
    val kenBurns = remember(current) { Animatable(0f) }
    LaunchedEffect(kenBurns, motion) {
        if (motion) kenBurns.animateTo(1f, tween(PROLOGUE_KEN_BURNS_MILLIS.toInt(), easing = LinearEasing))
    }
    // 장면 번호와 제목은 장면과 함께 나타난다.
    val chapterFade = remember(current) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(chapterFade, motion) {
        if (motion) {
            chapterFade.animateTo(1f, tween(PROLOGUE_CHAPTER_FADE_MILLIS, easing = PrologueFadeEasing))
        } else {
            chapterFade.snapTo(1f)
        }
    }

    // 지금 장면과 다음 장면 그림(경로 → 그림, 읽지 못했으면 null). 다음 장면을 미리 읽어 두어 눈을 뜨면 바로 보인다.
    // 그림은 화면을 덮는 크기(끝 확대 포함)로 메인 스레드 밖에서 읽는다(읽는 쪽이 2048px로 자른다).
    val context = LocalContext.current
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val pictures = remember { mutableStateMapOf<String, ImageBitmap?>() }
    LaunchedEffect(current, viewSize) {
        if (viewSize.width <= 0 || viewSize.height <= 0) return@LaunchedEffect
        val wanted = scenes.subList(current, min(current + 2, scenes.size))
        for (wantedScene in wanted) {
            val path = wantedScene.image.path
            if (pictures.containsKey(path)) continue
            val request = prologueLoadSize(viewSize.width, viewSize.height, wantedScene.imageRatio)
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    PixelAssetLoader.load(context, listOf(wantedScene.image), request.width, request.height, ScenePresentation.EMPTY)
                        ?.also { it.bitmap.prepareToDraw() }
                }.getOrNull()
            }
            pictures[path] = loaded?.bitmap?.asImageBitmap()
        }
        val keep = wanted.map { it.image.path }.toSet()
        pictures.keys.filter { it !in keep }.forEach { pictures.remove(it) }
    }

    BackHandler(enabled = !finished) { finish(CutsceneStatus.SKIPPED) }

    val density = LocalDensity.current
    var skipWidth by remember { mutableIntStateOf(0) }
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .onSizeChanged { viewSize = it }
            // 화면 어디를 눌러도 한 걸음. 건너뛰기 · 다음 버튼은 제 터치를 먼저 쓴다.
            .pointerInput(Unit) { detectTapGestures { currentAdvance() } }
            .testTag("life_prologue"),
    ) {
        Box(Modifier.fillMaxSize().testTag("prologue_scene_${scene.key}")) {
            PrologueScenePicture(
                scene = scene,
                picture = pictures[scene.image.path],
                kenBurns = kenBurns,
                moving = motion,
            )
            PrologueChapterLabel(
                number = current + 1,
                count = scenes.size,
                title = scene.title,
                fade = { chapterFade.value },
                // 오른쪽 위 건너뛰기와 겹치지 않게 그 폭만큼 비운다(큰 글씨에서도).
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 18.dp, top = 20.dp, end = with(density) { skipWidth.toDp() } + 12.dp),
            )
            PrologueDialogueBox(
                line = if (busy) null else line,
                // 움직임이 꺼져 있으면 치지 않고 처음부터 다 보인다(넘긴 직후 한 프레임도 비지 않게).
                typed = { if (motion) typed.intValue else Int.MAX_VALUE },
                stepButton = !motion,
                caret = motion && !busy && shown,
                onNext = { currentAdvance() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 14.dp, end = 14.dp, bottom = 22.dp),
            )
        }
        // 흰 빛, 그 위에 눈꺼풀. 그리기만 하므로 터치는 그대로 화면에 닿는다. 건너뛰기만 눈꺼풀 위에 둔다.
        Spacer(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val white = if (motion) flash.value.coerceIn(0f, 1f) else 0f
                    if (white > 0f) drawRect(PrologueFlashWhite, alpha = white)
                },
        )
        Spacer(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val lid = prologueLidPath(size)
                    onDrawBehind { drawPrologueLids(lid, if (motion) lids.value else 0f) }
                },
        )
        PrologueSkipPill(
            onSkip = { finish(CutsceneStatus.SKIPPED) },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .onSizeChanged { skipWidth = it.width }
                .padding(top = 11.dp, end = 14.dp),
        )
    }
}

/** [entrance] 방식으로 장면을 연다. 눈꺼풀이 감긴 채로 부른다(흰 빛은 눈꺼풀 없이 흰 화면에서 시작한다). */
private suspend fun playPrologueEntrance(
    entrance: PrologueEntrance,
    lids: Animatable<Float, AnimationVector1D>,
    flash: Animatable<Float, AnimationVector1D>,
) {
    when (entrance) {
        PrologueEntrance.WAKE -> {
            lids.snapTo(1f)
            awaitFrameMillis(PROLOGUE_WAKE_DARK_MILLIS)
            lids.animateTo(PROLOGUE_WAKE_PEEK_CLOSURE, tween(PROLOGUE_WAKE_PEEK_MILLIS.toInt(), easing = PrologueLidEasing))
            lids.animateTo(PROLOGUE_WAKE_DROOP_CLOSURE, tween(PROLOGUE_WAKE_DROOP_MILLIS.toInt(), easing = PrologueLidEasing))
            lids.animateTo(0f, tween(PROLOGUE_WAKE_OPEN_MILLIS.toInt(), easing = PrologueLidEasing))
        }
        PrologueEntrance.LIGHT -> {
            lids.snapTo(0f)
            flash.snapTo(1f)
            flash.animateTo(0f, tween(PROLOGUE_LIGHT_MILLIS.toInt(), easing = PrologueFlashEasing))
        }
        PrologueEntrance.BLINK -> {
            lids.animateTo(0f, tween(PROLOGUE_BLINK_OPEN_MILLIS.toInt(), easing = PrologueLidEasing))
        }
    }
}

/**
 * 장면 그림(화면을 덮도록 키우고 도트 그대로)과 위 · 아래 그늘. 흐름 · 확대 값은 그리기 단계에서만 읽는다.
 * [moving]이 아니면 가운데(흐름의 중간)에 멈춘 그림을 그린다. 그림이 없으면(읽는 중 · 실패) 검은 바탕에 그늘만.
 */
@Composable
private fun PrologueScenePicture(
    scene: PrologueSceneUi,
    picture: ImageBitmap?,
    kenBurns: Animatable<Float, AnimationVector1D>,
    moving: Boolean,
    modifier: Modifier = Modifier,
) {
    Spacer(
        modifier
            .fillMaxSize()
            .then(
                if (picture != null) {
                    Modifier.semantics {
                        contentDescription = scene.imageDescription
                        role = Role.Image
                    }
                } else {
                    Modifier
                },
            )
            .testTag("prologue_image")
            .drawWithCache {
                val topHeight = size.height * PROLOGUE_TOP_SHADE
                val topShade = Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent),
                    startY = 0f,
                    endY = topHeight,
                )
                val bottomTop = size.height * (1f - PROLOGUE_BOTTOM_SHADE)
                val bottomShade = Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                    startY = bottomTop,
                    endY = size.height,
                )
                onDrawBehind {
                    if (picture != null) {
                        val progress = if (moving) kenBurns.value else 0.5f
                        val pan = scene.panFrom + (scene.panTo - scene.panFrom) * progress
                        val zoom = if (moving) 1f + (PROLOGUE_KEN_BURNS_ZOOM - 1f) * progress else 1f
                        drawPrologueScene(picture, pan, zoom)
                    }
                    drawRect(topShade, size = Size(size.width, topHeight))
                    drawRect(bottomShade, topLeft = Offset(0f, bottomTop), size = Size(size.width, size.height - bottomTop))
                }
            },
    )
}

/** 왼쪽 위 "PROLOGUE n / 5"와 장면 제목. [fade]는 그리기 단계에서만 읽는다. */
@Composable
private fun PrologueChapterLabel(
    number: Int,
    count: Int,
    title: String,
    fade: () -> Float,
    modifier: Modifier = Modifier,
) {
    // 밝은 그림 위에서도 읽히게 옅은 그림자를 둔다.
    val shadowed = LocalTextStyle.current.copy(shadow = PrologueChapterShadow)
    Column(
        modifier
            .graphicsLayer { alpha = fade() }
            .semantics(mergeDescendants = true) { heading() }
            .testTag("prologue_chapter"),
    ) {
        Text(
            text = "PROLOGUE $number / $count",
            color = PrologueMutedText,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.18.em,
            style = shadowed,
        )
        Text(
            text = title,
            color = LifePaperOnDark,
            fontFamily = LifeGameSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            letterSpacing = 0.02.em,
            style = shadowed,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * 아래 대화 상자. [line]이 null이면(전환 중) 빈 상자만 둔다. 대사는 처음부터 다 배치해 두고 아직 치지 않은 글자만 투명하게
 * 그린다(치는 동안 줄이 바뀌거나 상자가 커지지 않는다). TalkBack은 상자 하나로 "말하는 사람: 대사" 전체를 읽고, 두 번 탭하면 다음.
 * [stepButton]이면(움직임 줄이기 · TalkBack) "다음 ▶" 버튼을, [caret]이면 대사 끝 ▼를 둔다.
 */
@Composable
private fun PrologueDialogueBox(
    line: PrologueLine?,
    typed: () -> Int,
    stepButton: Boolean,
    caret: Boolean,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val panel = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                if (line != null) {
                    contentDescription = line.spoken
                    role = Role.Button
                    onClick(label = "다음") {
                        onNext()
                        true
                    }
                }
            }
            .testTag("prologue_dialogue"),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 128.dp)
                .background(PrologueDialogueFill, panel)
                .border(1.dp, LifePaperOnDark.copy(alpha = 0.2f), panel)
                .padding(start = 18.dp, top = 24.dp, end = 18.dp, bottom = if (stepButton) 4.dp else 30.dp),
        ) {
            if (line != null) {
                val narration = line.speaker == null
                Text(
                    text = prologueTypewriterText(line.text, prologueTypedEnd(line.text, typed())),
                    color = if (narration) PrologueMutedText else LifePaperOnDark,
                    fontFamily = LifeGameSerif,
                    fontSize = if (narration) 17.sp else 19.sp,
                    lineHeight = if (narration) 28.sp else 31.sp,
                    modifier = Modifier.fillMaxWidth().testTag("prologue_text"),
                )
                if (stepButton) PrologueNextButton(onNext = onNext, modifier = Modifier.align(Alignment.End))
            }
        }
        val speaker = line?.speaker
        if (speaker != null) {
            // 말하는 사람 이름표: 상자 위 테두리에 반쯤 걸친 금빛 알약.
            Text(
                text = speaker,
                color = LifeGameInk,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp)
                    .prologueStraddleTopEdge()
                    .drawBehind {
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.35f),
                            topLeft = Offset(0f, 2.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                    .background(LifeGameGold, RoundedCornerShape(percent = 50))
                    .padding(horizontal = 13.dp, vertical = 5.dp)
                    .testTag("prologue_speaker"),
            )
        }
        if (line != null && caret) {
            PrologueCaret(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 10.dp))
        }
    }
}

/** 대사가 다 나왔을 때 깜빡이는 금빛 ▼. 읽지 않는다(테스트 표시만 남긴다). */
@Composable
private fun PrologueCaret(modifier: Modifier = Modifier) {
    val phase = rememberInfiniteTransition(label = "prologue_caret").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(PROLOGUE_CARET_BLINK_MILLIS, easing = LinearEasing)),
        label = "prologue_caret_blink",
    )
    Text(
        text = "▼",
        color = LifeGameGold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        modifier = modifier
            .graphicsLayer { alpha = if (phase.value < 0.5f) 1f else 0f }
            .clearAndSetSemantics { testTag = "prologue_caret" },
    )
}

/** 움직임 줄이기 · TalkBack에서 대화 상자 안에 두는 "다음 ▶"(터치 영역 48dp). */
@Composable
private fun PrologueNextButton(onNext: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onNext)
            .semantics { contentDescription = "다음" }
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .padding(horizontal = 12.dp)
            .testTag("prologue_next"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "다음 ▶",
            color = LifeGameGold,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 20.sp,
            maxLines = 1,
        )
    }
}

/** 오른쪽 위 "건너뛰기 ▸▸" 알약. 보이는 알약은 작게, 누르는 자리는 48dp 이상. */
@Composable
private fun PrologueSkipPill(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val pill = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .clip(pill)
            .clickable(role = Role.Button, onClick = onSkip)
            .semantics { contentDescription = "건너뛰기" }
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("prologue_skip"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "건너뛰기 ▸▸",
            color = LifePaperOnDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 18.sp,
            maxLines = 1,
            modifier = Modifier
                .background(LifePaperOnDark.copy(alpha = 0.16f), pill)
                .border(1.dp, LifePaperOnDark.copy(alpha = 0.22f), pill)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** 제 자리에서 제 높이의 반만큼 위로 올려 놓는다(이름표가 상자 위 테두리에 걸친다). 크기는 그대로다. */
private fun Modifier.prologueStraddleTopEdge(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, -placeable.height / 2) }
}

/**
 * [imageWidth] × [imageHeight] 그림이 [viewWidth] × [viewHeight] 화면에 놓이는 자리(확대 전). 화면을 덮도록 키우고
 * (배율 = max(화면 폭 / 그림 폭, 화면 높이 / 그림 높이)), 넘치는 쪽은 [pan](0 = 왼쪽 · 위 끝, 1 = 오른쪽 · 아래 끝, CSS
 * background-position과 같다)에, 다른 쪽은 가운데에 둔다.
 */
internal fun prologueCoverRect(viewWidth: Float, viewHeight: Float, imageWidth: Float, imageHeight: Float, pan: Float): Rect {
    if (viewWidth <= 0f || viewHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) return Rect.Zero
    val scale = max(viewWidth / imageWidth, viewHeight / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    val overflowX = width - viewWidth
    val overflowY = height - viewHeight
    val at = pan.coerceIn(0f, 1f)
    val panX = overflowX >= overflowY
    val left = if (panX) -overflowX * at else -overflowX / 2f
    val top = if (panX) -overflowY / 2f else -overflowY * at
    return Rect(left, top, left + width, top + height)
}

/** 가로 / 세로 비율이 [imageRatio]인 그림을 읽을 크기: 화면을 덮는 크기에 끝 확대(1.06배)까지. 2048px 상한은 읽는 쪽이 둔다. */
internal fun prologueLoadSize(viewWidth: Int, viewHeight: Int, imageRatio: Float): IntSize {
    if (viewWidth <= 0 || viewHeight <= 0 || imageRatio <= 0f) return IntSize.Zero
    val cover = prologueCoverRect(viewWidth.toFloat(), viewHeight.toFloat(), imageRatio, 1f, 0.5f)
    return IntSize(ceil(cover.width * PROLOGUE_KEN_BURNS_ZOOM).toInt(), ceil(cover.height * PROLOGUE_KEN_BURNS_ZOOM).toInt())
}

/** 대사 [text]에서 [typed]글자(코드 포인트)까지의 끝 위치. 이모지처럼 두 칸을 쓰는 글자를 반으로 자르지 않는다. */
internal fun prologueTypedEnd(text: String, typed: Int): Int {
    if (typed <= 0) return 0
    val length = text.codePointCount(0, text.length)
    return if (typed >= length) text.length else text.offsetByCodePoints(0, typed)
}

/** 대사 전체를 두고 [end]부터 끝까지만 투명하게 칠한 글. */
private fun prologueTypewriterText(text: String, end: Int): AnnotatedString =
    if (end >= text.length) {
        AnnotatedString(text)
    } else {
        buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = Color.Transparent), end.coerceAtLeast(0), text.length)
        }
    }

/** 그림을 덮는 자리에 두고 확대 중심(가운데, 위에서 45%)을 기준으로 [zoom]배 키워 도트 그대로 그린다. */
private fun DrawScope.drawPrologueScene(picture: ImageBitmap, pan: Float, zoom: Float) {
    val target = prologueCoverRect(size.width, size.height, picture.width.toFloat(), picture.height.toFloat(), pan)
    if (target.isEmpty) return
    withTransform({
        scale(zoom, zoom, pivot = Offset(size.width * 0.5f, size.height * 0.45f))
        translate(target.left, target.top)
    }) {
        drawImage(
            image = picture,
            dstSize = IntSize(ceil(target.width).toInt(), ceil(target.height).toInt()),
            filterQuality = FilterQuality.None,
        )
    }
}

/** 다 감았을 때의 위 눈꺼풀: 화면 양옆으로 넘치는 판, 아래 가장자리는 가운데가 가장 깊게 둥글다. */
private fun prologueLidPath(size: Size): Path {
    val left = -PROLOGUE_LID_OVERHANG * size.width
    val right = (1f + PROLOGUE_LID_OVERHANG) * size.width
    val depth = PROLOGUE_LID_DEPTH * size.height
    val curve = PROLOGUE_LID_CURVE * depth
    return Path().apply {
        moveTo(left, 0f)
        lineTo(right, 0f)
        lineTo(right, depth - curve)
        arcTo(Rect(left, depth - 2f * curve, right, depth), 0f, 180f, false)
        close()
    }
}

/** 위 · 아래 눈꺼풀을 화면 위 · 아래 끝에서 [closure]만큼 세로로 늘여 그린다. 다 감으면 화면 전체가 어둡다. */
private fun DrawScope.drawPrologueLids(topLid: Path, closure: Float) {
    if (closure <= 0f) return
    if (closure >= 1f) {
        drawRect(Color.Black)
        return
    }
    withTransform({ scale(1f, closure, pivot = Offset.Zero) }) { drawPath(topLid, Color.Black) }
    withTransform({
        translate(0f, size.height)
        scale(1f, -closure, pivot = Offset.Zero)
    }) { drawPath(topLid, Color.Black) }
}

/**
 * 그림 한 장을 자르지 않고 통째로, 도트 그대로(FilterQuality.None) 그린다. 읽는 중이거나 읽지 못하면 아무것도 그리지 않고
 * [onStatus]로 알린다(파일 없음도 실패). 화면 비율용 세로 변형 그림은 쓰지 않는다(ScenePresentation.EMPTY).
 */
@Composable
internal fun WholePixelPicture(
    image: ImageCandidate,
    onStatus: (SceneImageStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentOnStatus by rememberUpdatedState(onStatus)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var bitmap by remember(image) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(image, size) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                PixelAssetLoader.load(context, listOf(image), size.width, size.height, ScenePresentation.EMPTY)
            }.getOrNull()
        }
        bitmap = loaded?.bitmap?.asImageBitmap()
        currentOnStatus(if (loaded != null) SceneImageStatus.READY else SceneImageStatus.FAILED)
    }
    Canvas(modifier.onSizeChanged { size = it }) {
        bitmap?.let { drawWholeImage(it) }
    }
}

/** 그림 비율 그대로 칸 안에 맞춰 가운데 그린다. 칸이 같은 비율이면 칸을 꽉 채운다. */
private fun DrawScope.drawWholeImage(image: ImageBitmap) {
    if (image.width <= 0 || image.height <= 0) return
    val scale = min(size.width / image.width, size.height / image.height)
    val width = (image.width * scale).roundToInt()
    val height = (image.height * scale).roundToInt()
    drawImage(
        image = image,
        dstOffset = IntOffset(((size.width - width) / 2f).roundToInt(), ((size.height - height) / 2f).roundToInt()),
        dstSize = IntSize(width, height),
        filterQuality = FilterQuality.None,
    )
}
