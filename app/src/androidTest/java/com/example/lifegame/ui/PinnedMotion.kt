package com.example.lifegame.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import com.example.lifegame.ui.components.ExperiencePreferences
import com.example.lifegame.ui.components.LocalExperiencePreferences
import com.example.lifegame.ui.components.LocalSystemAnimatorScale
import com.example.lifegame.ui.components.LocalTouchExploration

/**
 * 기기 테스트에서 움직임 조건을 고정한다(null이면 그대로 둔다).
 * - [motion]: 앱의 "화면 움직임" 설정. 켜면 에뮬레이터의 애니메이션 배율(꺼져 있으면 움직임 줄이기로 본다)과 상관없이 켠다.
 * - [touchExploration]: TalkBack(터치 탐색). 기기 테스트에서는 켤 수 없어 여기서 덮어쓴다.
 * LifeGameTheme가 저장된 설정과 기기 애니메이션 배율을 다시 제공하므로 반드시 테마 안쪽에서 감싼다.
 */
@Composable
internal fun PinnedMotion(motion: Boolean?, touchExploration: Boolean? = null, content: @Composable () -> Unit) {
    val values = buildList<ProvidedValue<*>> {
        if (motion != null) {
            add(LocalExperiencePreferences provides ExperiencePreferences(motionEnabled = motion, hapticsEnabled = false))
            add(LocalSystemAnimatorScale provides if (motion) 1f else 0f)
        }
        if (touchExploration != null) add(LocalTouchExploration provides touchExploration)
    }
    CompositionLocalProvider(*values.toTypedArray(), content = content)
}
