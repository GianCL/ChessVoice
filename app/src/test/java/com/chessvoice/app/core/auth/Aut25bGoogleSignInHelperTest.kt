package com.chessvoice.app.core.auth

import com.chessvoice.app.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut25bGoogleSignInHelperTest {

    @Test
    fun buildFullNamePrefersDisplayNameAndNormalizesWhitespace() {
        assertEquals(
            "Mateo García López",
            GoogleSignInHelper.buildFullName("  Mateo   García  López ", "Mateo", "García")
        )
    }

    @Test
    fun buildFullNameFallsBackToGivenAndFamilyName() {
        assertEquals(
            "Ana Sofía Ruiz",
            GoogleSignInHelper.buildFullName("", "Ana Sofía", "Ruiz")
        )
        assertEquals(
            "Carlos",
            GoogleSignInHelper.buildFullName(null, "Carlos", null)
        )
        assertEquals(
            "",
            GoogleSignInHelper.buildFullName("  ", null, "")
        )
    }

    @Test
    fun googleWebClientIdBuildConfigIsWellFormed() {
        val id = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (id.isNotBlank()) {
            assertTrue(
                "GOOGLE_WEB_CLIENT_ID debe terminar en .apps.googleusercontent.com",
                id.endsWith(".apps.googleusercontent.com")
            )
        }
    }
}
