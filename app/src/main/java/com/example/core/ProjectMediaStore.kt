package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class ProjectAttachmentMeta(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val mimeType: String,
    val kind: String, // IMAGE, PDF, ZIP, DOCUMENT, TRANSCRIPT
    val localPath: String,
    val sizeBytes: Long,
    val extractedPreview: String = "",
    val addedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Local offline-first media & attachment vault for Enoc Proyectos.
 * Stores covers, images, PDFs, ZIPs, and documents inside app-private filesDir/enoc_projects/
 * so pages open instantly offline on mobile (fixing Notion's mobile lag and file paywalls).
 */
object ProjectMediaStore {

    private fun coversDir(context: Context): File =
        File(context.filesDir, "enoc_projects/covers").apply { mkdirs() }

    private fun filesDir(context: Context): File =
        File(context.filesDir, "enoc_projects/files").apply { mkdirs() }

    fun parseAttachments(json: String): List<ProjectAttachmentMeta> {
        if (json.isBlank() || json.trim() == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val fileName = obj.optString("fileName").trim()
                    val localPath = obj.optString("localPath").trim()
                    if (fileName.isNotBlank()) {
                        add(
                            ProjectAttachmentMeta(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                fileName = fileName,
                                mimeType = obj.optString("mimeType", "application/octet-stream"),
                                kind = obj.optString("kind", "DOCUMENT"),
                                localPath = localPath,
                                sizeBytes = obj.optLong("sizeBytes", 0L),
                                extractedPreview = obj.optString("extractedPreview", ""),
                                addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis()),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serializeAttachments(items: List<ProjectAttachmentMeta>): String {
        val arr = JSONArray()
        items.take(30).forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id)
                    .put("fileName", item.fileName.take(180))
                    .put("mimeType", item.mimeType.take(90))
                    .put("kind", item.kind.take(24))
                    .put("localPath", item.localPath.take(400))
                    .put("sizeBytes", item.sizeBytes.coerceAtLeast(0L))
                    .put("extractedPreview", item.extractedPreview.take(800))
                    .put("addedAtMillis", item.addedAtMillis)
            )
        }
        return arr.toString().take(48_000)
    }

    suspend fun saveCoverFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaledBitmapFromUri(context, uri, maxDim = 1400)
                ?: throw IllegalStateException("Formato de imagen no compatible.")
            saveCoverBitmap(context, bitmap).getOrThrow()
        }
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val largest = maxOf(w, h)
                    if (largest > maxDim && maxDim > 0) {
                        val ratio = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * ratio).toInt().coerceAtLeast(1),
                            (h * ratio).toInt().coerceAtLeast(1),
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }

    suspend fun saveCoverBitmap(context: Context, bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val scaled = if (bitmap.width > 1400 || bitmap.height > 900) {
                val ratio = minOf(1400f / bitmap.width, 900f / bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            val outFile = File(coversDir(context), "cover_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            outFile.absolutePath
        }
    }

    suspend fun importAttachmentFromUri(
        context: Context,
        uri: Uri,
    ): Result<ProjectAttachmentMeta> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var fileName = "archivo_${System.currentTimeMillis()}"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) fileName = cursor.getString(idx) ?: fileName
                }
            }

            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(80)
            val targetFile = File(filesDir(context), "${System.currentTimeMillis()}_$safeName")

            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var copied = 0L
                    val maxBytes = 20L * 1024L * 1024L // 20 MB local safety cap
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > maxBytes) break
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("No se pudo copiar el archivo al proyecto.")

            // Extract readable preview for AI awareness & transcription
            val extracted = DocumentExtractor.extractChatAttachment(context, uri).getOrNull()
            val kind = when {
                mimeType.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp") -> "IMAGE"
                mimeType.contains("pdf") || ext == "pdf" -> "PDF"
                mimeType.contains("zip") || ext == "zip" -> "ZIP"
                else -> "DOCUMENT"
            }

            ProjectAttachmentMeta(
                fileName = fileName.take(180),
                mimeType = mimeType.take(90),
                kind = kind,
                localPath = targetFile.absolutePath,
                sizeBytes = targetFile.length(),
                extractedPreview = DocumentExtractor.sanitizeText(extracted?.extractedText.orEmpty()).take(800),
            )
        }
    }

    fun fromGeneratedArtifact(artifact: GeneratedArtifact, preview: String = ""): ProjectAttachmentMeta {
        val kind = when (artifact.kind) {
            ArtifactKind.IMAGE -> "IMAGE"
            ArtifactKind.PDF -> "PDF"
            ArtifactKind.ZIP -> "ZIP"
            ArtifactKind.DOCUMENT -> "DOCUMENT"
            ArtifactKind.VIDEO -> "VIDEO"
            ArtifactKind.AUDIO -> "AUDIO"
        }
        return ProjectAttachmentMeta(
            id = artifact.id,
            fileName = artifact.fileName,
            mimeType = artifact.mimeType,
            kind = kind,
            localPath = artifact.filePath,
            sizeBytes = artifact.sizeBytes,
            extractedPreview = preview.take(800),
            addedAtMillis = artifact.createdAtMillis,
        )
    }

    fun toGeneratedArtifact(meta: ProjectAttachmentMeta): GeneratedArtifact {
        val kind = when (meta.kind.uppercase(Locale.ROOT)) {
            "IMAGE" -> ArtifactKind.IMAGE
            "PDF" -> ArtifactKind.PDF
            "ZIP" -> ArtifactKind.ZIP
            "VIDEO" -> ArtifactKind.VIDEO
            "AUDIO" -> ArtifactKind.AUDIO
            else -> ArtifactKind.DOCUMENT
        }
        return GeneratedArtifact(
            id = meta.id,
            conversationId = "projects",
            title = meta.fileName,
            fileName = meta.fileName,
            mimeType = meta.mimeType,
            kind = kind,
            filePath = meta.localPath,
            sizeBytes = meta.sizeBytes,
            createdAtMillis = meta.addedAtMillis,
        )
    }

    fun duplicateAttachments(context: Context, originals: List<ProjectAttachmentMeta>): List<ProjectAttachmentMeta> {
        return originals.map { meta ->
            val src = File(meta.localPath)
            if (src.exists()) {
                val copyFile = File(filesDir(context), "${System.currentTimeMillis()}_copy_${src.name.takeLast(60)}")
                runCatching { src.copyTo(copyFile, overwrite = true) }
                meta.copy(
                    id = UUID.randomUUID().toString(),
                    localPath = if (copyFile.exists()) copyFile.absolutePath else meta.localPath,
                    addedAtMillis = System.currentTimeMillis(),
                )
            } else {
                meta.copy(id = UUID.randomUUID().toString(), addedAtMillis = System.currentTimeMillis())
            }
        }
    }

    fun duplicateCover(context: Context, originalPath: String): String {
        if (originalPath.isBlank()) return ""
        val src = File(originalPath)
        if (!src.exists()) return ""
        val copyFile = File(coversDir(context), "cover_copy_${System.currentTimeMillis()}.jpg")
        return runCatching {
            src.copyTo(copyFile, overwrite = true)
            copyFile.absolutePath
        }.getOrDefault("")
    }

    fun deleteLocalFiles(coverImagePath: String, attachments: List<ProjectAttachmentMeta>) {
        if (coverImagePath.isNotBlank()) {
            runCatching { File(coverImagePath).delete() }
        }
        attachments.forEach { meta ->
            if (meta.localPath.contains("enoc_projects")) {
                runCatching { File(meta.localPath).delete() }
            }
        }
    }

    fun loadBitmapOrNull(path: String, maxSize: Int = 1000): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            var sample = 1
            while (opts.outWidth / sample > maxSize || opts.outHeight / sample > maxSize) {
                sample *= 2
            }
            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        }.getOrNull()
    }
}
