package com.chessvoice.app.core.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Aut63LichessOAuthPkceTest {

    @Test
    fun `s256 code challenge matches rfc 7636 appendix b vector`() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, LichessOAuthPkce.computeCodeChallengeS256(verifier))
    }

    @Test
    fun `pkce generator produces unique url safe unpadded values`() {
        val req1 = LichessOAuthPkce.createAuthorizationRequest()
        val req2 = LichessOAuthPkce.createAuthorizationRequest()
        assertTrue(req1.codeVerifier.length in 43..128)
        assertTrue(req1.state.length >= 16)
        assertFalse(req1.codeVerifier.contains("="))
        assertFalse(req1.codeChallenge.contains("="))
        assertFalse(req1.codeChallenge.contains("+"))
        assertFalse(req1.codeChallenge.contains("/"))
        assertNotEquals(req1.codeVerifier, req2.codeVerifier)
        assertNotEquals(req1.state, req2.state)
    }

    @Test
    fun `authorize url and token body follow lichess pkce contract without client secret`() {
        val req = LichessOAuthPkce.createAuthorizationRequest(scope = "")
        val url = req.authorizeUrl
        assertTrue(url.startsWith("https://lichess.org/oauth?"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("client_id=com.chessvoice.app"))
        assertTrue(url.contains("redirect_uri=com.chessvoice.app%3A%2F%2Foauth%2Flichess"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("code_challenge=${req.codeChallenge}"))
        assertTrue(url.contains("state=${req.state}"))
        assertFalse(url.contains("client_secret"))
        assertFalse(url.contains("scope="))

        val scoped = LichessOAuthPkce.buildAuthorizeUrl(
            codeChallenge = "abc",
            state = "xyz",
            scope = "preference:read"
        )
        assertTrue(scoped.contains("scope=preference%3Aread"))

        val body = LichessOAuthPkce.buildTokenFormBody(code = "lip_code_1", codeVerifier = req.codeVerifier)
        assertTrue(body.contains("grant_type=authorization_code"))
        assertTrue(body.contains("code=lip_code_1"))
        assertTrue(body.contains("code_verifier=${req.codeVerifier}"))
        assertTrue(body.contains("client_id=com.chessvoice.app"))
        assertFalse(body.contains("client_secret"))
    }

    @Test
    fun `callback parser validates redirect uri and exact state match`() {
        assertTrue(LichessOAuthPkce.isLichessRedirectUri("com.chessvoice.app://oauth/lichess?code=123&state=s1"))
        assertFalse(LichessOAuthPkce.isLichessRedirectUri("https://evil.example/oauth/lichess?code=123&state=s1"))
        assertFalse(LichessOAuthPkce.isLichessRedirectUri("com.chessvoice.app://other/path"))

        val ok = LichessOAuthPkce.parseRedirectCallback(
            "com.chessvoice.app://oauth/lichess?code=ABC_123&state=STATE_OK",
            expectedState = "STATE_OK"
        )
        assertEquals(LichessOAuthPkce.CallbackResult.Authorized("ABC_123", "STATE_OK"), ok)

        val mismatch = LichessOAuthPkce.parseRedirectCallback(
            "com.chessvoice.app://oauth/lichess?code=ABC_123&state=WRONG",
            expectedState = "STATE_OK"
        )
        assertEquals(LichessOAuthPkce.CallbackResult.StateMismatch, mismatch)

        val denied = LichessOAuthPkce.parseRedirectCallback(
            "com.chessvoice.app://oauth/lichess?error=access_denied&state=STATE_OK",
            expectedState = "STATE_OK"
        )
        assertEquals(LichessOAuthPkce.CallbackResult.Denied("access_denied"), denied)

        val invalid = LichessOAuthPkce.parseRedirectCallback(
            "com.chessvoice.app://oauth/lichess?state=STATE_OK",
            expectedState = "STATE_OK"
        )
        assertEquals(LichessOAuthPkce.CallbackResult.Invalid, invalid)
    }

    @Test
    fun `token and account json parsers extract verified username safely`() {
        val tok = LichessOAuthPkce.parseTokenResponseJson(
            """{"token_type":"Bearer","access_token":"lip_dummy_value_000","expires_in":31536000}"""
        )
        assertNotNull(tok)
        assertEquals("Bearer", tok!!.tokenType)
        assertEquals("lip_dummy_value_000", tok.accessToken)
        assertEquals(31536000L, tok.expiresInSeconds)
        assertNull(LichessOAuthPkce.parseTokenResponseJson("""{"error":"invalid_grant"}"""))

        val acct = LichessOAuthPkce.parseAccountJson(
            """{"id":"mateog","username":"MateoG","title":"FM"}"""
        )
        assertNotNull(acct)
        assertEquals("mateog", acct!!.id)
        assertEquals("MateoG", acct.username)
        assertNull(LichessOAuthPkce.parseAccountJson("""{}"""))
    }
}
