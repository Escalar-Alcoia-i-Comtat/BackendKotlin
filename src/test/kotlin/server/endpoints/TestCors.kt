package server.endpoints

import io.ktor.client.request.header
import io.ktor.client.request.options
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import server.base.ApplicationTestBase

class TestCors : ApplicationTestBase() {
    @Test
    fun `test the web app may send the authorization header`() = test {
        for (origin in listOf("https://web.escalaralcoiaicomtat.org", "http://localhost:8080")) {
            val response = client.options("/sector/1/image") {
                header(HttpHeaders.Origin, origin)
                header(HttpHeaders.AccessControlRequestMethod, "GET")
                header(HttpHeaders.AccessControlRequestHeaders, "authorization")
            }
            assertEquals(HttpStatusCode.OK, response.status, origin)
            assertEquals(origin, response.headers[HttpHeaders.AccessControlAllowOrigin])
            val allowed = response.headers[HttpHeaders.AccessControlAllowHeaders].orEmpty()
            assertTrue(allowed.contains(HttpHeaders.Authorization, ignoreCase = true), allowed)
        }
    }
}
