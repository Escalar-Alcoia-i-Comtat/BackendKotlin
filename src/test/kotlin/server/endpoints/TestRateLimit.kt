package server.endpoints

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import server.base.ApplicationTestBase
import system.EnvironmentVariables

class TestRateLimit : ApplicationTestBase() {
    @BeforeTest
    fun lowerLimits() {
        EnvironmentVariables.Security.RateLimitRequests.value = "5"
        EnvironmentVariables.Security.RateLimitImages.value = "2"
    }

    @AfterTest
    fun restoreLimits() {
        EnvironmentVariables.Security.RateLimitRequests.value = null
        EnvironmentVariables.Security.RateLimitImages.value = null
    }

    private fun assertLimited(response: HttpResponse) {
        assertEquals(HttpStatusCode.TooManyRequests, response.status)
        assertNotNull(response.headers[HttpHeaders.RetryAfter])
    }

    @Test
    fun `test each client has its own limit`() = test {
        suspend fun request(address: String) = client.get("/info") { header("CF-Connecting-IP", address) }

        repeat(5) { assertEquals(HttpStatusCode.OK, request("1.1.1.1").status) }
        assertLimited(request("1.1.1.1"))
        assertEquals(HttpStatusCode.OK, request("2.2.2.2").status)
    }

    @Test
    fun `test sector images have a lower limit`() = test {
        suspend fun request() = client.get("/sector/1/image") { header("CF-Connecting-IP", "3.3.3.3") }

        repeat(2) { assertNotEquals(HttpStatusCode.TooManyRequests, request().status) }
        assertLimited(request())
    }

    @Test
    fun `test administrators are not limited`() = test {
        repeat(20) { assertEquals(HttpStatusCode.OK, get("/info").status) }
    }
}
