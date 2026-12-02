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
    private var ttsInitializing = false
    @Volatile
    private var onSpeechFinishedCallback: (() -> Unit)? = null

    private data class PendingSpeech(
        val text: String,
        val language: SupportedLanguage,
        val preferMaleVoice: Boolean,
        val onFinished: () -> Unit,
        val onStatus: (String) -> Unit
    )

    @Volatile
    private var pendingSpeech: PendingSpeech? = null

    val isSpeechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun initTts(onReady: (Boolean) -> Unit = {}) {
        if (textToSpeech != null) {
            onReady(ttsReady)
            return
        }
        if (ttsInitializing) return
        ttsInitializing = true
        try {
            val engine = TextToSpeech(context.applicationContext) { status ->
                ttsInitializing = false
                ttsReady = status == TextToSpeech.SUCCESS
                onReady(ttsReady)
                val queued = pendingSpeech
                pendingSpeech = null
                if (queued != null) {
                    if (ttsReady) {
                        speak(
                            text = queued.text,
                            language = queued.language,
                            preferMaleVoice = queued.preferMaleVoice,
                            onFinished = queued.onFinished,
                            onStatus = queued.onStatus
                        )
                    } else {
                        queued.onStatus("TTS engine unavailable — displaying text response.")
                        queued.onFinished()
                    }
                }
            }
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    val cb = onSpeechFinishedCallback
                    onSpeechFinishedCallback = null
                    cb?.invoke()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    val cb = onSpeechFinishedCallback
                    onSpeechFinishedCallback = null
                    cb?.invoke()
                }
                override fun onError(utteranceId: String?, errorCode: Int) {
                    val cb = onSpeechFinishedCallback
                    onSpeechFinishedCallback = null
                    cb?.invoke()
                }
            })
            textToSpeech = engine
        } catch (e: Exception) {
            ttsInitializing = false
            pendingSpeech = null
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
        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            onError("Unable to start SpeechRecognizer: ${e.localizedMessage ?: "unavailable"}")
            return
        }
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
                releaseRecognizer(recognizer)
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
                releaseRecognizer(recognizer)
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
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            releaseRecognizer(recognizer)
            onError("Unable to listen for voice input: ${e.localizedMessage ?: "error"}")
        }
    }

    private fun releaseRecognizer(target: SpeechRecognizer) {
        if (speechRecognizer === target) {
            speechRecognizer = null
        }
        try {
            target.destroy()
        } catch (_: Exception) {
        }
    }

    fun stopListening() {
        val current = speechRecognizer
        speechRecognizer = null
        try {
            current?.stopListening()
            current?.destroy()
        } catch (e: Exception) {
            if (com.example.BuildConfig.DEBUG) {
                Log.w(TAG, "Stop listening error: ${e.message}")
            }
        }
    }

    /**
     * Speaks [text] in the matching [language] locale and selects a male voice if available on the
     * device TTS engine (falling back cleanly to pitch tuning + text output if unavailable).
     * Returns true if utterance playback started or is queued during TTS warmup, false if unavailable/skipped.
     */
    fun speak(
        text: String,
        language: SupportedLanguage,
        preferMaleVoice: Boolean,
        onFinished: () -> Unit = {},
        onStatus: (String) -> Unit
    ): Boolean {
        val cleanText = text
            .replace(Regex("\\[.*?]"), "")
            .trim()
            .take(900)
        if (cleanText.isBlank()) {
            onFinished()
            return false
        }

        if (textToSpeech == null || (!ttsReady && ttsInitializing)) {
            pendingSpeech = PendingSpeech(
                text = cleanText,
                language = language,
                preferMaleVoice = preferMaleVoice,
                onFinished = onFinished,
                onStatus = onStatus
            )
            if (textToSpeech == null) {
                initTts()
            }
            return ttsInitializing || ttsReady
        }
        val tts = textToSpeech
        if (!ttsReady || tts == null) {
            onStatus("TTS engine unavailable — displaying text response.")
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
        pendingSpeech = null
        onSpeechFinishedCallback = null
        textToSpeech?.stop()
    }

    fun shutdown() {
        stopListening()
        pendingSpeech = null
        onSpeechFinishedCallback = null
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        ttsReady = false
        ttsInitializing = false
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
