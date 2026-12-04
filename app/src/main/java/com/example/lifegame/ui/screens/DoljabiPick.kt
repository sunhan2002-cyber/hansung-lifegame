package com.example.lifegame.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.lifegame.ui.DecisionChoiceUi
import com.example.lifegame.ui.DecisionUi
import com.example.lifegame.ui.components.InkButton
import com.example.lifegame.ui.components.LifeMutedOnDark
import com.example.lifegame.ui.components.LifePaperOnDark
import com.example.lifegame.ui.components.SceneImageStatus
import com.example.lifegame.ui.components.rememberReduceMotion
import com.example.lifegame.ui.images.ImageCandidate
import com.example.lifegame.ui.images.PixelAssetLoader
import com.example.lifegame.ui.images.ScenePresentation
import com.example.lifegame.ui.theme.LifeGameGold
import com.example.lifegame.ui.theme.LifeGameInk
import com.example.lifegame.ui.theme.LifeGameSerif
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

/** 확인을 누른 뒤에도 이 시간이 지나도록 화면이 그대로면(저장 실패로 선택이 반영되지 않음) 다시 누를 수 있게 한다. */
internal const val DOLJABI_CONFIRM_RETRY_MILLIS = 1_500L

/** 아직 아무것도 고르지 않았을 때 그림 위쪽 가운데에 떠 있는 안내 */
internal const val DOLJABI_PICK_PROMPT = "그림에서 선택하세요!"

/** 돌상 그림을 읽지 못했을 때 그림 카드에 나오는 문구. 그 아래에 물건 목록이 나온다. */
internal const val DOLJABI_PICK_FAILED_TEXT = "그림을 불러오지 못했어요."

/** 돌잡이 문장이 `사회자: "…"`로 시작하면 따옴표 안을 이 사람의 대사로 보여 준다. */
internal const val DOLJABI_HOST_SPEAKER = "사회자"

/** 고른 물건 둘레의 빛이 한 번 차올랐다 가라앉는 시간(시안 pulse 1.4초) */
private const val DOLJABI_GLOW_MILLIS = 1_400

/** 물건 가운데 점에서 물결이 한 번 퍼지는 시간(시안 ping 1.8초) */
private const val DOLJABI_PING_MILLIS = 1_800

/** "그림에서 선택하세요!"가 한 번 내려갔다 올라오는 시간(시안 bob 1.6초) */
private const val DOLJABI_BOB_MILLIS = 1_600

/** 고른 물건 밖의 그림을 덮는 어둠(시안 38%) */
private const val DOLJABI_DIM_ALPHA = 0.38f

/** 고르기 전(비활성) 확인 단추를 어두운 화면에 묻히게 하는 투명도(시안의 어두운 확인) */
private const val DOLJABI_CONFIRM_DISABLED_ALPHA = 0.4f

/** 흐린 배경을 어둡게 덮는 정도. RenderEffect 흐림은 시안의 brightness(.42), 줄여 그린 배경은 55%. */
private const val DOLJABI_BLUR_VEIL = 0.58f
private const val DOLJABI_DOWNSCALE_VEIL = 0.55f

/** 배경은 흐리게 덮을 그림이라 화면 크기를 이 수로 나눈 크기로만 읽는다(읽는 일 · 메모리를 줄인다). */
private const val DOLJABI_BACKDROP_DIVISOR = 6

/** 흐림이 없는 기기(API 31 미만)에서 배경 그림을 줄이는 크기(긴 변, px). 아주 작게 줄였다가 부드럽게 늘리면 흐린 것처럼 보인다. */
private const val DOLJABI_DOWNSCALE_SIDE = 24

/** 그림 위 물건 하나의 터치 자리는 적어도 이만큼(가로 · 세로)이다. */
private val DoljabiMinTouch = 48.dp

/** API 31 이상에서 배경 그림을 흐리는 반경 */
private val DoljabiBackdropBlur = 30.dp

/** "그림에서 선택하세요!"가 내려가는 거리(시안 5px) */
private val DoljabiPromptBob = 5.dp

/** 대화 상자 바탕(프롤로그와 같은 86% 먹색) · 그림 카드 바탕(그림을 읽기 전) */
private val DoljabiDialogueFill = Color(0xDB14110E)
private val DoljabiCardFill = Color(0xFF14110E)

/** 흐린 배경 위 힌트 글자(시안의 muted). 배경이 식탁보처럼 밝은 곳이어도 읽히게 LifeMutedOnDark보다 밝다. */
private val DoljabiHintColor = Color(0xFFCFC5B6)

/** 고른 물건 둘레 빛(시안 rgba(255,240,200)) · 고르기 전 물건 가운데 점(시안 rgba(255,248,230)) */
private val DoljabiGlowColor = Color(0xFFFFF0C8)
private val DoljabiDotColor = Color(0xFFFFF8E6)

/** 흐린 배경 위에 바로 놓이는 글자의 그림자 */
private val DoljabiTextShadow = Shadow(color = Color.Black.copy(alpha = 0.6f), offset = Offset(0f, 1f), blurRadius = 6f)

/**
 * 돌상 위 물건 하나: 선택지 ID, 짧은 이름, 그림에서 잰 물건 자리.
 * [rect]는 4:3 그림 전체를 0..1로 본 비율이다(왼쪽 위 0, 오른쪽 아래 1: left = x0, top = y0, right = x1, bottom = y1).
 */
data class DoljabiSpot(val choiceId: String, val label: String, val rect: Rect)

/**
 * 돌잡이 그림: 아직 아무 물건도 잡지 않은 일곱 물건 돌상(2026-12-03 Figma 생성, 1280×960 = 4:3).
 * [DoljabiSpots]는 이 그림에서 천과 다른 색 픽셀을 묶어 잰 값이다.
 */
internal val DoljabiTableArt: ImageCandidate = ImageCandidate(
    imageId = "img_infant_doljabi_table_001",
    path = "followup_20261203/img_infant_doljabi_table_001.png",
    usage = "scene",
)

/**
 * [DoljabiTableArt] 위 물건 자리(그림에 놓인 차례: 윗줄 A · B · C, 아랫줄 D · E · F · G).
 * 선택지 ID가 같은 선택지가 결정에 있을 때만 그림에 자리가 생긴다.
 */
internal val DoljabiSpots: List<DoljabiSpot> = listOf(
    DoljabiSpot("A", "피아노 장난감", Rect(0.125f, 0.512f, 0.314f, 0.683f)),
    DoljabiSpot("B", "판사봉", Rect(0.370f, 0.518f, 0.557f, 0.650f)),
    DoljabiSpot("C", "5만 원권", Rect(0.609f, 0.556f, 0.791f, 0.634f)),
    DoljabiSpot("D", "실", Rect(0.101f, 0.725f, 0.238f, 0.806f)),
    DoljabiSpot("E", "연필", Rect(0.298f, 0.700f, 0.480f, 0.808f)),
    DoljabiSpot("F", "마이크", Rect(0.509f, 0.698f, 0.663f, 0.813f)),
    DoljabiSpot("G", "청진기", Rect(0.714f, 0.655f, 0.900f, 0.837f)),
)

/**
 * 그림 위 물건 자리 계산. 터치 자리는 물건 자리를 가운데 기준으로 가로 · 세로 각각 최소 터치 크기까지 넓히고,
 * 그림 밖으로 나가면 안쪽으로 민다. 터치 자리가 겹치는 곳은 물건 중심이 더 가까운 쪽이다.
 */
internal object DoljabiTable {
    /** 그림 크기([widthPx] × [heightPx]) 위 물건 자리(px) */
    fun objectRect(spot: DoljabiSpot, widthPx: Float, heightPx: Float): Rect {
        val unit = spot.rect
        return Rect(unit.left * widthPx, unit.top * heightPx, unit.right * widthPx, unit.bottom * heightPx)
    }

    /** 물건 자리를 가운데 기준으로 가로 · 세로 각각 [minTouchPx] 이상이 되게 넓힌 터치 자리. 그림 안에 둔다. */
    fun touchRect(spot: DoljabiSpot, widthPx: Float, heightPx: Float, minTouchPx: Float): Rect {
        val target = objectRect(spot, widthPx, heightPx)
        val width = max(target.width, minTouchPx).coerceAtMost(widthPx)
        val height = max(target.height, minTouchPx).coerceAtMost(heightPx)
        val left = (target.center.x - width / 2f).coerceIn(0f, widthPx - width)
        val top = (target.center.y - height / 2f).coerceIn(0f, heightPx - height)
        return Rect(left, top, left + width, top + height)
    }

    /** ([x], [y])를 터치 자리에 품은 [spots] 가운데 물건 중심이 가장 가까운 것의 선택지 ID. 어느 자리에도 없으면 null. */
    fun hit(spots: List<DoljabiSpot>, x: Float, y: Float, widthPx: Float, heightPx: Float, minTouchPx: Float): String? {
        if (widthPx <= 0f || heightPx <= 0f) return null
        val point = Offset(x, y)
        return spots
            .filter { touchRect(it, widthPx, heightPx, minTouchPx).contains(point) }
            .minByOrNull { (objectRect(it, widthPx, heightPx).center - point).getDistanceSquared() }
            ?.choiceId
    }
}

/** 그림에 자리가 생긴 물건 하나와 그 선택지. */
internal data class DoljabiItem(val spot: DoljabiSpot, val choice: DecisionChoiceUi) {
    val id: String get() = spot.choiceId
    val available: Boolean get() = choice.available
    val lockText: String get() = choice.lockReason ?: "현재 선택할 수 없어요"

    /** 그림 위 투명 자리를 TalkBack이 읽는 이름: "판사봉. 판사봉을 잡는다"(고를 수 없으면 이유를 덧붙인다). */
    val description: String get() = "${spot.label}. ${choice.label}" + if (available) "" else ". $lockText"
}

/** 결정에 있는 선택지만 그림에 놓인 차례대로 물건과 짝짓는다. 선택지에 없는 물건은 그림에 자리를 두지 않는다. */
internal fun doljabiItems(choices: List<DecisionChoiceUi>, spots: List<DoljabiSpot> = DoljabiSpots): List<DoljabiItem> =
    spots.mapNotNull { spot -> choices.firstOrNull { it.choiceId == spot.choiceId }?.let { DoljabiItem(spot, it) } }

/** 대화 상자 한 줄. [speaker]가 없으면 이름표 없이 글만 보여 준다. */
internal data class DoljabiHostLine(val speaker: String?, val text: String)

/**
 * 돌잡이 문장이 `사회자: "`로 시작하면 따옴표 안 대사만 사회자의 말로 쓰고(예: 자~ 지민 아기, 무엇을 잡을까요~?),
 * 아니면(닫는 따옴표가 없거나 대사가 비어도) 문장 전체를 이름표 없이 쓴다.
 */
internal fun doljabiHostLine(decisionText: String): DoljabiHostLine {
    val opening = "$DOLJABI_HOST_SPEAKER: \""
    if (decisionText.startsWith(opening)) {
        val closing = decisionText.indexOf('"', opening.length)
        val quoted = if (closing >= 0) decisionText.substring(opening.length, closing).trim() else ""
        if (quoted.isNotEmpty()) return DoljabiHostLine(DOLJABI_HOST_SPEAKER, quoted)
    }
    return DoljabiHostLine(null, decisionText)
}

/**
 * 돌잡이 고르기(2026-12-03, 그림에서만 고른다). 프롤로그를 끝내거나 건너뛰면 흐린 돌상 그림을 배경으로 돌상 그림 카드,
 * 사회자의 말, 고른 선택지, 확인이 나온다. 그림에서 물건을 누르면 그 물건이 강조되고(나머지는 어둡게, 물건 둘레에 테두리),
 * "확인"을 누르면 그 선택지를 한 번만 보낸다. 결과는 결정 화면이 이어서 보여 준다.
 * - 물건 단추(칩)는 없다. 고르기 전에는 그림 위에 "그림에서 선택하세요!"가 떠 있고, 고를 수 있는 물건 가운데마다 점이 깜빡인다.
 * - TalkBack은 그림 위 물건마다 놓인 투명한 라디오 버튼으로 고른다. 그림을 읽지 못했을 때만 그림 카드에 물건 목록이 나온다.
 * - 처음에는 아무것도 고르지 않은 상태다. 고른 것은 화면이 다시 만들어져도 남는다.
 * - 뒤로가기는 따로 막지 않는다(결정 화면처럼 홈으로 나가고, 이어하면 다시 이 화면).
 */
@Composable
fun DoljabiPickScreen(
    decision: DecisionUi,
    runKey: String,
    onConfirm: (choiceId: String) -> Unit,
    onImageShown: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = remember(decision.choices) { doljabiItems(decision.choices) }
    val hostLine = remember(decision.text) { doljabiHostLine(decision.text) }
    var selected by rememberSaveable(runKey) { mutableStateOf<String?>(null) }
    val chosen = items.firstOrNull { it.id == selected && it.available }
    var submitting by remember { mutableStateOf(false) }
    var picture by remember { mutableStateOf(SceneImageStatus.LOADING) }
    var imageReported by rememberSaveable(runKey) { mutableStateOf(false) }
    val currentConfirm by rememberUpdatedState(onConfirm)
    val currentImageShown by rememberUpdatedState(onImageShown)
    val select: (String) -> Unit = { id ->
        if (!submitting && items.any { it.id == id && it.available }) selected = id
    }
    // 연타해도 선택은 한 번만 보낸다.
    val confirm: () -> Unit = {
        val id = selected
        if (!submitting && id != null && items.any { it.id == id && it.available }) {
            submitting = true
            currentConfirm(id)
        }
    }
    LaunchedEffect(submitting) {
        if (!submitting) return@LaunchedEffect
        delay(DOLJABI_CONFIRM_RETRY_MILLIS)
        submitting = false
    }
    LaunchedEffect(picture) {
        if (picture == SceneImageStatus.READY && !imageReported) {
            imageReported = true
            currentImageShown(DOLJABI_EVENT_ID)
        }
    }
    val canConfirm = chosen != null && !submitting

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            // 화면에 제목 글자는 없지만 TalkBack에는 "돌잡이" 화면으로 알린다.
            .semantics { paneTitle = decision.title }
            .testTag("doljabi_pick"),
    ) {
        DoljabiBackdrop(image = DoljabiTableArt, modifier = Modifier.matchParentSize())
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, top = 22.dp, end = 14.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DoljabiPictureCard(
                items = items,
                selectedId = chosen?.id,
                status = picture,
                onStatus = { picture = it },
                onSelect = select,
            )
            DoljabiHostDialogue(line = hostLine)
            DoljabiSelectedLabel(chosen = chosen)
            // 내용이 짧으면 확인을 화면 맨 아래로 민다. 글씨가 커서 넘치면 0이 되고 화면이 스크롤된다.
            Spacer(Modifier.weight(1f))
            InkButton(
                text = "확인",
                onClick = confirm,
                enabled = canConfirm,
                highlight = chosen != null,
                containerColor = LifeGameGold,
                contentColor = LifeGameInk,
                modifier = Modifier
                    .alpha(if (canConfirm) 1f else DOLJABI_CONFIRM_DISABLED_ALPHA)
                    .testTag("doljabi_confirm"),
            )
        }
    }
}

/**
 * 화면 전체를 덮는(cover) 흐리고 어두운 돌상 그림. Android 12(API 31)부터는 RenderEffect 흐림(Modifier.blur)을 쓰고,
 * 그 전에는 흐림이 없으므로 그림을 아주 작게 줄였다가 부드럽게(bilinear) 늘려 그린다. 그림을 읽지 못하면 검은 바탕 그대로다.
 */
@Composable
private fun DoljabiBackdrop(image: ImageCandidate, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val renderBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var size by remember { mutableStateOf(IntSize.Zero) }
    var bitmap by remember(image) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(image, size) {
        val target = size
        if (target.width <= 0 || target.height <= 0) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching { loadDoljabiBackdrop(context, image, target, shrink = !renderBlur) }.getOrNull()
        }
        if (loaded != null) bitmap = loaded
    }
    Box(modifier.clipToBounds().onSizeChanged { size = it }) {
        bitmap?.let { backdrop ->
            Canvas(
                Modifier
                    .fillMaxSize()
                    .then(if (renderBlur) Modifier.blur(DoljabiBackdropBlur, BlurredEdgeTreatment.Rectangle) else Modifier),
            ) { drawDoljabiCover(backdrop) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (renderBlur) DOLJABI_BLUR_VEIL else DOLJABI_DOWNSCALE_VEIL)),
        )
    }
}

/** 배경 그림을 화면의 1/[DOLJABI_BACKDROP_DIVISOR] 크기로 읽는다. [shrink]면 긴 변이 [DOLJABI_DOWNSCALE_SIDE]px 이하가 되게 더 줄인다. */
private fun loadDoljabiBackdrop(context: Context, image: ImageCandidate, size: IntSize, shrink: Boolean): ImageBitmap? {
    val loaded = PixelAssetLoader.load(
        context,
        listOf(image),
        (size.width / DOLJABI_BACKDROP_DIVISOR).coerceAtLeast(1),
        (size.height / DOLJABI_BACKDROP_DIVISOR).coerceAtLeast(1),
        ScenePresentation.EMPTY,
    ) ?: return null
    val bitmap = if (shrink) shrinkDoljabiBackdrop(loaded.bitmap, DOLJABI_DOWNSCALE_SIDE) else loaded.bitmap
    return bitmap.asImageBitmap()
}

/**
 * 긴 변이 [maxSide]px 이하가 될 때까지 반씩 줄인다. 한 번에 크게 줄이면 띄엄띄엄 몇 픽셀만 남아 지글거리고, 반씩 줄여야
 * 이웃 픽셀이 고르게 섞인다. [source]는 그림 읽기 캐시의 것이라 건드리지 않고, 중간에 만든 것만 정리한다.
 */
private fun shrinkDoljabiBackdrop(source: Bitmap, maxSide: Int): Bitmap {
    var current = source
    while (max(current.width, current.height) > maxSide && current.width >= 2 && current.height >= 2) {
        val next = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
        if (current !== source) current.recycle()
        current = next
    }
    return current
}

/** 칸을 빈틈없이 덮도록(cover) 그림을 키워 가운데 그린다. 넘치는 쪽은 칸 밖이라 잘린다. 부드럽게(bilinear) 늘린다. */
private fun DrawScope.drawDoljabiCover(image: ImageBitmap) {
    if (image.width <= 0 || image.height <= 0 || size.width <= 0f || size.height <= 0f) return
    val scale = max(size.width / image.width, size.height / image.height)
    val width = (image.width * scale).roundToInt()
    val height = (image.height * scale).roundToInt()
    drawImage(
        image = image,
        dstOffset = IntOffset(((size.width - width) / 2f).roundToInt(), ((size.height - height) / 2f).roundToInt()),
        dstSize = IntSize(width, height),
        filterQuality = FilterQuality.Low,
    )
}

/** 돌상 그림 카드(4:3 전체, 자르지 않음). 그림을 읽지 못하면 카드 안에 안내와 물건 목록을 대신 둔다(그때만 있는 목록). */
@Composable
private fun DoljabiPictureCard(
    items: List<DoljabiItem>,
    selectedId: String?,
    status: SceneImageStatus,
    onStatus: (SceneImageStatus) -> Unit,
    onSelect: (String) -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(elevation = 14.dp, shape = shape, clip = true)
            .background(DoljabiCardFill)
            .testTag("doljabi_pick_image"),
    ) {
        if (status == SceneImageStatus.FAILED) {
            DoljabiFallbackList(items = items, selectedId = selectedId, onSelect = onSelect)
        } else {
            // 오른쪽에서 왼쪽으로 쓰는 언어에서도 그림과 물건 자리가 뒤집히지 않게 한다.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                DoljabiPicture(
                    items = items,
                    selectedId = selectedId,
                    ready = status == SceneImageStatus.READY,
                    onStatus = onStatus,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
                )
            }
        }
    }
}

/**
 * 그림과 물건 자리. 터치는 그림 하나가 받아 [DoljabiTable.hit]으로 물건을 정한다. 물건마다 놓인 투명 상자는
 * 의미(라디오 버튼 · 선택됨 · 이름)만 갖고 터치를 가로채지 않는다. 고르기 전에는 물건 가운데 점과 안내를,
 * 고른 뒤에는 고른 물건의 강조를 그린다. 되풀이 움직임은 움직임 줄이기이거나 화면이 멈춘 동안 멈춘다.
 */
@Composable
private fun DoljabiPicture(
    items: List<DoljabiItem>,
    selectedId: String?,
    ready: Boolean,
    onStatus: (SceneImageStatus) -> Unit,
    onSelect: (String) -> Unit,
    modifier: Modifier,
) {
    val spots = remember(items) { items.map { it.spot } }
    val dots = remember(items) { items.filter { it.available }.map { it.spot } }
    val focus = items.firstOrNull { it.id == selectedId }?.spot
    val currentReady by rememberUpdatedState(ready)
    val currentSpots by rememberUpdatedState(spots)
    val currentSelect by rememberUpdatedState(onSelect)
    val reduceMotion = rememberReduceMotion()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val loops = ready && !reduceMotion && lifecycleState == Lifecycle.State.RESUMED
    val glow = rememberDoljabiLoop(loops && focus != null, DOLJABI_GLOW_MILLIS, "doljabi_pick_glow")
    val ping = rememberDoljabiLoop(loops && focus == null, DOLJABI_PING_MILLIS, "doljabi_pick_ping")
    val bob = rememberDoljabiLoop(loops && focus == null, DOLJABI_BOB_MILLIS, "doljabi_pick_bob")
    val density = LocalDensity.current
    BoxWithConstraints(
        modifier.pointerInput(Unit) {
            detectTapGestures { at ->
                if (!currentReady) return@detectTapGestures
                DoljabiTable.hit(currentSpots, at.x, at.y, size.width.toFloat(), size.height.toFloat(), DoljabiMinTouch.toPx())
                    ?.let { currentSelect(it) }
            }
        },
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val minTouch = with(density) { DoljabiMinTouch.toPx() }
        WholePixelPicture(
            image = DoljabiTableArt,
            onStatus = onStatus,
            modifier = Modifier
                .fillMaxSize()
                .then(if (ready) Modifier.semantics { contentDescription = DOLJABI_IMAGE_DESCRIPTION } else Modifier),
        )
        if (ready) {
            // 위상 값은 그리기 단계에서만 읽는다(매 프레임 다시 구성하지 않는다).
            Canvas(Modifier.fillMaxSize()) {
                if (focus != null) drawDoljabiHighlight(focus, glow?.value) else drawDoljabiDots(dots, ping?.value)
            }
            items.forEach { item ->
                val touch = DoljabiTable.touchRect(item.spot, width, height, minTouch)
                Box(
                    Modifier
                        .absoluteOffset { IntOffset(touch.left.roundToInt(), touch.top.roundToInt()) }
                        .size(with(density) { touch.width.toDp() }, with(density) { touch.height.toDp() })
                        .semantics(mergeDescendants = true) {
                            role = Role.RadioButton
                            selected = item.id == selectedId
                            contentDescription = item.description
                            if (!item.available) disabled()
                            onClick {
                                currentSelect(item.id)
                                true
                            }
                        }
                        .testTag("doljabi_item_${item.id}"),
                )
            }
            if (focus == null) {
                DoljabiPickPrompt(
                    bob = bob,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = 12.dp, top = 10.dp, end = 12.dp),
                )
            }
        }
    }
}

/** 0..1을 [periodMillis]마다 처음부터 되풀이하는 위상. [active]가 아니면 null(멈춘 그림). */
@Composable
private fun rememberDoljabiLoop(active: Boolean, periodMillis: Int, label: String): State<Float>? {
    if (!active) return null
    return rememberInfiniteTransition(label = label).animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodMillis, easing = LinearEasing), RepeatMode.Restart),
        label = label,
    )
}

/** 위상 0..1 한 바퀴 동안 0 → 1 → 0으로 부드럽게 오가는 값(시안의 ease-in-out 왕복) */
private fun doljabiWave(phase: Float): Float = 0.5f - 0.5f * cos(2f * PI.toFloat() * phase)

/** 빠르게 퍼졌다가 천천히 멎는 0..1(시안의 ease-out) */
private fun doljabiEaseOut(progress: Float): Float {
    val rest = 1f - progress.coerceIn(0f, 1f)
    return 1f - rest * rest * rest
}

/**
 * 고른 물건만 밝게 두고 나머지 그림을 38% 어둡게 덮은 뒤, 물건 둘레에 밝은 안선(3dp)과 어두운 바깥선(4dp)을 두른다
 * (밝은 식탁보 위에서도, 어두운 바닥 위에서도 보인다). [glowPhase]가 있으면 테두리 밖으로 따뜻한 빛이 천천히 차올랐다
 * 가라앉는다(시안의 pulse).
 */
private fun DrawScope.drawDoljabiHighlight(spot: DoljabiSpot, glowPhase: Float?) {
    val target = DoljabiTable.objectRect(spot, size.width, size.height)
    val corner = 8.dp.toPx()
    val light = 3.dp.toPx()
    val dark = 4.dp.toPx()
    val ring = light + dark
    val veil = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(Offset.Zero, size))
        addRoundRect(RoundRect(target.inflate(ring), CornerRadius(corner + ring)))
    }
    drawPath(veil, Color.Black.copy(alpha = DOLJABI_DIM_ALPHA))
    if (glowPhase != null) {
        val strength = doljabiWave(glowPhase)
        val band = 3.dp.toPx()
        val bands = 6
        for (step in 0 until bands) {
            val reach = ring + band * (step + 0.5f)
            val fade = 1f - (step + 0.5f) / bands
            val halo = target.inflate(reach)
            drawRoundRect(
                color = DoljabiGlowColor.copy(alpha = 0.45f * strength * fade * fade),
                topLeft = halo.topLeft,
                size = halo.size,
                cornerRadius = CornerRadius(corner + reach),
                style = Stroke(band),
            )
        }
    }
    val outer = target.inflate(light + dark / 2f)
    drawRoundRect(
        color = LifeGameInk,
        topLeft = outer.topLeft,
        size = outer.size,
        cornerRadius = CornerRadius(corner + light + dark / 2f),
        style = Stroke(dark),
    )
    val inner = target.inflate(light / 2f)
    drawRoundRect(
        color = Color.White,
        topLeft = inner.topLeft,
        size = inner.size,
        cornerRadius = CornerRadius(corner + light / 2f),
        style = Stroke(light),
    )
}

/** 고르기 전 물건 가운데마다 작은 점을 찍는다. [pingPhase]가 있으면 점에서 물결이 퍼진다(시안의 ping). */
private fun DrawScope.drawDoljabiDots(spots: List<DoljabiSpot>, pingPhase: Float?) {
    val dot = 5.dp.toPx()
    val reach = 16.dp.toPx()
    val rim = 1.dp.toPx()
    val spread = pingPhase?.let { doljabiEaseOut(it) }
    spots.forEach { spot ->
        val center = DoljabiTable.objectRect(spot, size.width, size.height).center
        if (spread != null) {
            drawCircle(DoljabiDotColor.copy(alpha = 0.75f * (1f - spread)), radius = dot + reach * spread, center = center)
        }
        drawCircle(Color.Black.copy(alpha = 0.3f), radius = dot + rim, center = center)
        drawCircle(DoljabiDotColor.copy(alpha = 0.95f), radius = dot, center = center)
    }
}

/** 고르기 전 그림 위쪽 가운데에 떠서 천천히 오르내리는 금빛 안내(아래를 가리키는 꼬리). 움직임 줄이기면 멈춰 있다. */
@Composable
private fun DoljabiPickPrompt(bob: State<Float>?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .graphicsLayer {
                val phase = bob?.value
                translationY = if (phase == null) 0f else DoljabiPromptBob.toPx() * doljabiWave(phase)
            }
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .testTag("doljabi_pick_prompt"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = DOLJABI_PICK_PROMPT,
            color = LifeGameInk,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .shadow(elevation = 6.dp, shape = shape)
                .background(LifeGameGold, shape)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        )
        // 아래를 가리키는 꼬리(시안: 폭 14 · 높이 7 삼각형)
        Canvas(Modifier.size(width = 14.dp, height = 7.dp)) {
            val tail = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(tail, LifeGameGold)
        }
    }
}

/** 프롤로그와 같은 대화 상자. 말하는 사람이 있으면 왼쪽 위 테두리에 걸친 금빛 이름표를 단다. */
@Composable
private fun DoljabiHostDialogue(line: DoljabiHostLine) {
    val shape = RoundedCornerShape(16.dp)
    val speaker = line.speaker
    Box(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = if (speaker != null) "$speaker: ${line.text}" else line.text
            }
            .testTag("doljabi_host_line"),
    ) {
        Text(
            text = line.text,
            color = if (speaker != null) LifePaperOnDark else LifeMutedOnDark,
            fontFamily = LifeGameSerif,
            fontSize = if (speaker != null) 19.sp else 17.sp,
            lineHeight = if (speaker != null) 31.sp else 28.sp,
            modifier = Modifier
                .fillMaxWidth()
                .background(DoljabiDialogueFill, shape)
                .border(1.dp, LifePaperOnDark.copy(alpha = 0.2f), shape)
                .padding(start = 16.dp, top = if (speaker != null) 22.dp else 14.dp, end = 16.dp, bottom = 14.dp),
        )
        if (speaker != null) {
            Text(
                text = speaker,
                color = LifeGameInk,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .offset(x = 16.dp, y = (-15).dp)
                    .drawBehind {
                        // 시안의 그림자: 아래로 2px 밀린 어두운 이름표
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.35f),
                            topLeft = Offset(0f, 2.dp.toPx()),
                            size = size,
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                    .background(LifeGameGold, CircleShape)
                    .padding(horizontal = 13.dp, vertical = 5.dp),
            )
        }
    }
}

/**
 * 고른 선택지 문장과 힌트(가운데). 자리는 늘 있어 고르면 글이 바뀌고 TalkBack이 읽어 준다(liveRegion).
 * 고르기 전에는 비어 있고, 비어 있는 동안은 묶지 않아 TalkBack이 빈 칸에 멈추지 않는다.
 */
@Composable
private fun DoljabiSelectedLabel(chosen: DoljabiItem?) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .semantics(mergeDescendants = chosen != null) { liveRegion = LiveRegionMode.Polite }
            .testTag("doljabi_selected_label"),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (chosen != null) {
            val shadowed = LocalTextStyle.current.copy(shadow = DoljabiTextShadow)
            Text(
                text = chosen.choice.label,
                color = LifePaperOnDark,
                fontFamily = LifeGameSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center,
                style = shadowed,
            )
            if (chosen.choice.hint.isNotBlank()) {
                Text(
                    text = chosen.choice.hint,
                    color = DoljabiHintColor,
                    fontFamily = LifeGameSerif,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    style = shadowed,
                )
            }
        }
    }
}

/** 그림을 읽지 못했을 때만 그림 카드 안에 두는 안내와 물건 목록(라디오 버튼). 고를 수 없는 물건은 이유를 보여 준다. */
@Composable
private fun DoljabiFallbackList(items: List<DoljabiItem>, selectedId: String?, onSelect: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .padding(16.dp)
            .testTag("doljabi_pick_fallback"),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = DOLJABI_PICK_FAILED_TEXT,
            color = LifePaperOnDark,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item -> DoljabiFallbackRow(item = item, chosen = item.id == selectedId, onSelect = onSelect) }
        }
    }
}

@Composable
private fun DoljabiFallbackRow(item: DoljabiItem, chosen: Boolean, onSelect: (String) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val ink = when {
        chosen -> LifeGameInk
        item.available -> LifePaperOnDark
        else -> LifeMutedOnDark
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (chosen) LifePaperOnDark else Color.Transparent)
            .border(1.dp, if (chosen) LifePaperOnDark else ink.copy(alpha = 0.5f), shape)
            .selectable(
                selected = chosen,
                enabled = item.available,
                role = Role.RadioButton,
                onClick = { onSelect(item.id) },
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("doljabi_fallback_${item.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val stroke = 2.dp.toPx()
            drawCircle(ink, radius = (size.minDimension - stroke) / 2f, style = Stroke(stroke))
            if (chosen) drawCircle(ink, radius = size.minDimension / 4f)
        }
        Column(Modifier.weight(1f)) {
            Text(text = item.spot.label, color = ink, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
            if (!item.available) {
                Text(text = item.lockText, color = LifeMutedOnDark, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }
    }
}
