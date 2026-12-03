package com.example.lifegame.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.domain.interaction.SceneInput
import com.example.lifegame.ui.interaction.AndroidSceneHardware
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Run with RECORD_AUDIO granted; the denied branch is a separate test. No recording is saved. */
@RunWith(AndroidJUnit4::class)
class SpecialSceneMicrophoneTest {
    @Test fun realAudioRecordStartsAndReleases() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(PackageManager.PERMISSION_GRANTED,context.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        val started=CountDownLatch(1);val samples=AtomicInteger();val errors=mutableListOf<String>()
        val handle=AndroidSceneHardware(context,SceneInput.BLOW).start({samples.incrementAndGet();started.countDown()},
            {synchronized(errors){errors+=it};started.countDown()})
        try {
            assertTrue("microphone callback missing",started.await(8,TimeUnit.SECONDS))
            assertTrue("microphone failed: $errors",errors.isEmpty())
            assertTrue(samples.get()>0)
        } finally { handle.close() }
        Thread.sleep(250);val after=samples.get();Thread.sleep(250)
        assertEquals(after,samples.get())
    }
}
