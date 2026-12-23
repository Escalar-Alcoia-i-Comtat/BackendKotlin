package server.response

import kotlinx.serialization.Serializable

/**
 * A session for the web app.
 * @param token To be sent as a bearer token.
 * @param expiresAt When the token stops being valid, in milliseconds since the epoch.
 */
@Serializable
data class WebSessionResponseData(
    val token: String,
    val expiresAt: Long
) : ResponseData
