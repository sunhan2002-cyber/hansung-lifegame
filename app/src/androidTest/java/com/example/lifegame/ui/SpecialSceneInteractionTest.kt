package com.example.lifegame.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.data.ContentRepository
import com.example.lifegame.data.ImageRoutingRepository
import com.example.lifegame.domain.interaction.SpecialScenes
import com.example.lifegame.ui.components.ExperiencePreferences
import com.example.lifegame.ui.components.LocalExperiencePreferences
import com.example.lifegame.ui.interaction.SceneHardware
import com.example.lifegame.ui.interaction.SpecialSceneOverlay
import com.example.lifegame.ui.theme.LifeGameTheme
import com.example.lifegame.ui.screens.DecisionScreen
import com.example.lifegame.domain.model.EventImageExposureStatus
import com.example.lifegame.domain.model.PresentationState
import com.example.lifegame.domain.model.Stats
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpecialSceneInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val events by lazy { ContentRepository(context).loadDecisionEvents().associateBy { it.eventId } }
    private val routing by lazy { ImageRoutingRepository(context).load() }
    private val picks = mutableListOf<String>()
    private var dismissed = false
    private fun decision(id: String, locked: Set<String> = emptySet()): DecisionUi {
        val event=events.getValue(id)
        return DecisionUi(id,event.kind,event.title,event.text,event.povImageId.orEmpty(),null,
            event.choices.map { DecisionChoiceUi(it.choiceId,it.choiceId,it.label,"", available=it.choiceId !in locked,
                lockReason=if(it.choiceId in locked) "조건이 부족해요" else null) },
            images=listOfNotNull(routing.assets[event.povImageId]))
    }
    private fun show(id: String, locked: Set<String> = emptySet(), hardware: SceneHardware? = null, largeText: Boolean = false) {
        val d=decision(id,locked)
        compose.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,if(largeText) 2f else 1f)) {
                LifeGameTheme {
                    CompositionLocalProvider(LocalExperiencePreferences provides ExperiencePreferences(motionEnabled=false)) {
                        SpecialSceneOverlay(d,SpecialScenes.forEvent(id)!!,onChoose={picks+=it},onDismiss={dismissed=true},hardwareOverride=hardware)
                    }
                }
            }
        }
        if(id=="infant_007") compose.waitUntil(10_000) {
            runCatching { compose.onNodeWithTag("scene_object_A").assertIsEnabled(); true }.getOrDefault(false)
        }
    }
    private fun button(tag: String) = compose.onNodeWithTag(tag).performScrollTo()
    private fun settledChoice(id: String) { compose.waitForIdle();compose.runOnIdle { assertEquals(listOf(id),picks) } }

    @Test fun doljabiObjectsDispatchOriginalChoiceOnce() {
        show("infant_007")
        button("scene_object_B").performClick()
        settledChoice("B")
        compose.onNodeWithTag("scene_object_C").assertIsNotEnabled()
    }
    @Test fun lockedObjectCannotBeSelected() {
        show("infant_007",setOf("C"))
        button("scene_object_C").assertIsNotEnabled().performTouchInput { click() }
        compose.runOnIdle { assertTrue(picks.isEmpty()) }
        button("scene_object_A").performClick();settledChoice("A")
    }
    @Test fun weddingVowDispatchesOriginalVow() {
        show("love_wedding_01");button("scene_object_B").performClick();settledChoice("B")
    }
    @Test fun letterOpensAndRespectsChosenReply() {
        show("love_letter_01");button("scene_select_C").performClick()
        button("scene_gesture").performClick();settledChoice("C")
    }
    @Test fun boxOpensByTouch() {
        show("adult_042");button("scene_gesture").performClick();settledChoice("A")
    }
    @Test fun diplomaCanBeReceivedByDragging() {
        show("teen_039");button("scene_select_B").performClick()
        button("scene_gesture").performTouchInput { swipe(center.copy(y=height*.2f),center.copy(y=height*.8f),600) }
        settledChoice("B")
    }
    @Test fun diplomaCanAlsoBeReceivedByTouch() {
        show("teen_039");button("scene_select_C").performClick()
        button("scene_gesture").performClick();settledChoice("C")
    }
    @Test fun wrongWayDiplomaDragDoesNotChoose() {
        show("teen_039")
        button("scene_gesture").performTouchInput { swipe(center.copy(y=height*.8f),center.copy(y=height*.2f),600) }
        compose.runOnIdle { assertTrue(picks.isEmpty()) }
        button("scene_action_button").performClick();settledChoice("A")
    }
    @Test fun doorOpensBySwipingRight() {
        show("adult_055")
        button("scene_gesture").performTouchInput { swipe(center.copy(x=width*.15f),center.copy(x=width*.85f),600) }
        settledChoice("B")
    }
    @Test fun birthdayHasButtonWithoutRequestingMicrophone() {
        show("infant_028");button("scene_action_button").performClick();settledChoice("B")
    }
    @Test fun microphoneProgressCompletesOnlyAfterFullInput() {
        lateinit var emit: (Float)->Unit
        val closes=AtomicInteger()
        show("adult_052",hardware=SceneHardware { progress,_ -> emit=progress;AutoCloseable{closes.incrementAndGet()} })
        button("scene_select_B").performClick();button("scene_start_input").performClick()
        compose.runOnIdle { emit(.5f) };compose.waitForIdle()
        compose.runOnIdle { assertTrue(picks.isEmpty());emit(1f) }
        settledChoice("B");assertEquals(1,closes.get())
    }
    @Test fun shakeAndButtonCannotDoubleSubmit() {
        lateinit var emit:(Float)->Unit
        show("path_luk_15",hardware=SceneHardware { progress,_->emit=progress;AutoCloseable{} })
        button("scene_start_input").performClick()
        compose.runOnIdle { emit(1f);emit(1f) };settledChoice("A")
        button("scene_action_button").assertIsNotEnabled().performTouchInput { click() };settledChoice("A")
    }
    @Test fun unavailableTiltSensorOffersSameChoiceByButton() {
        show("child_042",hardware=SceneHardware { _,error -> error("이 기기에는 움직임 센서가 없어요");AutoCloseable{} })
        button("scene_start_input").performClick()
        compose.onNodeWithText("이 기기에는 움직임 센서가 없어요").performScrollTo().assertIsDisplayed()
        button("scene_action_button").performClick();settledChoice("A")
    }
    @Test fun microphoneFailureDoesNotBlockGame() {
        show("infant_028",hardware=SceneHardware { _,error -> error("마이크 입력을 읽을 수 없어요");AutoCloseable{} })
        button("scene_start_input").performClick();button("scene_action_button").performClick();settledChoice("B")
    }
    @Test fun leavingSceneReleasesHardwareWithoutChoosing() {
        val close=AtomicInteger();var visible by mutableStateOf(true)
        val d=decision("path_luk_15")
        compose.setContent { LifeGameTheme { if(visible) SpecialSceneOverlay(d,SpecialScenes.forEvent(d.eventId)!!,
            {picks+=it},{visible=false},SceneHardware { _,_->AutoCloseable{close.incrementAndGet()} }) } }
        button("scene_start_input").performClick();button("scene_fallback").performClick()
        compose.runOnIdle { assertEquals(1,close.get());assertTrue(picks.isEmpty()) }
    }
    @Test fun backgroundStopsHardwareAndDoesNotRestartIt() {
        val starts=AtomicInteger();val closes=AtomicInteger()
        show("child_042",hardware=SceneHardware { _,_->starts.incrementAndGet();AutoCloseable{closes.incrementAndGet()} })
        button("scene_start_input").performClick()
        compose.waitUntil(5000) { starts.get()==1 }
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle();assertEquals(1,starts.get());assertEquals(1,closes.get())
        button("scene_action_button").performClick();settledChoice("A")
    }
    @Test fun largeTextKeepsFallbackReachable() {
        show("love_wedding_book",largeText=true)
        button("scene_fallback").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(dismissed);assertTrue(picks.isEmpty()) }
    }
    @Test fun interruptedLetterRestoresSelectionWithoutApplyingAReward() {
        val restoration=StateRestorationTester(compose)
        val d=decision("love_letter_01")
        restoration.setContent { LifeGameTheme { SpecialSceneOverlay(d,SpecialScenes.forEvent(d.eventId)!!,{picks+=it},{}) } }
        button("scene_select_C").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertTrue(picks.isEmpty()) }
        button("scene_select_C").assertIsSelected()
        button("scene_action_button").performClick()
        compose.waitUntil(5000) { picks.size==1 }
        settledChoice("C")
    }
    @Test fun interruptedHardwareRequiresExplicitRestartAfterRestoration() {
        val starts=AtomicInteger();val closes=AtomicInteger();val restoration=StateRestorationTester(compose)
        val d=decision("child_042")
        val hardware=SceneHardware { _,_->starts.incrementAndGet();AutoCloseable{closes.incrementAndGet()} }
        restoration.setContent { LifeGameTheme { SpecialSceneOverlay(d,SpecialScenes.forEvent(d.eventId)!!,{picks+=it},{},hardware) } }
        button("scene_start_input").performClick()
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { assertEquals(1,starts.get());assertEquals(1,closes.get());assertTrue(picks.isEmpty()) }
        button("scene_action_button").performClick();compose.waitUntil(5000) { picks.size==1 };settledChoice("A")
    }
    @Test fun captureDoljabiForeground() {
        show("infant_007")
        button("scene_object_A").assertIsDisplayed()
        val bitmap=compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        val file=File(context.getExternalFilesDir(null),"special-scene-doljabi.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        assertTrue(file.length()>0)
    }
    @Test fun realDecisionEntryOpensSceneAndAppliesOneResult() {
        val d=decision("infant_007")
        var state by mutableStateOf(PeriodPlayUiState(
            runKey="interaction-entry",playerName="검증",phase=PlayPhase.DECISION,periodName="영아기",chapterLabel="제1장",
            periodYears=5,periodIntro="",yearInPeriod=1,periodMarks=emptyList(),previousPeriodName=null,stats=Stats(),focus=null,
            focusOptions=emptyList(),sceneImageId=d.imageId,sceneFile=null,log=emptyList(),yearKey="entry-1",decision=d,outcome=null,
            isDead=false,autoPlaying=false,speed=1,presentation=PresentationState(exposedEventId=d.eventId,eventImageExposure=EventImageExposureStatus.SHOWN)))
        compose.setContent { LifeGameTheme {
            CompositionLocalProvider(LocalExperiencePreferences provides ExperiencePreferences(motionEnabled=false)) {
                DecisionScreen(state,onChoose={picks+=it;state=state.copy(outcome=OutcomeUi("선택","결과",emptyList(),false))},onContinue={})
            }
        } }
        compose.waitUntil(10_000){runCatching{button("open_special_scene").assertIsEnabled();true}.getOrDefault(false)}
        button("open_special_scene").performClick()
        compose.waitUntil(10_000){runCatching{compose.onNodeWithTag("scene_object_B").assertIsEnabled();true}.getOrDefault(false)}
        button("scene_object_B").performClick();settledChoice("B")
        compose.onNodeWithTag("special_scene").assertDoesNotExist()
        compose.onNodeWithTag("open_special_scene").assertDoesNotExist()
    }
}
