package com.squeeze.app.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.MessageDigest
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores scan photographs, encrypted, in the app's private storage.
 *
 * The photographs are the most sensitive thing this app touches — more so than the numbers
 * derived from them — so they get the same protection the measurement database gets rather
 * than being dropped in a folder as plain JPEGs. A key in the Android Keystore encrypts each
 * file with AES-GCM; the key material never leaves the secure hardware, so the files are
 * unreadable if the storage is recovered from a lost device.
 *
 * They live in `filesDir`, which is private to the app and excluded from the media store, so
 * they never appear in the gallery and no other app can read them. `allowBackup="false"` in
 * the manifest keeps them out of cloud backups too.
 *
 * Photos are deleted with the measurement they belong to. There is no orphan sweep because
 * there is no path that creates one: the file is written before the row and removed with it.
 */
@Singleton
class ScanPhotoStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val directory: File
        get() = File(context.filesDir, DIRECTORY).apply { mkdirs() }

    /**
     * Encrypts and writes [bitmap], returning the id to store on the measurement.
     *
     * Returns null on failure rather than throwing. A photograph that cannot be saved must
     * not cost the user the measurement it came from — the numbers are the point, the image
     * is a record of how they were obtained.
     */
    fun save(bitmap: Bitmap): String? = runCatching {
        val id = UUID.randomUUID().toString()

        // Re-encoded rather than stored raw. A modern phone camera frame is several
        // megabytes and nothing here needs that: the measurement was already taken, and what
        // remains is a visual record the user looks back at on a phone screen.
        // Capped as well: a full-size camera frame is kept at a size a phone screen shows.
        val longest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (longest > MAX_EDGE) {
            val k = MAX_EDGE.toFloat() / longest
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * k).toInt().coerceAtLeast(1), (bitmap.height * k).toInt().coerceAtLeast(1), true)
        } else {
            bitmap
        }
        val jpeg = try {
            java.io.ByteArrayOutputStream().use { stream ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
                stream.toByteArray()
            }
        } finally {
            // Only the copy made here; the caller's bitmap is theirs.
            if (scaled !== bitmap) scaled.recycle()
        }

        File(directory, id).writeBytes(encrypt(jpeg))
        id
    }.getOrNull()

    /**
     * Encrypts [plain] with the photo key: the IV length, the IV, then the AES-GCM payload.
     * Used for other small private files too, such as video check reports.
     */
    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        // The IV is generated per file by the cipher and prefixed to the payload. It is not
        // secret, and reusing one across files with the same key would be the classic GCM
        // failure.
        val iv = cipher.iv
        return byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(plain)
    }

    /** Reverses [encrypt]; null when the bytes are not a payload this key wrote. */
    fun decrypt(payload: ByteArray): ByteArray? = runCatching {
        val ivLength = payload.firstOrNull()?.toInt()?.and(0xFF) ?: return null
        if (ivLength <= 0 || payload.size <= 1 + ivLength) return null
        val iv = payload.copyOfRange(1, 1 + ivLength)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
        cipher.doFinal(payload, 1 + ivLength, payload.size - 1 - ivLength)
    }.getOrNull()

    /**
     * Decrypts a stored photograph, or null when it is missing or unreadable.
     *
     * Decoded subsampled so neither edge passes [maxDimension] by more than a factor of two:
     * older photos were stored at the camera's full size.
     */
    fun load(id: String, maxDimension: Int = MAX_EDGE): Bitmap? = runCatching {
        val file = File(directory, id)
        if (!file.exists()) return null

        file.inputStream().use { input ->
            val ivLength = input.read()
            if (ivLength <= 0) return null

            val iv = ByteArray(ivLength)
            if (input.read(iv) != ivLength) return null

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))

            val plain = cipher.doFinal(input.readBytes())
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(plain, 0, plain.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxDimension || bounds.outHeight / (sample * 2) >= maxDimension) {
                sample *= 2
            }
            BitmapFactory.decodeByteArray(plain, 0, plain.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }.getOrNull()

    /**
     * SHA-256 of a stored photograph's decrypted bytes, as lowercase hex.
     *
     * Of the plaintext, not of the file. Each write uses a fresh IV under a per-device
     * Keystore key, so the same photograph produces different ciphertext on two devices and
     * even on two saves — a hash of the file would change when nothing about the image did,
     * and every corpus label pointing at it would become a dangling reference.
     *
     * Hashed from the raw decrypted JPEG rather than from a decoded bitmap, because decoding
     * is lossy in a way that varies with the platform: the same file decoded on two Android
     * versions can differ by a pixel, and the identity of a photograph must not depend on
     * which phone is asking.
     *
     * @return null when the photograph is missing or cannot be decrypted
     */
    fun pixelHash(id: String): String? = runCatching {
        val file = File(directory, id)
        if (!file.exists()) return null

        file.inputStream().use { input ->
            val ivLength = input.read()
            if (ivLength <= 0) return null

            val iv = ByteArray(ivLength)
            if (input.read(iv) != ivLength) return null

            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))

            MessageDigest.getInstance("SHA-256")
                .digest(cipher.doFinal(input.readBytes()))
                .joinToString("") { byte -> "%02x".format(byte) }
        }
    }.getOrNull()

    /** Removes a stored photograph. Safe to call for an id that no longer exists. */
    fun delete(id: String) {
        runCatching { File(directory, id).delete() }
    }

    /**
     * The wrapping key, created on first use.
     *
     * Deliberately not requiring user authentication for each use. The app already gates
     * itself behind a biometric prompt at launch, and a per-operation requirement would make
     * the history screen prompt for a fingerprint on every scroll.
     */
    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)
            ?.secretKey
            ?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val DIRECTORY = "scan_photos"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEYSTORE_ALIAS = "squeeze_photo_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val JPEG_QUALITY = 85

        /** Longest edge a photo is stored and shown at. */
        const val MAX_EDGE = 1600
    }
}
