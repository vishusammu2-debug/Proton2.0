package com.example.language

import com.example.domain.model.SupportedLanguage

data class LanguageDetectionResult(
    val primaryLanguage: SupportedLanguage,
    val secondaryLanguage: SupportedLanguage? = null,
    val isMixed: Boolean = false,
    val confidence: Float,
    val needsClarification: Boolean,
    val reason: String
)

/**
 * Deterministic multi-script + dialect + Romanized-mixed detector supporting all 17 Indian languages,
 * including Uttara Kannada Kannada dialect and Kannada-English / Hindi-English code-switching.
 */
object LanguageDetector {

    private val uttaraKannadaNativeMarkers = setOf(
        "ಆತಾ", "ಎಂಥಾ", "ಎಂತ", "ಹೋಗ್ತಾ", "ಬರ್ತಾ", "ಮಾರಾಯ", "ಮಾರಾಯ್ರೆ", "ಹೌದಾ",
        "ಆಗ್ತದಾ", "ಇರ್ತದೆ", "ಕೊಡ್ತೀನಿ", "ಬೇಡ್ವಾ", "ಹೇಗಿದ್ದಿ", "ಚೆನ್ನಾಗಿದ್ದೀಯಾ",
        "ನಮ್ಮೂರು", "ಕಡಲತೀರ", "ಸಿರಸಿ", "ಕುಮಟಾ", "ಕಾರವಾರ", "ಹೊನ್ನಾವರ", "ಭಟ್ಕಳ"
    )

    private val uttaraKannadaRomanMarkers = setOf(
        "entha", "aata", "hogta", "barta", "maaraaya", "maraya", "houda",
        "agtada", "sirsi", "kumta", "karwar", "honnavar", "bhatkal", "hege"
    )

    private val kannadaRomanMarkers = setOf(
        "namaskara", "hegidira", "chennagide", "kannada", "nanna", "nimma",
        "yakke", "yaake", "illi", "alli", "madi", "maadi", "helu", "kelsa",
        "gottilla", "gottide", "beku", "beda", "houdu", "alla"
    )

    private val hindiRomanMarkers = setOf(
        "namaste", "kaise", "kya", "hai", "hain", "mera", "tera", "aap",
        "tum", "haan", "nahi", "kahan", "kab", "kyun", "bhai", "dost",
        "chalo", "karo", "batao", "samjhao", "hindi", "theek", "accha"
    )

    private val marathiMarkers = setOf("आहे", "आहेत", "नाही", "तुम्ही", "माझं", "कसं", "मराठी", "काय")
    private val sanskritMarkers = setOf("अस्ति", "भवति", "नमः", "संस्कृत", "संस्कृतम्", "तत्", "अहम्", "त्वम्", "श्लोक")
    private val konkaniMarkers = setOf("कोंकणी", "आसा", "म्हज्या", "तुज्या", "किदें", "बरें")
    private val assameseMarkers = setOf("অসমীয়া", "আছে", "নাই", "মই", "তুমি", "কেনে", "ৰ", "ৱ")

    fun detect(text: String): LanguageDetectionResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.ENGLISH,
                confidence = 0.2f,
                needsClarification = true,
                reason = "Empty input"
            )
        }

        val counts = mutableMapOf<SupportedLanguage, Int>()
        var latinCount = 0

        for (ch in trimmed) {
            val code = ch.code
            when (code) {
                in 0x0900..0x097F -> increment(counts, SupportedLanguage.HINDI) // Devanagari bucket
                in 0x0C80..0x0CFF -> increment(counts, SupportedLanguage.KANNADA)
                in 0x0C00..0x0C7F -> increment(counts, SupportedLanguage.TELUGU)
                in 0x0B80..0x0BFF -> increment(counts, SupportedLanguage.TAMIL)
                in 0x0D00..0x0D7F -> increment(counts, SupportedLanguage.MALAYALAM)
                in 0x0A80..0x0AFF -> increment(counts, SupportedLanguage.GUJARATI)
                in 0x0980..0x09FF -> increment(counts, SupportedLanguage.BENGALI)
                in 0x0A00..0x0A7F -> increment(counts, SupportedLanguage.PUNJABI)
                in 0x0B00..0x0B7F -> increment(counts, SupportedLanguage.ODIA)
                in 0x0600..0x06FF -> increment(counts, SupportedLanguage.URDU)
                in 0xABC0..0xABFF -> increment(counts, SupportedLanguage.MANIPURI)
                in 0x0041..0x005A, in 0x0061..0x007A -> latinCount++
            }
        }

        val totalLetters = counts.values.sum() + latinCount
        if (totalLetters == 0) {
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.ENGLISH,
                confidence = 0.25f,
                needsClarification = true,
                reason = "No recognizable script letters found"
            )
        }

        val tokens = trimmed.lowercase()
            .split(Regex("[\\s,.!?;:\"'()]+"))
            .filter { it.isNotBlank() }

        // Disambiguate Devanagari into Hindi / Marathi / Sanskrit / Konkani
        if ((counts[SupportedLanguage.HINDI] ?: 0) > 0) {
            val devanagariScore = counts.remove(SupportedLanguage.HINDI) ?: 0
            val target = when {
                tokens.any { it in konkaniMarkers } -> SupportedLanguage.KONKANI
                tokens.any { it in sanskritMarkers } -> SupportedLanguage.SANSKRIT
                tokens.any { it in marathiMarkers } || trimmed.contains("ळ") -> SupportedLanguage.MARATHI
                else -> SupportedLanguage.HINDI
            }
            counts[target] = devanagariScore
        }

        // Disambiguate Bengali vs Assamese (Assamese uses ৰ U+09F0 and ৱ U+09F1)
        if ((counts[SupportedLanguage.BENGALI] ?: 0) > 0) {
            val bnCount = counts[SupportedLanguage.BENGALI] ?: 0
            if (trimmed.contains('\u09F0') || trimmed.contains('\u09F1') ||
                tokens.any { it in assameseMarkers }
            ) {
                counts.remove(SupportedLanguage.BENGALI)
                counts[SupportedLanguage.ASSAMESE] = bnCount
            }
        }

        // Disambiguate Kannada vs Uttara Kannada dialect
        if ((counts[SupportedLanguage.KANNADA] ?: 0) > 0) {
            val knCount = counts[SupportedLanguage.KANNADA] ?: 0
            if (uttaraKannadaNativeMarkers.any { trimmed.contains(it) }) {
                counts.remove(SupportedLanguage.KANNADA)
                counts[SupportedLanguage.UTTARA_KANNADA] = knCount
            }
        }

        val indicSorted = counts.entries.sortedByDescending { it.value }
        val topIndic = indicSorted.firstOrNull()

        if (topIndic != null) {
            val indicRatio = topIndic.value.toFloat() / totalLetters
            val latinRatio = latinCount.toFloat() / totalLetters
            val isMixed = latinRatio >= 0.18f && indicRatio >= 0.18f
            val confidence = (0.75f + indicRatio * 0.25f).coerceIn(0f, 0.99f)
            return LanguageDetectionResult(
                primaryLanguage = topIndic.key,
                secondaryLanguage = if (isMixed) SupportedLanguage.ENGLISH else null,
                isMixed = isMixed,
                confidence = confidence,
                needsClarification = false,
                reason = if (isMixed) {
                    "Detected ${topIndic.key.displayName} + English mixed script"
                } else {
                    "Detected ${topIndic.key.scriptLabel} script"
                }
            )
        }

        // Pure Latin script: check for Romanized Uttara Kannada, Kanglish, Hinglish, or explicit language name
        val ukMatches = tokens.count { it in uttaraKannadaRomanMarkers }
        val knMatches = tokens.count { it in kannadaRomanMarkers }
        val hiMatches = tokens.count { it in hindiRomanMarkers }

        if (ukMatches > 0) {
            val isMixed = tokens.size > ukMatches
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.UTTARA_KANNADA,
                secondaryLanguage = if (isMixed) SupportedLanguage.ENGLISH else null,
                isMixed = isMixed,
                confidence = 0.78f,
                needsClarification = false,
                reason = "Detected Uttara Kannada dialect markers"
            )
        }

        if (knMatches > 0 && knMatches >= hiMatches) {
            val isMixed = tokens.size > knMatches
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.KANNADA,
                secondaryLanguage = if (isMixed) SupportedLanguage.ENGLISH else null,
                isMixed = isMixed,
                confidence = (0.68f + (knMatches.toFloat() / tokens.size) * 0.25f).coerceAtMost(0.92f),
                needsClarification = false,
                reason = if (isMixed) "Detected Kannada-English (Kanglish)" else "Detected Romanized Kannada"
            )
        }

        if (hiMatches > 0) {
            val isMixed = tokens.size > hiMatches
            return LanguageDetectionResult(
                primaryLanguage = SupportedLanguage.HINDI,
                secondaryLanguage = if (isMixed) SupportedLanguage.ENGLISH else null,
                isMixed = isMixed,
                confidence = (0.68f + (hiMatches.toFloat() / tokens.size) * 0.25f).coerceAtMost(0.92f),
                needsClarification = false,
                reason = if (isMixed) "Detected Hindi-English (Hinglish)" else "Detected Romanized Hindi"
            )
        }

        // Very short ambiguous 1-2 char input triggers clarification prompt
        val lowConfidence = trimmed.length <= 2
        return LanguageDetectionResult(
            primaryLanguage = SupportedLanguage.ENGLISH,
            confidence = if (lowConfidence) 0.35f else 0.90f,
            needsClarification = lowConfidence,
            reason = if (lowConfidence) "Input too short for reliable detection" else "Detected English (Latin)"
        )
    }

    private fun increment(map: MutableMap<SupportedLanguage, Int>, lang: SupportedLanguage) {
        map[lang] = (map[lang] ?: 0) + 1
    }
}
