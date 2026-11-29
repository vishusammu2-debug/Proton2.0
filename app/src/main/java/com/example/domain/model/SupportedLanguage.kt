package com.example.domain.model

enum class SupportedLanguage(
    val id: String,
    val displayName: String,
    val nativeName: String,
    val bcp47Locale: String,
    val ttsFallbackLocale: String,
    val scriptLabel: String
) {
    ENGLISH("en", "English", "English", "en-IN", "en-US", "Latin"),
    HINDI("hi", "Hindi", "हिन्दी", "hi-IN", "hi-IN", "Devanagari"),
    KANNADA("kn", "Kannada", "ಕನ್ನಡ", "kn-IN", "kn-IN", "Kannada"),
    UTTARA_KANNADA("kn_uk", "Uttara Kannada Dialect", "ಉತ್ತರ ಕನ್ನಡ", "kn-IN", "kn-IN", "Kannada (Coastal/Malnad)"),
    TELUGU("te", "Telugu", "తెలుగు", "te-IN", "te-IN", "Telugu"),
    TAMIL("ta", "Tamil", "தமிழ்", "ta-IN", "ta-IN", "Tamil"),
    MALAYALAM("ml", "Malayalam", "മലയാളം", "ml-IN", "ml-IN", "Malayalam"),
    MARATHI("mr", "Marathi", "मराठी", "mr-IN", "hi-IN", "Devanagari"),
    GUJARATI("gu", "Gujarati", "ગુજરાતી", "gu-IN", "gu-IN", "Gujarati"),
    BENGALI("bn", "Bengali", "বাংলা", "bn-IN", "bn-IN", "Bengali"),
    PUNJABI("pa", "Punjabi", "ਪੰਜਾਬੀ", "pa-IN", "pa-IN", "Gurmukhi"),
    ODIA("or", "Odia", "ଓଡ଼ିଆ", "or-IN", "hi-IN", "Odia"),
    ASSAMESE("as", "Assamese", "অসমীয়া", "as-IN", "bn-IN", "Assamese/Bengali"),
    URDU("ur", "Urdu", "اردو", "ur-IN", "ur-PK", "Perso-Arabic"),
    SANSKRIT("sa", "Sanskrit", "संस्कृतम्", "sa-IN", "hi-IN", "Devanagari"),
    KONKANI("kok", "Konkani", "कोंकणी", "kok-IN", "hi-IN", "Devanagari/Kannada"),
    MANIPURI("mni", "Manipuri", "ꯃꯩꯇꯩꯂꯣꯟ", "mni-IN", "bn-IN", "Meitei Mayek/Bengali");

    companion object {
        fun fromId(id: String?): SupportedLanguage =
            entries.firstOrNull { it.id == id } ?: ENGLISH
    }
}
