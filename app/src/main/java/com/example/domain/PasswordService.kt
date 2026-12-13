package com.example.domain

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class PasswordCredentials(
    val salt: String,
    val hash: String
)

/**
 * PBKDF2-HMAC-SHA256 Passwort-/PIN-Hashing kompatibel ab Android API 24.
 */
object PasswordService {
    const val MINIMUM_ADMIN_LENGTH = 8
    private const val ITERATIONS = 100_000
    private const val SALT_LENGTH = 16
    private const val HASH_LENGTH = 32

    suspend fun hashPassword(password: String): PasswordCredentials =
        withContext(Dispatchers.Default) {
            val salt = ByteArray(SALT_LENGTH).also { SecureRandom().nextBytes(it) }
            val hash = deriveKey(password.toByteArray(Charsets.UTF_8), salt, ITERATIONS)
            val flags = Base64.URL_SAFE or Base64.NO_WRAP
            PasswordCredentials(
                salt = Base64.encodeToString(salt, flags),
                hash = Base64.encodeToString(hash, flags)
            )
        }

    suspend fun verifyPassword(password: String, credentials: PasswordCredentials): Boolean =
        withContext(Dispatchers.Default) {
            val flags = Base64.URL_SAFE or Base64.NO_WRAP
            val salt = runCatching { Base64.decode(credentials.salt, flags) }.getOrNull()
                ?: throw IllegalArgumentException("Zugangsdaten sind beschädigt.")
            val expected = runCatching { Base64.decode(credentials.hash, flags) }.getOrNull()
                ?: throw IllegalArgumentException("Zugangsdaten sind beschädigt.")
            if (salt.size != SALT_LENGTH || expected.size != HASH_LENGTH) {
                throw IllegalArgumentException("Zugangsdaten sind beschädigt.")
            }
            val actual = deriveKey(password.toByteArray(Charsets.UTF_8), salt, ITERATIONS)
            MessageDigest.isEqual(expected, actual)
        }

    private fun deriveKey(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(password, "HmacSHA256"))
        }
        val block = ByteArray(salt.size + 4)
        System.arraycopy(salt, 0, block, 0, salt.size)
        block[salt.size + 3] = 1
        var current = mac.doFinal(block)
        val result = current.copyOf()
        for (i in 1 until iterations) {
            current = mac.doFinal(current)
            for (j in result.indices) {
                result[j] = (result[j].toInt() xor current[j].toInt()).toByte()
            }
        }
        return result
    }
}
