package com.example.core

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.LocalTriadTaskRunner
import com.example.data.LocalTriadTaskStore
import com.example.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

private const val WORKER_TAG = "LocalTriadWorker"
private const val UNIQUE_PERIODIC_WORK = "enoc_local_triad_periodic"
private const val UNIQUE_IMMEDIATE_WORK = "enoc_local_triad_immediate"
private const val MAX_TASKS_PER_ROUND = 10

/**
 * 100% offline, Google Play-compliant background worker powered by WorkManager.
 * Uses `NetworkType.NOT_REQUIRED` so the 3×3 Local Triad can finish pending tasks
 * even when the app is closed and the device has no Internet connection.
 */
class LocalTriadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = LocalTriadTaskStore(applicationContext)
        val queue = store.reloadFromDisk()
        val pending = store.readPendingTasksSnapshot().take(MAX_TASKS_PER_ROUND)
        if (pending.isEmpty()) {
            runCatching { store.runSleepTimeConsolidation() }
            return Result.success()
        }

        var completedCount = 0
        var lastTitle = ""
        for (task in pending) {
            try {
                LocalTriadTaskRunner.executeTask(
                    context = applicationContext,
                    store = store,
                    task = task,
                    executedBy = "Worker local offline",
                    language = AppLanguage.ES,
                )
                completedCount++
                lastTitle = task.title
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(WORKER_TAG, "Failed executing local triad task ${task.id}", e)
            }
        }

        if (completedCount > 0) {
            store.recordRoundSummary(completedCount)
        }
        runCatching { store.runSleepTimeConsolidation() }

        if (completedCount > 0 && queue.notifyOnComplete) {
            val title = if (completedCount == 1) {
                "Tríada Local completó una tarea"
            } else {
                "Tríada Local completó $completedCount tareas"
            }
            val body = if (completedCount == 1) {
                "«$lastTitle» ya está marcada como Realizada en Tareas → Tríada."
            } else {
                "Revisa los informes y citas cruzadas en Tareas → Tríada."
            }
            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_TASKS,
                notificationId = UNIQUE_PERIODIC_WORK.hashCode() + completedCount,
                title = title,
                body = body,
            )
        }

        return Result.success()
    }
}

object LocalTriadScheduler {

    private val offlineConstraints: Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
        .build()

    fun syncPeriodicSchedule(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!enabled) {
            wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
            return
        }
        val req = PeriodicWorkRequestBuilder<LocalTriadWorker>(15, TimeUnit.MINUTES)
            .setConstraints(offlineConstraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            req,
        )
    }

    fun enqueueImmediateRun(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val req = OneTimeWorkRequestBuilder<LocalTriadWorker>()
            .setConstraints(offlineConstraints)
            .build()
        wm.enqueueUniqueWork(
            UNIQUE_IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            req,
        )
    }
}
