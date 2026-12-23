package server.endpoints

import assertions.assertFailure
import assertions.assertSuccess
import com.auth0.jwk.Jwk
import com.auth0.jwk.JwkProvider
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import database.EntityTypes
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.time.Instant
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import security.AppCheckVerifier
import security.ClientVerification
import security.TurnstileVerifier
import security.WebSessions
import server.base.ApplicationTestBase
import server.base.StubApplicationTestBuilder
import server.base.provide
import server.error.Errors
import server.response.WebSessionResponseData

class TestSectorImage : ApplicationTestBase() {
    private val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun encode(value: BigInteger) = Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray())

    private val keys = JwkProvider { id ->
        val public = keyPair.public as RSAPublicKey
        Jwk.fromValues(
            mapOf("kid" to id, "kty" to "RSA", "n" to encode(public.modulus), "e" to encode(public.publicExponent))
        )
    }

    private fun appCheckToken(project: String = "1234", expiresAt: Instant = Instant.now().plusSeconds(60)) =
        JWT.create()
            .withKeyId("key")
            .withIssuer("https://firebaseappcheck.googleapis.com/$project")
            .withAudience("projects/$project")
            .withExpiresAt(expiresAt)
            .sign(Algorithm.RSA256(null, keyPair.private as RSAPrivateKey))

    @BeforeTest
    fun setVerifiers() {
        ClientVerification.appCheck = AppCheckVerifier("1234", keys)
        ClientVerification.turnstile = TurnstileVerifier { token, _ -> token == "human" }
    }

    @AfterTest
    fun clearVerifiers() {
        ClientVerification.appCheck = null
        ClientVerification.turnstile = null
    }

    private suspend fun StubApplicationTestBuilder.image(
        sectorId: Int,
        appCheck: String? = null,
        bearer: String? = null
    ): HttpResponse = client.get("/sector/$sectorId/image") {
        appCheck?.let { header("X-Firebase-AppCheck", it) }
        bearer?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    private suspend fun HttpResponse.assertImage() {
        assertEquals(HttpStatusCode.OK, status)
        assertEquals("private, no-store", headers[HttpHeaders.CacheControl])
        assertTrue(readRawBytes().isNotEmpty())
    }

    @Test
    fun `test the image requires a verified client`() = test {
        val sectorId = assertNotNull(EntityTypes.SECTOR.provide(this))

        image(sectorId).assertFailure(Errors.AuthenticationRequired)
        image(sectorId, appCheck = "nonsense").assertFailure(Errors.AuthenticationFailed)
        image(sectorId, appCheck = appCheckToken(project = "9999")).assertFailure(Errors.AuthenticationFailed)
        image(sectorId, appCheck = appCheckToken(expiresAt = Instant.now().minusSeconds(60)))
            .assertFailure(Errors.AuthenticationFailed)
        image(sectorId, bearer = "nonsense").assertFailure(Errors.AuthenticationFailed)
    }

    @Test
    fun `test verified clients get the image`() = test {
        val sectorId = assertNotNull(EntityTypes.SECTOR.provide(this))

        image(sectorId, appCheck = appCheckToken()).assertImage()
        image(sectorId, bearer = AUTH_TOKEN).assertImage()
        image(sectorId, bearer = WebSessions.create().token).assertImage()
    }

    @Test
    fun `test missing sector`() = test {
        image(123, bearer = AUTH_TOKEN).assertFailure(Errors.ObjectNotFound)
    }

    @Test
    fun `test a web session is given after passing turnstile`() = test {
        val sectorId = assertNotNull(EntityTypes.SECTOR.provide(this))
        suspend fun session(token: String) = client.submitForm("/session/web", parameters { append("token", token) })

        session("bot").assertFailure(Errors.AuthenticationFailed)
        var given: String? = null
        session("human").assertSuccess<WebSessionResponseData> { given = it?.token }

        image(sectorId, bearer = assertNotNull(given)).assertImage()
    }

    @Test
    fun `test web sessions expire and can't be altered`() {
        val session = WebSessions.create()
        assertTrue(WebSessions.isValid(session.token))
        assertFalse(WebSessions.isValid(session.token, now = session.expiresAt.plusSeconds(1)))

        val later = (session.expiresAt.epochSecond + 3600).toString()
        assertFalse(WebSessions.isValid(later + "." + session.token.substringAfter('.')))
        assertFalse(WebSessions.isValid(""))
    }
}
