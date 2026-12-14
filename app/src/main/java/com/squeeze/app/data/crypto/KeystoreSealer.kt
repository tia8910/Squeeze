package com.squeeze.app.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps small secrets (a key, never bulk data) with an AES-GCM key held in the Android
 * Keystore, the same hardware-backed scheme [DatabaseKeyManager] uses for the database
 * passphrase. The output is the IV length, the IV, then the sealed bytes.
 */
class KeystoreSealer(private val alias: String) {

    fun seal(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        return byteArrayOf(iv.size.toByte()) + iv + cipher.doFinal(plain)
    }

    /** Reverses [seal]; null when the bytes were not sealed by this key (or the key is gone). */
    fun open(sealed: ByteArray): ByteArray? = runCatching {
        val ivLength = sealed.first().toInt() and 0xFF
        require(ivLength > 0 && sealed.size > 1 + ivLength)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed.copyOfRange(1, 1 + ivLength)))
        cipher.doFinal(sealed, 1 + ivLength, sealed.size - 1 - ivLength)
    }.getOrNull()

    /** Deletes the Keystore key: whatever it sealed can no longer be opened. */
    fun destroy() {
        runCatching { keyStore().deleteEntry(alias) }
    }

    private fun key(): SecretKey {
        val keyStore = keyStore()
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
    }
}
