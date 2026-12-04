package com.example.lifegame.data

import org.junit.Assert.*
import org.junit.Test

class OpenAIBridgeTest {
    private fun config(url: String, token: String = "p".repeat(40)) =
        """{"endpoint":"$url","token":"$token"}"""

    @Test fun releaseAllowsOnlyHttpsWithPrivatePairingConfig() {
        assertNotNull(PhotoBridgeConfig.parse(config("https://demo.example.com"), false))
        assertNull(PhotoBridgeConfig.parse(config("http://127.0.0.1:8877"), false))
        assertNull(PhotoBridgeConfig.parse(config("http://demo.example.com"), false))
    }
    @Test fun debugHttpIsRestrictedToAdbLoopback() {
        assertNotNull(PhotoBridgeConfig.parse(config("http://127.0.0.1:8877"), true))
        assertNull(PhotoBridgeConfig.parse(config("http://192.168.1.2:8877"), true))
        assertNull(PhotoBridgeConfig.parse(config("https://user:pass@example.com"), true))
        assertNull(PhotoBridgeConfig.parse(config("https://example.com?key=x"), true))
        assertNull(PhotoBridgeConfig.parse(config("https://example.com", "short"), true))
    }
    @Test fun quotaFailureGivesSpecificGuidanceWithoutProviderResponseEcho() {
        assertTrue(OpenAiBridgeClient.errorMessage(429, "provider_429").contains("결제"))
        assertTrue(OpenAiBridgeClient.errorMessage(403, "billing_required").contains("크레딧"))
        assertTrue(OpenAiBridgeClient.errorMessage(429, "session_limit").contains("시연용"))
        assertTrue(OpenAiPhotoPolicy.CONSENT.contains("OpenAI"))
        assertTrue(OpenAiPhotoPolicy.CONSENT.contains("사용료"))
        assertFalse(OpenAiPhotoPolicy.CONSENT.contains("LAION"))
    }
}
