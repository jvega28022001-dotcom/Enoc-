package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ArtifactKind {
    IMAGE,
    PDF,
    DOCUMENT,
    ZIP,
    VIDEO,
    AUDIO,
}

data class GeneratedArtifact(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val kind: ArtifactKind,
    val filePath: String,
    val sizeBytes: Long,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

object ArtifactGenerator {
    private const val ARTIFACTS_DIR = "enoc_artifacts"
    private const val INDEX_FILE = "artifacts_index.json"

    private fun artifactsDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, ARTIFACTS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun sanitizeSlug(raw: String, fallback: String): String {
        val clean = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
        return clean.ifBlank { fallback }
    }

    suspend fun loadAllArtifacts(context: Context): List<GeneratedArtifact> = withContext(Dispatchers.IO) {
        val indexFile = File(artifactsDir(context), INDEX_FILE)
        if (!indexFile.exists()) return@withContext emptyList()
        try {
            val arr = JSONArray(indexFile.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val path = obj.optString("filePath")
                    if (path.isBlank() || !File(path).exists()) continue
                    val kind = runCatching { ArtifactKind.valueOf(obj.optString("kind")) }
                        .getOrDefault(ArtifactKind.DOCUMENT)
                    add(
                        GeneratedArtifact(
                            id = obj.optString("id"),
                            conversationId = obj.optString("conversationId"),
                            title = obj.optString("title"),
                            fileName = obj.optString("fileName"),
                            mimeType = obj.optString("mimeType"),
                            kind = kind,
                            filePath = path,
                            sizeBytes = obj.optLong("sizeBytes"),
                            createdAtMillis = obj.optLong("createdAtMillis"),
                        )
                    )
                }
            }.sortedByDescending { it.createdAtMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun appendToIndex(context: Context, artifact: GeneratedArtifact) {
        val indexFile = File(artifactsDir(context), INDEX_FILE)
        val existing = try {
            if (indexFile.exists()) JSONArray(indexFile.readText(StandardCharsets.UTF_8)) else JSONArray()
        } catch (_: Exception) {
            JSONArray()
        }
        val obj = JSONObject().apply {
            put("id", artifact.id)
            put("conversationId", artifact.conversationId)
            put("title", artifact.title)
            put("fileName", artifact.fileName)
            put("mimeType", artifact.mimeType)
            put("kind", artifact.kind.name)
            put("filePath", artifact.filePath)
            put("sizeBytes", artifact.sizeBytes)
            put("createdAtMillis", artifact.createdAtMillis)
        }
        existing.put(obj)
        indexFile.writeText(existing.toString(), StandardCharsets.UTF_8)
    }

    suspend fun registerExistingFile(
        context: Context,
        title: String,
        file: File,
        mimeType: String,
        kind: ArtifactKind,
        conversationId: String = "stickman_studio",
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = title.take(90),
            fileName = file.name,
            mimeType = mimeType,
            kind = kind,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun deleteArtifact(context: Context, artifactId: String): Boolean = withContext(Dispatchers.IO) {
        val indexFile = File(artifactsDir(context), INDEX_FILE)
        var deletedFile = false
        try {
            if (!indexFile.exists()) return@withContext false
            val arr = JSONArray(indexFile.readText(StandardCharsets.UTF_8))
            val kept = JSONArray()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("id") == artifactId) {
                    val path = obj.optString("filePath")
                    if (path.isNotBlank()) {
                        val f = File(path)
                        if (f.exists()) {
                            deletedFile = runCatching { f.delete() }.getOrDefault(false)
                        }
                    }
                } else {
                    kept.put(obj)
                }
            }
            indexFile.writeText(kept.toString(), StandardCharsets.UTF_8)
            true
        } catch (_: Exception) {
            deletedFile
        }
    }

    suspend fun saveGeneratedImage(
        context: Context,
        conversationId: String,
        title: String,
        bitmap: Bitmap,
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val slug = sanitizeSlug(title, "enoc_imagen")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${slug}_$stamp.png"
        val file = File(artifactsDir(context), fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = title.take(90),
            fileName = fileName,
            mimeType = "image/png",
            kind = ArtifactKind.IMAGE,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun createPdf(
        context: Context,
        conversationId: String,
        title: String,
        bodyText: String,
        sources: List<String> = emptyList(),
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val cleanTitle = DocumentExtractor.sanitizeText(title).ifBlank { "Informe Enoc" }
        val cleanBody = DocumentExtractor.sanitizeText(bodyText)
        val cleanSources = sources.map { DocumentExtractor.sanitizeText(it) }.filter { it.isNotBlank() }
        val slug = sanitizeSlug(cleanTitle, "enoc_informe")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${slug}_$stamp.pdf"
        val file = File(artifactsDir(context), fileName)
        val pdfBytes = renderPdfBytes(cleanTitle, cleanBody, cleanSources)
        file.writeBytes(pdfBytes)
        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = title.take(90),
            fileName = fileName,
            mimeType = "application/pdf",
            kind = ArtifactKind.PDF,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun createDocument(
        context: Context,
        conversationId: String,
        title: String,
        bodyText: String,
        extension: String = "md",
        sources: List<String> = emptyList(),
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val safeExt = when (extension.lowercase(Locale.ROOT)) {
            "txt" -> "txt"
            "html", "doc" -> "html"
            else -> "md"
        }
        val mime = when (safeExt) {
            "txt" -> "text/plain"
            "html" -> "text/html"
            else -> "text/markdown"
        }
        val slug = sanitizeSlug(title, "enoc_documento")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${slug}_$stamp.$safeExt"
        val file = File(artifactsDir(context), fileName)
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())

        val formattedContent = when (safeExt) {
            "html" -> buildHtmlDocument(title, bodyText, sources, dateStr)
            "txt" -> buildString {
                appendLine(title.uppercase(Locale.getDefault()))
                appendLine("Generado por Enoc · $dateStr")
                appendLine("=".repeat(50))
                appendLine()
                appendLine(stripMarkdown(bodyText))
                if (sources.isNotEmpty()) {
                    appendLine()
                    appendLine("FUENTES CONSULTADAS:")
                    sources.forEach { appendLine("- $it") }
                }
            }
            else -> buildString {
                appendLine("# $title")
                appendLine()
                appendLine("_Generado por Enoc · ${dateStr}_")
                appendLine()
                appendLine(bodyText)
                if (sources.isNotEmpty()) {
                    appendLine()
                    appendLine("## Fuentes consultadas")
                    sources.forEach { appendLine("- $it") }
                }
            }
        }

        file.writeText(formattedContent, StandardCharsets.UTF_8)
        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = title.take(90),
            fileName = fileName,
            mimeType = mime,
            kind = ArtifactKind.DOCUMENT,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun createDocx(
        context: Context,
        conversationId: String,
        title: String,
        bodyText: String,
        sources: List<String> = emptyList(),
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val cleanTitle = DocumentExtractor.sanitizeText(title).ifBlank { "Documento Enoc" }
        val slug = sanitizeSlug(cleanTitle, "enoc_docx")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${slug}_$stamp.docx"
        val file = File(artifactsDir(context), fileName)
        val bytes = OfficeDocumentGenerator.buildDocxBytes(
            title = cleanTitle,
            bodyMarkdown = bodyText,
            sources = sources,
        )
        file.writeBytes(bytes)
        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = cleanTitle.take(90),
            fileName = fileName,
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            kind = ArtifactKind.DOCUMENT,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun createPptx(
        context: Context,
        conversationId: String,
        deckTitle: String,
        slides: List<SlideDeckItem>,
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val cleanTitle = DocumentExtractor.sanitizeText(deckTitle).ifBlank { "Presentacion Enoc" }
        val slug = sanitizeSlug(cleanTitle, "enoc_pptx")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${slug}_$stamp.pptx"
        val file = File(artifactsDir(context), fileName)
        val bytes = OfficeDocumentGenerator.buildPptxBytes(
            deckTitle = cleanTitle,
            slides = slides,
        )
        file.writeBytes(bytes)
        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = cleanTitle.take(90),
            fileName = fileName,
            mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            kind = ArtifactKind.DOCUMENT,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun createZipFromFiles(
        context: Context,
        conversationId: String,
        title: String,
        files: List<Pair<String, ByteArray>>,
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val slug = sanitizeSlug(title, "enoc_paquete")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${slug}_$stamp.zip"
        val zipFile = File(artifactsDir(context), fileName)

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            val usedNames = mutableSetOf<String>()
            files.forEach { (rawEntryName, bytes) ->
                var safeName = rawEntryName
                    .replace('\\', '/')
                    .split('/')
                    .filter { it.isNotBlank() && it != "." && it != ".." }
                    .joinToString("/")
                    .ifBlank { "archivo.txt" }
                if (safeName in usedNames) {
                    safeName = "${usedNames.size}_$safeName"
                }
                usedNames.add(safeName)
                zos.putNextEntry(ZipEntry(safeName))
                zos.write(bytes)
                zos.closeEntry()
            }
        }

        val artifact = GeneratedArtifact(
            conversationId = conversationId,
            title = title.take(90),
            fileName = fileName,
            mimeType = "application/zip",
            kind = ArtifactKind.ZIP,
            filePath = zipFile.absolutePath,
            sizeBytes = zipFile.length(),
        )
        appendToIndex(context, artifact)
        artifact
    }

    suspend fun createBundleZipFromReply(
        context: Context,
        conversationId: String,
        title: String,
        bodyText: String,
        sources: List<String> = emptyList(),
    ): GeneratedArtifact = withContext(Dispatchers.IO) {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        val pdfBytes = renderPdfBytes(title, bodyText, sources)
        val mdBytes = buildString {
            appendLine("# $title")
            appendLine("\n_Generado por Enoc · ${dateStr}_\n")
            appendLine(bodyText)
        }.toByteArray(StandardCharsets.UTF_8)
        val txtBytes = stripMarkdown(bodyText).toByteArray(StandardCharsets.UTF_8)
        val htmlBytes = buildHtmlDocument(title, bodyText, sources, dateStr).toByteArray(StandardCharsets.UTF_8)
        val metaJson = JSONObject().apply {
            put("title", title)
            put("generatedBy", "Enoc AI")
            put("createdAt", dateStr)
            put("sources", JSONArray(sources))
        }.toString(2).toByteArray(StandardCharsets.UTF_8)

        createZipFromFiles(
            context = context,
            conversationId = conversationId,
            title = title,
            files = listOf(
                "informe.pdf" to pdfBytes,
                "documento.md" to mdBytes,
                "documento.html" to htmlBytes,
                "texto.txt" to txtBytes,
                "metadata.json" to metaJson,
            ),
        )
    }

    suspend fun exportToUserUri(
        context: Context,
        artifact: GeneratedArtifact,
        destUri: Uri,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val source = File(artifact.filePath)
            require(source.exists()) { "Archivo no encontrado." }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: error("No se pudo abrir el destino seleccionado.")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun loadBitmapThumbnail(artifact: GeneratedArtifact): Bitmap? {
        if (artifact.kind != ArtifactKind.IMAGE) return null
        return try {
            val file = File(artifact.filePath)
            if (!file.exists()) null else BitmapFactory.decodeFile(file.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    fun shareArtifact(context: Context, artifact: GeneratedArtifact): Boolean {
        return try {
            val file = File(artifact.filePath)
            if (!file.exists()) return false
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = artifact.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, artifact.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, artifact.fileName).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openArtifact(context: Context, artifact: GeneratedArtifact): Boolean {
        return try {
            val file = File(artifact.filePath)
            if (!file.exists()) return false
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, artifact.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        } catch (_: Exception) {
            shareArtifact(context, artifact)
        }
    }

    private fun renderPdfBytes(title: String, bodyText: String, sources: List<String>): ByteArray {
        val pageWidth = 595 // A4 points
        val pageHeight = 842
        val marginX = 48f
        val contentWidth = (pageWidth - marginX * 2).toInt()
        val topMargin = 54f
        val bottomLimit = pageHeight - 54f

        val accentColor = Color.rgb(66, 70, 82)
        val silverColor = Color.rgb(122, 126, 138)
        val inkColor = Color.rgb(20, 21, 26)

        val headerTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 10.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = silverColor
            textSize = 9f
        }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            strokeWidth = 1.2f
        }

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var cursorY = topMargin

        fun drawFooter() {
            val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
            canvas.drawLine(marginX, pageHeight - 40f, pageWidth - marginX, pageHeight - 40f, rulePaint)
            canvas.drawText("ENOC · Documento generado ($dateStr)", marginX, pageHeight - 25f, footerPaint)
            canvas.drawText("Página $pageNum", pageWidth - marginX - 50f, pageHeight - 25f, footerPaint)
        }

        fun newPage() {
            drawFooter()
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            cursorY = topMargin
        }

        fun drawWrapped(text: String, paint: TextPaint, extraSpacing: Float = 8f, indent: Float = 0f) {
            val width = (contentWidth - indent).toInt().coerceAtLeast(100)
            val maxChunkChars = 850
            val chunks = if (text.length <= maxChunkChars) {
                listOf(text)
            } else {
                buildList {
                    var start = 0
                    while (start < text.length) {
                        var end = (start + maxChunkChars).coerceAtMost(text.length)
                        if (end < text.length) {
                            val lastSpace = text.lastIndexOf(' ', end)
                            if (lastSpace > start + 200) end = lastSpace
                        }
                        add(text.substring(start, end).trim())
                        start = end
                        while (start < text.length && text[start].isWhitespace()) start++
                    }
                }
            }
            chunks.forEachIndexed { idx, chunk ->
                if (chunk.isEmpty()) return@forEachIndexed
                val layout = StaticLayout.Builder.obtain(chunk, 0, chunk.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2.5f, 1.15f)
                    .build()
                if (cursorY + layout.height > bottomLimit && cursorY > topMargin + 20f) {
                    newPage()
                }
                canvas.save()
                canvas.translate(marginX + indent, cursorY)
                layout.draw(canvas)
                canvas.restore()
                val spacing = if (idx == chunks.lastIndex) extraSpacing else 2f
                cursorY += layout.height + spacing
            }
        }

        // First page header banner
        canvas.drawText("ENOC · ARCHIVO EDITORIAL", marginX, cursorY, brandPaint)
        cursorY += 16f
        drawWrapped(title, headerTitlePaint, extraSpacing = 10f)
        canvas.drawLine(marginX, cursorY, pageWidth - marginX, cursorY, rulePaint)
        cursorY += 18f

        // Render paragraphs & headings cleanly
        bodyText.replace("\r\n", "\n").lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> cursorY += 6f
                trimmed.startsWith("### ") || trimmed.startsWith("## ") || trimmed.startsWith("# ") -> {
                    val heading = trimmed.trimStart('#').trim().replace("**", "")
                    cursorY += 4f
                    drawWrapped(heading, headingPaint, extraSpacing = 6f)
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                    val bullet = "•  " + trimmed.drop(2).replace("**", "").replace("`", "")
                    drawWrapped(bullet, bodyPaint, extraSpacing = 5f, indent = 10f)
                }
                else -> {
                    val clean = trimmed.replace("**", "").replace("`", "")
                    drawWrapped(clean, bodyPaint, extraSpacing = 6f)
                }
            }
        }

        if (sources.isNotEmpty()) {
            cursorY += 10f
            drawWrapped("Fuentes consultadas", headingPaint, extraSpacing = 6f)
            sources.forEach { src ->
                drawWrapped("•  $src", bodyPaint, extraSpacing = 4f, indent = 10f)
            }
        }

        drawFooter()
        doc.finishPage(page)

        val baos = ByteArrayOutputStream()
        doc.writeTo(baos)
        doc.close()
        return baos.toByteArray()
    }

    private fun buildHtmlDocument(
        title: String,
        bodyText: String,
        sources: List<String>,
        dateStr: String,
    ): String {
        val escapedTitle = escapeHtml(title)
        val htmlBody = bodyText.replace("\r\n", "\n").lines().joinToString("\n") { line ->
            val t = line.trim()
            when {
                t.startsWith("### ") -> "<h3>${escapeHtml(t.drop(4).replace("**", ""))}</h3>"
                t.startsWith("## ") -> "<h2>${escapeHtml(t.drop(3).replace("**", ""))}</h2>"
                t.startsWith("# ") -> "<h1>${escapeHtml(t.drop(2).replace("**", ""))}</h1>"
                t.startsWith("- ") || t.startsWith("* ") -> "<p style=\"margin-left:18px;\">&bull; ${escapeHtml(t.drop(2).replace("**", ""))}</p>"
                t.isEmpty() -> "<br/>"
                else -> "<p>${escapeHtml(t.replace("**", ""))}</p>"
            }
        }
        val sourcesHtml = if (sources.isEmpty()) "" else buildString {
            append("<h2>Fuentes consultadas</h2><ul>")
            sources.forEach { append("<li>${escapeHtml(it)}</li>") }
            append("</ul>")
        }
        return """
            <!DOCTYPE html>
            <html lang="es">
            <head>
              <meta charset="utf-8" />
              <title>$escapedTitle</title>
              <style>
                body { font-family: Georgia, serif; max-width: 780px; margin: 36px auto; padding: 0 20px; color: #16171C; line-height: 1.65; }
                header { border-bottom: 2px solid #3A3D47; padding-bottom: 12px; margin-bottom: 24px; }
                .brand { font-family: sans-serif; font-size: 11px; letter-spacing: 2px; color: #525663; font-weight: bold; }
                h1, h2, h3 { color: #14151A; }
                footer { margin-top: 32px; border-top: 1px solid #C6C9D2; padding-top: 10px; font-size: 12px; color: #6B7280; }
              </style>
            </head>
            <body>
              <header>
                <div class="brand">ENOC · DOCUMENTO EDITORIAL</div>
                <h1>$escapedTitle</h1>
              </header>
              $htmlBody
              $sourcesHtml
              <footer>Generado por Enoc · $dateStr</footer>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun stripMarkdown(text: String): String = text
        .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
        .replace("**", "")
        .replace("`", "")
}
