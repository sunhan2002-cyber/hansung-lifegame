package com.example.lifegame.data

import com.example.lifegame.domain.generation.GenerationClient
import android.content.Context
import java.io.File
import com.example.lifegame.BuildConfig

/**
 * The app's online-generation boundary. No provider credential is accepted or read here.
 *
 * Paired OpenAI bridge only. No automatic fallback to a different external provider.
 */
object FaceSheetClients {
    fun onlineClient(context: Context): GenerationClient? {
        val file = File(context.filesDir, "photo_bridge.json")
        val config = runCatching {
            require(file.length() in 1..4096)
            PhotoBridgeConfig.parse(file.readText(), BuildConfig.DEBUG)
        }.getOrNull() ?: return null
        return OpenAiBridgeClient(context, config)
    }
}
