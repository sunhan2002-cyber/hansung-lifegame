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

@RunWith(AndroidJUnit4::class)
class SpecialSceneHardwareTest {
    private val context=InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun deniedMicrophoneDoesNotStartCapture() {
        assertEquals(PackageManager.PERMISSION_DENIED,context.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        val errors=mutableListOf<String>();val samples=AtomicInteger()
        val handle=AndroidSceneHardware(context,SceneInput.BLOW).start({samples.incrementAndGet()},{errors+=it})
        handle.close();handle.close()
        assertEquals(0,samples.get());assertEquals(1,errors.size)
    }
    @Test fun actualAccelerometerRegistrationReceivesEventsAndCloses() {
        val received=CountDownLatch(1);val count=AtomicInteger();val errors=mutableListOf<String>()
        val handle=AndroidSceneHardware(context,SceneInput.TILT).start({count.incrementAndGet();received.countDown()},{errors+=it})
        assertTrue("accelerometer callback missing: $errors",received.await(5,TimeUnit.SECONDS))
        handle.close();handle.close()
        Thread.sleep(100)
        val afterClose=count.get();Thread.sleep(200)
        assertEquals(afterClose,count.get());assertTrue(errors.isEmpty())
    }
}
