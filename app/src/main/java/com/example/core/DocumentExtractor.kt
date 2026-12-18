package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

data class ExtractedDocument(
    val title: String,
    val fileName: String,
    val mimeType: String,
    val content: String,
    val wordCount: Int,
)

enum class AttachmentKind {
    IMAGE,
    PDF,
    ZIP,
    DOCUMENT,
}

data class ChatAttachment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val fileName: String,
    val mimeType: String,
    val kind: AttachmentKind,
    val sizeBytes: Long = 0L,
    val bitmap: Bitmap? = null,
    val inlineBytes: ByteArray? = null,
    val extractedText: String = "",
    val summaryBadge: String = "",
)

object DocumentExtractor {
    private const val MAX_TEXT_CHARS = 100_000
    private const val MAX_INLINE_PDF_BYTES = 14 * 1024 * 1024 // 14 MB safe under Gemini 20MB inline limit
    private const val MAX_ZIP_ENTRIES = 120
    private const val MAX_ZIP_TOTAL_EXTRACTED_BYTES = 2 * 1024 * 1024 // 2 MB cap against zip bombs
    private const val MAX_SINGLE_ZIP_FILE_BYTES = 120_000

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm",
        "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "css", "scss",
        "sql", "yml", "yaml", "toml", "ini", "cfg", "conf", "properties",
        "gradle", "sh", "bat", "c", "cpp", "h", "hpp", "cs", "go", "rs",
        "php", "rb", "swift", "dart", "log", "rtf", "svg",
    )

    suspend fun extractChatAttachment(context: Context, uri: Uri): Result<ChatAttachment> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                var fileName = "archivo_${System.currentTimeMillis()}"
                var sizeBytes = 0L

                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                    }
                }

                val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val lowerMime = mimeType.lowercase(Locale.ROOT)

                when {
                    lowerMime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "bmp", "gif") -> {
                        val bmp = loadScaledBitmap(context, uri, maxDim = 1400)
                            ?: return@withContext Result.failure(IllegalArgumentException("No se pudo decodificar la imagen."))
                        Result.success(
                            ChatAttachment(
                                fileName = fileName.take(180),
                                mimeType = if (lowerMime.startsWith("image/")) mimeType else "image/jpeg",
                                kind = AttachmentKind.IMAGE,
                                sizeBytes = sizeBytes,
                                bitmap = bmp,
                                summaryBadge = "${bmp.width}×${bmp.height}",
                            )
                        )
                    }

                    lowerMime.contains("pdf") || ext == "pdf" -> {
                        val pdfBytes = readBoundedBytes(resolver.openInputStream(uri), MAX_INLINE_PDF_BYTES)
                        val actualSize = if (sizeBytes > 0L) sizeBytes else (pdfBytes?.size?.toLong() ?: 0L)
                        val pageCount = countPdfPages(context, uri)
                        val localExtracted = extractPdfSummaryAndText(context, uri, fileName)
                        Result.success(
                            ChatAttachment(
                                fileName = fileName.take(180),
                                mimeType = "application/pdf",
                                kind = AttachmentKind.PDF,
                                sizeBytes = actualSize,
                                inlineBytes = pdfBytes,
                                extractedText = sanitizeText(localExtracted).take(MAX_TEXT_CHARS),
                                summaryBadge = if (pageCount > 0) "$pageCount págs" else "PDF",
                            )
                        )
                    }

                    lowerMime.contains("zip") || ext == "zip" -> {
                        val zipAnalysis = extractZipArchiveText(resolver.openInputStream(uri), fileName)
                        Result.success(
                            ChatAttachment(
                                fileName = fileName.take(180),
                                mimeType = "application/zip",
                                kind = AttachmentKind.ZIP,
                                sizeBytes = sizeBytes,
                                extractedText = sanitizeText(zipAnalysis.first).take(MAX_TEXT_CHARS),
                                summaryBadge = "${zipAnalysis.second} archivos",
                            )
                        )
                    }

                    ext in setOf("docx", "xlsx", "pptx", "odt") ||
                        lowerMime.contains("wordprocessingml") ||
                        lowerMime.contains("spreadsheetml") ||
                        lowerMime.contains("presentationml") -> {
                        val officeText = extractOfficeZipDocument(resolver.openInputStream(uri), fileName, ext)
                        Result.success(
                            ChatAttachment(
                                fileName = fileName.take(180),
                                mimeType = mimeType.take(90),
                                kind = AttachmentKind.DOCUMENT,
                                sizeBytes = sizeBytes,
                                extractedText = sanitizeText(officeText).take(MAX_TEXT_CHARS),
                                summaryBadge = ext.uppercase(Locale.ROOT).ifBlank { "DOC" },
                            )
                        )
                    }

                    else -> {
                        val rawBytes = readBoundedBytes(resolver.openInputStream(uri), 1_500_000) ?: ByteArray(0)
                        val decoded = sanitizeText(String(rawBytes, StandardCharsets.UTF_8))
                        val safeText = if (decoded.isNotBlank() && isMostlyReadable(decoded)) {
                            decoded.take(MAX_TEXT_CHARS)
                        } else {
                            "[Archivo binario adjunto: $fileName ($mimeType, ${formatBytes(if (sizeBytes > 0L) sizeBytes else rawBytes.size.toLong())}). No contiene texto plano UTF-8 directo.]"
                        }
                        Result.success(
                            ChatAttachment(
                                fileName = fileName.take(180),
                                mimeType = mimeType.take(90),
                                kind = AttachmentKind.DOCUMENT,
                                sizeBytes = if (sizeBytes > 0L) sizeBytes else rawBytes.size.toLong(),
                                extractedText = safeText,
                                summaryBadge = ext.uppercase(Locale.ROOT).ifBlank { "DOC" },
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun extractFromUri(context: Context, uri: Uri): Result<ExtractedDocument> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "text/plain"
                var fileName = "documento_${System.currentTimeMillis()}.txt"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            fileName = cursor.getString(idx) ?: fileName
                        }
                    }
                }
                val title = fileName.substringBeforeLast('.').ifBlank { fileName }.take(140)
                val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val lowerMime = mimeType.lowercase(Locale.ROOT)

                val extractedText = when {
                    lowerMime.contains("pdf") || ext == "pdf" ->
                        extractPdfSummaryAndText(context, uri, fileName)
                    lowerMime.contains("zip") || ext == "zip" ->
                        extractZipArchiveText(resolver.openInputStream(uri), fileName).first
                    ext in setOf("docx", "xlsx", "pptx", "odt") ||
                        lowerMime.contains("wordprocessingml") ||
                        lowerMime.contains("spreadsheetml") ->
                        extractOfficeZipDocument(resolver.openInputStream(uri), fileName, ext)
                    else -> {
                        resolver.openInputStream(uri)?.use { input ->
                            val bytes = readBoundedBytes(input, 2_000_000) ?: ByteArray(0)
                            String(bytes, StandardCharsets.UTF_8).replace('\u0000', ' ').trim()
                        } ?: ""
                    }
                }

                val safeContent = sanitizeText(extractedText).ifBlank {
                    "Documento cargado: $fileName ($mimeType). Añade notas o texto extraído para consulta detallada."
                }.take(MAX_TEXT_CHARS)

                val words = safeContent.split(Regex("\\s+")).count { it.isNotBlank() }

                Result.success(
                    ExtractedDocument(
                        title = title,
                        fileName = fileName.take(180),
                        mimeType = mimeType.take(90),
                        content = safeContent,
                        wordCount = words,
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun extractZipArchiveText(inputStream: InputStream?, fileName: String): Pair<String, Int> {
        if (inputStream == null) return "[Archivo ZIP vacío: $fileName]" to 0
        val fileTree = mutableListOf<String>()
        val extractedBodies = StringBuilder()
        var totalEntries = 0
        var totalBytesRead = 0

        inputStream.use { raw ->
            ZipInputStream(raw).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && totalEntries < MAX_ZIP_ENTRIES) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..")) {
                        totalEntries++
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val sizeLabel = if (entry.size >= 0L) formatBytes(entry.size) else "?"
                        fileTree.add("- $name ($sizeLabel)")

                        if (ext in TEXT_EXTENSIONS && totalBytesRead < MAX_ZIP_TOTAL_EXTRACTED_BYTES) {
                            val bytes = readZipEntryBounded(zis, MAX_SINGLE_ZIP_FILE_BYTES)
                            totalBytesRead += bytes.size
                            val text = String(bytes, StandardCharsets.UTF_8).replace('\u0000', ' ').trim()
                            if (text.isNotBlank() && isMostlyReadable(text)) {
                                extractedBodies.appendLine("\n--- ARCHIVO EN ZIP: $name ---")
                                extractedBodies.appendLine(text.take(12_000))
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        val sb = StringBuilder()
        sb.appendLine("[Archivo ZIP analizado: $fileName · $totalEntries archivo(s)]")
        sb.appendLine("Estructura interna:")
        fileTree.take(80).forEach { sb.appendLine(it) }
        if (extractedBodies.isNotEmpty()) {
            sb.appendLine("\nContenido textual extraído:")
            sb.append(extractedBodies.toString())
        } else {
            sb.appendLine("\n(No se encontraron archivos de texto plano legibles dentro del ZIP.)")
        }
        return sb.toString() to totalEntries
    }

    private fun extractOfficeZipDocument(inputStream: InputStream?, fileName: String, ext: String): String {
        if (inputStream == null) return "[Documento $fileName vacío]"
        val sb = StringBuilder()
        sb.appendLine("[Documento ${ext.uppercase(Locale.ROOT)}: $fileName]")
        var totalRead = 0

        try {
            inputStream.use { raw ->
                ZipInputStream(raw).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null && totalRead < MAX_ZIP_TOTAL_EXTRACTED_BYTES) {
                        val name = entry.name
                        val isRelevantXml = when {
                            name == "word/document.xml" -> true
                            name == "xl/sharedStrings.xml" -> true
                            name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> true
                            name.startsWith("ppt/slides/slide") && name.endsWith(".xml") -> true
                            name == "content.xml" -> true
                            else -> false
                        }
                        if (!entry.isDirectory && isRelevantXml) {
                            val bytes = readZipEntryBounded(zis, 500_000)
                            totalRead += bytes.size
                            val xml = String(bytes, StandardCharsets.UTF_8)
                            val plain = xml
                                .replace(Regex("</w:p>|</text:p>|</a:p>|</row>|</si>"), "\n")
                                .replace(Regex("<[^>]+>"), " ")
                                .replace("&amp;", "&")
                                .replace("&lt;", "<")
                                .replace("&gt;", ">")
                                .replace("&quot;", "\"")
                                .replace("&apos;", "'")
                                .replace(Regex("[ \\t]+"), " ")
                                .replace(Regex("\\n{3,}"), "\n\n")
                                .trim()
                            if (plain.isNotBlank()) {
                                sb.appendLine(plain)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (_: Exception) {
            sb.appendLine("No se pudo extraer XML interno completo de $fileName.")
        }
        return sb.toString().trim()
    }

    private fun readZipEntryBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buf.size, maxBytes - total)
            val read = zis.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun readBoundedBytes(stream: InputStream?, maxBytes: Int): ByteArray? {
        if (stream == null) return null
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16_384)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
    }

    private fun countPdfPages(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { it.pageCount }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun sanitizeText(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch == '\u0000' -> continue
                ch == '\n' || ch == '\r' || ch == '\t' -> sb.append(ch)
                ch.code in 1..31 || ch.code == 127 -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun isMostlyReadable(text: String): Boolean {
        if (text.isEmpty()) return false
        val sample = text.take(500)
        val printable = sample.count { ch ->
            ch == '\n' || ch == '\r' || ch == '\t' || (!Character.isISOControl(ch) && ch != '\u0000')
        }
        return printable.toFloat() / sample.length.toFloat() >= 0.85f
    }

    private fun extractPdfSummaryAndText(context: Context, uri: Uri, fileName: String): String {
        val sb = StringBuilder()
        val pageCount = countPdfPages(context, uri)

        val rawText = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val pdfBytes = readBoundedBytes(stream, 8_000_000) ?: ByteArray(0)
                val extractedChunks = mutableListOf<String>()

                // 1. Decompress FlateDecode (zlib) streams inside PDF
                val rawLatin = String(pdfBytes, StandardCharsets.ISO_8859_1)
                var searchIndex = 0
                var streamCount = 0
                while (streamCount < 140) {
                    val startMarker = rawLatin.indexOf("stream", searchIndex)
                    if (startMarker < 0) break
                    var dataStart = startMarker + 6
                    if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
                    if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++
                    val endMarker = rawLatin.indexOf("endstream", dataStart)
                    if (endMarker <= dataStart) break
                    searchIndex = endMarker + 9
                    streamCount++

                    val sliceLen = (endMarker - dataStart).coerceAtMost(512_000)
                    val inflated = tryInflate(pdfBytes, dataStart, sliceLen)
                    val contentStr = if (inflated != null) {
                        String(inflated, StandardCharsets.ISO_8859_1)
                    } else {
                        String(pdfBytes, dataStart, sliceLen, StandardCharsets.ISO_8859_1)
                    }
                    extractPdfTextOperators(contentStr, extractedChunks)
                    if (extractedChunks.size >= 2500) break
                }

                // 2. Also scan top-level uncompressed strings if needed
                if (extractedChunks.isEmpty()) {
                    extractPdfTextOperators(rawLatin, extractedChunks)
                }

                sanitizeText(extractedChunks.joinToString(" "))
            } ?: ""
        } catch (_: Exception) {
            ""
        }

        sb.append("[PDF: ").append(fileName)
        if (pageCount > 0) sb.append(" · ").append(pageCount).append(" páginas")
        sb.append("]\n")
        if (rawText.length >= 24) {
            sb.append(rawText.take(60_000))
        } else {
            sb.append("PDF adjuntado ($pageCount páginas). Su contenido está codificado como gráficos o páginas escaneadas sin texto ASCII directo; usa el motor multimodal o indica qué aspecto deseas revisar.")
        }
        return sanitizeText(sb.toString())
    }

    private fun tryInflate(source: ByteArray, offset: Int, length: Int): ByteArray? {
        if (length < 4) return null
        val inflater = Inflater()
        return try {
            inflater.setInput(source, offset, length)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (!inflater.finished() && total < 512_000) {
                val count = inflater.inflate(buf)
                if (count <= 0) break
                out.write(buf, 0, count)
                total += count
            }
            if (total > 0) out.toByteArray() else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    private fun decodePdfLiteralText(rawLatin: String): String {
        val unescaped = rawLatin
            .replace("\\(", "(")
            .replace("\\)", ")")
            .replace("\\n", "\n")
            .replace("\\r", " ")
            .replace("\\t", " ")
            .replace("\\\\", "\\")
        val bytes = unescaped.toByteArray(StandardCharsets.ISO_8859_1)
        val hasUtf16Bom = bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()
        val nulCount = bytes.count { it == 0.toByte() }
        val decoded = if (hasUtf16Bom || (bytes.size >= 4 && nulCount * 3 >= bytes.size)) {
            val start = if (hasUtf16Bom) 2 else 0
            String(bytes, start, bytes.size - start, StandardCharsets.UTF_16BE)
        } else {
            unescaped
        }
        return sanitizeText(decoded)
    }

    private fun decodePdfHexText(hexRaw: String): String {
        val hex = hexRaw.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (hex.length < 4 || hex.length % 2 != 0) return ""
        val bytes = ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        val nulCount = bytes.count { it == 0.toByte() }
        val decoded = if (nulCount * 3 >= bytes.size) {
            String(bytes, StandardCharsets.UTF_16BE)
        } else {
            String(bytes, StandardCharsets.UTF_8)
        }
        return sanitizeText(decoded)
    }

    private fun extractPdfTextOperators(streamText: String, target: MutableList<String>) {
        // Parenthesized PDF string operators: (Hello) Tj / [(Hello) -20 (World)] TJ
        val parenRegex = Regex("\\(([^()\\\\]*(?:\\\\.[^()\\\\]*)*)\\)")
        parenRegex.findAll(streamText).forEach { m ->
            val clean = decodePdfLiteralText(m.groupValues[1])
            if (clean.length >= 2 &&
                clean.any { it.isLetterOrDigit() } &&
                !clean.startsWith("PDF") &&
                !clean.contains("Adobe", ignoreCase = true) &&
                isMostlyReadable(clean)
            ) {
                target.add(clean)
            }
        }
        // Hex-encoded PDF text operators: <00480065006C006C006F> Tj
        if (target.size < 200) {
            val hexRegex = Regex("<([0-9A-Fa-f]{4,240})>\\s*(?:Tj|'|\"|\\])")
            hexRegex.findAll(streamText).forEach { m ->
                val clean = decodePdfHexText(m.groupValues[1])
                if (clean.length >= 2 && clean.any { it.isLetterOrDigit() } && isMostlyReadable(clean)) {
                    target.add(clean)
                }
            }
        }
    }

    suspend fun loadScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sampleSize = 1
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val decoded = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                    if (decoded != null) return@withContext decoded
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    return@withContext ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        val w = info.size.width
                        val h = info.size.height
                        if (w > maxDim || h > maxDim) {
                            val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                            decoder.setTargetSize(
                                (w * ratio).toInt().coerceAtLeast(1),
                                (h * ratio).toInt().coerceAtLeast(1),
                            )
                        }
                        decoder.isMutableRequired = false
                    }
                }
                null
            } catch (_: Exception) {
                null
            }
        }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
