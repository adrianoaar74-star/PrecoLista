package com.precolista.app.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class PriceSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("pt", "BR"))
                ready = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    fun speakAdded(productName: String, cents: Long, weightOrUnit: String = "") {
        if (!ready) return
        val priceText = formatSpokenPrice(cents)
        val cleanName = productName.trim()
        val weightSpoken = formatSpokenWeight(weightOrUnit)

        val parts = buildList {
            if (cleanName.isNotEmpty() && !cleanName.equals("Produto", ignoreCase = true) &&
                !cleanName.equals("Produto sem nome", ignoreCase = true)
            ) {
                add(cleanName)
            }
            if (weightSpoken.isNotEmpty()) {
                add(weightSpoken)
            }
            add(priceText)
            add("adicionado à lista")
        }

        val message = parts.joinToString(", ") + "."
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "added_${System.currentTimeMillis()}")
    }

    fun speakDetected(productName: String, cents: Long, weightOrUnit: String = "") {
        if (!ready) return
        val priceText = formatSpokenPrice(cents)
        val cleanName = productName.trim()
        val weightSpoken = formatSpokenWeight(weightOrUnit)
        val message = buildList {
            if (cleanName.isNotEmpty()) add(cleanName)
            if (weightSpoken.isNotEmpty()) add(weightSpoken)
            add(priceText)
        }.joinToString(", ")
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "det_${System.currentTimeMillis()}")
    }

    private fun formatSpokenPrice(cents: Long): String {
        val reais = cents / 100
        val centavos = cents % 100
        return when {
            reais == 0L -> "$centavos centavos"
            centavos == 0L -> if (reais == 1L) "1 real" else "$reais reais"
            reais == 1L -> "1 real e $centavos centavos"
            else -> "$reais reais e $centavos centavos"
        }
    }

    private fun formatSpokenWeight(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace(Regex("""(?i)\bkg\b"""), "quilos")
            .replace(Regex("""(?i)\bg\b"""), "gramas")
            .replace(Regex("""(?i)\bml\b"""), "mililitros")
            .replace(Regex("""(?i)\bL\b"""), "litros")
            .replace(Regex("""(?i)\bun\b"""), "unidades")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
    }
}
