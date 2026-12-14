package com.squeeze.app.health

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Hands the worker the app's single [HealthSync]. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface HealthSyncEntryPoint {
    fun healthSync(): HealthSync
}

/**
 * Runs [HealthSync] in the background: every hour while connected, at once when asked, and a
 * few seconds after the app goes to the background so a fresh scan or workout reaches Health
 * Connect without waiting for the hour.
 */
class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val sync = EntryPointAccessors.fromApplication(applicationContext, HealthSyncEntryPoint::class.java).healthSync()
        if (!sync.enabled) return Result.success()
        return if (runCatching { sync.sync() }.getOrDefault(false)) Result.success() else Result.retry().takeIf { runAttemptCount < MAX_RETRIES } ?: Result.success()
    }

    companion object {
        private const val PERIODIC = "health-sync"
        private const val NOW = "health-sync-now"
        private const val MAX_RETRIES = 3

        /** The hourly sync; kept if already scheduled. Also runs one straight away. */
        fun schedule(context: Context) {
            val work = WorkManager.getInstance(context)
            work.enqueueUniquePeriodicWork(
                PERIODIC,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<HealthSyncWorker>(1, TimeUnit.HOURS).build(),
            )
            now(context)
        }

        /** One sync as soon as possible, or after [delaySeconds]. */
        fun now(context: Context, delaySeconds: Long = 0) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NOW,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<HealthSyncWorker>().setInitialDelay(delaySeconds, TimeUnit.SECONDS).build(),
            )
        }

        fun cancel(context: Context) {
            val work = WorkManager.getInstance(context)
            work.cancelUniqueWork(PERIODIC)
            work.cancelUniqueWork(NOW)
        }
    }
}
