package security

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Short-lived tokens given to the web app once it has passed Turnstile.
 *
 * They're signed with a key generated on start-up, so nothing needs to be stored, and restarting the server only means
 * that web clients have to verify again.
 */
object WebSessions {
    private const val ALGORITHM = "HmacSHA256"
    private const val KEY_SIZE = 32

    val DURATION: Duration = Duration.ofHours(6)

    private val key = SecretKeySpec(ByteArray(KEY_SIZE).also(SecureRandom()::nextBytes), ALGORITHM)

    /** A token and the moment it stops being valid. */
    data class Session(val token: String, val expiresAt: Instant)

    private fun sign(value: String): String {
        val mac = Mac.getInstance(ALGORITHM).apply { init(key) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(value.toByteArray()))
    }

    fun create(now: Instant = Instant.now()): Session {
        val expiresAt = now.plus(DURATION)
        val expiry = expiresAt.epochSecond.toString()
        return Session("$expiry.${sign(expiry)}", expiresAt)
    }

    fun isValid(token: String, now: Instant = Instant.now()): Boolean {
        val expiry = token.substringBefore('.')
        val signature = token.substringAfter('.', "")
        if (!MessageDigest.isEqual(signature.toByteArray(), sign(expiry).toByteArray())) return false
        return expiry.toLongOrNull()?.let { now.epochSecond < it } == true
    }
}
