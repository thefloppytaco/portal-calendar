package com.portal.calendar

import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-encrypted backups: PBKDF2-HMAC-SHA256 to a 256-bit key, then
 * AES-GCM, which also detects a damaged file. The text form is
 * `PORTALHUBENC1:<iterations>:<salt>:<iv>:<ciphertext>`, parts in base64.
 *
 * The nightly job has no one to ask for the password, so the Portal keeps the
 * derived [Key], never the password. Lose the password and the backup is lost.
 */
object BackupCrypto {
    private const val MAGIC = "PORTALHUBENC1"
    const val ITERATIONS = 310_000
    private const val MAX_ITERATIONS = 5_000_000
    private val random = SecureRandom()

    class Key(val bytes: ByteArray, val salt: ByteArray, val iterations: Int)

    fun newKey(password: String, iterations: Int = ITERATIONS): Key =
        derive(password, ByteArray(16).also { random.nextBytes(it) }, iterations)

    private fun derive(password: String, salt: ByteArray, iterations: Int): Key {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return Key(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded,
            salt, iterations)
    }

    private fun cipher(mode: Int, key: Key, iv: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key.bytes, "AES"), GCMParameterSpec(128, iv))
            updateAAD("$MAGIC:${key.iterations}".toByteArray())
        }

    fun seal(text: String, key: Key): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val sealed = cipher(Cipher.ENCRYPT_MODE, key, iv).doFinal(text.toByteArray(Charsets.UTF_8))
        val b = Base64.getEncoder()
        return listOf(MAGIC, key.iterations.toString(), b.encodeToString(key.salt),
            b.encodeToString(iv), b.encodeToString(sealed)).joinToString(":")
    }

    fun open(blob: String, password: String): String {
        val p = blob.trim().split(":")
        if (p.size != 5 || p[0] != MAGIC)
            throw IllegalArgumentException("that isn't an encrypted PortalHub backup")
        // Android rejects an empty password in a way that would read as a damaged file.
        if (password.isEmpty()) throw IllegalArgumentException("enter the password for that backup")
        try {
            val b = Base64.getDecoder()
            val iterations = p[1].toInt()
            require(iterations in 1..MAX_ITERATIONS)
            val key = derive(password, b.decode(p[2]), iterations)
            return String(cipher(Cipher.DECRYPT_MODE, key, b.decode(p[3])).doFinal(b.decode(p[4])), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            throw IllegalArgumentException("wrong password, or the backup file is damaged")
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("the backup file is damaged")
        }
    }
}
