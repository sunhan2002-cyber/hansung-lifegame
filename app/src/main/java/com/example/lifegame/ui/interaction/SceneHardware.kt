package com.example.lifegame.ui.interaction

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.lifegame.domain.interaction.BlowDetector
import com.example.lifegame.domain.interaction.MotionDetector
import com.example.lifegame.domain.interaction.SceneInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/** No audio files or network requests. The owner must close on pause, dismissal and completion. */
fun interface SceneHardware {
    fun start(onProgress: (Float) -> Unit, onError: (String) -> Unit): AutoCloseable
}

class AndroidSceneHardware(private val context: Context, private val input: SceneInput) : SceneHardware {
    override fun start(onProgress: (Float) -> Unit, onError: (String) -> Unit): AutoCloseable =
        if (input == SceneInput.BLOW) microphone(onProgress, onError) else motion(onProgress, onError)

    private fun motion(progress: (Float) -> Unit, error: (String) -> Unit): AutoCloseable {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) {
            error("이 기기에는 움직임 센서가 없어요. 버튼으로 선택할 수 있어요")
            return AutoCloseable { }
        }
        val detector = MotionDetector(input)
        val closed = AtomicBoolean(false)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                if (!closed.get() && event.values.size >= 3) progress(detector.sample(
                    event.values[0], event.values[1], event.values[2], SystemClock.elapsedRealtime()))
            }
        }
        try {
            if (!manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)) {
                manager.unregisterListener(listener)
                error("움직임 센서를 시작할 수 없어요. 버튼으로 선택해 주세요")
            }
        } catch (_: RuntimeException) {
            manager.unregisterListener(listener)
            error("움직임 센서를 사용할 수 없어요. 버튼으로 선택해 주세요")
        }
        return AutoCloseable { if (closed.compareAndSet(false, true)) manager.unregisterListener(listener) }
    }

    private fun microphone(progress: (Float) -> Unit, error: (String) -> Unit): AutoCloseable {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            error("마이크 권한이 없어요. 버튼으로도 촛불을 끌 수 있어요")
            return AutoCloseable { }
        }
        val closed = AtomicBoolean(false)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            var recorder: AudioRecord? = null
            try {
                val minimum = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                check(minimum > 0)
                recorder = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, 4096))
                check(recorder.state == AudioRecord.STATE_INITIALIZED)
                if (closed.get()) return@launch
                recorder.startRecording()
                check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                val detector = BlowDetector()
                val samples = ShortArray(800)
                while (isActive && !closed.get()) {
                    val count = recorder.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING)
                    check(count >= 0)
                    if (count > 0) {
                        var squareSum = 0.0
                        for (i in 0 until count) squareSum += samples[i].toDouble() * samples[i]
                        progress(detector.sample(sqrt(squareSum / count).toFloat()))
                    }
                    delay(50)
                }
            } catch (_: Exception) {
                if (!closed.get()) error("마이크 입력을 읽을 수 없어요. 버튼으로 촛불을 꺼 주세요")
            } finally {
                recorder?.let { runCatching { it.stop() }; it.release() }
            }
        }
        return AutoCloseable { if (closed.compareAndSet(false, true)) scope.cancel() }
    }
}
