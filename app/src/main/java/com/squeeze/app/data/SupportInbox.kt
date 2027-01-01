package com.squeeze.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.squeeze.app.MainActivity
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.notify.Reminders
import com.squeeze.core.support.RequestState
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Finds out that the team answered: while the app is open, and every so often while it is closed. */
object SupportInbox {
    /** Between looks while the app is open. */
    const val EVERY_MS = 60_000L

    private const val WORK = "support-inbox"
    private const val CHANNEL = "support_v1"
    private const val NOTE_ID = 1_030

    @Volatile
    private var lastLook = 0L

    /** Looks for replies while the app is open, at most once a minute. The bubble shows them. */
    suspend fun look(context: Context) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastLook != 0L && now - lastLook < EVERY_MS - 1_000) return
        lastLook = now
        check(context)
    }

    /** Asks the server about every open chat. @return true when the team wrote something new */
    suspend fun check(context: Context): Boolean {
        var wrote = false
        val open = SupportStore.load(context).filter { it.chat != null && it.state == RequestState.SENT }
        for (r in open) {
            val chat = r.chat ?: continue
            try {
                val got = SupportApi.read(chat, maxOf(r.seen, r.told))
                SupportStore.change(context, r.number) { now ->
                    now.heard(got.messages, got.solved).also { if (it.told > now.told) wrote = true }
                }
            } catch (e: ChatGone) {
                SupportStore.change(context, r.number) { it.copy(chat = null, state = RequestState.SOLVED, news = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // No connection: the next look finds it.
            }
        }
        return wrote
    }

    /** Keeps looking while the app is closed, for as long as a chat is open. */
    fun watch(context: Context) {
        val work = PeriodicWorkRequestBuilder<SupportWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        runCatching { WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, work) }
    }

    internal fun watching(context: Context): Boolean {
        val today = LocalDate.now().toEpochDay()
        return SupportStore.load(context).any { it.watched(today) }
    }

    internal fun stop(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
    }

    fun dismiss(context: Context) = NotificationManagerCompat.from(context).cancel(NOTE_ID)

    /** Says that there is a reply, and not what it says: a locked phone shows it to anyone. */
    internal fun notify(context: Context) {
        if (!Reminders.canPost(context)) return
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Help and support"), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = tr("When our team answers you.") },
        )
        val open = PendingIntent.getActivity(
            context, NOTE_ID,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Reminders.EXTRA_OPEN, "support"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val note = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1768FF.toInt())
            .setContentTitle(tr("Our team answered"))
            .setContentText(tr("Tap to read the reply."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTE_ID, note) }
    }
}

/** One look while the app is closed. It ends itself once no chat is open. */
class SupportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // With the app on screen the bubble or the chat itself shows the reply.
        if (SupportInbox.check(applicationContext) && !Reminders.inFront) SupportInbox.notify(applicationContext)
        if (!SupportInbox.watching(applicationContext)) SupportInbox.stop(applicationContext)
        return Result.success()
    }
}
