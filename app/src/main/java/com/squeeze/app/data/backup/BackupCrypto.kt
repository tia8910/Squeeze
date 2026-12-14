package com.squeeze.app.data.backup

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** The backup in Drive is sealed with a backup password and none (or no stored key) fits yet. */
class BackupPasswordNeeded : Exception("This backup is locked with a password.")

/** The password typed does not open the backup. Nothing was changed. */
class WrongBackupPassword : Exception("Wrong password. Nothing was changed.")

/**
 * A key derived from the backup password, with the salt and rounds it was derived with. This is
 * what the phone keeps (wrapped by the Keystore) so automatic backups need no typing; the
 * password itself is not kept.
 */
class PasswordKey(val key: ByteArray, val salt: ByteArray, val iterations: Int)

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
 *
 * **Optional password.** When the user sets a backup password the file is sealed in a second
 * mode instead ("mode": "password", version 2): the key comes from PBKDF2 over the password with
 * [PASSWORD_ITERATIONS] rounds and a random salt in the header, so only someone who knows the
 * password can open it. Files from before (version 1, account mode) still open as they did.
 */
internal object BackupCrypto {

    private const val MAGIC = "squeeze-backup"
    private const val CIPHER = "AES/GCM/NoPadding"
    private const val KDF = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    private const val MODE_PASSWORD = "password"
    private const val PASSWORD_AAD = MAGIC + "|" + MODE_PASSWORD

    /** Rounds for a password key: above the 210,000 floor, and still quick enough on an older phone. */
    const val PASSWORD_ITERATIONS = 310_000

    /** A header asking for more rounds than this is refused rather than tying up the phone. */
    private const val MAX_ITERATIONS = 5_000_000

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
        if (needsPassword(sealed)) throw BackupPasswordNeeded()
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

    /** True when the sealed backup [text] needs the backup password. */
    fun needsPassword(text: String): Boolean =
        runCatching { JSONObject(text).optString("mode") == MODE_PASSWORD }.getOrDefault(false)

    /** Derives a new password key with a fresh random salt. Slow on purpose: call off the main thread. */
    fun deriveNew(password: CharArray): PasswordKey {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        return PasswordKey(derive(password, salt, PASSWORD_ITERATIONS), salt, PASSWORD_ITERATIONS)
    }

    /** Seals [plain] with a password key: version 2, the salt and rounds in the header. */
    fun sealWithPassword(plain: String, key: PasswordKey): String {
        val iv = ByteArray(IV_BYTES).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key.key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(PASSWORD_AAD.toByteArray())
        val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return JSONObject()
            .put("magic", MAGIC)
            .put("v", 2)
            .put("mode", MODE_PASSWORD)
            .put("cipher", "AES-256-GCM")
            .put("kdf", KDF)
            .put("iter", key.iterations)
            .put("salt", b64(key.salt))
            .put("iv", b64(iv))
            .put("data", b64(sealed))
            .toString()
    }

    /**
     * Opens a password sealed backup with the key this phone keeps, when it was derived with the
     * same salt and rounds. Null when there is no such key or it does not fit.
     */
    fun openWithStoredKey(sealed: String, key: PasswordKey?): String? {
        key ?: return null
        val root = JSONObject(sealed)
        if (!unb64(root.getString("salt")).contentEquals(key.salt)) return null
        if (root.optInt("iter") != key.iterations) return null
        return decryptPassword(root, key.key)
    }

    /**
     * Opens a password sealed backup with [password]. Returns the text and the key it derived,
     * so the phone can keep backing up under the same password. Throws [WrongBackupPassword].
     */
    fun openWithPassword(sealed: String, password: CharArray): Pair<String, PasswordKey> {
        val root = JSONObject(sealed)
        val salt = unb64(root.getString("salt"))
        val iterations = root.optInt("iter", PASSWORD_ITERATIONS)
        if (iterations !in 1..MAX_ITERATIONS) throw WrongBackupPassword()
        val key = derive(password, salt, iterations)
        val plain = decryptPassword(root, key) ?: run {
            key.fill(0)
            throw WrongBackupPassword()
        }
        return plain to PasswordKey(key, salt, iterations)
    }

    private fun decryptPassword(root: JSONObject, key: ByteArray): String? = runCatching {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, unb64(root.getString("iv"))))
        cipher.updateAAD(PASSWORD_AAD.toByteArray())
        String(cipher.doFinal(unb64(root.getString("data"))), Charsets.UTF_8)
    }.getOrNull()

    private fun derive(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            return SecretKeyFactory.getInstance(KDF).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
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
