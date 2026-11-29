package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.domain.model.SupportedLanguage
import java.util.Locale

class ProtonVoiceManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var onSpeechFinishedCallback: (() -> Unit)? = null

    val isSpeechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun initTts(onReady: (Boolean) -> Unit = {}) {
        if (textToSpeech != null) {
            onReady(ttsReady)
            return
        }
        try {
            val engine = TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                onReady(ttsReady)
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    onSpeechFinishedCallback?.invoke()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    onSpeechFinishedCallback?.invoke()
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    onSpeechFinishedCallback?.invoke()
                }
            })
            textToSpeech = engine
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) {
                Log.w(TAG, "Unable to initialize TextToSpeech: ${e.message}")
            }
            ttsReady = false
            onReady(false)
        }
    }

    fun startListening(
        language: SupportedLanguage,
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isSpeechRecognitionAvailable) {
            onError("On-device/system SpeechRecognizer service is unavailable on this device.")
            return
        }
        stopListening()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        var finalResultDelivered = false

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (finalResultDelivered) return
                finalResultDelivered = true
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched. Please speak clearly."
                    SpeechRecognizer.ERROR_NETWORK -> "Speech recognition network error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out"
                    else -> "Voice error code: $error"
                }
                onError(msg)
            }

            override fun onResults(results: Bundle?) {
                if (finalResultDelivered) return
                finalResultDelivered = true
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val raw = matches?.firstOrNull().orEmpty().trim()
                val cleaned = stripWakePhrase(raw)
                if (cleaned.isBlank()) {
                    onError("Heard wake phrase only — please include your command after 'Hey Proton'.")
                } else {
                    onFinal(cleaned)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) onPartial(stripWakePhrase(partial))
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47Locale)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47Locale)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) {
                Log.w(TAG, "Stop listening error: ${e.message}")
            }
        } finally {
            speechRecognizer = null
        }
    }

    /**
     * Speaks [text] in the matching [language] locale and selects a male voice if available on the
     * device TTS engine (falling back cleanly to pitch tuning + text output if unavailable).
     * Returns true if utterance playback started, false if unavailable/skipped.
     */
    fun speak(
        text: String,
        language: SupportedLanguage,
        preferMaleVoice: Boolean,
        onFinished: () -> Unit = {},
        onStatus: (String) -> Unit
    ): Boolean {
        if (textToSpeech == null) {
            initTts()
        }
        val tts = textToSpeech
        if (!ttsReady || tts == null) {
            onStatus("TTS engine unavailable — displaying text response.")
            onFinished()
            return false
        }

        val cleanText = text
            .replace(Regex("\\[.*?]"), "")
            .trim()
            .take(900)
        if (cleanText.isBlank()) {
            onFinished()
            return false
        }

        val primaryLocale = Locale.forLanguageTag(language.bcp47Locale)
        var langSupport = tts.setLanguage(primaryLocale)
        if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackLocale = Locale.forLanguageTag(language.ttsFallbackLocale)
            langSupport = tts.setLanguage(fallbackLocale)
        }

        if (langSupport == TextToSpeech.LANG_MISSING_DATA || langSupport == TextToSpeech.LANG_NOT_SUPPORTED) {
            onStatus("Voice pack for ${language.displayName} unavailable on device — text output shown.")
            onFinished()
            return false
        }

        if (preferMaleVoice) {
            val activeLocale = tts.voice?.locale ?: primaryLocale
            val maleVoice = findMaleVoice(tts, activeLocale)
            if (maleVoice != null) {
                tts.voice = maleVoice
                tts.setPitch(0.95f)
            } else {
                tts.setPitch(0.82f)
            }
        } else {
            tts.setPitch(1.0f)
        }

        onSpeechFinishedCallback = onFinished
        tts.setSpeechRate(1.0f)
        val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "proton_utterance_${System.currentTimeMillis()}")
        if (result == TextToSpeech.ERROR) {
            onStatus("TTS playback failed — text response displayed.")
            onSpeechFinishedCallback = null
            onFinished()
            return false
        }
        onStatus("Speaking (${language.displayName}${if (preferMaleVoice) " • Male Profile" else ""})")
        return true
    }

    fun stopSpeaking() {
        onSpeechFinishedCallback = null
        textToSpeech?.stop()
    }

    fun shutdown() {
        stopListening()
        onSpeechFinishedCallback = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        ttsReady = false
    }

    private fun findMaleVoice(tts: TextToSpeech, targetLocale: Locale): Voice? {
        val voices = try {
            tts.voices.orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
        return voices.firstOrNull { voice ->
            voice.locale.language == targetLocale.language &&
                !voice.isNetworkConnectionRequired &&
                (voice.name.contains("male", ignoreCase = true) ||
                    voice.name.contains("-m-", ignoreCase = true) ||
                    voice.name.contains("inm", ignoreCase = true) ||
                    voice.name.endsWith("d", ignoreCase = true))
        }
    }

    companion object {
        private const val TAG = "ProtonVoiceManager"

        fun stripWakePhrase(input: String): String {
            return input
                .replace(Regex("^(hey|hi|ok)\\s+proton[,:\\s]*", RegexOption.IGNORE_CASE), "")
                .trim()
        }
    }
}
