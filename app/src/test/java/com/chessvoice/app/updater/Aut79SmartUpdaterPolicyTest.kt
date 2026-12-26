package com.chessvoice.app.updater

import com.chessvoice.app.core.updater.AppVersionPolicy
import com.chessvoice.app.core.updater.SmartUpdatePhase
import com.chessvoice.app.core.updater.SmartUpdatePolicy
import com.chessvoice.app.core.updater.VersionPolicyDecision
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut79SmartUpdaterPolicyTest {

    @Test
    fun versionPolicyEvaluatesUpToDateOptionalAndForceUpdate() {
        val forcePolicy = AppVersionPolicy(
            latestVersionCode = 70,
            latestVersionName = "1.5",
            minSupportedVersionCode = 68,
            forceUpdate = true,
            updateUrl = "https://github.com/GianCL/ChessVoice/releases/latest",
            message = "Actualización de seguridad requerida."
        )
        assertEquals(
            VersionPolicyDecision.FORCE_UPDATE,
            SmartUpdatePolicy.evaluatePolicy(currentVersionCode = 65, policy = forcePolicy)
        )
        assertEquals(
            VersionPolicyDecision.OPTIONAL_UPDATE,
            SmartUpdatePolicy.evaluatePolicy(currentVersionCode = 68, policy = forcePolicy)
        )
        assertEquals(
            VersionPolicyDecision.UP_TO_DATE,
            SmartUpdatePolicy.evaluatePolicy(currentVersionCode = 70, policy = forcePolicy)
        )

        val optionalOnly = forcePolicy.copy(forceUpdate = false)
        assertEquals(
            VersionPolicyDecision.OPTIONAL_UPDATE,
            SmartUpdatePolicy.evaluatePolicy(currentVersionCode = 65, policy = optionalOnly)
        )
    }

    @Test
    fun offlineNullPolicyDegradesSafelyWithoutBlocking() {
        assertEquals(
            VersionPolicyDecision.OFFLINE_ALLOWED,
            SmartUpdatePolicy.evaluatePolicy(currentVersionCode = 1, policy = null)
        )
        assertEquals(
            SmartUpdatePolicy.FALLBACK_RELEASES_URL,
            SmartUpdatePolicy.sanitizePolicyUrl("http://evil.example.com/app.apk")
        )
        assertEquals(
            "https://github.com/GianCL/ChessVoice/releases/latest",
            SmartUpdatePolicy.sanitizePolicyUrl("https://github.com/GianCL/ChessVoice/releases/latest")
        )
    }

    @Test
    fun stateTransitionsFollowSafeUpdaterLifecycle() {
        assertTrue(SmartUpdatePolicy.canTransition(SmartUpdatePhase.IDLE, SmartUpdatePhase.CHECKING))
        assertTrue(SmartUpdatePolicy.canTransition(SmartUpdatePhase.CHECKING, SmartUpdatePhase.DOWNLOADING))
        assertTrue(SmartUpdatePolicy.canTransition(SmartUpdatePhase.DOWNLOADING, SmartUpdatePhase.READY_TO_INSTALL))
        assertTrue(SmartUpdatePolicy.canTransition(SmartUpdatePhase.DOWNLOADING, SmartUpdatePhase.ERROR))
        assertTrue(SmartUpdatePolicy.canTransition(SmartUpdatePhase.ERROR, SmartUpdatePhase.CHECKING))
        assertFalse(SmartUpdatePolicy.canTransition(SmartUpdatePhase.IDLE, SmartUpdatePhase.READY_TO_INSTALL))
        assertFalse(SmartUpdatePolicy.canTransition(SmartUpdatePhase.IDLE, SmartUpdatePhase.DOWNLOADING))

        assertEquals(
            "Actualización lista (v1.5) — Toca para instalar",
            SmartUpdatePolicy.formatReadyBannerText("v1.5")
        )

        val json = Json { ignoreUnknownKeys = true }
        val decoded = json.decodeFromString<AppVersionPolicy>(
            """{"latestVersionCode":66,"latestVersionName":"1.4","minSupportedVersionCode":1,"forceUpdate":false,"updateUrl":"https://github.com/GianCL/ChessVoice/releases/latest","message":""}"""
        )
        assertEquals(66, decoded.latestVersionCode)
        assertFalse(decoded.forceUpdate)
    }
}
