package server.endpoints

import io.ktor.http.HttpHeaders
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.request.header
import io.ktor.server.routing.RoutingContext
import security.ClientVerification
import security.WebSessions
import server.error.Errors
import server.response.respondFailure
import system.EnvironmentVariables

/**
 * An endpoint only verified clients can access:
 * - The Android and iOS apps, with an App Check token in the [APP_CHECK_HEADER] header.
 * - The web app, with a web session as a bearer token. See `WebSessionEndpoint`.
 * - Administrators, with the authentication token as a bearer token.
 */
abstract class VerifiedClientEndpointBase(endpoint: String) : EndpointModel(endpoint) {
    companion object {
        const val APP_CHECK_HEADER = "X-Firebase-AppCheck"

        private const val BEARER_KEYWORD = "Bearer "
    }

    override suspend fun call(context: RoutingContext): Unit = try {
        with(context) {
            val appCheckToken = call.request.header(APP_CHECK_HEADER)
            val bearer = call.request.header(HttpHeaders.Authorization)
                ?.takeIf { it.startsWith(BEARER_KEYWORD) }
                ?.substring(BEARER_KEYWORD.length)

            if (appCheckToken == null && bearer == null) return respondFailure(Errors.AuthenticationRequired)

            val adminToken = EnvironmentVariables.Authentication.AuthToken.value
            val verified = (bearer != null && (bearer == adminToken || WebSessions.isValid(bearer))) ||
                (appCheckToken != null && ClientVerification.appCheck?.verify(appCheckToken) == true)
            if (!verified) return respondFailure(Errors.AuthenticationFailed)

            endpoint()
        }
    } catch (_: BadRequestException) {
        context.respondFailure(Errors.MissingData)
    }
}
