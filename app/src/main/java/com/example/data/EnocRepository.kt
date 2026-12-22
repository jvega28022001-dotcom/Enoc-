package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class EnocRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireMatchingUid(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google antes de acceder a la nube.")
        check(uid == expectedUserId) { "La sesión cambió; operación cancelada." }
        return uid
    }

    /**
     * Firestore Android caches writes synchronously on device before server ACK.
     * When offline, awaiting indefinitely blocks the caller; waiting up to [timeoutMs]
     * catches immediate permission/validation errors online while returning cleanly offline.
     */
    private suspend fun <T> Task<T>.awaitLocalFirst(timeoutMs: Long = 1_500L) {
        try {
            withTimeoutOrNull(timeoutMs) { await() }
        } catch (t: TimeoutCancellationException) {
            // Normal when offline; local cache & snapshot listeners already updated
        }
    }

    private fun <T> Flow<T>.logFirestoreErrors(userId: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == userId) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // ---- 1. User Settings / Personalization ----

    fun observeUserSettings(userId: String): Flow<UserSettings> {
        val path = "users/$userId/profile/settings"
        return db.collection("users").document(userId)
            .collection("profile").document("settings")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserSettings(userId = userId)
            }
            .logFirestoreErrors(userId, OperationType.GET, path)
    }

    suspend fun ensureInitialSetup(userId: String): Result<Unit> {
        val settingsPath = "users/$userId/profile/settings"
        return try {
            requireMatchingUid(userId)
            val settingsRef = db.collection("users").document(userId)
                .collection("profile").document("settings")
            val snap = settingsRef.get().await()
            if (!snap.exists()) {
                settingsRef.set(
                    mapOf(
                        "userId" to userId,
                        "aboutMe" to "",
                        "responseStyle" to "Responde con naturalidad, claridad y estructura ordenada. Cuando analices temas complejos, prioriza precisión y fuentes verificables.",
                        "epistemologicalMode" to false,
                        "webSearchDefault" to true,
                        "preferredLanguage" to "ES",
                        "totalWebSearches" to 0L,
                        "totalLibraryQueries" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Seed starter ChatGPT-style slash commands if empty
            val commandsRef = db.collection("users").document(userId).collection("commands")
            val existingCmds = commandsRef.limit(1).get().await()
            if (existingCmds.isEmpty) {
                val starters = listOf(
                    Triple("/resumir", "Resumen ejecutivo", "Sintetiza el texto en puntos clave accionables, destacando conclusiones principales y datos críticos."),
                    Triple("/auditar", "Auditoría documental", "Separa rigurosamente hechos documentados, inferencias, posibles omisiones o contradicciones y cuestiones pendientes por verificar."),
                    Triple("/investigar", "Investigación con fuentes", "Investiga a fondo el tema priorizando fuentes primarias, fechas, enlaces verificables y comparando posturas cuando existan."),
                    Triple("/comparar", "Tabla comparativa", "Elabora una comparación estructurada por criterios claros, ventajas, límites y recomendación final."),
                    Triple("/redactar", "Redacción profesional", "Redacta un texto pulido, natural y bien estructurado, listo para publicar o enviar."),
                )
                starters.forEach { (trigger, label, instruction) ->
                    commandsRef.document().set(
                        mapOf(
                            "userId" to userId,
                            "trigger" to trigger,
                            "label" to label,
                            "instruction" to instruction,
                            "active" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, settingsPath)
            Result.failure(e)
        }
    }

    suspend fun saveUserSettings(
        userId: String,
        aboutMe: String,
        responseStyle: String,
        epistemologicalMode: Boolean,
        webSearchDefault: Boolean,
        preferredLanguage: String,
    ): Result<Unit> {
        val path = "users/$userId/profile/settings"
        return try {
            requireMatchingUid(userId)
            val ref = db.collection("users").document(userId)
                .collection("profile").document("settings")
            val snap = ref.get().await()
            val safeLang = if (preferredLanguage in listOf("ES", "EN", "PT", "FR")) preferredLanguage else "ES"
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "aboutMe" to aboutMe.take(4000),
                        "responseStyle" to responseStyle.take(4000),
                        "epistemologicalMode" to epistemologicalMode,
                        "webSearchDefault" to webSearchDefault,
                        "preferredLanguage" to safeLang,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to userId,
                        "aboutMe" to aboutMe.take(4000),
                        "responseStyle" to responseStyle.take(4000),
                        "epistemologicalMode" to epistemologicalMode,
                        "webSearchDefault" to webSearchDefault,
                        "preferredLanguage" to safeLang,
                        "totalWebSearches" to 0L,
                        "totalLibraryQueries" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementUsageCounters(
        userId: String,
        webSearchDelta: Long = 0L,
        libraryQueryDelta: Long = 0L,
    ): Result<Unit> {
        val path = "users/$userId/profile/settings"
        return try {
            requireMatchingUid(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (webSearchDelta > 0L) updates["totalWebSearches"] = FieldValue.increment(webSearchDelta)
            if (libraryQueryDelta > 0L) updates["totalLibraryQueries"] = FieldValue.increment(libraryQueryDelta)
            if (updates.size > 1) {
                db.collection("users").document(userId)
                    .collection("profile").document("settings")
                    .update(updates)
                    .awaitLocalFirst()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // ---- 2. Conversations & Messages ----

    fun observeConversations(userId: String): Flow<List<Conversation>> {
        val path = "users/$userId/conversations"
        return db.collection("users").document(userId)
            .collection("conversations")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<Conversation> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    fun observeMessages(userId: String, convId: String): Flow<List<ChatMessage>> {
        val path = "users/$userId/conversations/$convId/messages"
        return db.collection("users").document(userId)
            .collection("conversations").document(convId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun createConversation(
        userId: String,
        title: String,
        effortLevel: EffortLevel,
    ): Result<String> {
        val path = "users/$userId/conversations"
        return try {
            requireMatchingUid(userId)
            val ref = db.collection("users").document(userId)
                .collection("conversations").document()
            val safeTitle = title.trim().ifBlank { "Nueva conversación" }.take(160)
            ref.set(
                mapOf(
                    "userId" to userId,
                    "title" to safeTitle,
                    "preview" to "",
                    "pinned" to false,
                    "messageCount" to 0L,
                    "effortLevel" to effortLevel.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).awaitLocalFirst()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        userId: String,
        convId: String,
        role: String,
        content: String,
        usedWebSearch: Boolean,
        modelUsed: String,
        latencyMs: Long,
        citedSources: List<String>,
        commandUsed: String? = null,
        updatedTitle: String? = null,
        effortLevel: EffortLevel = EffortLevel.BALANCED,
    ): Result<Unit> {
        val path = "users/$userId/conversations/$convId/messages"
        return try {
            requireMatchingUid(userId)
            require(convId.isNotBlank())
            val safeContent = content.trim().ifBlank { "(vacío)" }.take(40_000)
            val msgRef = db.collection("users").document(userId)
                .collection("conversations").document(convId)
                .collection("messages").document()

            val payload = mapOf(
                "userId" to userId,
                "role" to role,
                "content" to safeContent,
                "usedWebSearch" to usedWebSearch,
                "modelUsed" to modelUsed.take(64),
                "latencyMs" to latencyMs.coerceAtLeast(0L),
                "citedSources" to citedSources.take(20),
                "commandUsed" to commandUsed?.take(64)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            msgRef.set(payload).awaitLocalFirst()

            val convUpdate = mutableMapOf<String, Any>(
                "preview" to safeContent.replace("\n", " ").take(280),
                "messageCount" to FieldValue.increment(1L),
                "effortLevel" to effortLevel.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!updatedTitle.isNullOrBlank()) {
                convUpdate["title"] = updatedTitle.trim().take(160)
            }
            db.collection("users").document(userId)
                .collection("conversations").document(convId)
                .update(convUpdate)
                .awaitLocalFirst()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePinConversation(userId: String, convId: String, pinned: Boolean): Result<Unit> {
        val path = "users/$userId/conversations/$convId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("conversations").document(convId)
                .update(
                    mapOf(
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, convId: String): Result<Unit> {
        val path = "users/$userId/conversations/$convId"
        return try {
            requireMatchingUid(userId)
            val convRef = db.collection("users").document(userId)
                .collection("conversations").document(convId)
            val msgs = convRef.collection("messages").get().await()
            msgs.documents.forEach { it.reference.delete().await() }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- 3. Long-Term Memories ----

    fun observeMemories(userId: String): Flow<List<MemoryItem>> {
        val path = "users/$userId/memories"
        return db.collection("users").document(userId)
            .collection("memories")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun addMemory(
        userId: String,
        title: String,
        content: String,
        category: MemoryCategory,
    ): Result<Unit> {
        val path = "users/$userId/memories"
        return try {
            requireMatchingUid(userId)
            val safeTitle = title.trim().take(120)
            val safeContent = content.trim().take(2000)
            require(safeTitle.isNotEmpty() && safeContent.isNotEmpty())
            db.collection("users").document(userId)
                .collection("memories").document()
                .set(
                    mapOf(
                        "userId" to userId,
                        "title" to safeTitle,
                        "content" to safeContent,
                        "category" to category.name,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMemoryActive(userId: String, memoryId: String, active: Boolean): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("memories").document(memoryId)
                .update(mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryId: String): Result<Unit> {
        val path = "users/$userId/memories/$memoryId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("memories").document(memoryId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- 4. Custom Slash Commands ----

    fun observeCommands(userId: String): Flow<List<CustomCommand>> {
        val path = "users/$userId/commands"
        return db.collection("users").document(userId)
            .collection("commands")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(CustomCommand::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.trigger }
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun addCommand(
        userId: String,
        trigger: String,
        label: String,
        instruction: String,
    ): Result<Unit> {
        val path = "users/$userId/commands"
        return try {
            requireMatchingUid(userId)
            val normalizedTrigger = trigger.trim().let { if (it.startsWith("/")) it else "/$it" }
                .replace(" ", "_")
                .lowercase()
                .take(40)
            val safeLabel = label.trim().take(80)
            val safeInstruction = instruction.trim().take(3000)
            require(normalizedTrigger.length >= 2 && safeLabel.isNotEmpty() && safeInstruction.isNotEmpty())
            db.collection("users").document(userId)
                .collection("commands").document()
                .set(
                    mapOf(
                        "userId" to userId,
                        "trigger" to normalizedTrigger,
                        "label" to safeLabel,
                        "instruction" to safeInstruction,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCommandActive(userId: String, commandId: String, active: Boolean): Result<Unit> {
        val path = "users/$userId/commands/$commandId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("commands").document(commandId)
                .update(mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommand(userId: String, commandId: String): Result<Unit> {
        val path = "users/$userId/commands/$commandId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("commands").document(commandId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- 5. Independent Expandable Biblioteca Viva ----

    fun observeLibraryDocs(userId: String): Flow<List<LibraryDocument>> {
        val path = "users/$userId/libraryDocs"
        return db.collection("users").document(userId)
            .collection("libraryDocs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(LibraryDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun addLibraryDocument(
        userId: String,
        title: String,
        fileName: String,
        mimeType: String,
        category: LibraryCategory,
        content: String,
        wordCount: Long,
        readOnly: Boolean = true,
    ): Result<Unit> {
        val path = "users/$userId/libraryDocs"
        return try {
            requireMatchingUid(userId)
            val safeTitle = title.trim().ifBlank { "Documento sin título" }.take(160)
            val safeFile = fileName.trim().ifBlank { "nota.txt" }.take(200)
            val safeMime = mimeType.trim().ifBlank { "text/plain" }.take(100)
            val safeContent = com.example.core.DocumentExtractor
                .sanitizeText(content)
                .ifBlank { "Contenido vacío" }
                .take(100_000)
            db.collection("users").document(userId)
                .collection("libraryDocs").document()
                .set(
                    mapOf(
                        "userId" to userId,
                        "title" to safeTitle,
                        "fileName" to safeFile,
                        "mimeType" to safeMime,
                        "category" to category.name,
                        "content" to safeContent,
                        "wordCount" to wordCount.coerceAtLeast(0L),
                        "readOnly" to readOnly,
                        "enabledForAi" to true,
                        "version" to 1L,
                        "queryCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLibraryDocForAi(userId: String, docId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId/libraryDocs/$docId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("libraryDocs").document(docId)
                .update(mapOf("enabledForAi" to enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementLibraryDocQueryCount(userId: String, docId: String): Result<Unit> {
        val path = "users/$userId/libraryDocs/$docId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("libraryDocs").document(docId)
                .update(
                    mapOf(
                        "queryCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLibraryDoc(userId: String, docId: String): Result<Unit> {
        val path = "users/$userId/libraryDocs/$docId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("libraryDocs").document(docId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- 6. Persistent Tasks & Goals ----

    fun observeTasks(userId: String): Flow<List<PersistentTask>> {
        val path = "users/$userId/tasks"
        return db.collection("users").document(userId)
            .collection("tasks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PersistentTask::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun addTask(
        userId: String,
        title: String,
        instruction: String,
        taskType: TaskType,
        recurrence: TaskRecurrence,
        priority: TaskPriority,
        requiresApproval: Boolean,
        scheduledAtMillis: Long,
    ): Result<String> {
        val path = "users/$userId/tasks"
        return try {
            requireMatchingUid(userId)
            val safeTitle = title.trim().take(160)
            val safeInstr = instruction.trim().take(3000)
            require(safeTitle.isNotEmpty() && safeInstr.isNotEmpty())
            val initialStatus = if (requiresApproval) TaskStatus.AWAITING_APPROVAL else TaskStatus.PENDING
            val ref = db.collection("users").document(userId).collection("tasks").document()
            ref.set(
                mapOf(
                    "userId" to userId,
                    "title" to safeTitle,
                    "instruction" to safeInstr,
                    "taskType" to taskType.name,
                    "recurrence" to recurrence.name,
                    "priority" to priority.name,
                    "status" to initialStatus.name,
                    "requiresApproval" to requiresApproval,
                    "scheduledAtMillis" to scheduledAtMillis.coerceAtLeast(0L),
                    "progressPercent" to 0L,
                    "lastResult" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskExecution(
        userId: String,
        taskId: String,
        status: TaskStatus,
        progressPercent: Long,
        lastResult: String,
    ): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("tasks").document(taskId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "progressPercent" to progressPercent.coerceIn(0L, 100L),
                        "lastResult" to lastResult.take(15_000),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val path = "users/$userId/tasks/$taskId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("tasks").document(taskId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- 7. Real-time API Connectors ----

    fun observeConnectors(userId: String): Flow<List<ApiConnector>> {
        val path = "users/$userId/connectors"
        return db.collection("users").document(userId)
            .collection("connectors")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ApiConnector::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun addConnector(
        userId: String,
        name: String,
        endpointUrl: String,
        method: String,
        permissionMode: ConnectorPermission,
    ): Result<Unit> {
        val path = "users/$userId/connectors"
        return try {
            requireMatchingUid(userId)
            val safeName = name.trim().take(80)
            val safeUrl = endpointUrl.trim().take(500)
            val safeMethod = if (method == "POST") "POST" else "GET"
            require(safeName.isNotEmpty() && safeUrl.startsWith("https://"))
            db.collection("users").document(userId)
                .collection("connectors").document()
                .set(
                    mapOf(
                        "userId" to userId,
                        "name" to safeName,
                        "endpointUrl" to safeUrl,
                        "method" to safeMethod,
                        "permissionMode" to permissionMode.name,
                        "lastStatus" to "Configurado",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConnectorStatus(userId: String, connectorId: String, lastStatus: String): Result<Unit> {
        val path = "users/$userId/connectors/$connectorId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("connectors").document(connectorId)
                .update(
                    mapOf(
                        "lastStatus" to lastStatus.take(200),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConnector(userId: String, connectorId: String): Result<Unit> {
        val path = "users/$userId/connectors/$connectorId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("connectors").document(connectorId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---- 8. Sentinel Audit Logs ----

    fun observeAuditLogs(userId: String): Flow<List<AuditLog>> {
        val path = "users/$userId/auditLogs"
        return db.collection("users").document(userId)
            .collection("auditLogs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun addAuditLog(
        userId: String,
        actionType: String,
        summary: String,
        status: String,
        latencyMs: Long = 0L,
    ): Result<Unit> {
        val path = "users/$userId/auditLogs"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("auditLogs").document()
                .set(
                    mapOf(
                        "userId" to userId,
                        "actionType" to actionType,
                        "summary" to summary.trim().ifBlank { actionType }.take(400),
                        "status" to status,
                        "latencyMs" to latencyMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).awaitLocalFirst()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // ---- 9. Personal Projects Workspace (Notion-inspired Pages & Subpages) ----

    fun observeProjectPages(userId: String): Flow<List<ProjectPage>> {
        val path = "users/$userId/projectPages"
        return db.collection("users").document(userId)
            .collection("projectPages")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ProjectPage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<ProjectPage> { it.pinned }
                            .thenByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    )
            }
            .logFirestoreErrors(userId, OperationType.LIST, path)
    }

    suspend fun createProjectPage(
        userId: String,
        parentId: String = "",
        title: String,
        iconType: ProjectIconType = ProjectIconType.FOLDER,
        coverTheme: ProjectCoverTheme = ProjectCoverTheme.OBSIDIAN_GOLD,
        coverImagePath: String = "",
        status: ProjectPageStatus = ProjectPageStatus.ACTIVE,
        progressPercent: Long = 0L,
        tags: List<String> = emptyList(),
        content: String = "",
        pinned: Boolean = false,
        attachmentsJson: String = "[]",
    ): Result<String> {
        val path = "users/$userId/projectPages"
        return try {
            requireMatchingUid(userId)
            val safeTitle = title.trim().ifBlank { "Página sin título" }.take(160)
            val safeTags = tags.map { it.trim().take(28) }.filter { it.isNotBlank() }.distinct().take(10)
            val ref = db.collection("users").document(userId).collection("projectPages").document()
            ref.set(
                mapOf(
                    "userId" to userId,
                    "parentId" to parentId.trim().take(128),
                    "title" to safeTitle,
                    "iconName" to iconType.name,
                    "coverTheme" to coverTheme.name,
                    "coverImagePath" to coverImagePath.trim().take(500),
                    "status" to status.name,
                    "progressPercent" to progressPercent.coerceIn(0L, 100L),
                    "tags" to safeTags,
                    "content" to content.take(100_000),
                    "pinned" to pinned,
                    "attachmentsJson" to attachmentsJson.ifBlank { "[]" }.take(50_000),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).awaitLocalFirst()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProjectPage(
        userId: String,
        pageId: String,
        parentId: String? = null,
        title: String? = null,
        iconType: ProjectIconType? = null,
        coverTheme: ProjectCoverTheme? = null,
        coverImagePath: String? = null,
        status: ProjectPageStatus? = null,
        progressPercent: Long? = null,
        tags: List<String>? = null,
        content: String? = null,
        pinned: Boolean? = null,
        attachmentsJson: String? = null,
    ): Result<Unit> {
        val path = "users/$userId/projectPages/$pageId"
        return try {
            requireMatchingUid(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            parentId?.let { updates["parentId"] = it.trim().take(128) }
            title?.let {
                val safe = it.trim().ifBlank { "Página sin título" }.take(160)
                updates["title"] = safe
            }
            iconType?.let { updates["iconName"] = it.name }
            coverTheme?.let { updates["coverTheme"] = it.name }
            coverImagePath?.let { updates["coverImagePath"] = it.trim().take(500) }
            status?.let { updates["status"] = it.name }
            progressPercent?.let { updates["progressPercent"] = it.coerceIn(0L, 100L) }
            tags?.let { raw ->
                updates["tags"] = raw.map { t -> t.trim().take(28) }.filter { t -> t.isNotBlank() }.distinct().take(10)
            }
            content?.let { updates["content"] = it.take(100_000) }
            pinned?.let { updates["pinned"] = it }
            attachmentsJson?.let { updates["attachmentsJson"] = it.ifBlank { "[]" }.take(50_000) }

            db.collection("users").document(userId)
                .collection("projectPages").document(pageId)
                .update(updates)
                .awaitLocalFirst()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProjectPage(userId: String, pageId: String): Result<Unit> {
        val path = "users/$userId/projectPages/$pageId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId)
                .collection("projectPages").document(pageId)
                .delete().awaitLocalFirst()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

