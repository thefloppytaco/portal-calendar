package com.portal.calendar

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The short code the board shows (as a QR and as digits) so a phone can pair.
 * Lives in memory only: it expires, and a run of wrong guesses kills it.
 */
class PairingCode(private val now: () -> Long = System::currentTimeMillis) {
    private var code = ""
    private var expires = 0L
    private var wrong = 0

    /** The live code, or a new one if there is none, it is about to expire, or it was guessed at. */
    @Synchronized
    fun current(): String {
        if (code.isEmpty() || now() > expires - MIN_LEFT_MS) {
            code = "%0${DIGITS}d".format(random.nextInt(LIMIT))
            expires = now() + LIFE_MS
            wrong = 0
        }
        return code
    }

    @Synchronized
    fun accepts(attempt: String): Boolean {
        if (code.isEmpty() || now() > expires) return false
        val digits = attempt.filter { it.isDigit() }
        if (MessageDigest.isEqual(digits.toByteArray(), code.toByteArray())) return true
        if (++wrong >= MAX_WRONG) code = ""
        return false
    }

    companion object {
        const val DIGITS = 8
        private const val LIMIT = 100_000_000
        const val LIFE_MS = 10 * 60_000L
        private const val MIN_LEFT_MS = 2 * 60_000L
        const val MAX_WRONG = 10
        private val random = SecureRandom()

        fun newToken(): String {
            val b = ByteArray(32).also { random.nextBytes(it) }
            return b.joinToString("") { "%02x".format(it) }
        }

        /** Tokens are 256-bit random, so a plain hash is enough; only the hash is stored. */
        fun hash(token: String): String =
            MessageDigest.getInstance("SHA-256").digest(token.toByteArray())
                .joinToString("") { "%02x".format(it) }
    }
}
