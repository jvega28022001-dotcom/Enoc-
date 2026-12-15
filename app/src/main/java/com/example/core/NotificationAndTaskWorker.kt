package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import java.util.concurrent.TimeUnit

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
                description = "Recordatorios y ejecución programada de tareas de Enoc"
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

class EnocTaskWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString(KEY_TITLE) ?: "Tarea de Enoc"
        val instruction = inputData.getString(KEY_INSTRUCTION) ?: "Tu tarea programada está lista para revisión."
        val requiresApproval = inputData.getBoolean(KEY_REQUIRES_APPROVAL, false)
        val notifId = inputData.getInt(KEY_NOTIF_ID, System.currentTimeMillis().toInt())

        val channel = if (requiresApproval) {
            NotificationHelper.CHANNEL_SENTINEL
        } else {
            NotificationHelper.CHANNEL_TASKS
        }
        val prefix = if (requiresApproval) "Sentinel requiere aprobación: " else "Tarea persistente: "
        NotificationHelper.showNotification(
            context = applicationContext,
            channelId = channel,
            notificationId = notifId,
            title = "$prefix$title",
            body = instruction.take(180),
        )
        return Result.success()
    }

    companion object {
        const val KEY_TITLE = "task_title"
        const val KEY_INSTRUCTION = "task_instruction"
        const val KEY_REQUIRES_APPROVAL = "requires_approval"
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
    ) {
        val data = Data.Builder()
            .putString(EnocTaskWorker.KEY_TITLE, title)
            .putString(EnocTaskWorker.KEY_INSTRUCTION, instruction)
            .putBoolean(EnocTaskWorker.KEY_REQUIRES_APPROVAL, requiresApproval)
            .putInt(EnocTaskWorker.KEY_NOTIF_ID, taskId.hashCode())
            .build()

        val wm = WorkManager.getInstance(context)
        val workName = "enoc_task_$taskId"
        val delayMs = (scheduledAtMillis - System.currentTimeMillis()).coerceAtLeast(10_000L)

        when (recurrence) {
            "DAILY" -> {
                val req = PeriodicWorkRequestBuilder<EnocTaskWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(data)
                    .build()
                wm.enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            "WEEKLY" -> {
                val req = PeriodicWorkRequestBuilder<EnocTaskWorker>(7, TimeUnit.DAYS)
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(data)
                    .build()
                wm.enqueueUniquePeriodicWork(workName, ExistingPeriodicWorkPolicy.UPDATE, req)
            }
            else -> {
                val req = OneTimeWorkRequestBuilder<EnocTaskWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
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
