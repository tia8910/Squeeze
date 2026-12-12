package com.squeeze.app.data.backup

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Seals the backup before it goes to Drive, so the file is not readable as plain JSON.
 *
 * AES-256-GCM with a key stretched (PBKDF2, SHA-256) from the signed-in Google account and a
 * random salt kept in the file's header. A new phone signed in to the same account derives the
 * same key, so a restore needs nothing more from the user.
 *
 * What this protects against: someone who gets the file itself (a Drive export, a copy that
 * leaks) without knowing whose account it came from. What it does not: anyone who knows the
 * account and can also reach its app folder. The key is derived from an identity, not from a
 * secret only the user holds; there is no passphrase to forget, which is the point for a
 * backup most people restore once, years later.
 */
internal object BackupCrypto {

    private const val MAGIC = "squeeze-backup"
    private const val CIPHER = "AES/GCM/NoPadding"
    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** True when [text] is a sealed backup rather than the plain JSON older versions wrote. */
    fun isSealed(text: String): Boolean =
        runCatching { JSONObject(text).optString("magic") == MAGIC }.getOrDefault(false)

    fun seal(plain: String, identity: String): String {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, key(identity, salt, ITERATIONS), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MAGIC.toByteArray())
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("magic", MAGIC)
            .put("v", 1)
            .put("cipher", "AES-256-GCM")
            .put("kdf", KDF)
            .put("iter", ITERATIONS)
            .put("salt", b64(salt))
            .put("iv", b64(iv))
            .put("data", b64(sealed))
            .toString()
    }

    /**
     * Opens a sealed backup with the first identity that fits; GCM's tag says which one does.
     * Throws when none does, so a wrong account never restores garbage.
     */
    fun open(sealed: String, identities: List<String>): String {
        val root = JSONObject(sealed)
        val salt = unb64(root.getString("salt"))
        val iv = unb64(root.getString("iv"))
        val data = unb64(root.getString("data"))
        val iterations = root.optInt("iter", ITERATIONS)
        identities.distinct().forEach { identity ->
            val plain = runCatching {
                val cipher = Cipher.getInstance(CIPHER)
                cipher.init(Cipher.DECRYPT_MODE, key(identity, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
                cipher.updateAAD(MAGIC.toByteArray())
                String(cipher.doFinal(data), Charsets.UTF_8)
            }.getOrNull()
            if (plain != null) return plain
        }
        throw IllegalStateException("This backup belongs to another Google account. Sign in with that account to restore it.")
    }

    private fun key(identity: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(identity.trim().lowercase().toCharArray(), salt, iterations, 256)
        val bytes = SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(bytes, "AES")
    }

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(text: String): ByteArray = Base64.decode(text, Base64.NO_WRAP)
}
