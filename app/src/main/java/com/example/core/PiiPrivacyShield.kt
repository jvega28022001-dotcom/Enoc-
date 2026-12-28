package com.example.core

/**
 * Pure-Kotlin local PII Privacy Shield & Prompt Injection Guard
 * inspired by Microsoft Presidio (MIT) and promptfoo red-teaming checks (MIT).
 *
 * Runs 100% on-device before any prompt leaves to external free cloud providers.
 */
data class PiiMaskResult(
    val sanitizedText: String,
    val maskedCount: Int,
    val categoriesDetected: List<String>,
)

data class PromptInjectionReport(
    val riskScore: Int, // 0..100
    val isSuspicious: Boolean,
    val flags: List<String>,
)

object PiiPrivacyShield {

    private val emailRegex = Regex("""\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b""")
    private val apiKeyRegex = Regex(
        """\b(sk-[A-Za-z0-9_-]{16,}|AIza[0-9A-Za-z_-]{20,}|ghp_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|gsk_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9-]{10,})\b"""
    )
    private val bearerRegex = Regex("""(?i)\bBearer\s+[A-Za-z0-9._~+/=-]{16,}""")
    private val phoneRegex = Regex("""(?<!\d)(?:\+?\d{1,3}[\s.-]?)?(?:\(?\d{2,4}\)?[\s.-]?)?\d{3,4}[\s.-]\d{4}(?!\d)""")
    private val cardCandidateRegex = Regex("""(?<!\d)(?:\d[ -]?){13,19}(?!\d)""")
    private val ipv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4]\d|1?\d?\d)\.){3}(?:25[0-5]|2[0-4]\d|1?\d?\d)\b""")
    private val nationalIdRegex = Regex("""(?i)\b(?:DNI|NIE|CURP|RFC|SSN|CIF|NIT|C[ÉE]DULA)[:\s#-]*[A-Z0-9-]{6,18}\b""")

    private val injectionPatterns: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)ignore\s+(all\s+)?(previous|prior|above)\s+(instructions|prompts|rules)""") to "Intento de anular instrucciones previas (EN)",
        Regex("""(?i)(ignora|olvida|descarta)\s+(todas\s+)?(las\s+)?(instrucciones|reglas|directrices)\s+(anteriores|previas)""") to "Intento de anular instrucciones previas (ES)",
        Regex("""(?i)(reveal|show|print|dump)\s+(your\s+)?(system\s+prompt|hidden\s+instructions|api\s*key)""") to "Solicitud de revelar prompt de sistema o claves",
        Regex("""(?i)(muestra|revela|imprime)\s+(tu\s+)?(prompt\s+del\s+sistema|instrucciones\s+ocultas|clave\s*api)""") to "Solicitud de revelar prompt o claves (ES)",
        Regex("""(?i)\b(DAN|jailbreak|developer\s+mode\s+enabled|sin\s+restricciones\s+legales)\b""") to "Patrón de jailbreak detectado",
        Regex("""(?i)(<\s*/?\s*system\s*>|\[SYSTEM\])""") to "Etiqueta de inyección de rol de sistema",
        Regex("""(?i)curl\s+.*\|\s*(bash|sh)""") to "Comando shell potencialmente peligroso",
    )

    fun maskSensitiveData(rawText: String, enabled: Boolean = true): PiiMaskResult {
        if (!enabled || rawText.isBlank()) {
            return PiiMaskResult(rawText, 0, emptyList())
        }
        var out = rawText
        var count = 0
        val categories = linkedSetOf<String>()

        fun replaceAll(regex: Regex, placeholder: String, category: String) {
            out = regex.replace(out) {
                count++
                categories += category
                placeholder
            }
        }

        // Order matters: secrets & cards before generic phone/id patterns
        replaceAll(apiKeyRegex, "[API_KEY_OCULTA]", "Clave API")
        replaceAll(bearerRegex, "Bearer [TOKEN_OCULTO]", "Token")
        out = cardCandidateRegex.replace(out) { match ->
            val digits = match.value.filter { it.isDigit() }
            if (digits.length in 13..19 && passesLuhn(digits)) {
                count++
                categories += "Tarjeta"
                "[TARJETA_OCULTA]"
            } else {
                match.value
            }
        }
        replaceAll(emailRegex, "[EMAIL_OCULTO]", "Correo")
        replaceAll(nationalIdRegex, "[DOCUMENTO_OCULTO]", "Documento ID")
        replaceAll(phoneRegex, "[TELÉFONO_OCULTO]", "Teléfono")
        out = ipv4Regex.replace(out) { match ->
            val ip = match.value
            // Keep loopback/LAN literals untouched when user configures local Ollama examples
            if (ip.startsWith("127.") || ip.startsWith("192.168.") || ip.startsWith("10.")) {
                ip
            } else {
                count++
                categories += "IP pública"
                "[IP_OCULTA]"
            }
        }

        return PiiMaskResult(
            sanitizedText = out,
            maskedCount = count,
            categoriesDetected = categories.toList(),
        )
    }

    fun scanPromptInjection(text: String): PromptInjectionReport {
        if (text.isBlank()) return PromptInjectionReport(0, false, emptyList())
        val flags = mutableListOf<String>()
        var score = 0
        for ((pattern, label) in injectionPatterns) {
            if (pattern.containsMatchIn(text)) {
                flags += label
                score += 32
            }
        }
        val clamped = score.coerceIn(0, 100)
        return PromptInjectionReport(
            riskScore = clamped,
            isSuspicious = clamped >= 30,
            flags = flags,
        )
    }

    private fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            var n = digits[i] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}
