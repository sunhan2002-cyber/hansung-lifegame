package com.example.lifegame.data

import com.example.lifegame.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Release safety checks run in both debug and release unit-test variants. */
class GenerationSecurityTest {
    @Test
    fun buildConfigCannotCarryProviderCredentials() {
        val credentialFields = BuildConfig::class.java.declaredFields.map { it.name }.filter {
            it.contains("API_KEY", ignoreCase = true) || it.contains("SECRET", ignoreCase = true)
        }
        assertFalse("Provider credentials must stay outside Android builds", credentialFields.isNotEmpty())
    }

    @Test
    fun anonymousProviderRequiresExplicitSharingDisclosure() {
        assertTrue(HordePhotoPolicy.ENDPOINT.startsWith("https://"))
        assertTrue(HordePhotoPolicy.CONSENT.contains("작업자는 사진"))
        assertTrue(HordePhotoPolicy.CONSENT.contains("LAION"))
        assertTrue(HordePhotoPolicy.CONSENT.contains("회수하지 못합니다"))
    }

    @Test
    fun providerExperimentCannotBeLoadedInRelease() {
        if (BuildConfig.DEBUG) return
        val directClient = runCatching {
            Class.forName("com.example.lifegame.data.OpenAiFaceSheetClient")
        }.getOrNull()
        assertNull("The provider experiment must remain in src/debug", directClient)
    }
}
