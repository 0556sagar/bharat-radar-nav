package com.bharatradarnav.core.tts

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

class NavigationSpeaker(context: Context) : TextToSpeech.OnInitListener {
    private val engine = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private var enabled = true
    private var preferredLocale = Locale("en", "IN")
    private var useHindi = false
    private var lastBeepAt = 0L
    private var pendingMessage: String? = null
    private val tone = ToneGenerator(AudioManager.STREAM_ALARM, 90)

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        ready = true
        configure(preferredLocale)
        if (enabled) pendingMessage?.let { engine.speak(it, TextToSpeech.QUEUE_FLUSH, null, "bharat-initial") }
        pendingMessage = null
    }

    fun setEnabled(value: Boolean) {
        enabled = value
        if (!enabled) {
            pendingMessage = null
            if (ready) engine.stop()
        }
    }

    fun setLanguage(language: String) {
        useHindi = language.equals("hi", true)
        preferredLocale = if (useHindi) Locale("hi", "IN") else Locale("en", "IN")
        if (ready) configure(preferredLocale)
    }

    private fun hindiPhrase(message: String): String {
        val police = Regex("Warning! Police checking ahead in ([0-9]+) meters", RegexOption.IGNORE_CASE)
        val camera = Regex("Warning! Speed camera ahead in ([0-9]+) meters", RegexOption.IGNORE_CASE)
        val redCamera = Regex("Warning! Red-light camera ahead in ([0-9]+) meters", RegexOption.IGNORE_CASE)
        police.matchEntire(message)?.let { return "सावधान! आगे ${it.groupValues[1]} मीटर पर पुलिस की चेकिंग है।" }
        camera.matchEntire(message)?.let { return "सावधान! आगे ${it.groupValues[1]} मीटर पर स्पीड कैमरा है।" }
        redCamera.matchEntire(message)?.let { return "सावधान! आगे ${it.groupValues[1]} मीटर पर रेड लाइट कैमरा है।" }
        val roundabout = Regex("Enter the roundabout and take exit ([0-9]+)(?: onto (.+))?", RegexOption.IGNORE_CASE)
        roundabout.matchEntire(message)?.let { match ->
            val exit = match.groupValues[1]
            val road = match.groupValues[2].takeIf(String::isNotBlank)
            return "गोल चक्कर में प्रवेश करें और निकास $exit लें${road?.let { ", $it की ओर" }.orEmpty()}।"
        }
        val turn = Regex("In (?:about )?([0-9]+) meters, (.+)", RegexOption.IGNORE_CASE)
        turn.matchEntire(message)?.let { match ->
            val meters = match.groupValues[1]
            val instruction = match.groupValues[2]
            val translated = when {
                instruction.contains("turn left", true) -> "बाएँ मुड़ें"
                instruction.contains("turn right", true) -> "दाएँ मुड़ें"
                instruction.contains("continue straight", true) -> "सीधे चलते रहें"
                instruction.contains("U-turn", true) -> "यू टर्न लें"
                instruction.contains("roundabout", true) -> "गोल चक्कर में प्रवेश करें"
                else -> instruction
            }
            return "${meters} मीटर बाद ${translated}।"
        }
        return when {
            message.contains("you have arrived", true) -> "आप अपनी मंज़िल पर पहुँच गए हैं।"
            message.contains("turn left", true) -> "बाएँ मुड़ें।"
            message.contains("turn right", true) -> "दाएँ मुड़ें।"
            message.contains("continue straight", true) -> "सीधे चलते रहें।"
            else -> message
        }
    }

    private fun configure(locale: Locale) {
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.UK)
        }
        val localVoice = engine.voices
            ?.filter { it.locale.language == locale.language && !it.isNetworkConnectionRequired }
            ?.maxByOrNull(Voice::getQuality)
        if (localVoice != null) engine.voice = localVoice
        engine.setSpeechRate(1.0f)
    }

    fun speak(message: String) {
        if (!enabled || message.isBlank()) return
        val spokenMessage = if (useHindi) hindiPhrase(message) else message
        if (ready) engine.speak(spokenMessage, TextToSpeech.QUEUE_FLUSH, null, "bharat-${System.nanoTime()}")
        else pendingMessage = spokenMessage
    }

    fun warningBeep() {
        if (!enabled) return
        val now = System.currentTimeMillis()
        if (now - lastBeepAt < 2500L) return
        lastBeepAt = now
        tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450)
    }

    fun close() {
        runCatching { engine.stop(); engine.shutdown(); tone.release() }
    }
}
