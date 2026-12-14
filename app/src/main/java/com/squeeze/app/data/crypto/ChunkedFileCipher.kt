package com.squeeze.app.data.crypto

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts large files (video recordings) with AES-256-GCM in fixed size chunks, so a file of
 * any length is streamed through a small buffer and never held in memory whole.
 *
 * Envelope scheme, as [DatabaseKeyManager] uses for the database: every file gets its own
 * random 256-bit data key; that key is wrapped by a caller supplied function (in practice
 * the hardware-backed Keystore key of the photo store) and only the wrapped form is written
 * into the file's header. The bulk encryption then runs in software, which keeps it fast.
 *
 * Layout:
 *  - [MAGIC] (8 bytes)
 *  - wrapped key length (int) and the wrapped key
 *  - chunk size (int)
 *  - chunks: IV (12 bytes), ciphertext length (int), ciphertext with its 16 byte tag
 *
 * Each chunk is authenticated with its index and a "last chunk" flag as associated data, so
 * chunks cannot be reordered, dropped, duplicated, or the file cut short without decryption
 * failing.
 */
object ChunkedFileCipher {

    private const val MAGIC_TAG = "SQZVID01"
    private val MAGIC = MAGIC_TAG.toByteArray(Charsets.US_ASCII)
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_BYTES = 32
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    const val DEFAULT_CHUNK = 256 * 1024
    private const val MAX_CHUNK = 8 * 1024 * 1024
    private const val MAX_WRAPPED = 4096

    /** True when [file] starts with this format's header. */
    fun isSealed(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val head = ByteArray(MAGIC.size)
            DataInputStream(input).readFully(head)
            head.contentEquals(MAGIC)
        }
    }.getOrDefault(false)

    /**
     * Encrypts [source] into [target]. Writes to a temporary file first and renames, so a crash
     * never leaves a half written [target]. [wrapKey] protects the per file data key.
     */
    fun encryptFile(source: File, target: File, wrapKey: (ByteArray) -> ByteArray, chunkSize: Int = DEFAULT_CHUNK) {
        val temp = File(target.parentFile, target.name + ".tmp")
        try {
            source.inputStream().buffered().use { input ->
                temp.outputStream().buffered().use { output -> encrypt(input, output, wrapKey, chunkSize) }
            }
            if (!temp.renameTo(target)) {
                target.delete()
                check(temp.renameTo(target))
            }
        } finally {
            temp.delete()
        }
    }

    /** Decrypts [source] into [target]; throws when the file was altered or the key is wrong. */
    fun decryptFile(source: File, target: File, unwrapKey: (ByteArray) -> ByteArray?) {
        try {
            source.inputStream().buffered().use { input ->
                target.outputStream().buffered().use { output -> decrypt(input, output, unwrapKey) }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun encrypt(input: InputStream, output: OutputStream, wrapKey: (ByteArray) -> ByteArray, chunkSize: Int = DEFAULT_CHUNK) {
        require(chunkSize in 1..MAX_CHUNK)
        val random = SecureRandom()
        val dataKey = ByteArray(KEY_BYTES).also(random::nextBytes)
        try {
            val wrapped = wrapKey(dataKey)
            val out = DataOutputStream(output)
            out.write(MAGIC)
            out.writeInt(wrapped.size)
            out.write(wrapped)
            out.writeInt(chunkSize)

            val key = SecretKeySpec(dataKey, "AES")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            var current = ByteArray(chunkSize)
            var next = ByteArray(chunkSize)
            var currentLength = readChunk(input, current)
            var index = 0L
            while (true) {
                // Read one chunk ahead, so the last chunk can be marked as last.
                val nextLength = if (currentLength < chunkSize) -1 else readChunk(input, next)
                val last = nextLength <= 0
                val iv = ByteArray(IV_BYTES).also(random::nextBytes)
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
                cipher.updateAAD(aad(index, last))
                val sealed = cipher.doFinal(current, 0, currentLength.coerceAtLeast(0))
                out.write(iv)
                out.writeInt(sealed.size)
                out.write(sealed)
                if (last) break
                val swap = current
                current = next
                next = swap
                currentLength = nextLength
                index++
            }
            out.flush()
        } finally {
            dataKey.fill(0)
        }
    }

    fun decrypt(input: InputStream, output: OutputStream, unwrapKey: (ByteArray) -> ByteArray?) {
        val inp = DataInputStream(input)
        val head = ByteArray(MAGIC.size)
        inp.readFully(head)
        check(head.contentEquals(MAGIC))
        val wrappedLength = inp.readInt()
        check(wrappedLength in 1..MAX_WRAPPED)
        val wrapped = ByteArray(wrappedLength).also(inp::readFully)
        val chunkSize = inp.readInt()
        check(chunkSize in 1..MAX_CHUNK)
        val dataKey = checkNotNull(unwrapKey(wrapped))
        try {
            val key = SecretKeySpec(dataKey, "AES")
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = ByteArray(IV_BYTES)
            val buffer = ByteArray(chunkSize + TAG_BYTES)
            var index = 0L
            while (true) {
                try {
                    inp.readFully(iv)
                } catch (e: EOFException) {
                    // The file was cut short.
                    throw IllegalStateException(e)
                }
                val length = inp.readInt()
                check(length in TAG_BYTES..chunkSize + TAG_BYTES)
                inp.readFully(buffer, 0, length)
                // A full chunk may still be the last one, so the flag decides, not the size.
                val plain = runCatching {
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
                    cipher.updateAAD(aad(index, false))
                    cipher.doFinal(buffer, 0, length)
                }.getOrNull()
                if (plain != null) {
                    output.write(plain)
                    index++
                    continue
                }
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
                cipher.updateAAD(aad(index, true))
                output.write(cipher.doFinal(buffer, 0, length))
                check(inp.read() == -1)
                break
            }
            output.flush()
        } finally {
            dataKey.fill(0)
        }
    }

    private fun readChunk(input: InputStream, into: ByteArray): Int {
        var total = 0
        while (total < into.size) {
            val n = input.read(into, total, into.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun aad(index: Long, last: Boolean): ByteArray {
        val bytes = ByteArray(9)
        for (i in 0 until 8) bytes[i] = (index ushr (56 - 8 * i)).toByte()
        bytes[8] = if (last) 1 else 0
        return bytes
    }
}
