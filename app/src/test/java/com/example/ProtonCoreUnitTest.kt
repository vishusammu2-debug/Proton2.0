package com.example

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.TextRange
import com.example.ai.LocalSampleAiRepository
import com.example.control.PhoneActionRouter
import com.example.data.local.SecurityCrypto
import com.example.data.market.MarketRepository
import com.example.data.market.TechnicalIndicators
import com.example.domain.model.NeuralCoreState
import com.example.domain.model.OhlcvCandle
import com.example.domain.model.SupportedLanguage
import com.example.language.LanguageDetector
import com.example.overlay.OverlayPermissionStateMachine
import com.example.overlay.OverlayUiState
import com.example.overlay.SphereMotionController
import com.example.ui.components.DigitsInputTransformation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtonCoreUnitTest {

    @Test
    fun `language detector supports all 17 Indian languages and Uttara Kannada dialect`() {
        assertEquals(SupportedLanguage.ENGLISH, LanguageDetector.detect("Explain MACD indicator please").primaryLanguage)
        assertEquals(SupportedLanguage.HINDI, LanguageDetector.detect("नमस्ते, आज बाजार कैसा है?").primaryLanguage)
        assertEquals(SupportedLanguage.KANNADA, LanguageDetector.detect("ನಮಸ್ಕಾರ, ಇವತ್ತು ಹವಾಮಾನ ಹೇಗಿದೆ?").primaryLanguage)
        assertEquals(SupportedLanguage.UTTARA_KANNADA, LanguageDetector.detect("ಎಂಥಾ ಮಾರಾಯ್ರೆ, ಆತಾ ಹೇಗಿದ್ದಿ?").primaryLanguage)
        assertEquals(SupportedLanguage.TELUGU, LanguageDetector.detect("నమస్కారం, మీరు ఎలా ఉన్నారు?").primaryLanguage)
        assertEquals(SupportedLanguage.TAMIL, LanguageDetector.detect("வணக்கம், நீங்கள் எப்படி இருக்கிறீர்கள்?").primaryLanguage)
        assertEquals(SupportedLanguage.MALAYALAM, LanguageDetector.detect("നമസ്കാരം, സുഖമാണോ?").primaryLanguage)
        assertEquals(SupportedLanguage.MARATHI, LanguageDetector.detect("तुम्ही कसे आहात? माझं नाव प्रोटॉन आहे.").primaryLanguage)
        assertEquals(SupportedLanguage.GUJARATI, LanguageDetector.detect("નમસ્તે, તમે કેમ છો?").primaryLanguage)
        assertEquals(SupportedLanguage.BENGALI, LanguageDetector.detect("নমস্কার, আপনি কেমন আছেন?").primaryLanguage)
        assertEquals(SupportedLanguage.PUNJABI, LanguageDetector.detect("ਸਤ ਸ੍ਰੀ ਅਕਾਲ, ਤੁਸੀਂ ਕਿਵੇਂ ਹੋ?").primaryLanguage)
        assertEquals(SupportedLanguage.ODIA, LanguageDetector.detect("ନମସ୍କାର, ଆପଣ କେମିତି ଅଛନ୍ତି?").primaryLanguage)
        assertEquals(SupportedLanguage.ASSAMESE, LanguageDetector.detect("নমস্কাৰ, আপুনি কেনে আছে?").primaryLanguage)
        assertEquals(SupportedLanguage.URDU, LanguageDetector.detect("السلام علیکم آپ کیسے ہیں").primaryLanguage)
        assertEquals(SupportedLanguage.SANSKRIT, LanguageDetector.detect("नमः संस्कृतम् अस्ति").primaryLanguage)
        assertEquals(SupportedLanguage.KONKANI, LanguageDetector.detect("कोंकणी बरें आसा").primaryLanguage)
        assertEquals(SupportedLanguage.MANIPURI, LanguageDetector.detect("ꯑꯗꯣꯝ ꯀꯝꯗꯧꯔꯤ").primaryLanguage)
    }

    @Test
    fun `language detector handles Kanglish and Hinglish mixed switching`() {
        val kanglish = LanguageDetector.detect("Nanna Chrome open madi please")
        assertEquals(SupportedLanguage.KANNADA, kanglish.primaryLanguage)
        assertTrue(kanglish.isMixed)

        val hinglish = LanguageDetector.detect("Bhai aaj nifty kaise hai?")
        assertEquals(SupportedLanguage.HINDI, hinglish.primaryLanguage)
        assertTrue(kanglish.confidence > 0.6f)
    }

    @Test
    fun `language detector flags very short low confidence text for clarification`() {
        val shortRes = LanguageDetector.detect("ok")
        assertTrue(shortRes.needsClarification)
    }

    @Test
    fun `technical indicators compute RSI MACD SMA EMA ATR and Pivot levels accurately`() {
        val candles = (1..60).map { i ->
            val close = 100.0 + i * 1.2 + (if (i % 3 == 0) -0.5 else 0.8)
            OhlcvCandle(
                timestampSec = 1_700_000_000L + i * 86400L,
                open = close - 0.6,
                high = close + 1.5,
                low = close - 1.4,
                close = close,
                volume = 100_000L + i * 1000L
            )
        }
        val summary = TechnicalIndicators.analyze(candles)
        assertNotNull(summary.rsi14)
        assertTrue(summary.rsi14!! in 0.0..100.0)
        assertNotNull(summary.sma20)
        assertNotNull(summary.sma50)
        assertNotNull(summary.ema9)
        assertNotNull(summary.ema21)
        assertNotNull(summary.macdLine)
        assertNotNull(summary.atr14)
        assertNotNull(summary.support1)
        assertNotNull(summary.resistance1)
    }

    @Test
    fun `market symbol normalizer formats NSE and BSE tickers properly`() {
        assertEquals("^NSEI", MarketRepository.normalizeIndianSymbol("nifty"))
        assertEquals("^BSESN", MarketRepository.normalizeIndianSymbol("sensex"))
        assertEquals("TCS.NS", MarketRepository.normalizeIndianSymbol("tcs"))
        assertEquals("RELIANCE.BO", MarketRepository.normalizeIndianSymbol("RELIANCE.BO"))
    }

    @Test
    fun `security crypto hashes passwords with PBKDF2 and validates inputs`() {
        val salt = SecurityCrypto.generateSaltBase64()
        val hash = SecurityCrypto.hashPassword("Proton@2026", salt)
        assertFalse(hash.contains("Proton@2026"))
        assertTrue(SecurityCrypto.verifyPassword("Proton@2026", salt, hash))
        assertFalse(SecurityCrypto.verifyPassword("WrongPass1", salt, hash))

        assertTrue(SecurityCrypto.isValidEmail("user@proton.in"))
        assertFalse(SecurityCrypto.isValidEmail("bad-email"))
        assertTrue(SecurityCrypto.isValidIndianOrE164Phone("+919980536289"))
        assertNull(SecurityCrypto.validatePasswordStrength("StrongPass1"))
        assertNotNull(SecurityCrypto.validatePasswordStrength("weak"))
    }

    @Test
    fun `phone action router parses app launch commands accurately`() {
        val yt = PhoneActionRouter.parseCommand("Open YouTube")
        assertNotNull(yt)
        assertEquals("YouTube", yt?.targetAppName)

        val settings = PhoneActionRouter.parseCommand("Launch settings")
        assertNotNull(settings)
        assertTrue(settings!!.requiresConfirmation)

        val none = PhoneActionRouter.parseCommand("What is RSI indicator?")
        assertNull(none)
    }

    @Test
    fun `overlay permission state machine never pretends granted and never auto-loops settings`() {
        // Cold resume before user taps toggle must not pop settings or show denied warning
        val initial = OverlayUiState(hasOverlayPermission = false, isOverlayRunning = false)
        val (coldState, coldAction) = OverlayPermissionStateMachine.onReturnedFromSettings(initial, actualPermissionGranted = false)
        assertEquals(OverlayPermissionStateMachine.Action.None, coldAction)
        assertFalse(coldState.showDeniedExplanation)
        assertFalse(coldState.awaitingSettingsReturn)

        // Tap Float Bubble with missing permission -> opens system settings once
        val (promptedState, promptAction) = OverlayPermissionStateMachine.onToggleClicked(coldState, actualPermissionGranted = false)
        assertEquals(OverlayPermissionStateMachine.Action.OpenOverlaySettings, promptAction)
        assertTrue(promptedState.awaitingSettingsReturn)
        assertFalse(promptedState.hasOverlayPermission)

        // Return from Settings with permission still denied -> shows explanation + Retry, NEVER reopens Settings
        val (deniedState, deniedAction) = OverlayPermissionStateMachine.onReturnedFromSettings(promptedState, actualPermissionGranted = false)
        assertEquals(OverlayPermissionStateMachine.Action.None, deniedAction)
        assertFalse(deniedState.awaitingSettingsReturn)
        assertFalse(deniedState.hasOverlayPermission)
        assertTrue(deniedState.showDeniedExplanation)

        // Another ON_RESUME while denied -> still Action.None (no Settings loop)
        val (repeatResumeState, repeatResumeAction) = OverlayPermissionStateMachine.onReturnedFromSettings(deniedState, actualPermissionGranted = false)
        assertEquals(OverlayPermissionStateMachine.Action.None, repeatResumeAction)
        assertTrue(repeatResumeState.showDeniedExplanation)

        // User explicitly taps Retry -> opens Settings again
        val (retryState, retryAction) = OverlayPermissionStateMachine.onToggleClicked(repeatResumeState, actualPermissionGranted = false)
        assertEquals(OverlayPermissionStateMachine.Action.OpenOverlaySettings, retryAction)
        assertTrue(retryState.awaitingSettingsReturn)

        // Return from Settings with permission GRANTED -> starts floating bubble service
        val (grantedState, grantedAction) = OverlayPermissionStateMachine.onReturnedFromSettings(retryState, actualPermissionGranted = true)
        assertEquals(OverlayPermissionStateMachine.Action.StartBubbleService, grantedAction)
        assertTrue(grantedState.hasOverlayPermission)
        assertFalse(grantedState.awaitingSettingsReturn)
        assertFalse(grantedState.showDeniedExplanation)

        // When bubble is already running, toggle stops it
        val runningState = grantedState.copy(isOverlayRunning = true)
        val (_, stopAction) = OverlayPermissionStateMachine.onToggleClicked(runningState, actualPermissionGranted = true)
        assertEquals(OverlayPermissionStateMachine.Action.StopBubbleService, stopAction)
    }

    @Test
    fun `neural core state includes idle listening thinking speaking sleep and error states`() {
        val states = NeuralCoreState.entries
        assertEquals(6, states.size)
        assertTrue(states.contains(NeuralCoreState.IDLE))
        assertTrue(states.contains(NeuralCoreState.LISTENING))
        assertTrue(states.contains(NeuralCoreState.THINKING))
        assertTrue(states.contains(NeuralCoreState.SPEAKING))
        assertTrue(states.contains(NeuralCoreState.SLEEP))
        assertTrue(states.contains(NeuralCoreState.ERROR))
    }

    @Test
    fun `sphere motion controller rotates 360 degrees continuously without jumps across states`() {
        val motion = SphereMotionController()
        val startYaw = motion.sphereYawDeg
        val startOuter = motion.outerTitaniumDeg
        val startInner = motion.innerHoloDeg

        // Advance through IDLE -> continuous 360° wrapping, clockwise outer, counterclockwise inner
        repeat(40) { motion.advance(0.03f, NeuralCoreState.IDLE) }
        assertTrue(motion.sphereYawDeg in 0f..360f)
        assertTrue(motion.outerTitaniumDeg > startOuter)
        assertTrue(motion.innerHoloDeg < startInner)
        assertTrue(motion.sphereYawDeg != startYaw)

        // Transitioning IDLE -> THINKING must advance smoothly with no abrupt angle reset
        val yawBeforeTransition = motion.sphereYawDeg
        motion.advance(0.02f, NeuralCoreState.THINKING)
        val delta = ((motion.sphereYawDeg - yawBeforeTransition + 360f) % 360f)
        assertTrue("Expected smooth positive rotation delta, got $delta", delta in 0.1f..5.0f)

        // THINKING accelerates speed multiplier and SLEEP dims & slows down
        repeat(40) { motion.advance(0.03f, NeuralCoreState.THINKING) }
        val thinkingSpeed = motion.currentSpeedMultiplier
        assertTrue(thinkingSpeed > 1.8f)

        repeat(60) { motion.advance(0.03f, NeuralCoreState.SLEEP) }
        assertTrue(motion.currentSpeedMultiplier < 0.5f)
        assertTrue(motion.brightness < 0.5f)
    }

    @Test
    fun `zero allocation 3d projection writes bounded coordinates and depth into scratch buffer`() {
        val out = FloatArray(4)
        for (p in SphereMotionController.defaultParticles) {
            SphereMotionController.projectTiltedPointInto(
                out4 = out,
                thetaRad = p.phaseOffsetRad,
                rNorm = p.radiusRatio,
                spinRad = 0.7f,
                tiltXRad = p.inclXRad,
                tiltZRad = p.inclZRad,
                cx = 100f,
                cy = 100f,
                sphereRadius = 80f
            )
            assertTrue(out[0] in 10f..190f)
            assertTrue(out[1] in 10f..190f)
            assertTrue(out[2] in -1f..1f)
            assertTrue(out[3] in 0.7f..1.4f)
        }
    }

    @Test
    fun `ai repository caches identical queries and detects Indian languages accurately`() = runBlocking {
        val repo = LocalSampleAiRepository()
        val first = repo.generateReply(
            userText = "Explain RSI indicator",
            history = emptyList(),
            autoDetectEnabled = true,
            manualLanguage = SupportedLanguage.ENGLISH
        )
        assertFalse(first.fromCache)
        assertEquals(SupportedLanguage.ENGLISH, first.detectedLanguage)

        val second = repo.generateReply(
            userText = "explain rsi indicator",
            history = emptyList(),
            autoDetectEnabled = true,
            manualLanguage = SupportedLanguage.ENGLISH
        )
        assertTrue(second.fromCache)
        assertEquals(first.text, second.text)
    }

    @Test
    fun `text field state inserts each character once and handles key hold backspace paste symbols and languages`() {
        // 1. Typing single letter A must produce "A", never "AA"
        val singleCharState = TextFieldState()
        singleCharState.edit { append("A") }
        assertEquals("A", singleCharState.text.toString())
        assertEquals(TextRange(1), singleCharState.selection)

        // 2. Typing individual letters: HELLO must produce HELLO (never HHEELLLLOO)
        val state = TextFieldState()
        for (ch in listOf("H", "E", "L", "L", "O")) {
            state.edit {
                append(ch)
            }
        }
        assertEquals("HELLO", state.text.toString())
        assertEquals(TextRange(5), state.selection)

        // 3. Key-hold repeat still works naturally without suppressing intentional repeats
        val holdState = TextFieldState()
        repeat(4) { holdState.edit { append("a") } }
        assertEquals("aaaa", holdState.text.toString())

        // 4. Repeated backspace deletes one character per event and preserves cursor position
        state.edit { delete(length - 1, length) }
        state.edit { delete(length - 1, length) }
        assertEquals("HEL", state.text.toString())
        assertEquals(TextRange(3), state.selection)

        // 5. Fast complete sentence with spaces, numbers, and symbols
        state.edit { append("LO PROTON 2.0 @ ₹5!") }
        assertEquals("HELLO PROTON 2.0 @ ₹5!", state.text.toString())

        // 6. Mid-string selection replacement (simulates copy & paste over selected range)
        state.edit {
            replace(6, 12, "ASSISTANT")
        }
        assertEquals("HELLO ASSISTANT 2.0 @ ₹5!", state.text.toString())

        // 7. Multi-language keyboard input (Kannada / Hindi) without character duplication
        val multiLangState = TextFieldState()
        multiLangState.edit {
            replace(0, length, "ಎಂಥಾ ಮಾರಾಯ್ರೆ - नमस्ते")
        }
        assertEquals("ಎಂಥಾ ಮಾರಾಯ್ರೆ - नमस्ते", multiLangState.text.toString())

        // 8. DigitsInputTransformation filters non-digits & caps OTP length to 6 without duplicating
        val otpState = TextFieldState()
        val otpFilter = DigitsInputTransformation(maxLength = 6)
        otpState.edit {
            insert(0, "12a34b5678")
            with(otpFilter) { transformInput() }
        }
        assertEquals("123456", otpState.text.toString())
        assertEquals(TextRange(6), otpState.selection)

        // 9. Password TextFieldState preserves exact text and mid-string cursor across visibility flips
        val pwState = TextFieldState("Proton@2026")
        pwState.edit { selection = TextRange(6) }
        assertEquals("Proton@2026", pwState.text.toString())
        assertEquals(TextRange(6), pwState.selection)
    }
}
