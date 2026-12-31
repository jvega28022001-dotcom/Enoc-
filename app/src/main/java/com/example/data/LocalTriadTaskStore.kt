package com.example.data

import android.content.Context
import android.util.Log
import com.example.i18n.AppLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

private const val TAG = "LocalTriadTaskStore"
private const val TASKS_FILE = "enoc_local_triad_tasks_v1.json"
private const val CONTEXT_FILE = "enoc_local_triad_context_v1.json"
private const val MAX_PROJECT_CONTENT_CHARS = 6_000
private const val MAX_LIBRARY_CONTENT_CHARS = 8_000
private const val MAX_PROJECTS_IN_SNAPSHOT = 80
private const val MAX_LIBRARY_IN_SNAPSHOT = 60

enum class LocalTriadTaskStatus(val labelEs: String) {
    PENDING("Pendiente"),
    RUNNING("Procesando"),
    PAUSED("Pausada (revisión)"),
    COMPLETED("Realizada");

    companion object {
        fun fromRaw(raw: String?): LocalTriadTaskStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

data class LocalTriadTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val instruction: String,
    val useProjects: Boolean = true,
    val useLibrary: Boolean = true,
    val useWikipedia: Boolean = true,
    val useInstructions: Boolean = true,
    val status: LocalTriadTaskStatus = LocalTriadTaskStatus.PENDING,
    val createdAtMs: Long = System.currentTimeMillis(),
    val completedAtMs: Long = 0L,
    val resultMarkdown: String = "",
    val citations: List<String> = emptyList(),
    val crossLinksSummary: String = "",
    val organTraceSummary: String = "",
    val totalHits: Int = 0,
    val latencyMs: Long = 0L,
    val verifiedCitationRatio: Float = 1f,
    val executedBy: String = "",
    // Reformed-agent inspired operator-oversight fields (MIT)
    val creatorOrigin: String = "user:local",
    val isPaused: Boolean = false,
    val pausedReason: String = "",
    val scheduleZoneId: String = java.util.TimeZone.getDefault().id.ifBlank { "UTC" },
    val importedExternally: Boolean = false,
) {
    val hasTrustedCreator: Boolean
        get() = creatorOrigin.startsWith("user:") && creatorOrigin.length > 5

    val canRunAutonomously: Boolean
        get() = !isPaused &&
            status != LocalTriadTaskStatus.PAUSED &&
            status != LocalTriadTaskStatus.COMPLETED &&
            hasTrustedCreator
}

data class LocalTriadSharedContext(
    val projects: List<ProjectPage> = emptyList(),
    val libraryDocs: List<LibraryDocument> = emptyList(),
    val memories: List<String> = emptyList(),
    val instructionsText: String = "",
    val customCommands: List<String> = emptyList(),
    val updatedAtMs: Long = 0L,
)

data class LocalTriadQueueState(
    val tasks: List<LocalTriadTask> = emptyList(),
    val autoRunEnabled: Boolean = true,
    val notifyOnComplete: Boolean = true,
    val lastRoundAtMs: Long = 0L,
    val lastRoundProcessedCount: Int = 0,
    val isRunningNow: Boolean = false,
    val sharedProjectsCount: Int = 0,
    val sharedLibraryCount: Int = 0,
    val sharedInstructionsCount: Int = 0,
    val contextUpdatedAtMs: Long = 0L,
    val lastConsolidationSummary: String = "",
    val lastConsolidationAtMs: Long = 0L,
) {
    val pausedTasks: List<LocalTriadTask>
        get() = tasks.filter {
            it.status == LocalTriadTaskStatus.PAUSED || (it.isPaused && it.status != LocalTriadTaskStatus.COMPLETED)
        }.sortedByDescending { it.createdAtMs }

    val pendingTasks: List<LocalTriadTask>
        get() = tasks.filter { it.status != LocalTriadTaskStatus.COMPLETED }
            .sortedByDescending { it.createdAtMs }

    val runnableTasks: List<LocalTriadTask>
        get() = tasks.filter { it.canRunAutonomously }
            .sortedBy { it.createdAtMs }

    val completedTasks: List<LocalTriadTask>
        get() = tasks.filter { it.status == LocalTriadTaskStatus.COMPLETED }
            .sortedByDescending { if (it.completedAtMs > 0L) it.completedAtMs else it.createdAtMs }
}

/**
 * 100% on-device queue + shared context snapshot for the 3×3 Local Triad.
 * Persists strictly in app-private `filesDir` JSON files so background WorkManager
 * rounds can execute tasks completely offline even after the app is closed.
 */
class LocalTriadTaskStore(private val context: Context) {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(loadStateSnapshot())
    val state: StateFlow<LocalTriadQueueState> = _state.asStateFlow()

    fun reloadFromDisk(): LocalTriadQueueState {
        val loaded = loadStateSnapshot()
        _state.value = loaded
        return loaded
    }

    fun addTask(
        title: String,
        instruction: String,
        useProjects: Boolean,
        useLibrary: Boolean,
        useWikipedia: Boolean,
        useInstructions: Boolean,
        creatorOrigin: String = "user:local",
        scheduleZoneId: String = java.util.TimeZone.getDefault().id.ifBlank { "UTC" },
        importedExternally: Boolean = false,
    ): LocalTriadTask {
        val safeTitle = title.trim().ifBlank { instruction.trim().take(54) }.take(120)
        val safeInstr = instruction.trim().ifBlank { safeTitle }.take(1_200)
        val normalizedOrigin = creatorOrigin.trim()
        val hasTrusted = normalizedOrigin.startsWith("user:") && normalizedOrigin.length > 5
        // Reformed-agent safety rule: imported or unbound routines always start paused in UTC for manual review.
        val mustPause = importedExternally || !hasTrusted
        val effectiveZone = if (mustPause) "UTC" else scheduleZoneId.ifBlank { "UTC" }
        val pauseNote = when {
            importedExternally -> "Importada externamente: revisa y reanuda manualmente (UTC)."
            !hasTrusted -> "Sin creador confiable vinculado: bloqueada hasta revisión manual."
            else -> ""
        }
        val newTask = LocalTriadTask(
            id = UUID.randomUUID().toString(),
            title = safeTitle,
            instruction = safeInstr,
            useProjects = useProjects,
            useLibrary = useLibrary,
            useWikipedia = useWikipedia,
            useInstructions = useInstructions,
            status = if (mustPause) LocalTriadTaskStatus.PAUSED else LocalTriadTaskStatus.PENDING,
            createdAtMs = System.currentTimeMillis(),
            creatorOrigin = if (hasTrusted) normalizedOrigin else "unbound",
            isPaused = mustPause,
            pausedReason = pauseNote,
            scheduleZoneId = effectiveZone,
            importedExternally = importedExternally,
        )
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(tasks = (listOf(newTask) + current.tasks).take(120))
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
        return newTask
    }

    fun pauseTask(taskId: String, reason: String = "Pausada manualmente por el usuario") {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(
                tasks = current.tasks.map { task ->
                    if (task.id == taskId && task.status != LocalTriadTaskStatus.COMPLETED) {
                        task.copy(
                            status = LocalTriadTaskStatus.PAUSED,
                            isPaused = true,
                            pausedReason = reason.take(160),
                        )
                    } else task
                }
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
    }

    fun resumeTask(taskId: String, trustedCreatorOrigin: String): Boolean {
        val origin = trustedCreatorOrigin.trim()
        if (!origin.startsWith("user:") || origin.length <= 5) {
            Log.w(TAG, "Refused to resume task $taskId without trusted user origin")
            return false
        }
        var resumed = false
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(
                tasks = current.tasks.map { task ->
                    if (task.id == taskId && task.status != LocalTriadTaskStatus.COMPLETED) {
                        resumed = true
                        task.copy(
                            status = LocalTriadTaskStatus.PENDING,
                            isPaused = false,
                            pausedReason = "",
                            creatorOrigin = origin,
                            scheduleZoneId = java.util.TimeZone.getDefault().id.ifBlank { "UTC" },
                        )
                    } else task
                }
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
        return resumed
    }

    fun deleteTask(taskId: String) {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(tasks = current.tasks.filterNot { it.id == taskId })
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
    }

    fun resetTaskToPending(taskId: String): LocalTriadTask? {
        var resetTask: LocalTriadTask? = null
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val nextTasks = current.tasks.map { task ->
                if (task.id == taskId) {
                    val copy = task.copy(
                        status = if (task.isPaused || !task.hasTrustedCreator) {
                            LocalTriadTaskStatus.PAUSED
                        } else {
                            LocalTriadTaskStatus.PENDING
                        },
                        completedAtMs = 0L,
                        executedBy = "",
                    )
                    resetTask = copy
                    copy
                } else {
                    task
                }
            }
            val updated = current.copy(tasks = nextTasks)
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
        return resetTask
    }

    fun setAutoRunEnabled(enabled: Boolean) {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(autoRunEnabled = enabled)
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
    }

    fun setNotifyOnComplete(enabled: Boolean) {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(notifyOnComplete = enabled)
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated)
        }
    }

    fun setRunningNow(running: Boolean) {
        _state.value = _state.value.copy(isRunningNow = running)
    }

    fun updateSharedContext(
        projects: List<ProjectPage>? = null,
        libraryDocs: List<LibraryDocument>? = null,
        memories: List<MemoryItem>? = null,
        settings: UserSettings? = null,
        commands: List<CustomCommand>? = null,
    ) {
        synchronized(FILE_LOCK) {
            val prev = readContextFileLocked()
            val nextProjects = projects?.take(MAX_PROJECTS_IN_SNAPSHOT)?.map { page ->
                page.copy(content = page.content.take(MAX_PROJECT_CONTENT_CHARS))
            } ?: prev.projects
            val nextDocs = libraryDocs
                ?.filter { it.enabledForAi && it.content.isNotBlank() }
                ?.take(MAX_LIBRARY_IN_SNAPSHOT)
                ?.map { doc ->
                    doc.copy(content = doc.content.take(MAX_LIBRARY_CONTENT_CHARS))
                } ?: prev.libraryDocs
            val nextMemories = memories
                ?.filter { it.active && (it.title.isNotBlank() || it.content.isNotBlank()) }
                ?.take(40)
                ?.map { "${it.title.trim()}: ${it.content.trim()}".trim(':', ' ').take(400) }
                ?: prev.memories
            val nextCommands = commands
                ?.filter { it.active && it.trigger.isNotBlank() }
                ?.take(30)
                ?.map { "${it.trigger} (${it.label}): ${it.instruction.take(260)}" }
                ?: prev.customCommands
            val nextInstructions = if (settings != null && (settings.aboutMe.isNotBlank() || settings.responseStyle.isNotBlank())) {
                buildString {
                    if (settings.aboutMe.isNotBlank()) {
                        appendLine("Perfil/Contexto: ${settings.aboutMe.trim().take(800)}")
                    }
                    if (settings.responseStyle.isNotBlank()) {
                        append("Estilo preferido: ${settings.responseStyle.trim().take(400)}")
                    }
                }.trim()
            } else {
                prev.instructionsText
            }

            // Skip writing if nothing is loaded yet and we already had nothing saved
            if (projects == null && libraryDocs == null && memories == null && commands == null &&
                nextInstructions == prev.instructionsText && prev.updatedAtMs > 0L
            ) {
                return
            }

            val snapshot = LocalTriadSharedContext(
                projects = nextProjects,
                libraryDocs = nextDocs,
                memories = nextMemories,
                instructionsText = nextInstructions,
                customCommands = nextCommands,
                updatedAtMs = System.currentTimeMillis(),
            )
            writeContextFileLocked(snapshot)
            val current = readQueueFileLocked()
            _state.value = current.copy(
                isRunningNow = _state.value.isRunningNow,
                sharedProjectsCount = snapshot.projects.size,
                sharedLibraryCount = snapshot.libraryDocs.size,
                sharedInstructionsCount = snapshot.memories.size + snapshot.customCommands.size +
                    if (snapshot.instructionsText.isNotBlank()) 1 else 0,
                contextUpdatedAtMs = snapshot.updatedAtMs,
            )
        }
    }

    fun markTaskRunning(taskId: String) {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(
                tasks = current.tasks.map {
                    if (it.id == taskId && it.status != LocalTriadTaskStatus.COMPLETED) {
                        it.copy(status = LocalTriadTaskStatus.RUNNING)
                    } else it
                }
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated).copy(isRunningNow = true)
        }
    }

    fun revertTaskIfStillRunning(taskId: String) {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(
                tasks = current.tasks.map {
                    if (it.id == taskId && it.status == LocalTriadTaskStatus.RUNNING) {
                        it.copy(
                            status = if (it.isPaused || !it.hasTrustedCreator) {
                                LocalTriadTaskStatus.PAUSED
                            } else {
                                LocalTriadTaskStatus.PENDING
                            }
                        )
                    } else it
                }
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated).copy(isRunningNow = false)
        }
    }

    fun saveTaskCompleted(
        completed: LocalTriadTask,
        processedCountDelta: Int = 1,
    ) {
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val now = System.currentTimeMillis()
            val updated = current.copy(
                tasks = current.tasks.map { if (it.id == completed.id) completed else it },
                lastRoundAtMs = now,
                lastRoundProcessedCount = processedCountDelta,
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated).copy(isRunningNow = false)
        }
    }

    fun recordRoundSummary(processedCount: Int) {
        if (processedCount <= 0) return
        synchronized(FILE_LOCK) {
            val current = readQueueFileLocked()
            val updated = current.copy(
                lastRoundAtMs = System.currentTimeMillis(),
                lastRoundProcessedCount = processedCount,
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated).copy(isRunningNow = false)
        }
    }

    /**
     * Read-only sleep-time consolidation pass (`agent-memory` pattern).
     * Audits active memories in the shared snapshot for near-duplicates and themes
     * without deleting any user-authored record silently.
     */
    fun runSleepTimeConsolidation(): MemoryConsolidationReport {
        return synchronized(FILE_LOCK) {
            val ctx = readContextFileLocked()
            val report = AgentMemoryRuntime.consolidateSleepTime(ctx.memories)
            val current = readQueueFileLocked()
            val updated = current.copy(
                lastConsolidationSummary = report.summaryEs,
                lastConsolidationAtMs = report.executedAtMs,
            )
            writeQueueFileLocked(updated)
            _state.value = mergeWithContextStats(updated).copy(isRunningNow = _state.value.isRunningNow)
            report
        }
    }

    fun readPendingTasksSnapshot(): List<LocalTriadTask> =
        synchronized(FILE_LOCK) {
            readQueueFileLocked().tasks
                .filter { it.canRunAutonomously }
                .sortedBy { it.createdAtMs }
        }

    fun readSharedContextSnapshot(): LocalTriadSharedContext =
        synchronized(FILE_LOCK) { readContextFileLocked() }

    private fun loadStateSnapshot(): LocalTriadQueueState =
        synchronized(FILE_LOCK) {
            mergeWithContextStats(readQueueFileLocked())
        }

    private fun mergeWithContextStats(queue: LocalTriadQueueState): LocalTriadQueueState {
        val ctx = readContextFileLocked()
        return queue.copy(
            sharedProjectsCount = ctx.projects.size,
            sharedLibraryCount = ctx.libraryDocs.size,
            sharedInstructionsCount = ctx.memories.size + ctx.customCommands.size +
                if (ctx.instructionsText.isNotBlank()) 1 else 0,
            contextUpdatedAtMs = ctx.updatedAtMs,
        )
    }

    private fun readQueueFileLocked(): LocalTriadQueueState {
        val file = File(appContext.filesDir, TASKS_FILE)
        if (!file.exists()) return LocalTriadQueueState()
        return try {
            val root = JSONObject(file.readText())
            val arr = root.optJSONArray("tasks") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val citationsArr = o.optJSONArray("citations") ?: JSONArray()
                    val citations = buildList {
                        for (c in 0 until citationsArr.length()) {
                            citationsArr.optString(c).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    add(
                        LocalTriadTask(
                            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                            title = o.optString("title"),
                            instruction = o.optString("instruction"),
                            useProjects = o.optBoolean("useProjects", true),
                            useLibrary = o.optBoolean("useLibrary", true),
                            useWikipedia = o.optBoolean("useWikipedia", true),
                            useInstructions = o.optBoolean("useInstructions", true),
                            status = LocalTriadTaskStatus.fromRaw(o.optString("status")),
                            createdAtMs = o.optLong("createdAtMs", 0L),
                            completedAtMs = o.optLong("completedAtMs", 0L),
                            resultMarkdown = o.optString("resultMarkdown"),
                            citations = citations,
                            crossLinksSummary = o.optString("crossLinksSummary"),
                            organTraceSummary = o.optString("organTraceSummary"),
                            totalHits = o.optInt("totalHits", 0),
                            latencyMs = o.optLong("latencyMs", 0L),
                            verifiedCitationRatio = o.optDouble("verifiedCitationRatio", 1.0).toFloat(),
                            executedBy = o.optString("executedBy"),
                            creatorOrigin = o.optString("creatorOrigin").ifBlank { "user:local" },
                            isPaused = o.optBoolean("isPaused", false),
                            pausedReason = o.optString("pausedReason"),
                            scheduleZoneId = o.optString("scheduleZoneId").ifBlank { "UTC" },
                            importedExternally = o.optBoolean("importedExternally", false),
                        )
                    )
                }
            }
            LocalTriadQueueState(
                tasks = list,
                autoRunEnabled = root.optBoolean("autoRunEnabled", true),
                notifyOnComplete = root.optBoolean("notifyOnComplete", true),
                lastRoundAtMs = root.optLong("lastRoundAtMs", 0L),
                lastRoundProcessedCount = root.optInt("lastRoundProcessedCount", 0),
                lastConsolidationSummary = root.optString("lastConsolidationSummary"),
                lastConsolidationAtMs = root.optLong("lastConsolidationAtMs", 0L),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading local triad tasks JSON", e)
            LocalTriadQueueState()
        }
    }

    private fun writeQueueFileLocked(queue: LocalTriadQueueState) {
        try {
            val arr = JSONArray()
            queue.tasks.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("instruction", t.instruction)
                        put("useProjects", t.useProjects)
                        put("useLibrary", t.useLibrary)
                        put("useWikipedia", t.useWikipedia)
                        put("useInstructions", t.useInstructions)
                        put("status", t.status.name)
                        put("createdAtMs", t.createdAtMs)
                        put("completedAtMs", t.completedAtMs)
                        put("resultMarkdown", t.resultMarkdown)
                        put("citations", JSONArray(t.citations))
                        put("crossLinksSummary", t.crossLinksSummary)
                        put("organTraceSummary", t.organTraceSummary)
                        put("totalHits", t.totalHits)
                        put("latencyMs", t.latencyMs)
                        put("verifiedCitationRatio", t.verifiedCitationRatio.toDouble())
                        put("executedBy", t.executedBy)
                        put("creatorOrigin", t.creatorOrigin)
                        put("isPaused", t.isPaused)
                        put("pausedReason", t.pausedReason)
                        put("scheduleZoneId", t.scheduleZoneId)
                        put("importedExternally", t.importedExternally)
                    }
                )
            }
            val root = JSONObject().apply {
                put("autoRunEnabled", queue.autoRunEnabled)
                put("notifyOnComplete", queue.notifyOnComplete)
                put("lastRoundAtMs", queue.lastRoundAtMs)
                put("lastRoundProcessedCount", queue.lastRoundProcessedCount)
                put("lastConsolidationSummary", queue.lastConsolidationSummary)
                put("lastConsolidationAtMs", queue.lastConsolidationAtMs)
                put("tasks", arr)
            }
            atomicWriteText(File(appContext.filesDir, TASKS_FILE), root.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing local triad tasks JSON", e)
        }
    }

    private fun readContextFileLocked(): LocalTriadSharedContext {
        val file = File(appContext.filesDir, CONTEXT_FILE)
        if (!file.exists()) return LocalTriadSharedContext()
        return try {
            val root = JSONObject(file.readText())
            val projArr = root.optJSONArray("projects") ?: JSONArray()
            val projects = buildList {
                for (i in 0 until projArr.length()) {
                    val o = projArr.optJSONObject(i) ?: continue
                    val tagsArr = o.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (t in 0 until tagsArr.length()) {
                            tagsArr.optString(t).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    add(
                        ProjectPage(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            status = o.optString("status", ProjectPageStatus.ACTIVE.name),
                            tags = tags,
                            content = o.optString("content"),
                        )
                    )
                }
            }
            val libArr = root.optJSONArray("libraryDocs") ?: JSONArray()
            val docs = buildList {
                for (i in 0 until libArr.length()) {
                    val o = libArr.optJSONObject(i) ?: continue
                    add(
                        LibraryDocument(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            fileName = o.optString("fileName"),
                            category = o.optString("category", LibraryCategory.DOCUMENT.name),
                            content = o.optString("content"),
                            enabledForAi = true,
                        )
                    )
                }
            }
            val memArr = root.optJSONArray("memories") ?: JSONArray()
            val memories = buildList {
                for (i in 0 until memArr.length()) {
                    memArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val cmdArr = root.optJSONArray("customCommands") ?: JSONArray()
            val commands = buildList {
                for (i in 0 until cmdArr.length()) {
                    cmdArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            LocalTriadSharedContext(
                projects = projects,
                libraryDocs = docs,
                memories = memories,
                instructionsText = root.optString("instructionsText"),
                customCommands = commands,
                updatedAtMs = root.optLong("updatedAtMs", 0L),
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading shared context snapshot", e)
            LocalTriadSharedContext()
        }
    }

    private fun writeContextFileLocked(snapshot: LocalTriadSharedContext) {
        try {
            val projArr = JSONArray()
            snapshot.projects.forEach { p ->
                projArr.put(
                    JSONObject().apply {
                        put("id", p.id)
                        put("title", p.title)
                        put("status", p.status)
                        put("tags", JSONArray(p.tags))
                        put("content", p.content)
                    }
                )
            }
            val libArr = JSONArray()
            snapshot.libraryDocs.forEach { d ->
                libArr.put(
                    JSONObject().apply {
                        put("id", d.id)
                        put("title", d.title)
                        put("fileName", d.fileName)
                        put("category", d.category)
                        put("content", d.content)
                    }
                )
            }
            val root = JSONObject().apply {
                put("updatedAtMs", snapshot.updatedAtMs)
                put("instructionsText", snapshot.instructionsText)
                put("memories", JSONArray(snapshot.memories))
                put("customCommands", JSONArray(snapshot.customCommands))
                put("projects", projArr)
                put("libraryDocs", libArr)
            }
            atomicWriteText(File(appContext.filesDir, CONTEXT_FILE), root.toString())
        } catch (e: Exception) {
            Log.w(TAG, "Failed writing shared context snapshot", e)
        }
    }

    private fun atomicWriteText(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    companion object {
        private val FILE_LOCK = Any()
    }
}

/**
 * Shared execution engine called by BOTH foreground UI ("Ejecutar ahora")
 * and the offline background `LocalTriadWorker` (WorkManager 15-min rounds).
 */
object LocalTriadTaskRunner {

    suspend fun executeTask(
        context: Context,
        store: LocalTriadTaskStore,
        task: LocalTriadTask,
        executedBy: String,
        language: AppLanguage = AppLanguage.ES,
        approvedByOperator: Boolean = false,
    ): LocalTriadTask = withContext(Dispatchers.IO) {
        // Reformed-agent oversight guard: refuse autonomous execution for paused or unbound tasks.
        if (!approvedByOperator && !task.canRunAutonomously) {
            Log.w(TAG, "Blocked autonomous execution of paused/unbound task ${task.id} (${task.creatorOrigin})")
            return@withContext task
        }
        store.markTaskRunning(task.id)
        try {
        val shared = store.readSharedContextSnapshot()
        val wikiStore = LocalWikipediaStore(context.applicationContext)
        val engine = LocalTriadEngine()

        val combinedQuery = "${task.title} ${task.instruction}".trim()
        val projects = if (task.useProjects) shared.projects else emptyList()
        val docs = if (task.useLibrary) shared.libraryDocs else emptyList()
        val wikiArticles = if (task.useWikipedia) {
            runCatching { wikiStore.searchLocalArticles(combinedQuery, limit = 8) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val analysis = engine.analyze(
            rawQuery = combinedQuery,
            projectPages = projects,
            libraryDocs = docs,
            wikiArticles = wikiArticles,
            maxPerSource = 5,
        )

        val graph = LightRagGraphEngine.buildGraph(
            projects = projects,
            libraryDocs = docs,
            wikiArticles = wikiArticles,
        )

        val progressiveIndex = AgentMemoryRuntime.buildProgressiveIndex(
            query = combinedQuery,
            projects = projects,
            libraryDocs = docs,
            memories = if (task.useInstructions) shared.memories else emptyList(),
            wikiArticles = wikiArticles,
            limit = 8,
        )

        val deepGraphReport = DeepGraphLoopEngine.runFiveStepLoop(
            query = combinedQuery,
            analysis = analysis,
            graph = graph,
        )

        val queryTokens = tokenizeForMatch(combinedQuery)
        val matchedMemories = if (task.useInstructions) {
            shared.memories.filter { mem ->
                val norm = normalizeText(mem)
                queryTokens.any { it.length >= 4 && norm.contains(it) }
            }.ifEmpty { shared.memories.take(3) }.take(6)
        } else emptyList()

        val matchedCommands = if (task.useInstructions) {
            shared.customCommands.filter { cmd ->
                val norm = normalizeText(cmd)
                queryTokens.any { it.length >= 4 && norm.contains(it) } ||
                    combinedQuery.lowercase(Locale.ROOT).contains(cmd.substringBefore(" ").lowercase(Locale.ROOT))
            }.take(4)
        } else emptyList()

        val baseMarkdown = engine.buildOfflineTriadReply(
            analysis = analysis,
            totalProjectPages = projects.size,
            totalLibraryDocs = docs.size,
            totalWikiArticles = if (task.useWikipedia) wikiStore.state.value.totalArticles else 0,
            language = language,
        )

        val harnessSnippet = if (task.useInstructions) {
            runCatching { HarnessMemoryStore(context.applicationContext).lessonsPromptSnippet(combinedQuery) }
                .getOrDefault("")
        } else ""

        val enrichedMarkdown = buildString {
            appendLine("# ${task.title}")
            appendLine("_Ejecutada por **$executedBy** · 100% local (${analysis.latencyMs} ms · ${analysis.totalMicroNodesExecuted} micro-nodos)_")
            appendLine("_Auditoría: origen `${task.creatorOrigin}` · zona `${task.scheduleZoneId}`_")
            appendLine()
            appendLine(baseMarkdown)
            if (progressiveIndex.isNotEmpty()) {
                appendLine()
                appendLine("### Índice progresivo agent-memory (L0 → L1)")
                progressiveIndex.forEach { entry ->
                    val outline = if (entry.outlineL1.isNotEmpty()) " · [${entry.outlineL1.joinToString(" / ")}]" else ""
                    appendLine("- **${entry.sourceKind}** `${entry.path}`: ${entry.abstractLine}$outline")
                }
            }
            appendLine()
            appendLine(deepGraphReport.toMarkdownSection())
            if (task.useInstructions && (shared.instructionsText.isNotBlank() || matchedMemories.isNotEmpty() || matchedCommands.isNotEmpty() || harnessSnippet.isNotBlank())) {
                appendLine()
                appendLine("### Memoria compartida e Instrucciones aplicadas")
                if (shared.instructionsText.isNotBlank()) {
                    appendLine("- ${shared.instructionsText.replace("\n", " · ").take(360)}")
                }
                if (harnessSnippet.isNotBlank()) {
                    appendLine("- **Harness2:** ${harnessSnippet.take(320)}")
                }
                matchedMemories.forEach { mem ->
                    appendLine("- **Memoria:** ${mem.take(260)}")
                }
                matchedCommands.forEach { cmd ->
                    appendLine("- **Comando:** ${cmd.take(220)}")
                }
            }
            if (graph.crossSourceBridges > 0 || graph.topNodes.isNotEmpty()) {
                appendLine()
                appendLine("### Puentes LightRAG entre secciones")
                appendLine("- **${graph.crossSourceBridges}** puente(s) cruzados en **${graph.totalDocumentsIndexed}** fuente(s) activas.")
                graph.topNodes.take(6).forEach { node ->
                    appendLine("- **${node.concept}** (${node.sources.joinToString(" ↔ ")} · ${node.frequency}×)")
                }
            }
            if (analysis.organTraces.isNotEmpty()) {
                appendLine()
                appendLine("### Traza de la Tríada 3×3")
                analysis.organTraces.forEach { trace ->
                    appendLine("- **${trace.organName}** [${trace.microNodeCodes.joinToString("/")}]: ${trace.summary}")
                }
            }
        }.trim()

        val crossSummary = analysis.crossLinks.take(4).joinToString(" · ") {
            "${it.term} (${it.sources.joinToString("↔")})"
        }.ifBlank {
            if (graph.crossSourceBridges > 0) "${graph.crossSourceBridges} puentes LightRAG" else ""
        }

        val traceSummary = buildString {
            val base = analysis.organTraces.joinToString(" | ") {
                "${it.organName.substringBefore("—").trim()} (${it.microNodeCodes.size})"
            }.ifBlank { "3 órganos · 9 micro-nodos" }
            append(base)
            append(" · DeepGraph ${deepGraphReport.confidencePercent}%")
        }

        val completed = task.copy(
            status = LocalTriadTaskStatus.COMPLETED,
            completedAtMs = System.currentTimeMillis(),
            resultMarkdown = enrichedMarkdown,
            citations = analysis.allCitations,
            crossLinksSummary = crossSummary,
            organTraceSummary = traceSummary,
            totalHits = analysis.totalHits,
            latencyMs = analysis.latencyMs,
            verifiedCitationRatio = analysis.verifiedCitationRatio,
            executedBy = executedBy,
        )
        store.saveTaskCompleted(completed)
        completed
        } catch (t: Throwable) {
            store.revertTaskIfStillRunning(task.id)
            throw t
        } finally {
            store.setRunningNow(false)
        }
    }

    private fun normalizeText(raw: String): String {
        val decomposed = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun tokenizeForMatch(raw: String): List<String> {
        return normalizeText(raw)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 4 }
            .distinct()
            .take(12)
    }
}
