package com.squeeze.app.data.db

import android.content.Context
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File

/**
 * One time, silent move of an existing database from the legacy all-zero key to the real
 * Keystore-wrapped passphrase.
 *
 * Every install before this fix had its database keyed with 32 zero bytes, because the
 * passphrase array was cleared before SQLCipher first read it. This re-keys such a file in
 * place. It is written so that no outcome loses data:
 *
 *  - The real key opens the file: done (a fresh install, or an earlier re-key).
 *  - The zero key opens it: re-key with the real passphrase, then confirm the real key
 *    opens it. If anything fails on the way, the file still opens with whichever key works,
 *    and the move is tried again on the next launch.
 *  - Neither key opens it: hand back the real key, which is what the app did before.
 */
internal object DatabaseRekey {

    private const val PREFS = "squeeze_db_state"
    private const val KEY_DONE = "real_key_v2"
    private const val LEGACY_KEY_BYTES = 32

    /** The passphrase Room should open [dbFile] with. Never returns a zeroed copy of [real]. */
    fun keyToOpen(context: Context, dbFile: File, real: ByteArray): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DONE, false)) return real
        if (!dbFile.exists()) {
            // A new database is created with the real key from the start.
            prefs.edit().putBoolean(KEY_DONE, true).commit()
            return real
        }
        if (opens(dbFile, real)) {
            prefs.edit().putBoolean(KEY_DONE, true).commit()
            return real
        }
        val legacy = ByteArray(LEGACY_KEY_BYTES)
        if (!opens(dbFile, legacy)) return real

        val rekeyed = runCatching { rekey(dbFile, legacy, real) }.isSuccess
        if (rekeyed && opens(dbFile, real)) {
            prefs.edit().putBoolean(KEY_DONE, true).commit()
            return real
        }
        // Fallback that keeps the data: stay on whichever key still opens the file.
        return if (opens(dbFile, legacy)) legacy else real
    }

    private fun opens(dbFile: File, key: ByteArray): Boolean = runCatching {
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath, key.copyOf(), null, SQLiteDatabase.OPEN_READWRITE, null, null,
        )
        try {
            db.rawQuery("SELECT count(*) FROM sqlite_master", *arrayOf<Any>()).use { it.moveToFirst() }
        } finally {
            db.close()
        }
    }.getOrDefault(false)

    private fun rekey(dbFile: File, from: ByteArray, to: ByteArray) {
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath, from.copyOf(), null, SQLiteDatabase.OPEN_READWRITE, null, null,
        )
        try {
            // Fold any write-ahead log into the main file and leave WAL mode, so the re-key
            // rewrites every page. Room turns WAL back on when it next opens the file.
            db.rawQuery("PRAGMA wal_checkpoint(FULL)", *arrayOf<Any>()).use { it.moveToFirst() }
            db.rawQuery("PRAGMA journal_mode = DELETE", *arrayOf<Any>()).use { it.moveToFirst() }
            db.changePassword(to.copyOf())
        } finally {
            db.close()
        }
    }
}
