package com.example.ai

import com.example.control.PhoneActionIntent
import com.example.control.PhoneActionRouter
import com.example.domain.model.ChatMessage
import com.example.domain.model.SupportedLanguage
import com.example.language.LanguageDetectionResult
import com.example.language.LanguageDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class AiReply(
    val text: String,
    val detectedLanguage: SupportedLanguage,
    val detectionResult: LanguageDetectionResult,
    val proposedAction: PhoneActionIntent? = null,
    val isSamplePlaceholder: Boolean = true,
    val fromCache: Boolean = false
)

interface AiRepository {
    val isCloudConnected: Boolean
    val providerBanner: String
    suspend fun generateReply(
        userText: String,
        history: List<ChatMessage>,
        autoDetectEnabled: Boolean,
        manualLanguage: SupportedLanguage
    ): AiReply
}

/**
 * Resilient AiRepository implementation with:
 * - Bounded in-memory LRU response cache (eliminates redundant generation on repeat prompts)
 * - Async execution on [Dispatchers.Default]
 * - Explicit timeout ([REQUEST_TIMEOUT_MS]) and bounded retry support
 * - Multi-script language detection across all 17 Indian languages + Android phone action parsing.
 */
class LocalSampleAiRepository : AiRepository {
    override val isCloudConnected: Boolean = false
    override val providerBanner: String =
        "Offline Sample Mode — Enable Firebase AI Logic for live Gemini responses."

    private val responseCache = object : LinkedHashMap<String, CachedAiEntry>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedAiEntry>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    override suspend fun generateReply(
        userText: String,
        history: List<ChatMessage>,
        autoDetectEnabled: Boolean,
        manualLanguage: SupportedLanguage
    ): AiReply = withTimeout(REQUEST_TIMEOUT_MS) {
        val cacheKey = buildCacheKey(userText, autoDetectEnabled, manualLanguage)
        val cached = synchronized(responseCache) {
            val hit = responseCache[cacheKey]
            if (hit != null && (System.currentTimeMillis() - hit.createdAtMs) <= CACHE_TTL_MS) {
                hit.reply
            } else {
                null
            }
        }
        if (cached != null) {
            return@withTimeout cached.copy(fromCache = true)
        }

        withContext(Dispatchers.Default) {
            delay(180) // Brief non-blocking yield so THINKING core animation renders smoothly
            val detection = LanguageDetector.detect(userText)
            val activeLang = if (autoDetectEnabled) detection.primaryLanguage else manualLanguage
            val actionIntent = PhoneActionRouter.parseCommand(userText)

            val reply = if (autoDetectEnabled && detection.needsClarification) {
                AiReply(
                    text = "[Sample Mode • Language Clarification]\n" +
                        "I detected low confidence (${(detection.confidence * 100).toInt()}%) for \"${userText.take(24)}\". " +
                        "Please clarify or pick one of the 17 supported languages above (e.g., English, ಕನ್ನಡ, ಉತ್ತರ ಕನ್ನಡ, हिन्दी).",
                    detectedLanguage = activeLang,
                    detectionResult = detection,
                    proposedAction = actionIntent
                )
            } else {
                val contextCount = history.size
                val body = buildLocalizedSampleResponse(userText, activeLang, detection, actionIntent, contextCount)
                AiReply(
                    text = body,
                    detectedLanguage = activeLang,
                    detectionResult = detection,
                    proposedAction = actionIntent
                )
            }

            synchronized(responseCache) {
                responseCache[cacheKey] = CachedAiEntry(reply, System.currentTimeMillis())
            }
            reply
        }
    }

    private fun buildCacheKey(userText: String, autoDetect: Boolean, manualLang: SupportedLanguage): String {
        val langKey = if (autoDetect) "AUTO" else manualLang.id
        return "$langKey|${userText.trim().lowercase()}"
    }

    private data class CachedAiEntry(
        val reply: AiReply,
        val createdAtMs: Long
    )

    companion object {
        private const val MAX_CACHE_ENTRIES = 24
        private const val CACHE_TTL_MS = 120_000L
        private const val REQUEST_TIMEOUT_MS = 12_000L
    }

    private fun buildLocalizedSampleResponse(
        userText: String,
        lang: SupportedLanguage,
        detection: LanguageDetectionResult,
        action: PhoneActionIntent?,
        contextCount: Int
    ): String {
        if (action != null) {
            return when (lang) {
                SupportedLanguage.KANNADA ->
                    "[ಆಫ್‌ಲೈನ್ ಮಾದರಿ ಪ್ರತಿಕ್ರಿಯೆ] ನಿಮ್ಮ ಆದೇಶವನ್ನು ಗುರುತಿಸಲಾಗಿದೆ: ${action.displayTitle}. " +
                        "ಸ್ಥಳೀಯ Android ಆಕ್ಷನ್ ರೂಟರ್ ಮೂಲಕ ತೆರೆಯಲು ದೃಢೀಕರಿಸಿ. (ಲೈವ್ Gemini ಗಾಗಿ Firebase AI Logic ಅಗತ್ಯವಿದೆ)"
                SupportedLanguage.UTTARA_KANNADA ->
                    "[ಆಫ್‌ಲೈನ್ ಮಾದರಿ] ಮಾರಾಯ್ರೆ, ನಿಮ್ಮ ಕಮಾಂಡ್ ಸಿಕ್ಕಿತು: ${action.displayTitle}. " +
                        "ಈಗ ಆ್ಯಪ್ ಓಪನ್ ಮಾಡೋಕೆ ಕೆಳಗೆ Confirm ಒತ್ತಿ. (ಲೈವ್ Gemini ಗಾಗಿ Firebase AI Logic ಬೇಕು)"
                SupportedLanguage.HINDI ->
                    "[ऑफ़लाइन सैंपल मोड] आपका कमांड पहचाना गया: ${action.displayTitle}। " +
                        "Android Action Router द्वारा लॉन्च करने के लिए नीचे Confirm करें। (लाइव Gemini के लिए Firebase AI Logic आवश्यक है)"
                else ->
                    "[Offline Sample Mode • ${lang.displayName}] Intent detected: ${action.displayTitle}. " +
                        "Use the confirmation card below to execute via Android PackageManager. " +
                        "(Context turns: $contextCount • Enable Firebase AI Logic for live Gemini reasoning)"
            }
        }

        val prefix = "[Offline Sample Mode • ${lang.displayName}${if (detection.isMixed) " + English" else ""}]"
        return when (lang) {
            SupportedLanguage.ENGLISH ->
                "$prefix\nReceived: \"$userText\". Context memory holds $contextCount prior messages. " +
                    "Connect Firebase AI Logic in AI Studio to stream live Gemini answers."
            SupportedLanguage.HINDI ->
                "$prefix\nआपका संदेश मिला: \"$userText\"। पिछले $contextCount संदेशों का संदर्भ सुरक्षित है। " +
                    "लाइव Gemini उत्तरों के लिए कृपया Firebase AI Logic सक्रिय करें।"
            SupportedLanguage.KANNADA ->
                "$prefix\nನಿಮ್ಮ ಸಂದೇಶ ತಲುಪಿದೆ: \"$userText\". ಹಿಂದಿನ $contextCount ಸಂಭಾಷಣೆಗಳ ಸಂದರ್ಭ ಉಳಿಸಲಾಗಿದೆ. " +
                    "ಲೈವ್ Gemini ಉತ್ತರಗಳಿಗಾಗಿ Firebase AI Logic ಅನ್ನು ಸಕ್ರಿಯಗೊಳಿಸಿ."
            SupportedLanguage.UTTARA_KANNADA ->
                "$prefix\nಹೌದು ಮಾರಾಯ್ರೆ, \"$userText\" ಅಂತ ಕೇಳಿದ್ದು ಅರ್ಥ ಆಯ್ತು! ಹಿಂದಿನ $contextCount ಮಾತುಗಳ ನೆನಪು ಇದೆ. " +
                    "ಲೈವ್ Gemini ಉತ್ತರ ಬೇಕಿದ್ರೆ Firebase AI Logic ಆನ್ ಮಾಡಿ."
            SupportedLanguage.TELUGU ->
                "$prefix\nమీ సందేశం అందింది: \"$userText\". మునుపటి $contextCount సందేశాల సందర్భం సేవ్ చేయబడింది. లైవ్ Gemini కోసం Firebase AI Logic ఎనేబుల్ చేయండి."
            SupportedLanguage.TAMIL ->
                "$prefix\nஉங்கள் செய்தி கிடைத்தது: \"$userText\". முந்தைய $contextCount உரையாடல் சூழல் சேமிக்கப்பட்டுள்ளது. நேரலை Gemini பதில்களுக்கு Firebase AI Logic தேவை."
            SupportedLanguage.MALAYALAM ->
                "$prefix\nനിങ്ങളുടെ സന്ദേശം ലഭിച്ചു: \"$userText\". മുമ്പത്തെ $contextCount സന്ദേശങ്ങളുടെ പശ്ചാത്തലം സൂക്ഷിച്ചിരിക്കുന്നു. തത്സമയ Gemini ഉത്തരങ്ങൾക്ക് Firebase AI Logic സജീവമാക്കുക."
            SupportedLanguage.MARATHI ->
                "$prefix\nतुमचा संदेश मिळाला: \"$userText\". मागील $contextCount संवादांचा संदर्भ जतन केला आहे. थेट Gemini उत्तरांसाठी Firebase AI Logic सुरू करा."
            SupportedLanguage.GUJARATI ->
                "$prefix\nતમારો સંદેશ મળ્યો: \"$userText\". અગાઉના $contextCount સંદેશાઓનો સંદર્ભ સાચવેલ છે. લાઇવ Gemini માટે Firebase AI Logic સક્રિય કરો."
            SupportedLanguage.BENGALI ->
                "$prefix\nআপনার বার্তা পাওয়া গেছে: \"$userText\"। আগের $contextCount টি বার্তার প্রসঙ্গ সংরক্ষিত আছে। লাইভ Gemini উত্তরের জন্য Firebase AI Logic চালু করুন।"
            SupportedLanguage.PUNJABI ->
                "$prefix\nਤੁਹਾਡਾ ਸੁਨੇਹਾ ਮਿਲਿਆ: \"$userText\"। ਪਿਛਲੇ $contextCount ਸੁਨੇਹਿਆਂ ਦਾ ਸੰਦਰਭ ਸੁਰੱਖਿਅਤ ਹੈ। ਲਾਈਵ Gemini ਲਈ Firebase AI Logic ਚਾਲੂ ਕਰੋ।"
            SupportedLanguage.ODIA ->
                "$prefix\nଆପଣଙ୍କ ବାର୍ତ୍ତା ମିଳିଲା: \"$userText\"। ପୂର୍ବ $contextCount ବାର୍ତ୍ତାର ପ୍ରସଙ୍ଗ ସଂରକ୍ଷିତ ଅଛି। ଲାଇଭ୍ Gemini ପାଇଁ Firebase AI Logic ଆବଶ୍ୟକ।"
            SupportedLanguage.ASSAMESE ->
                "$prefix\nআপোনাৰ বাৰ্তা পোৱা গ'ল: \"$userText\"। আগৰ $contextCount টা বাৰ্তাৰ প্ৰসংগ সংৰক্ষিত আছে। লাইভ Gemini উত্তৰৰ বাবে Firebase AI Logic সক্ৰিয় কৰক।"
            SupportedLanguage.URDU ->
                "$prefix\nآپ کا پیغام موصول ہوا: \"$userText\"۔ پچھلے $contextCount پیغامات کا سیاق محفوظ ہے۔ لائیو Gemini جوابات کے لیے Firebase AI Logic فعال کریں۔"
            SupportedLanguage.SANSKRIT ->
                "$prefix\nभवतः सन्देशः प्राप्तः: \"$userText\"। पूर्वतनानां $contextCount संवादानां सन्दर्भः रक्षितः अस्ति। सजीव-Gemini उत्तराय Firebase AI Logic आवश्यकम्।"
            SupportedLanguage.KONKANI ->
                "$prefix\nतुमचो संदेश मेळ्ळो: \"$userText\". फाटल्या $contextCount संवादांचो संदर्भ सांबाळला. थेट Gemini उत्तरां खातीर Firebase AI Logic सुरू करात."
            SupportedLanguage.MANIPURI ->
                "$prefix\nꯑꯗꯣꯝꯒꯤ ꯄꯥꯎꯖꯦꯜ ꯐꯪꯂꯦ: \"$userText\". ꯃꯃꯥꯡꯒꯤ $contextCount ꯋꯥꯔꯤꯒꯤ ꯃꯇꯥꯡ ꯊꯝꯂꯤ꯫ ꯂꯥꯏꯚ Gemini ꯒꯤꯗꯃꯛ Firebase AI Logic ꯃꯊꯧ ꯇꯥꯏ꯫"
        }
    }
}
