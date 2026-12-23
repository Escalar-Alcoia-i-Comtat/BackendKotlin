package server.endpoints.session

import io.ktor.http.HttpHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.request.header
import io.ktor.server.request.receiveParameters
import io.ktor.server.routing.RoutingContext
import security.ClientVerification
import security.WebSessions
import server.endpoints.EndpointBase
import server.error.Errors
import server.response.WebSessionResponseData
import server.response.respondFailure
import server.response.respondSuccess

/** Exchanges a Turnstile token, sent as the `token` form parameter, for a web session. */
object WebSessionEndpoint : EndpointBase("/session/web") {
    override suspend fun RoutingContext.endpoint() {
        val verifier = ClientVerification.turnstile ?: return respondFailure(Errors.AuthenticationDisabled)
        val token = call.receiveParameters()["token"] ?: return respondFailure(Errors.MissingData)

        // The server is behind Cloudflare, which gives the address of the client in this header
        val clientIp = call.request.header("CF-Connecting-IP") ?: call.request.origin.remoteHost

        if (!verifier.verify(token, clientIp)) return respondFailure(Errors.AuthenticationFailed)

        val session = WebSessions.create()
        call.response.headers.append(HttpHeaders.CacheControl, "no-store")
        respondSuccess(WebSessionResponseData(session.token, session.expiresAt.toEpochMilli()))
    }
}
