package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.EnocAiService
import com.example.data.EnocDriveBridgeClient
import com.example.data.LibraryDocument
import com.example.data.MemoryItem
import com.example.data.PersistentTask
import com.example.data.TaskRecurrence
import com.example.data.TaskStatus
import com.example.data.TaskType
import com.example.data.UserSettings
import com.example.i18n.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val WORKER_TAG = "EnocTaskWorker"

object TaskExecutionHeader {
    const val EXECUTOR_ANDROID = "Android · WorkManager (Opción A)"
    const val EXECUTOR_CLOUD = "Nube · GitHub Actions (Opción B)"
    const val EXECUTOR_APP = "App · Enoc (Manual)"

    private val TS_REGEX = Regex("""ts=(\d{10,})""")
    private const val DAILY_COOLDOWN_MS = 20L * 60L * 60L * 1000L
    private const val WEEKLY_COOLDOWN_MS = (6L * 24L + 20L) * 60L * 60L * 1000L
    private const val STALE_RUNNING_MS = 10L * 60L * 1000L

    fun formatResult(
        executorLabel: String,
        modelUsed: String,
        body: String,
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestampMs))
        val safeModel = modelUsed.trim().ifBlank { "Enoc" }.take(60)
        val header = "> **Ejecución:** $executorLabel | $dateStr | $safeModel | ts=$timestampMs"
        return "$header\n\n${body.trim()}".take(15_000)
    }

    fun extractLastTimestampMs(lastResult: String): Long? {
        return TS_REGEX.find(lastResult.take(260))?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    /**
     * Returns (label, useGoldAccent) for UI badge display, or null if no recognized header is present.
     */
    fun extractExecutorBadge(lastResult: String): Pair<String, Boolean>? {
        val head = lastResult.take(220)
        return when {
            head.contains("GitHub Actions") || head.contains("Opción B") -> "Nube · B" to true
            head.contains("WorkManager") || head.contains("Opción A") -> "Teléfono · A" to false
            head.contains("App · Enoc") || head.contains("(Manual)") -> "App · Manual" to false
            else -> null
        }
    }

    fun stripTechnicalTimestamp(lastResult: String): String {
        return lastResult.replaceFirst(Regex("""\s*\|\s*ts=\d{10,}"""), "")
    }

    fun isWithinRecurrenceCooldown(recurrence: String, lastRunMs: Long, nowMs: Long): Boolean {
        if (lastRunMs <= 0L) return false
        val elapsed = nowMs - lastRunMs
        return when (recurrence) {
            TaskRecurrence.DAILY.name -> elapsed < DAILY_COOLDOWN_MS
            TaskRecurrence.WEEKLY.name -> elapsed < WEEKLY_COOLDOWN_MS
            else -> false
        }
    }

    fun isActivelyClaimed(status: String, updatedAtMs: Long, nowMs: Long): Boolean {
        if (status != TaskStatus.RUNNING.name) return false
        if (updatedAtMs <= 0L) return false
        return (nowMs - updatedAtMs) < STALE_RUNNING_MS
    }
}

object NotificationHelper {
    const val CHANNEL_TASKS = "enoc_persistent_tasks"
    const val CHANNEL_SENTINEL = "enoc_sentinel_alerts"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val taskChannel = NotificationChannel(
                CHANNEL_TASKS,
                "Enoc · Tareas Persistentes",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Recordatorios y ejecución automática en segundo plano (Opción A)"
            }
            val sentinelChannel = NotificationChannel(
                CHANNEL_SENTINEL,
                "Enoc · Sentinel y Aprobaciones",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas de supervisión humana y eventos en tiempo real"
            }
            manager.createNotificationChannel(taskChannel)
            manager.createNotificationChannel(sentinelChannel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
    ): Boolean {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return false
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (channelId == CHANNEL_SENTINEL) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

/**
 * Option A (Hybrid Execution): Real Android background worker powered by WorkManager.
 * Fires ONLY when the device has an active internet connection (even with the app closed),
 * claims the task in Firestore to coordinate with Option B (GitHub Actions Cloud Worker),
 * runs EnocAiService.runPersistentTask with live zero-key web search + AI rotation,
 * persists the result & audit log, and posts a local notification.
 */
class EnocTaskWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID).orEmpty()
        val userId = inputData.getString(KEY_USER_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE) ?: "Tarea de Enoc"
        val instruction = inputData.getString(KEY_INSTRUCTION) ?: "Tu tarea programada está lista para revisión."
        val requiresApproval = inputData.getBoolean(KEY_REQUIRES_APPROVAL, false)
        val languageCode = inputData.getString(KEY_LANGUAGE_CODE) ?: "ES"
        val notifId = inputData.getInt(KEY_NOTIF_ID, taskId.hashCode())

        // Sentinel governance: never auto-execute tasks requiring human approval.
        if (requiresApproval) {
            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_SENTINEL,
                notificationId = notifId,
                title = "Sentinel requiere aprobación: $title",
                body = instruction.take(180),
            )
            return Result.success()
        }

        // Legacy work requests without IDs fall back to notification only.
        if (taskId.isBlank() || userId.isBlank()) {
            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_TASKS,
                notificationId = notifId,
                title = "Tarea persistente: $title",
                body = instruction.take(180),
            )
            return Result.success()
        }

        // Ensure Firebase + App Check are ready during cold headless background process start.
        try {
            configureAppCheck(applicationContext, null)
        } catch (e: Exception) {
            Log.w(WORKER_TAG, "App Check warm-up warning in background worker", e)
        }

        val currentUid = try {
            Firebase.auth.currentUser?.uid
        } catch (e: Exception) {
            Log.w(WORKER_TAG, "Auth unavailable in background worker", e)
            null
        }
        if (currentUid.isNullOrBlank() || currentUid != userId) {
            Log.i(WORKER_TAG, "Skipping Option A execution: signed-in user does not match task owner.")
            return Result.success()
        }

        val db = FirebaseFirestore.getInstance(
            applicationContext.getString(R.string.firestore_database_id)
        )
        val taskRef = db.collection("users").document(userId).collection("tasks").document(taskId)
        val nowMs = System.currentTimeMillis()

        val taskSnap = try {
            taskRef.get().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(WORKER_TAG, "Failed fetching task $taskId; retrying later", e)
            return if (runAttemptCount < 2) Result.retry() else Result.success()
        }

        if (!taskSnap.exists()) {
            return Result.success()
        }

        val task = taskSnap.toObject(PersistentTask::class.java)?.copy(id = taskSnap.id)
            ?: return Result.success()

        // Double-check Sentinel approval flag from authoritative Firestore state.
        if (task.requiresApproval || task.status == TaskStatus.AWAITING_APPROVAL.name) {
            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_SENTINEL,
                notificationId = notifId,
                title = "Sentinel requiere aprobación: ${task.title}",
                body = task.instruction.take(180),
            )
            return Result.success()
        }

        // Skip paused or completed one-time tasks.
        if (task.status == TaskStatus.PAUSED.name) return Result.success()
        if (task.taskType == TaskType.ONE_TIME.name && task.status == TaskStatus.COMPLETED.name) {
            return Result.success()
        }

        // Skip if already claimed recently by Option B (GitHub Actions) or app foreground.
        val updatedAtMs = task.updatedAt?.toDate()?.time ?: 0L
        if (TaskExecutionHeader.isActivelyClaimed(task.status, updatedAtMs, nowMs)) {
            Log.i(WORKER_TAG, "Task $taskId is already RUNNING elsewhere; skipping duplicate.")
            return Result.success()
        }

        // Skip recurring tasks already completed within their cooldown window (e.g., by Option B).
        val lastRunMs = TaskExecutionHeader.extractLastTimestampMs(task.lastResult) ?: 0L
        if (task.taskType != TaskType.ONE_TIME.name &&
            TaskExecutionHeader.isWithinRecurrenceCooldown(task.recurrence, lastRunMs, nowMs)
        ) {
            Log.i(WORKER_TAG, "Task $taskId already ran recently; skipping duplicate.")
            return Result.success()
        }

        // Claim the task so Option B cloud worker sees RUNNING and backs off.
        try {
            taskRef.update(
                mapOf(
                    "status" to TaskStatus.RUNNING.name,
                    "progressPercent" to 35L,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(WORKER_TAG, "Could not claim task $taskId", e)
            return if (runAttemptCount < 2) Result.retry() else Result.success()
        }

        return try {
            val settings = try {
                db.collection("users").document(userId)
                    .collection("profile").document("settings")
                    .get().await()
                    .toObject(UserSettings::class.java)
                    ?: UserSettings(userId = userId)
            } catch (_: Exception) {
                UserSettings(userId = userId)
            }

            val activeMemories = try {
                db.collection("users").document(userId)
                    .collection("memories")
                    .get().await()
                    .toObjects(MemoryItem::class.java)
                    .filter { it.active }
            } catch (_: Exception) {
                emptyList()
            }

            val libraryDocs = try {
                db.collection("users").document(userId)
                    .collection("libraryDocs")
                    .get().await()
                    .toObjects(LibraryDocument::class.java)
            } catch (_: Exception) {
                emptyList()
            }

            val language = AppLanguage.entries.firstOrNull {
                it.code.equals(languageCode, ignoreCase = true) ||
                    it.name.equals(settings.preferredLanguage, ignoreCase = true)
            } ?: AppLanguage.ES

            val aiService = EnocAiService()
            val reply = aiService.runPersistentTask(
                task = task,
                language = language,
                settings = settings,
                activeMemories = activeMemories,
                libraryDocs = libraryDocs,
            )

            val doneAtMs = System.currentTimeMillis()
            val formattedResult = TaskExecutionHeader.formatResult(
                executorLabel = TaskExecutionHeader.EXECUTOR_ANDROID,
                modelUsed = reply.modelUsed,
                body = reply.text,
                timestampMs = doneAtMs,
            )
            val finalStatus = if (task.taskType == TaskType.ONE_TIME.name) {
                TaskStatus.COMPLETED.name
            } else {
                TaskStatus.PENDING.name
            }

            taskRef.update(
                mapOf(
                    "status" to finalStatus,
                    "progressPercent" to 100L,
                    "lastResult" to formattedResult,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            runCatching {
                db.collection("users").document(userId)
                    .collection("auditLogs").document()
                    .set(
                        mapOf(
                            "userId" to userId,
                            "actionType" to "TASK_RUN",
                            "summary" to "Opción A (Android): ${task.title}".take(400),
                            "status" to "COMPLETED",
                            "latencyMs" to reply.latencyMs.coerceAtLeast(0L),
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
            }

            runCatching {
                val driveConfig = PreferencesManager(applicationContext).readDriveBridgeConfig()
                if (driveConfig.isConfigured && driveConfig.autoSyncTasks) {
                    val slug = task.title.lowercase(Locale.ROOT)
                        .replace(Regex("[^a-z0-9]+"), "_")
                        .trim('_')
                        .take(40)
                        .ifBlank { "tarea" }
                    val tag = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(doneAtMs))
                    EnocDriveBridgeClient().uploadTextFile(
                        config = driveConfig,
                        section = "Tareas 24-7",
                        fileName = "${tag}_${slug}.md",
                        mimeType = "text/markdown; charset=utf-8",
                        textContent = "# ${task.title}\n\n$formattedResult",
                        overwrite = false,
                    )
                }
            }

            NotificationHelper.showNotification(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_TASKS,
                notificationId = notifId,
                title = "Enoc completó (Opción A): ${task.title}",
                body = reply.text.replace(Regex("[#*_>`]"), "").trim().take(180),
            )
            Result.success()
        } catch (e: CancellationException) {
            // Release lock back to PENDING so Option B cloud worker or retry can pick it up.
            runCatching {
                taskRef.update(
                    mapOf(
                        "status" to TaskStatus.PENDING.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            throw e
        } catch (e: Exception) {
            Log.e(WORKER_TAG, "Option A background execution failed for task $taskId", e)
            // Keep task PENDING (not PAUSED) so Option B cloud worker can take over if phone fails.
            runCatching {
                taskRef.update(
                    mapOf(
                        "status" to TaskStatus.PENDING.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
        const val KEY_USER_ID = "user_id"
        const val KEY_TITLE = "task_title"
        const val KEY_INSTRUCTION = "task_instruction"
        const val KEY_REQUIRES_APPROVAL = "requires_approval"
        const val KEY_LANGUAGE_CODE = "language_code"
        const val KEY_NOTIF_ID = "notif_id"
    }
}

class TaskScheduler(private val context: Context) {

    fun scheduleTask(
        taskId: String,
        title: String,
        instruction: String,
        recurrence: String,
        requiresApproval: Boolean,
        scheduledAtMillis: Long,
        userId: String = "",
        languageCode: String = "ES",
    ) {
        val data = Data.Builder()
            .putString(EnocTaskWorker.KEY_TASK_ID, taskId)
            .putString(EnocTaskWorker.KEY_USER_ID, userId)
            .putString(EnocTaskWorker.KEY_TITLE, title)
            .putString(EnocTaskWorker.KEY_INSTRUCTION, instruction)
            .putBoolean(EnocTaskWorker.KEY_REQUIRES_APPROVAL, requiresApproval)
            .putString(EnocTaskWorker.KEY_LANGUAGE_CODE, languageCode)
            .putInt(EnocTaskWorker.KEY_NOTIF_ID, taskId.hashCode())
            .build()

        // Option A runs strictly when online so offline devices defer cleanly to Option B (GitHub Actions).
        val constraints = if (requiresApproval) {
            Constraints.NONE
        } else {
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
        }

        val wm = WorkManager.getInstance(context)
        val workName = "enoc_task_$taskId"
        val delayMs = (scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(15_000L)

        when (recurrence) {
            TaskRecurrence.DAILY.name -> {
                val req = PeriodicWorkRequestBuilder<EnocTaskWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                    .setInputData(data)
                    .build()
                wm.enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            TaskRecurrence.WEEKLY.name -> {
                val req = PeriodicWorkRequestBuilder<EnocTaskWorker>(7, TimeUnit.DAYS)
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                    .setInputData(data)
                    .build()
                wm.enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            else -> {
                val req = OneTimeWorkRequestBuilder<EnocTaskWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                    .setInputData(data)
                    .build()
                wm.enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, req)
            }
        }
    }

    fun cancelTask(taskId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("enoc_task_$taskId")
    }
}
