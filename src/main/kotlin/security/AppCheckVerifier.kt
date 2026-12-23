package security

import com.auth0.jwk.JwkProvider
import com.auth0.jwk.JwkProviderBuilder
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.net.URI
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Verifies Firebase App Check tokens, which prove that a request comes from a genuine build of the app.
 *
 * See https://firebase.google.com/docs/app-check/custom-resource-backend
 *
 * @param projectNumber The number of the Firebase project the apps belong to.
 * @param keys The provider of the keys App Check signs its tokens with.
 */
class AppCheckVerifier(
    private val projectNumber: String,
    private val keys: JwkProvider = googleKeys()
) {
    companion object {
        private const val JWKS_URL = "https://firebaseappcheck.googleapis.com/v1/jwks"
        private const val ISSUER_PREFIX = "https://firebaseappcheck.googleapis.com/"
        private const val CACHED_KEYS = 10L
        private const val CACHE_HOURS = 6L
        private const val FETCHES_PER_MINUTE = 10L

        private fun googleKeys(): JwkProvider = JwkProviderBuilder(URI(JWKS_URL).toURL())
            .cached(CACHED_KEYS, CACHE_HOURS, TimeUnit.HOURS)
            .rateLimited(FETCHES_PER_MINUTE, 1, TimeUnit.MINUTES)
            .build()
    }

    /** Whether [token] is a valid, unexpired App Check token of this project. */
    suspend fun verify(token: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val key = keys.get(JWT.decode(token).keyId).publicKey as RSAPublicKey
            JWT.require(Algorithm.RSA256(key, null))
                .withIssuer(ISSUER_PREFIX + projectNumber)
                .withAudience("projects/$projectNumber")
                .withClaimPresence("exp")
                .build()
                .verify(token)
        }.isSuccess
    }
}
