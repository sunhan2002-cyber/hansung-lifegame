package com.example.lifegame.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.unit.Dp
import com.example.lifegame.ui.avatar.PlayerAvatar
import com.example.lifegame.ui.avatar.PlayerPortrait
import com.example.lifegame.ui.components.PeriodTrack
import com.example.lifegame.ui.components.PlayTopBar
import com.example.lifegame.ui.components.SceneBackdrop
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.lifegame.ui.LogKind
import com.example.lifegame.ui.LogLineUi
import com.example.lifegame.ui.PLAY_SPEEDS
import com.example.lifegame.ui.PeriodPlayUiState
import com.example.lifegame.ui.YEAR_MILLIS_AT_1X
import com.example.lifegame.ui.automaticEventHoldMillis
import com.example.lifegame.ui.components.LifeFactsSheet
import com.example.lifegame.ui.components.NOISE_ADVANCE_MILLIS
import com.example.lifegame.ui.components.normalAdvance
import com.example.lifegame.ui.components.rememberReduceMotion
import com.example.lifegame.ui.theme.LifeGameCard
import com.example.lifegame.ui.theme.LifeGameInk
import com.example.lifegame.ui.theme.LifeGameInkSecondary
import com.example.lifegame.ui.theme.LifeGameInkTertiary
import com.example.lifegame.ui.theme.LifeGamePaper
import com.example.lifegame.ui.theme.LifeGameRule
import com.example.lifegame.ui.theme.LifeGameSerif
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 시안 8-2 자동 진행. 결정할 일이 없는 해는 저절로 넘어간다 (R-20).
 * 필름 안에는 지금 초점을 하는 내 모습(3인칭 도트), 아래에는 한 해 한 줄 기록이 쌓인다.
 * 해가 바뀔 때마다 필름이 지지직거리며 한 칸 넘어간다 (R-23).
 */
@Composable
fun AutoProgressScreen(
    state: PeriodPlayUiState,
    onAdvanceYear: () -> Unit,
    onTogglePlaying: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onSkipToDecision: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var detailsOpen by remember { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    val advance by rememberUpdatedState(onAdvanceYear)
    val togglePlaying by rememberUpdatedState(onTogglePlaying)
    val contentScroll = rememberScrollState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val reading = detailsOpen || contentScroll.isScrollInProgress

    // Reading a long card or opening details pauses playback until the player resumes it.
    // The presentation never advances years or re-applies an automatic event on resume.
    LaunchedEffect(reading, state.autoPlaying) {
        if (reading && state.autoPlaying) togglePlaying()
    }

    val yearProgress = remember { Animatable(0f) }

    // 자동 진행 타이머. 해가 바뀌거나 배속 · 일시정지가 바뀌면 다시 센다. 자동 사건 카드는 읽을 시간만큼 더 둔다.
    val stepMillis = state.automaticEvent?.let(::automaticEventHoldMillis) ?: YEAR_MILLIS_AT_1X
    LaunchedEffect(state.yearKey, state.autoPlaying, state.speed, reading, lifecycleState) {
        yearProgress.snapTo(0f)
        if (!state.autoPlaying || reading || lifecycleState != Lifecycle.State.RESUMED) return@LaunchedEffect
        yearProgress.animateTo(1f, tween((stepMillis / state.speed).toInt(), easing = LinearEasing))
        advance()
    }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(LifeGamePaper),
    ) {
        val fontScale = LocalDensity.current.fontScale
        Column(Modifier.fillMaxSize()) {
            PlayTopBar(
                health = state.stats.health,
                onOpenDetails = { detailsOpen = true },
                onDark = false,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
                avatar = { avatarModifier -> PlayerPortrait(state.avatar, avatarModifier) },
            )
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            ) {
                // 장면은 4:3. 작은 화면 · 큰 글꼴에서는 최신 기록 두 줄(이름 줄 · 진행 막대 포함) 자리를 먼저 남기고
                // 남은 높이만 무대에 준다. 기록을 보려고 스크롤하지 않게 한다 (2026-11-06 요구 4).
                // 2026-11-09: 실기기 360×640dp · 글꼴 130%(상태 표시줄 · 내비게이션 바 포함)에서 무대가 최소 88dp에 걸려
                // 최신 기록 둘째 줄이 시기 막대에 가렸다. 무대는 56dp까지 줄이고, 그보다 작아야 하면 접는다(얼굴은 위 초상).
                val logReserve = 150.dp + 67.dp * fontScale
                val stageHeight = min((maxWidth - 32.dp) * 0.75f, maxHeight - logReserve)
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(contentScroll)
                        .testTag("auto_progress_content"),
                ) {
                    // 방금 지나간 자동 사건은 카드로 맨 위에 먼저 보여 주고(작은 화면 · 큰 글자에서도 스크롤 없이 시작이 보이게),
                    // 같은 문장은 아래 기록에서 한 번 뺀다.
                    val autoEvent = state.automaticEvent
                    autoEvent?.let { AutomaticEventCard(it) }
                    CharacterStage(state, height = stageHeight, onOpenDetails = { detailsOpen = true })
                    YearTimer(progress = { yearProgress.value }, playing = state.autoPlaying)
                    // 최신 기록이 맨 위. 방금 고른 선택 결과를 스크롤 없이 바로 본다 (2026-11-05 피드백 4번).
                    val recent = state.log.asReversed()
                        .let { lines -> if (autoEvent != null && lines.firstOrNull()?.text == autoEvent.text) lines.drop(1) else lines }
                        .take(if (autoEvent != null) YEAR_LOG_LINES - 2 else YEAR_LOG_LINES)
                    YearLog(lines = recent, currentPeriodName = state.periodName)
                }
            }
            PeriodTrack(marks = state.periodMarks, yearLabel = null)
            PlaybackBar(
                playing = state.autoPlaying,
                speed = state.speed,
                onTogglePlaying = onTogglePlaying,
                onSpeedChange = onSpeedChange,
                onSkipToDecision = onSkipToDecision,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                ),
            )
        }
    }

    if (detailsOpen) {
        LifeFactsSheet(
            facts = state.facts,
            stats = state.stats,
            onDismiss = { detailsOpen = false },
            place = state.place,
            focus = state.focus,
            showFocus = true,
            npcsMetAgain = state.npcsMetAgain,
        )
    }
}

/** 이보다 낮으면 무대(장면 · 전신)를 접는다. 얼굴은 위쪽 초상에 남는다. */
private val STAGE_MIN_HEIGHT = 56.dp

/**
 * 사건이 없을 때 계속 보이는 3인칭 무대. 배경(지금 초점의 장면)과 캐릭터를 따로 겹친다.
 * 배경 후보에서 사람이 그려진 시기 초상은 빼서 캐릭터가 두 번 보이지 않게 한다.
 */
@Composable
private fun CharacterStage(state: PeriodPlayUiState, height: Dp, onOpenDetails: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (height >= STAGE_MIN_HEIGHT) Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onOpenDetails)
                .semantics(mergeDescendants = true) { contentDescription = "${state.periodName} 플레이어 모습, 능력치와 이번 시기 초점 보기" }
                .testTag("character_stage"),
            contentAlignment = Alignment.BottomCenter,
        ) {
            SceneBackdrop(
                candidates = state.sceneImages.filter { it.usage != "character" },
                modifier = Modifier.fillMaxSize(),
            )
            PlayerAvatar(
                look = state.avatar,
                modifier = Modifier
                    .padding(bottom = height * 0.05f)
                    .height(height * 0.82f)
                    .aspectRatio(0.62f),
            )
        }
        // 2026-11-20: "영아기 · 다음 사건을 기다리는 중"은 지웠다. 시기는 아래 생애 시기 바가 보여 준다.
        Text(
            state.playerName,
            color = LifeGameInk,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.testTag("stage_player_name"),
        )
    }
}

/**
 * 다음 진행까지 남은 시간을 가는 선 하나로만 보여 준다. 2026-11-20: 옆의 "다음 해까지" · "멈춤" 글자는 지웠다
 * (멈춤 상태는 아래 재생 버튼이 보여 준다).
 */
@Composable
private fun YearTimer(progress: () -> Float, playing: Boolean) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 4.dp)
            .height(2.dp)
            .testTag("year_timer"),
    ) {
        drawRect(LifeGameRule)
        drawRect(if (playing) LifeGameInk else LifeGameInkTertiary, size = Size(size.width * progress(), size.height))
    }
}

private const val YEAR_LOG_LINES = 5

/**
 * 최신순. 맨 위가 지금이고 아래로 갈수록 지난 기록이라 흐려진다.
 * 2026-11-20: 줄마다 붙던 "영아기 · 1번째 해"를 해가 바뀌는 첫 줄에만 붙인다. 지금 시기의 해는 "2번째 해"처럼 시기 이름을 뺀다.
 */
@Composable
private fun YearLog(lines: List<LogLineUi>, currentPeriodName: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)
            .testTag("year_log"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        lines.forEachIndexed { index, line ->
            val isNow = index == 0
            val fade = when (index) {
                0 -> 1f
                1 -> 0.72f
                2 -> 0.56f
                else -> 0.42f
            }
            Column(
                modifier = Modifier.fillMaxWidth().testTag("year_log_line_$index"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val header = yearHeader(line.label, lines.getOrNull(index - 1)?.label, currentPeriodName)
                if (header != null || line.kind == LogKind.CHOICE || line.kind == LogKind.AUTO) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        header?.let {
                            Text(
                                text = it,
                                color = (if (isNow) LifeGameInk else LifeGameInkTertiary).copy(alpha = fade),
                                fontSize = 12.5.sp,
                                fontWeight = if (isNow) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.testTag("year_log_header_$index"),
                            )
                        }
                        LogKindTag(line.kind, fade)
                    }
                }
                Text(
                    text = line.text,
                    color = LifeGameInk.copy(alpha = fade),
                    fontFamily = LifeGameSerif,
                    fontSize = if (isNow) 16.5.sp else 14.5.sp,
                    lineHeight = if (isNow) 27.sp else 22.sp,
                )
            }
        }
    }
}

/**
 * 방금 지나간 자동 사건 카드(2026-11-16 프론트 마무리 과제 2). 선택 사건이 아니므로 고를 것은 없고, 자동 진행 타이머도 그대로 흐른다.
 * 능력치가 바뀌면 그 변화를 결과처럼 보여 주고, 바뀌지 않으면 "기록에만 남김"으로 표시한다.
 * 관계가 이어진 사람이 다시 나오는 자동 사건이면 그 사람을, 실제 선택에 이어지는 회상이 있으면 그 한 줄을 붙인다.
 */
@Composable
private fun AutomaticEventCard(event: com.example.lifegame.ui.AutomaticEventUi) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .clip(shape)
            .background(LifeGameCard)
            .border(1.dp, LifeGameRule, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("auto_event_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LogKindTag(LogKind.AUTO, 1f)
            if (event.topic.isNotBlank()) {
                Text(
                    text = event.topic,
                    color = LifeGameInk,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("auto_event_topic"),
                )
            }
        }
        if (event.recordOnly) {
            Text(
                text = "능력치 변화 없이 기록에만 남겼어요",
                color = LifeGameInkTertiary,
                fontSize = 13.sp,
                modifier = Modifier.testTag("auto_event_record_only"),
            )
        } else {
            Text(
                text = event.changes.joinToString("   ") { "${it.name} ${if (it.delta > 0) "+" else "−"}${kotlin.math.abs(it.delta)}" },
                color = LifeGameInkSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.testTag("auto_event_changes"),
            )
        }
        // Put the consequence before the long prose, including at 200% font scale.
        Text(
            text = event.text,
            color = LifeGameInk,
            fontFamily = LifeGameSerif,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            modifier = Modifier.testTag("auto_event_text"),
        )
        event.recall?.let { recall ->
            Text(
                text = "그때 그 선택 · ${recall.text}",
                color = LifeGameInkSecondary,
                fontFamily = LifeGameSerif,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                modifier = Modifier.testTag("auto_event_recall"),
            )
        }
        event.returningNpc?.let { npc ->
            Text(
                text = "다시 만난 사람 · ${npc.label} (${npc.originPeriodName} 「${npc.originTitle}」)",
                color = LifeGameInkSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                modifier = Modifier.testTag("auto_event_npc"),
            )
        }
    }
}

/**
 * 선택 결과와 자동 사건만 짧게 구분한다("내 선택" · "자동"). 2026-11-20: 해마다 붙던 "그해 이야기"는 지웠다.
 * 일반 기록(초점 · 이야기)은 표시하지 않는다.
 */
@Composable
private fun LogKindTag(kind: LogKind, fade: Float) {
    val text = when (kind) {
        LogKind.CHOICE -> "내 선택"
        LogKind.AUTO -> "자동"
        LogKind.STORY, LogKind.RECORD -> return
    }
    val shape = RoundedCornerShape(6.dp)
    Text(
        text = text,
        color = (if (kind == LogKind.CHOICE) LifeGameCard else LifeGameInkSecondary).copy(alpha = fade),
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(shape)
            .background(if (kind == LogKind.CHOICE) LifeGameInk.copy(alpha = fade) else LifeGameRule.copy(alpha = fade))
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .testTag("log_kind_${kind.name.lowercase()}"),
    )
}

/** 일시정지 · 배속 1×/2×/4× · 다음 결정까지 (R-20). */
@Composable
private fun PlaybackBar(
    playing: Boolean,
    speed: Int,
    onTogglePlaying: () -> Unit,
    onSpeedChange: (Int) -> Unit,
    onSkipToDecision: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(LifeGamePaper).then(modifier)) {
        // 좁은 폭 · 큰 글꼴에서 "다음 결정까지"가 글자 단위로 꺾이지 않도록, 들어갈 자리가 없으면 아랫줄로 내린다.
        val fontScale = LocalDensity.current.fontScale
        val skipWidth = (14f * fontScale * 8.6f + 14f).dp
        val rowSpace = maxWidth - 32.dp - 48.dp - SPEED_TOGGLE_WIDTH - 24.dp
        val stacked = skipWidth > rowSpace
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayPauseButton(playing = playing, onClick = onTogglePlaying)
                SpeedToggle(speed = speed, onSpeedChange = onSpeedChange)
                if (!stacked) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                        SkipToDecisionButton(onSkipToDecision)
                    }
                }
            }
            if (stacked) {
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.CenterEnd) {
                    SkipToDecisionButton(onSkipToDecision)
                }
            }
        }
    }
}

private val SPEED_TOGGLE_WIDTH = 132.dp

@Composable
private fun PlayPauseButton(playing: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(LifeGameInk)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (playing) "일시정지" else "계속 진행" }
            .testTag("play_pause"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            if (playing) {
                val bar = size.width * 0.28f
                drawRect(LifeGameCard, topLeft = Offset(size.width * 0.12f, 0f), size = Size(bar, size.height))
                drawRect(LifeGameCard, topLeft = Offset(size.width * 0.6f, 0f), size = Size(bar, size.height))
            } else {
                val path = Path().apply {
                    moveTo(size.width * 0.2f, 0f)
                    lineTo(size.width, size.height / 2)
                    lineTo(size.width * 0.2f, size.height)
                    close()
                }
                drawPath(path, LifeGameCard)
            }
        }
    }
}

@Composable
private fun SkipToDecisionButton(onClick: () -> Unit) {
    Text(
        text = "다음 결정까지 ›",
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 13.dp)
            .testTag("skip_to_decision"),
        color = LifeGameInk,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun SpeedToggle(speed: Int, onSpeedChange: (Int) -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(LifeGameCard)
            .border(1.dp, LifeGameRule, shape)
            .padding(3.dp)
            .testTag("speed_toggle"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PLAY_SPEEDS.forEach { option ->
            val selected = option == speed
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (selected) LifeGameInk else LifeGameCard)
                    .selectable(selected = selected, role = Role.RadioButton) { onSpeedChange(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${option}×",
                    color = if (selected) LifeGameCard else LifeGameInkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * 기록은 성장 시기만 표시한다. 구버전의 숫자 진행 표기도 제거하며 같은 시기 머리는 반복하지 않는다.
 */
internal fun yearHeader(label: String, newerLabel: String?, currentPeriodName: String): String? {
    fun periodOnly(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val clean = value.substringBefore(" · ").replace(Regex("""\d+번째\s*해"""), "").trim()
        return clean.ifBlank { currentPeriodName }
    }
    val period = periodOnly(label)
    if (period.isBlank() || period == periodOnly(newerLabel)) return null
    return period
}
