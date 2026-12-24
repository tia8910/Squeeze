package com.squeeze.app.scan

import android.content.Context
import com.google.mediapipe.tasks.core.BaseOptions
import java.io.File
import java.nio.ByteBuffer

/**
 * The files the body readers work from, each copied out of the app once and then left alone.
 *
 * Given an asset's name, MediaPipe copies it to its own cache every time a reader is made, over the
 * copy that is there, while readers made earlier still read from that very file. For that moment
 * the file is empty or short, and an earlier reader that looks at it is stopped by the phone with
 * SIGBUS, which no Kotlin code can catch. The video check makes two readers at the same time, one
 * for the coach and one for the person, and a scan makes one while another may still be open. A
 * phone with no space left has the same end: the copy stays short.
 *
 * Given a full path MediaPipe reads the file where it is. So the copy is made here, under another
 * name until it is whole, and never written again.
 */
internal object ReaderFile {
    private const val FOLDER = "readers"

    /** The options for a reader of [asset]. */
    fun options(context: Context, asset: String): BaseOptions {
        val file = runCatching { copy(context, asset) }.getOrNull()
        val builder = BaseOptions.builder()
        // No room for a copy: the reader holds the file in memory instead.
        return if (file != null) builder.setModelAssetPath(file.absolutePath).build() else builder.setModelAssetBuffer(bytes(context, asset)).build()
    }

    @Synchronized
    private fun copy(context: Context, asset: String): File {
        val folder = File(context.noBackupFilesDir, FOLDER)
        // A new install or update can bring another file under the same name.
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val file = File(folder, "$installed-$asset")
        if (file.exists()) return file
        folder.mkdirs()
        // Left by an older version of the app. A file still open somewhere stays readable there.
        folder.listFiles()?.filterNot { it.name.startsWith("$installed-") && !it.name.endsWith(PART) }?.forEach { it.delete() }
        File(context.cacheDir, "mediapipe_asset_cache").deleteRecursively()
        val part = File(folder, file.name + PART)
        try {
            context.assets.open(asset).use { input ->
                part.outputStream().use { out ->
                    input.copyTo(out)
                    out.fd.sync()
                }
            }
            check(part.renameTo(file))
        } finally {
            part.delete()
        }
        return file
    }

    private fun bytes(context: Context, asset: String): ByteBuffer {
        val all = context.assets.open(asset).use { it.readBytes() }
        return ByteBuffer.allocateDirect(all.size).apply { put(all); rewind() }
    }

    private const val PART = ".part"
}
