package com.example.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin structured JSON extractor, repairer, and schema validator
 * inspired by `567-labs/instructor` (MIT) and `dottxt-ai/outlines` (Apache-2.0).
 *
 * Ensures AI-generated storyboards, recipes, tables, and structured tools fail
 * loudly with clear diagnostics instead of silently breaking downstream parsers.
 */
data class JsonValidationResult(
    val isValid: Boolean,
    val jsonObject: JSONObject? = null,
    val jsonArray: JSONArray? = null,
    val rawCleaned: String = "",
    val repaired: Boolean = false,
    val errors: List<String> = emptyList(),
)

object StructuredJsonValidator {

    private val fenceRegex = Regex("""```(?:json)?\s*([\s\S]*?)```""", RegexOption.IGNORE_CASE)

    fun extractJsonCandidate(rawText: String): String {
        val trimmed = rawText.trim()
        fenceRegex.find(trimmed)?.groupValues?.getOrNull(1)?.trim()?.let { fenced ->
            if (fenced.startsWith("{") || fenced.startsWith("[")) return fenced
        }
        val firstObj = trimmed.indexOf('{')
        val firstArr = trimmed.indexOf('[')
        val start = when {
            firstObj < 0 -> firstArr
            firstArr < 0 -> firstObj
            else -> minOf(firstObj, firstArr)
        }
        if (start < 0) return trimmed
        val openChar = trimmed[start]
        val closeChar = if (openChar == '{') '}' else ']'
        val end = trimmed.lastIndexOf(closeChar)
        return if (end > start) trimmed.substring(start, end + 1) else trimmed.substring(start)
    }

    fun parseAndValidateObject(
        rawText: String,
        requiredKeys: List<String> = emptyList(),
    ): JsonValidationResult {
        val candidate = extractJsonCandidate(rawText)
        var repaired = false
        var obj = runCatching { JSONObject(candidate) }.getOrNull()
        var cleaned = candidate

        if (obj == null) {
            cleaned = repairMinorJsonIssues(candidate)
            obj = runCatching { JSONObject(cleaned) }.getOrNull()
            if (obj != null) repaired = true
        }

        if (obj == null) {
            return JsonValidationResult(
                isValid = false,
                rawCleaned = cleaned,
                repaired = false,
                errors = listOf("No se encontró un objeto JSON válido en la respuesta."),
            )
        }

        val missing = requiredKeys.filter { key ->
            !obj.has(key) || obj.isNull(key) || (obj.optString(key).isBlank() && obj.optJSONArray(key) == null && obj.optJSONObject(key) == null)
        }
        return if (missing.isEmpty()) {
            JsonValidationResult(
                isValid = true,
                jsonObject = obj,
                rawCleaned = cleaned,
                repaired = repaired,
            )
        } else {
            JsonValidationResult(
                isValid = false,
                jsonObject = obj,
                rawCleaned = cleaned,
                repaired = repaired,
                errors = missing.map { "Falta campo obligatorio: \"$it\"" },
            )
        }
    }

    fun parseAndValidateArray(rawText: String): JsonValidationResult {
        val candidate = extractJsonCandidate(rawText)
        var repaired = false
        var arr = runCatching { JSONArray(candidate) }.getOrNull()
        var cleaned = candidate
        if (arr == null) {
            cleaned = repairMinorJsonIssues(candidate)
            arr = runCatching { JSONArray(cleaned) }.getOrNull()
            if (arr != null) repaired = true
        }
        return if (arr != null) {
            JsonValidationResult(
                isValid = true,
                jsonArray = arr,
                rawCleaned = cleaned,
                repaired = repaired,
            )
        } else {
            JsonValidationResult(
                isValid = false,
                rawCleaned = cleaned,
                errors = listOf("No se encontró un arreglo JSON válido."),
            )
        }
    }

    private fun repairMinorJsonIssues(raw: String): String {
        var s = raw
            .replace("“", "\"")
            .replace("”", "\"")
            .replace("’", "'")
            .replace(Regex(""",\s*([}\]])"""), "$1") // trailing commas
            .trim()

        // Balance missing closing brackets/braces if output was truncated
        var openBraces = 0
        var openBrackets = 0
        var inQuotes = false
        var prev = '\u0000'
        for (c in s) {
            if (c == '"' && prev != '\\') inQuotes = !inQuotes
            if (!inQuotes) {
                when (c) {
                    '{' -> openBraces++
                    '}' -> if (openBraces > 0) openBraces--
                    '[' -> openBrackets++
                    ']' -> if (openBrackets > 0) openBrackets--
                }
            }
            prev = c
        }
        if (inQuotes) s += "\""
        repeat(openBrackets) { s += "]" }
        repeat(openBraces) { s += "}" }
        return s
    }
}
