package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

private const val ARCHIVED_CHATS_FILE = "enoc_archived_chats_v1.json"

/**
 * Local-only store for archived conversation IDs.
 * Keeps `Chats Archivados` instant and works offline without modifying Firestore schema or security rules.
 */
class ArchivedChatsStore(private val context: Context) {

    private val file: File
        get() = File(context.applicationContext.filesDir, ARCHIVED_CHATS_FILE)

    private val _archivedIds = MutableStateFlow(loadFromDisk())
    val archivedIds: StateFlow<Set<String>> = _archivedIds.asStateFlow()

    fun archive(convId: String) {
        if (convId.isBlank()) return
        val next = _archivedIds.value + convId
        _archivedIds.value = next
        saveToDisk(next)
    }

    fun unarchive(convId: String) {
        if (convId.isBlank()) return
        val next = _archivedIds.value - convId
        _archivedIds.value = next
        saveToDisk(next)
    }

    fun removeDeleted(convId: String) {
        if (convId in _archivedIds.value) {
            unarchive(convId)
        }
    }

    private fun loadFromDisk(): Set<String> = runCatching {
        if (!file.exists()) return emptySet()
        val arr = JSONArray(file.readText())
        buildSet {
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotBlank()) add(id)
            }
        }
    }.getOrDefault(emptySet())

    private fun saveToDisk(ids: Set<String>) {
        runCatching {
            val arr = JSONArray()
            ids.forEach { arr.put(it) }
            file.writeText(arr.toString())
        }
    }
}
