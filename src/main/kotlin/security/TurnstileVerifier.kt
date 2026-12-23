package security

import KoverIgnore
import Logger
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Verifies the tokens of Cloudflare Turnstile, the check the web app passes instead of App Check. */
fun interface TurnstileVerifier {
    /**
     * @param token The token the widget gave to the client.
     * @param clientIp The IP address of the client, if known.
     */
    suspend fun verify(token: String, clientIp: String?): Boolean
}

/** Asks Cloudflare whether a token is valid. Tokens can only be checked once. */
@KoverIgnore
class CloudflareTurnstileVerifier(private val secret: String) : TurnstileVerifier {
    private val client = HttpClient(CIO)

    override suspend fun verify(token: String, clientIp: String?): Boolean = try {
        val response = client.submitForm(
            url = "https://challenges.cloudflare.com/turnstile/v0/siteverify",
            formParameters = parameters {
                append("secret", secret)
                append("response", token)
                clientIp?.let { append("remoteip", it) }
            }
        )
        Json.parseToJsonElement(response.bodyAsText()).jsonObject["success"]?.jsonPrimitive?.boolean == true
    } catch (e: Exception) {
        Logger.error("Could not verify a Turnstile token", e)
        false
    }
}
