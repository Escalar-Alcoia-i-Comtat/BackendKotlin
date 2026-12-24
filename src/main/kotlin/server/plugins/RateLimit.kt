package server.plugins

import Logger
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.application.ApplicationCall
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimitConfig
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.RateLimitProviderConfig
import io.ktor.server.request.header
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.minutes
import system.EnvironmentVariables

/** Requests for sector images, which are the ones worth collecting. */
val SectorImagesRateLimit = RateLimitName("sector-images")

/** Requests for web sessions, which make the server ask Cloudflare. */
val WebSessionsRateLimit = RateLimitName("web-sessions")

private const val DEFAULT_REQUESTS_PER_MINUTE = 600
private const val DEFAULT_IMAGES_PER_MINUTE = 120
private const val SESSIONS_PER_MINUTE = 20

/** When each client was last reported, so the log isn't flooded. */
private val reported = ConcurrentHashMap<String, Long>()
private const val REPORT_EVERY_MILLIS = 60_000L
private const val MAXIMUM_REPORTED = 10_000

/**
 * The address of the client. The server is behind Cloudflare and a reverse proxy, so the connection's address is the
 * proxy's. Note that these headers could be forged by whoever reaches the server without going through them.
 */
fun ApplicationCall.clientAddress(): String =
    request.header("CF-Connecting-IP")
        ?: request.header("X-Real-IP")
        ?: request.header(HttpHeaders.XForwardedFor)?.substringAfterLast(',')?.trim()
        ?: request.origin.remoteAddress

/** Administrators import many files at once, and browsers send a preflight before each request. */
private fun ApplicationCall.isExempt(): Boolean {
    if (request.httpMethod == HttpMethod.Options) return true
    val authToken = EnvironmentVariables.Authentication.AuthToken.value ?: return false
    return request.header(HttpHeaders.Authorization) == "Bearer $authToken"
}

private fun RateLimitProviderConfig.perClient(limit: Int) {
    rateLimiter(limit = limit, refillPeriod = 1.minutes)
    requestKey { call -> call.clientAddress() }
    requestWeight { call, _ -> if (call.isExempt()) 0 else 1 }
}

/** Limits how fast each client can make requests, to slow down the massive collection of data. */
fun RateLimitConfig.configureRateLimits() {
    val requests = EnvironmentVariables.Security.RateLimitRequests.value?.toIntOrNull() ?: DEFAULT_REQUESTS_PER_MINUTE
    val images = EnvironmentVariables.Security.RateLimitImages.value?.toIntOrNull() ?: DEFAULT_IMAGES_PER_MINUTE

    global { perClient(requests) }
    register(SectorImagesRateLimit) { perClient(images) }
    register(WebSessionsRateLimit) { perClient(SESSIONS_PER_MINUTE) }
}

/** Logs that a client has been limited, at most once a minute for each. */
fun reportRateLimited(call: ApplicationCall) {
    val client = call.clientAddress()
    val now = System.currentTimeMillis()
    if (reported.size >= MAXIMUM_REPORTED) reported.clear()
    val last = reported.put(client, now)
    if (last == null || now - last >= REPORT_EVERY_MILLIS) {
        Logger.warn("Too many requests from $client, the last one to ${call.request.path()}")
    } else {
        reported[client] = last
    }
}
