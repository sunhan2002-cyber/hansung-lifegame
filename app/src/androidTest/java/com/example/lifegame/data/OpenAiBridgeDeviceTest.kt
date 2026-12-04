package com.example.lifegame.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.lifegame.domain.generation.FaceSheetRequest
import com.example.lifegame.domain.generation.GenerationResult
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.Before
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/** Requires the local demo bridge and adb reverse. Does not invoke paid generation. */
@RunWith(AndroidJUnit4::class)
class OpenAIBridgeDeviceTest {
    @Before fun requireExplicitLocalBridge() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("photoBridge") == "true")
    }
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun pairedAppReachesPcBridgeOverAdbLoopback() {
        val config = PhotoBridgeConfig.parse(File(context.filesDir, "photo_bridge.json").readText(), true)!!
        val connection = URL(config.endpoint + "/health").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 5_000; connection.readTimeout = 5_000
            connection.setRequestProperty("Authorization", "Bearer ${config.token}")
            assertEquals(200, connection.responseCode)
            val status = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            assertTrue(status.getBoolean("ready"))
            assertEquals("gpt-image-2.5-flare", status.getString("model"))
            assertEquals(0, status.getInt("calls"))
        } finally { connection.disconnect() }
    }

    @Test fun noConsentDoesNotReadPhotoOrSendGenerationRequest() {
        val client = FaceSheetClients.onlineClient(context)
        assertNotNull(client)
        assertTrue(client!!.createFaceSheet(FaceSheetRequest("no-consent", "content://invalid", false)) is GenerationResult.Failure)
    }
}
