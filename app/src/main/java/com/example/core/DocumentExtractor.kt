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
    val sizeBytes: Long = 0L,
    val note: String = "",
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
    private const val MAX_PDF_SCAN_BYTES = 18 * 1024 * 1024 // 18 MB prefix scan cap for heavy PDFs
    private const val MAX_PDF_PARSE_MILLIS = 6_500L
    private const val MAX_TEXT_PREFIX_BYTES = 600_000 // Read first 600 KB safely even for 50 MB TXT/CSV/JSON
    private const val MAX_ZIP_ENTRIES = 160
    private const val MAX_ZIP_TOTAL_EXTRACTED_BYTES = 2 * 1024 * 1024 // 2 MB cap against zip bombs
    private const val MAX_SINGLE_ZIP_FILE_BYTES = 160_000
    private const val MAX_OFFICE_XML_ENTRY_BYTES = 1_200_000

    private val ASCII_STREAM = "stream".toByteArray(StandardCharsets.US_ASCII)
    private val ASCII_ENDSTREAM = "endstream".toByteArray(StandardCharsets.US_ASCII)

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm",
        "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "css", "scss",
        "sql", "yml", "yaml", "toml", "ini", "cfg", "conf", "properties",
        "gradle", "sh", "bat", "c", "cpp", "h", "hpp", "cs", "go", "rs",
        "php", "rb", "swift", "dart", "log", "rtf", "svg",
    )

    fun readFileInfo(context: Context, uri: Uri): Pair<String, Long> {
        var fileName = "documento_${System.currentTimeMillis()}"
        var sizeBytes = 0L
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
            if (sizeBytes <= 0L) {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            }
        } catch (_: Exception) {
            // Keep defaults if provider doesn't expose metadata
        }
        return fileName to sizeBytes
    }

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
                        val (rawBytes, truncated) = readPrefixBytes(resolver.openInputStream(uri), MAX_TEXT_PREFIX_BYTES)
                        val effectiveSize = if (sizeBytes > 0L) sizeBytes else rawBytes.size.toLong()
                        val decoded = sanitizeText(String(rawBytes, StandardCharsets.UTF_8))
                        val safeText = if (decoded.isNotBlank() && isMostlyReadable(decoded)) {
                            val prefix = decoded.take(MAX_TEXT_CHARS)
                            if (truncated || decoded.length > MAX_TEXT_CHARS) {
                                "$prefix\n\n[Extracto inicial indexado de ${formatBytes(effectiveSize)}]"
                            } else {
                                prefix
                            }
                        } else {
                            "[Archivo binario adjunto: $fileName ($mimeType, ${formatBytes(effectiveSize)}). No contiene texto plano UTF-8 directo.]"
                        }
                        Result.success(
                            ChatAttachment(
                                fileName = fileName.take(180),
                                mimeType = mimeType.take(90),
                                kind = AttachmentKind.DOCUMENT,
                                sizeBytes = effectiveSize,
                                extractedText = safeText,
                                summaryBadge = ext.uppercase(Locale.ROOT).ifBlank { "DOC" },
                            )
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                Result.failure(IllegalStateException("El archivo es demasiado pesado para procesarlo en memoria. Prueba con una versión más ligera."))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun extractFromUri(context: Context, uri: Uri): Result<ExtractedDocument> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri) ?: "application/octet-stream"
                val (fileName, reportedSize) = readFileInfo(context, uri)
                val title = fileName.substringBeforeLast('.').ifBlank { fileName }.take(140)
                val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val lowerMime = mimeType.lowercase(Locale.ROOT)

                var actualSize = reportedSize
                var extractionNote = ""

                val extractedText = when {
                    lowerMime.contains("pdf") || ext == "pdf" -> {
                        val (pdfText, pdfNote, pdfSize) = extractPdfForLibrary(context, uri, fileName, reportedSize)
                        if (pdfSize > actualSize) actualSize = pdfSize
                        extractionNote = pdfNote
                        pdfText
                    }
                    lowerMime.contains("zip") || ext == "zip" -> {
                        val stream = resolver.openInputStream(uri)
                            ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir el archivo ZIP seleccionado."))
                        extractZipArchiveText(stream, fileName).first
                    }
                    ext in setOf("docx", "xlsx", "pptx", "odt") ||
                        lowerMime.contains("wordprocessingml") ||
                        lowerMime.contains("spreadsheetml") ||
                        lowerMime.contains("presentationml") -> {
                        val stream = resolver.openInputStream(uri)
                            ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir el documento Office seleccionado."))
                        extractOfficeZipDocument(stream, fileName, ext)
                    }
                    else -> {
                        val stream = resolver.openInputStream(uri)
                            ?: return@withContext Result.failure(IllegalStateException("No se pudo abrir el archivo seleccionado. Verifica que siga disponible en el dispositivo."))
                        val (bytes, truncated) = readPrefixBytes(stream, MAX_TEXT_PREFIX_BYTES)
                        if (actualSize <= 0L) actualSize = bytes.size.toLong()
                        val decoded = sanitizeText(String(bytes, StandardCharsets.UTF_8))
                        when {
                            decoded.isNotBlank() && isMostlyReadable(decoded) -> {
                                if (truncated) {
                                    extractionNote = "Se indexó el extracto inicial de un archivo de ${formatBytes(actualSize)}."
                                    "${decoded.take(MAX_TEXT_CHARS)}\n\n[Nota: extracto inicial indexado de ${formatBytes(actualSize)}]"
                                } else if (decoded.length > MAX_TEXT_CHARS) {
                                    extractionNote = "Texto extenso recortado a ${MAX_TEXT_CHARS} caracteres para consulta rápida."
                                    "${decoded.take(MAX_TEXT_CHARS)}\n\n[Nota: texto extenso resumido al límite de indexación (${MAX_TEXT_CHARS} caracteres)]"
                                } else {
                                    decoded
                                }
                            }
                            else -> {
                                extractionNote = "Archivo binario (${formatBytes(actualSize)}); se registró su ficha de referencia."
                                "Archivo de referencia cargado: $fileName ($mimeType · ${formatBytes(actualSize)}). No contiene texto plano UTF-8 directo."
                            }
                        }
                    }
                }

                val safeContent = sanitizeText(extractedText).ifBlank {
                    extractionNote = extractionNote.ifBlank { "No se encontró texto legible; se guardó la ficha del documento." }
                    "Documento cargado: $fileName ($mimeType · ${formatBytes(actualSize)}). Añade notas o texto extraído para consulta detallada."
                }.take(MAX_TEXT_CHARS)

                val words = safeContent.split(Regex("\\s+")).count { it.isNotBlank() }

                Result.success(
                    ExtractedDocument(
                        title = title,
                        fileName = fileName.take(180),
                        mimeType = mimeType.take(90),
                        content = safeContent,
                        wordCount = words,
                        sizeBytes = actualSize,
                        note = extractionNote,
                    )
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: OutOfMemoryError) {
                Result.failure(IllegalStateException("El archivo es demasiado pesado para procesarlo en memoria. Prueba con un archivo más ligero o dividido."))
            } catch (e: SecurityException) {
                Result.failure(IllegalStateException("Android revocó el acceso al archivo. Vuelve a seleccionarlo."))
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
                            val bytes = readZipEntryBounded(zis, MAX_OFFICE_XML_ENTRY_BYTES)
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

    private fun readPrefixBytes(stream: InputStream?, maxBytes: Int): Pair<ByteArray, Boolean> {
        if (stream == null) return ByteArray(0) to false
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16_384)
            var total = 0
            var truncated = false
            while (total < maxBytes) {
                val toRead = minOf(buf.size, maxBytes - total)
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
            }
            if (total >= maxBytes) {
                val extra = input.read()
                if (extra != -1) truncated = true
            }
            out.toByteArray() to truncated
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

    private fun extractPdfSummaryAndText(context: Context, uri: Uri, fileName: String): String =
        extractPdfForLibrary(context, uri, fileName, 0L).first

    private fun extractPdfForLibrary(
        context: Context,
        uri: Uri,
        fileName: String,
        reportedSize: Long,
    ): Triple<String, String, Long> {
        val sb = StringBuilder()
        val pageCount = countPdfPages(context, uri)
        val startMs = System.currentTimeMillis()
        var actualSize = reportedSize
        var wasTruncated = false
        var hitTimeBudget = false

        val rawText = try {
            val stream = context.contentResolver.openInputStream(uri)
            if (stream == null) {
                ""
            } else {
                val (pdfBytes, truncated) = readPrefixBytes(stream, MAX_PDF_SCAN_BYTES)
                wasTruncated = truncated
                if (actualSize <= 0L) actualSize = pdfBytes.size.toLong()
                val extractedChunks = mutableListOf<String>()

                // Fast byte-level stream scan (avoids duplicating 6-18 MB into ISO-8859-1 String)
                var searchIndex = 0
                var streamCount = 0
                while (streamCount < 220 && extractedChunks.size < 3000) {
                    if (System.currentTimeMillis() - startMs > MAX_PDF_PARSE_MILLIS) {
                        hitTimeBudget = true
                        break
                    }
                    val startMarker = indexOfAscii(pdfBytes, ASCII_STREAM, searchIndex)
                    if (startMarker < 0) break
                    var dataStart = startMarker + ASCII_STREAM.size
                    if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\r'.code.toByte()) dataStart++
                    if (dataStart < pdfBytes.size && pdfBytes[dataStart] == '\n'.code.toByte()) dataStart++
                    val endMarker = indexOfAscii(pdfBytes, ASCII_ENDSTREAM, dataStart)
                    if (endMarker <= dataStart) break
                    searchIndex = endMarker + ASCII_ENDSTREAM.size
                    streamCount++

                    // Skip image/binary streams cleanly so heavy PDFs parse quickly
                    if (isBinaryPdfStream(pdfBytes, startMarker, dataStart, endMarker)) continue

                    val sliceLen = (endMarker - dataStart).coerceAtMost(262_144)
                    val inflated = tryInflate(pdfBytes, dataStart, sliceLen)
                    val contentStr = if (inflated != null) {
                        if (looksLikeBinaryPayload(inflated)) continue
                        String(inflated, StandardCharsets.ISO_8859_1)
                    } else {
                        // Only scan uncompressed streams that contain PDF text operators
                        if (!containsPdfTextMarker(pdfBytes, dataStart, sliceLen)) continue
                        String(pdfBytes, dataStart, sliceLen, StandardCharsets.ISO_8859_1)
                    }
                    extractPdfTextOperatorsLinear(contentStr, extractedChunks)
                }

                sanitizeText(extractedChunks.joinToString(" "))
            }
        } catch (_: OutOfMemoryError) {
            ""
        } catch (_: Exception) {
            ""
        }

        sb.append("[PDF: ").append(fileName)
        if (pageCount > 0) sb.append(" · ").append(pageCount).append(" páginas")
        if (actualSize > 0L) sb.append(" · ").append(formatBytes(actualSize))
        sb.append("]\n")

        val note = when {
            rawText.length >= 24 && (wasTruncated || hitTimeBudget) ->
                "PDF pesado indexado parcialmente (${pageCount.takeIf { it > 0 }?.let { "$it págs · " } ?: ""}${formatBytes(actualSize)})."
            rawText.length >= 24 -> ""
            else -> "PDF indexado (${pageCount.takeIf { it > 0 }?.let { "$it págs · " } ?: ""}${formatBytes(actualSize)}) sin capa de texto ASCII directa (ej. escaneado o con gráficos)."
        }

        if (rawText.length >= 24) {
            sb.append(rawText.take(60_000))
            if (wasTruncated || hitTimeBudget) {
                sb.append("\n\n[Nota: PDF extenso indexado con límite seguro de tiempo/memoria.]")
            }
        } else {
            sb.append("PDF adjuntado ($pageCount páginas, ${formatBytes(actualSize)}). Su contenido está codificado como gráficos, fuentes embebidas o páginas escaneadas sin texto ASCII directo; usa el motor multimodal o indica qué aspecto deseas revisar.")
        }
        return Triple(sanitizeText(sb.toString()), note, actualSize)
    }

    private fun indexOfAscii(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        val maxStart = haystack.size - needle.size
        var i = fromIndex.coerceAtLeast(0)
        val first = needle[0]
        while (i <= maxStart) {
            if (haystack[i] == first) {
                var match = true
                for (j in 1 until needle.size) {
                    if (haystack[i + j] != needle[j]) {
                        match = false
                        break
                    }
                }
                if (match) return i
            }
            i++
        }
        return -1
    }

    private fun isBinaryPdfStream(
        pdfBytes: ByteArray,
        streamMarker: Int,
        dataStart: Int,
        dataEnd: Int,
    ): Boolean {
        if (dataEnd - dataStart >= 4) {
            val b0 = pdfBytes[dataStart].toInt() and 0xFF
            val b1 = pdfBytes[dataStart + 1].toInt() and 0xFF
            val b2 = pdfBytes[dataStart + 2].toInt() and 0xFF
            val b3 = pdfBytes[dataStart + 3].toInt() and 0xFF
            // JPEG, PNG, GIF, RIFF/WEBP
            if ((b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) ||
                (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) ||
                (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) ||
                (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46)
            ) {
                return true
            }
        }
        val headerStart = (streamMarker - 220).coerceAtLeast(0)
        val header = String(pdfBytes, headerStart, streamMarker - headerStart, StandardCharsets.ISO_8859_1)
        return header.contains("/Subtype/Image") ||
            header.contains("/Subtype /Image") ||
            header.contains("/DCTDecode") ||
            header.contains("/JPXDecode") ||
            header.contains("/JBIG2Decode") ||
            header.contains("/CCITTFaxDecode")
    }

    private fun looksLikeBinaryPayload(bytes: ByteArray): Boolean {
        val sample = bytes.size.coerceAtMost(256)
        if (sample < 16) return false
        var weird = 0
        for (i in 0 until sample) {
            val c = bytes[i].toInt() and 0xFF
            if (c == 0 || (c < 9) || (c in 14..31)) weird++
        }
        return weird * 4 > sample
    }

    private fun containsPdfTextMarker(bytes: ByteArray, start: Int, len: Int): Boolean {
        val end = (start + len).coerceAtMost(bytes.size)
        var i = start
        while (i + 1 < end) {
            val a = bytes[i]
            val b = bytes[i + 1]
            if ((a == 'B'.code.toByte() && b == 'T'.code.toByte()) ||
                (a == 'T'.code.toByte() && (b == 'j'.code.toByte() || b == 'J'.code.toByte()))
            ) {
                return true
            }
            i++
        }
        return false
    }

    private fun tryInflate(source: ByteArray, offset: Int, length: Int): ByteArray? {
        if (length < 4) return null
        val inflater = Inflater()
        return try {
            inflater.setInput(source, offset, length)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (!inflater.finished() && total < 262_144) {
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

    // O(n) single-pass parser — eliminates catastrophic regex backtracking on heavy/malformed PDFs
    private fun extractPdfTextOperatorsLinear(streamText: String, target: MutableList<String>) {
        val len = streamText.length
        var i = 0
        while (i < len && target.size < 3000) {
            val ch = streamText[i]
            if (ch == '(') {
                val start = i + 1
                var j = start
                var depth = 1
                while (j < len && depth > 0 && j - start < 4000) {
                    val c = streamText[j]
                    if (c == '\\') {
                        j += 2
                        continue
                    } else if (c == '(') {
                        depth++
                    } else if (c == ')') {
                        depth--
                    }
                    j++
                }
                if (depth == 0 && j - 1 > start) {
                    val clean = decodePdfLiteralText(streamText.substring(start, j - 1))
                    if (clean.length >= 2 &&
                        clean.any { it.isLetterOrDigit() } &&
                        !clean.startsWith("PDF") &&
                        !clean.contains("Adobe", ignoreCase = true) &&
                        isMostlyReadable(clean)
                    ) {
                        target.add(clean)
                    }
                }
                i = j
            } else if (ch == '<' && target.size < 300 && i + 5 < len && streamText[i + 1] != '<') {
                val endHex = streamText.indexOf('>', i + 1)
                if (endHex in (i + 5)..(i + 240)) {
                    val candidate = streamText.substring(i + 1, endHex)
                    if (candidate.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ' ' }) {
                        val clean = decodePdfHexText(candidate)
                        if (clean.length >= 2 && clean.any { it.isLetterOrDigit() } && isMostlyReadable(clean)) {
                            target.add(clean)
                        }
                    }
                    i = endHex + 1
                } else {
                    i++
                }
            } else {
                i++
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
