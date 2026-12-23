package security

import system.EnvironmentVariables

/**
 * The verifiers of the clients that may access protected resources. Each one is null when its environment variable
 * isn't set, and then that kind of client can't be verified.
 */
object ClientVerification {
    var appCheck: AppCheckVerifier? = EnvironmentVariables.Security.FirebaseProjectNumber.value
        ?.takeIf { it.isNotBlank() }
        ?.let { AppCheckVerifier(it) }

    var turnstile: TurnstileVerifier? = EnvironmentVariables.Security.TurnstileSecret.value
        ?.takeIf { it.isNotBlank() }
        ?.let(::CloudflareTurnstileVerifier)
}
