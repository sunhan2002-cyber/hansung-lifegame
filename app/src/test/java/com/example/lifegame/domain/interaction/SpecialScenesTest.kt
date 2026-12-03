package com.example.lifegame.domain.interaction

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import com.example.lifegame.data.V4ContentParser
import com.example.lifegame.data.V4SavedRun
import com.example.lifegame.data.Week10ProgressCodec
import com.example.lifegame.domain.engine.PeriodGameSession
import com.example.lifegame.domain.model.LifePeriod
import com.example.lifegame.domain.model.PeriodDefinition
import com.example.lifegame.domain.model.PeriodRunState
import com.example.lifegame.domain.model.TurnPhase

class SpecialScenesTest {
    @Test fun authoredScenesReferenceRealChoicesAndCoverEveryInput() {
        val raw = JSONArray(File("src/main/assets/events.sample.json").readText())
        val events = (0 until raw.length()).associate { i -> raw.getJSONObject(i).let { it.getString("eventId") to it } }
        assertEquals(SceneInput.entries.toSet(), SpecialScenes.scenes.values.map { it.input }.toSet())
        assertEquals(14, SpecialScenes.scenes.size)
        SpecialScenes.scenes.forEach { (id, scene) ->
            val event = requireNotNull(events[id]) { id }
            val choices = event.getJSONArray("choices")
            val ids = (0 until choices.length()).map { choices.getJSONObject(it).getString("choiceId") }.toSet()
            assertEquals(scene.actions.size, scene.actions.map { it.choiceId }.distinct().size)
            scene.actions.forEach { assertTrue("$id:${it.choiceId}", it.choiceId in ids) }
        }
    }
    @Test fun ordinaryEventsStayOrdinary() { assertNull(SpecialScenes.forEvent("teen_032")) }
    @Test fun lockedAndUnknownChoicesCannotDispatch() {
        val scene = SpecialScenes.forEvent("infant_007")!!
        assertFalse(SpecialScenes.canChoose(scene, "C", setOf("A", "B")))
        assertFalse(SpecialScenes.canChoose(scene, "D", setOf("D")))
        assertTrue(SpecialScenes.canChoose(scene, "A", setOf("A")))
    }
    @Test fun microphoneRequiresCalibrationAndSustainedInput() {
        val d = BlowDetector()
        repeat(8) { assertEquals(0f, d.sample(200f), 0f) }
        repeat(5) { assertTrue(d.sample(5000f) < 1f) }
        assertEquals(1f, d.sample(5000f), 0f)
    }
    @Test fun noiseAndSingleSpikeDoNotExtinguishCandles() {
        val d = BlowDetector(); repeat(8) { d.sample(500f) }
        repeat(40) { assertEquals(0f, d.sample(650f), 0f) }
        assertTrue(d.sample(20000f) < 1f)
        repeat(10) { d.sample(100f) }
        assertEquals(0f, d.sample(100f), 0f)
        assertEquals(0f, d.sample(Float.NaN), 0f)
    }
    @Test fun loudBaselineRequiresAnIncrease() {
        val d=BlowDetector();repeat(8){d.sample(4000f)}
        repeat(20){assertEquals(0f,d.sample(4500f),0f)}
    }
    @Test fun shakeNeedsTwoSeparatedPeaks() {
        val d=MotionDetector(SceneInput.SHAKE)
        assertEquals(.5f,d.sample(20f,0f,0f,100),0f)
        assertEquals(.5f,d.sample(20f,0f,0f,200),0f)
        assertEquals(1f,d.sample(20f,0f,0f,600),0f)
    }
    @Test fun stationaryPhoneDoesNotShake() {
        val d=MotionDetector(SceneInput.SHAKE)
        repeat(30){assertEquals(0f,d.sample(.2f,.3f,9.8f,it*500L),0f)}
    }
    @Test fun tiltNeedsBothDirectionsAndPlausibleGravity() {
        val d=MotionDetector(SceneInput.TILT)
        assertEquals(0f,d.sample(50f,0f,0f,0),0f)
        assertEquals(.5f,d.sample(-4f,0f,9f,100),0f)
        assertEquals(.5f,d.sample(-4f,0f,9f,200),0f)
        assertEquals(1f,d.sample(4f,0f,9f,300),0f)
    }
    @Test fun interruptedHardwareStartsFresh() {
        MotionDetector(SceneInput.SHAKE).sample(20f,0f,0f,0)
        assertEquals(.5f,MotionDetector(SceneInput.SHAKE).sample(20f,0f,0f,1000),0f)
        val d=BlowDetector(); repeat(40){assertEquals(0f,d.sample(100f),0f)}
    }
    @Test fun gesturesRespectDirectionAndScale() {
        assertEquals(1f,gestureProgress(SceneInput.DIPLOMA,0f,90f,300f,300f),0f)
        assertEquals(0f,gestureProgress(SceneInput.DIPLOMA,0f,-100f,300f,300f),0f)
        assertEquals(1f,gestureProgress(SceneInput.DOOR,120f,0f,300f,300f),0f)
        assertEquals(0f,gestureProgress(SceneInput.DOOR,-120f,0f,300f,300f),0f)
        assertEquals(1f,gestureProgress(SceneInput.BOX,0f,-75f,300f,300f),0f)
        assertEquals(0f,gestureProgress(SceneInput.BOX,0f,75f,300f,300f),0f)
        assertEquals(.5f,gestureProgress(SceneInput.DIPLOMA,0f,45f,300f,300f),.001f)
        assertEquals(0f,gestureProgress(SceneInput.DOOR,Float.NaN,0f,300f,300f),0f)
    }
    @Test fun oneSubmissionEvenAcrossCompetingInputs() {
        val gate=SceneSubmissionGate();val start=CountDownLatch(1);val count=AtomicInteger()
        assertFalse(gate.submit(false))
        val threads=(0..20).map { Thread { start.await();if(gate.submit(true))count.incrementAndGet() }.apply{start()} }
        start.countDown();threads.forEach{it.join()};assertEquals(1,count.get())
    }
    @Test fun sceneAndOriginalCardUseIdenticalRealEventRewardAndSave() {
        val event=V4ContentParser.parseDecisionEvents(File("src/main/assets/events.sample.json").readText()).first{it.eventId=="infant_007"}
        val periods=listOf(PeriodDefinition(LifePeriod.INFANT,order=0,years=5))
        fun session()=PeriodGameSession(periods=periods,focuses=emptyList(),decisions=listOf(event))
        val pending=PeriodRunState("scene-save",42,LifePeriod.INFANT,pendingDecisionId=event.eventId)
        val restored=Week10ProgressCodec.decode(Week10ProgressCodec.encode(V4SavedRun("검사",pending)))!!
        val card=session();card.restoreSaved(pending)
        val scene=session();assertEquals(TurnPhase.DECISION,scene.restoreSaved(restored.state).phase)
        val gate=SceneSubmissionGate();assertTrue(gate.submit(true))
        val byCard=card.choose("A",expectedEventId=event.eventId)
        val byScene=scene.choose("A",expectedEventId=event.eventId)
        assertEquals(byCard.outcome,byScene.outcome);assertEquals(card.state,scene.state)
        assertFalse(gate.submit(true))
        val saved=V4SavedRun("검사",scene.state!!)
        assertEquals(saved.state,Week10ProgressCodec.decode(Week10ProgressCodec.encode(saved))!!.state)
        val before=scene.state
        assertTrue(runCatching{scene.choose("A",expectedEventId=event.eventId)}.isFailure)
        assertEquals(before,scene.state)
    }
}
