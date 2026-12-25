package com.precolista.app.ocr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin representation of a recognized OCR text line (bounding box optional),
 * keeping PriceTagParser unit-testable on the JVM without Android dependencies.
 */
data class RecognizedLine(
    val text: String,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 100,
    val bottom: Int = 20
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

data class ParsedPriceTag(
    val primaryPriceCents: Long,
    val candidatePricesCents: List<Long>,
    val suggestedName: String,
    val weightOrUnit: String = "",
    val pricePerUnitLabel: String = "",
    val tagDetails: String = "",
    val barcodeOrCode: String = "",
    val rawMatchedLine: String = ""
)

/**
 * Parses supermarket price tags in Brazilian Portuguese format, extracting:
 * - Primary price (R$ 12,99, 1.234,56, split integer/cents "12" + ",99", OCR typos like "RS 8,50")
 * - Product name
 * - Weight/volume/pack size (e.g. "500g", "1 kg", "2 L", "900 ml", "12 un")
 * - Reference price per kg/L/100g/un (e.g. "R$ 37,80/kg")
 * - Extra tag details (old "De:" price, promo/atacado/clube, validity date)
 * - Barcode / internal product code
 */
object PriceTagParser {

    // Matches explicit currency prefix like "R$ 12,90", "RS12,90", "R5 9.99"
    private val CURRENCY_PRICE_REGEX = Regex(
        """(?i)(?:R\s?[${'$'}S5]|BRL)\s*(\d{1,3}(?:\.\d{3})*|\d+)(?:\s*[,.]\s*(\d{2}))?(?!\d)"""
    )

    // Matches standalone decimal price like "12,99", "9.90", "1.250,00"
    private val DECIMAL_PRICE_REGEX = Regex(
        """(?<!\d)(\d{1,3}(?:\.\d{3})*|\d+)\s*[,.]\s*(\d{2})(?!\d)"""
    )

    // Matches integer part followed on same or neighboring line by cents (",99" or ".99")
    private val STANDALONE_INT_REGEX = Regex("""^\s*(?:R\s?[${'$'}S5]\s*)?(\d{1,4})\s*$""", RegexOption.IGNORE_CASE)
    private val STANDALONE_CENTS_REGEX = Regex("""^\s*[,.]\s*(\d{2})\s*$""")

    // Reference / unit price lines: e.g. "R$ 37,80 / KG", "R$ 4,99 POR LITRO", "100g R$ 2,10", "KG R$ 19,90"
    private val UNIT_PRICE_LINE_REGEX = Regex(
        """(?i)(\b(?:kg|quilo|litro|lt|100\s*g|100\s*ml|por\s+kg|por\s+l|cada\s+100)\b|/\s*(?:kg|g|l|ml|un))"""
    )
    private val PRICE_PER_UNIT_AFTER_REGEX = Regex(
        """(?i)(?:R\s?[${'$'}S5]\s*)?(\d{1,3}(?:\.\d{3})*|\d+)\s*[,.]\s*(\d{2})\s*(?:/|por|p/|o\s+|a\s+)?\s*(100\s*g|100\s*ml|kg|quilo|litro|lt|l|unid\.?|un)\b"""
    )
    private val PRICE_PER_UNIT_BEFORE_REGEX = Regex(
        """(?i)\b(100\s*g|100\s*ml|kg|quilo|litro|lt|preco\s+kg|pre[cç]o\s+kg)\s*:?\s*(?:R\s?[${'$'}S5]\s*)?(\d{1,3}(?:\.\d{3})*|\d+)\s*[,.]\s*(\d{2})\b"""
    )

    // Product weight/volume/pack size: e.g. "500g", "1,5 L", "250 ml", "1 kg", "12 un", "c/ 6"
    private val WEIGHT_UNIT_REGEX = Regex(
        """(?i)(?<!\d)(\d+(?:[.,]\d{1,3})?)\s*(kg|g|gr|mg|ml|l|lt|litro|litros|un|unid|und|pct|cx|rolos|capsulas|c[aá]psulas|doses|sach[eê]s|saches)\b"""
    )

    // Barcode (EAN-8/12/13/14) or explicit internal tag code
    private val EAN_BARCODE_REGEX = Regex("""\b(\d{8}|\d{12,14})\b""")
    private val COD_REGEX = Regex("""(?i)\bc[oó]d(?:igo)?\.?\s*:?\s*(\d{3,14})\b""")

    // Validity date or promotional keywords
    private val VALIDITY_DATE_REGEX = Regex("""(?i)(?:val(?:idade)?\.?\s*:?\s*)?(\d{2}/\d{2}/\d{2,4})""")
    private val OLD_PRICE_REGEX = Regex("""(?i)\bde\s*:?\s*(?:R\s?[${'$'}S5]\s*)?(\d{1,3}(?:\.\d{3})*|\d+)\s*[,.]\s*(\d{2})""")
    private val PROMO_KEYWORD_REGEX = Regex("""(?i)\b(atacado|clube|oferta|promo[cç][aã]o|leve\s+\d+\s+pague\s+\d+|desconto)\b""")

    private val BARCODE_OR_DATE_REGEX = Regex("""(\b\d{8,14}\b|\b\d{2}/\d{2}/\d{2,4}\b)""")

    private val NOISE_PRODUCT_WORDS = Regex(
        """(?i)\b(pre[cç]o|promo[cç][aã]o|oferta|validade|val\.|cod\.?|c[oó]digo|unidade|unid\.?|un\b|kg\b|gr\b|atacado|varejo|clube|desconto|economia|por|de:|por:|a partir|leve|pague|nesta embalagem|embalagem|r\$|rs|brl|imposto|tributo|aprox\.?|fonte|ibpt|lote|fab\.?|data|parcela|sem juros|juros|cart[aã]o|pague meno|cada)\b"""
    )

    private val WEIGHT_ONLY_REGEX = Regex("""(?i)^\s*\d+(?:[.,]\d+)?\s*(?:g|gr|kg|ml|l|lt|un|pct|cx)?\s*$""")

    private data class PriceCandidate(
        val cents: Long,
        val score: Float,
        val sourceLine: RecognizedLine
    )

    fun parse(
        lines: List<RecognizedLine>,
        frameWidth: Int = 0,
        frameHeight: Int = 0
    ): ParsedPriceTag? {
        if (lines.isEmpty()) return null

        val nonEmpty = lines
            .map { it.copy(text = it.text.trim()) }
            .filter { it.text.isNotEmpty() }
        if (nonEmpty.isEmpty()) return null

        val maxHeight = nonEmpty.maxOf { it.height }.toFloat().coerceAtLeast(1f)
        val hasBounds = frameWidth > 0 && frameHeight > 0
        val centerX = frameWidth / 2f
        val centerY = frameHeight / 2f

        val candidates = mutableListOf<PriceCandidate>()

        for (line in nonEmpty) {
            val text = sanitizeForPriceScan(line.text)
            val isUnitPriceLine = isReferenceUnitPriceLine(line.text)
            val isBarcodeOrDate = BARCODE_OR_DATE_REGEX.containsMatchIn(line.text)
            val isOldPriceLine = OLD_PRICE_REGEX.containsMatchIn(text)

            var foundCurrencyInLine = false

            // 1. Explicit R$ prices (highest confidence)
            for (match in CURRENCY_PRICE_REGEX.findAll(text)) {
                val intPart = match.groupValues[1].replace(".", "")
                val decPart = match.groupValues[2].ifEmpty { "00" }
                val cents = toValidCents(intPart, decPart) ?: continue
                foundCurrencyInLine = true

                val sizeFactor = (line.height / maxHeight) * 45f
                val centerFactor = if (hasBounds) centerBonus(line, centerX, centerY, frameWidth, frameHeight) else 0f
                val penalty = (if (isUnitPriceLine) -40f else 0f) + (if (isOldPriceLine) -28f else 0f)
                val promoBonus = if (Regex("""(?i)\bpor\b""").containsMatchIn(line.text)) 15f else 0f

                candidates += PriceCandidate(
                    cents = cents,
                    score = 100f + sizeFactor + centerFactor + promoBonus + penalty,
                    sourceLine = line
                )
            }

            // 2. Standalone decimal prices (e.g. "12,99" on big supermarket shelf labels)
            if (!foundCurrencyInLine && !isBarcodeOrDate) {
                for (match in DECIMAL_PRICE_REGEX.findAll(text)) {
                    // Skip weights like "1,50 kg" or "2,00 L"
                    val after = text.substring(min(match.range.last + 1, text.length)).trimStart()
                    if (Regex("""(?i)^(g|gr|kg|ml|l|lt|m|cm|mm)\b""").containsMatchIn(after)) continue

                    val intPart = match.groupValues[1].replace(".", "")
                    val decPart = match.groupValues[2]
                    val cents = toValidCents(intPart, decPart) ?: continue

                    val sizeFactor = (line.height / maxHeight) * 55f
                    val centerFactor = if (hasBounds) centerBonus(line, centerX, centerY, frameWidth, frameHeight) else 0f
                    val penalty = (if (isUnitPriceLine) -45f else 0f) + (if (isOldPriceLine) -28f else 0f)
                    val promoBonus = if (Regex("""(?i)\bpor\b""").containsMatchIn(line.text)) 15f else 0f

                    candidates += PriceCandidate(
                        cents = cents,
                        score = 75f + sizeFactor + centerFactor + promoBonus + penalty,
                        sourceLine = line
                    )
                }
            }
        }

        // 3. Reconstruct split integer + cents (common in tags where ",99" is smaller next to "12")
        val intLines = nonEmpty.mapNotNull { line ->
            val match = STANDALONE_INT_REGEX.matchEntire(sanitizeForPriceScan(line.text)) ?: return@mapNotNull null
            val intVal = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            if (intVal !in 0..9999) return@mapNotNull null
            Pair(line, match.groupValues[1])
        }
        val centsLines = nonEmpty.mapNotNull { line ->
            val match = STANDALONE_CENTS_REGEX.matchEntire(sanitizeForPriceScan(line.text)) ?: return@mapNotNull null
            Pair(line, match.groupValues[1])
        }

        val pairedIntLines = mutableSetOf<RecognizedLine>()
        val splitCandidates = mutableListOf<PriceCandidate>()
        for ((intLine, intStr) in intLines) {
            for ((centsLine, centsStr) in centsLines) {
                if (intLine === centsLine) continue
                val closeHorizontally = abs(centsLine.left - intLine.right) <= max(intLine.height * 2, 120) ||
                    (centsLine.left >= intLine.left && centsLine.left <= intLine.right + intLine.height)
                val closeVertically = centsLine.top <= intLine.bottom && centsLine.bottom >= intLine.top - intLine.height / 2
                val adjacentIndex = nonEmpty.indexOf(centsLine) == nonEmpty.indexOf(intLine) + 1
                val noGeometry = intLine.top == 0 && centsLine.top == 0

                if ((closeHorizontally && closeVertically) || (noGeometry && adjacentIndex)) {
                    val cents = toValidCents(intStr, centsStr) ?: continue
                    val sizeFactor = (intLine.height / maxHeight) * 55f
                    val centerFactor = if (hasBounds) centerBonus(intLine, centerX, centerY, frameWidth, frameHeight) else 0f
                    val hasCurrency = CURRENCY_PRICE_REGEX.containsMatchIn(sanitizeForPriceScan(intLine.text))
                    pairedIntLines += intLine
                    splitCandidates += PriceCandidate(
                        cents = cents,
                        score = (if (hasCurrency) 115f else 98f) + sizeFactor + centerFactor,
                        sourceLine = intLine
                    )
                }
            }
        }
        if (pairedIntLines.isNotEmpty()) {
            candidates.removeAll { candidate -> candidate.sourceLine in pairedIntLines }
            candidates += splitCandidates
        }

        if (candidates.isEmpty()) return null

        val bestByPrice = candidates
            .groupBy { it.cents }
            .mapValues { (_, list) -> list.maxBy { it.score } }
            .values
            .sortedByDescending { it.score }

        val winner = bestByPrice.first()
        val distinctPrices = bestByPrice.take(4).map { it.cents }

        val suggestedName = extractProductName(nonEmpty, winner.sourceLine)
        val weightOrUnit = extractWeightOrUnit(nonEmpty)
        val pricePerUnitLabel = extractPricePerUnitLabel(nonEmpty)
            .ifEmpty { computePricePerUnitFromWeight(winner.cents, weightOrUnit) }
        val barcodeOrCode = extractBarcodeOrCode(nonEmpty)
        val tagDetails = extractExtraDetails(nonEmpty, winner.cents)

        return ParsedPriceTag(
            primaryPriceCents = winner.cents,
            candidatePricesCents = distinctPrices,
            suggestedName = suggestedName,
            weightOrUnit = weightOrUnit,
            pricePerUnitLabel = pricePerUnitLabel,
            tagDetails = tagDetails,
            barcodeOrCode = barcodeOrCode,
            rawMatchedLine = winner.sourceLine.text
        )
    }

    private fun isReferenceUnitPriceLine(raw: String): Boolean {
        return UNIT_PRICE_LINE_REGEX.containsMatchIn(raw) &&
            (PRICE_PER_UNIT_AFTER_REGEX.containsMatchIn(sanitizeForPriceScan(raw)) ||
                PRICE_PER_UNIT_BEFORE_REGEX.containsMatchIn(sanitizeForPriceScan(raw)) ||
                Regex("""(?i)preco\s*/|pre[cç]o\s*/|/\s*(?:kg|l|g|ml)""").containsMatchIn(raw))
    }

    private fun extractWeightOrUnit(lines: List<RecognizedLine>): String {
        for (line in lines) {
            // Skip pure price-per-unit lines like "R$ 37,80/kg" or "100g: R$ 3,78"
            val sanitized = sanitizeForPriceScan(line.text)
            if (Regex("""(?i)(?:/|por)\s*(?:kg|quilo|litro|lt|l|100\s*g|100\s*ml)\b""").containsMatchIn(line.text) &&
                !Regex("""(?i)\b\d+(?:[.,]\d+)?\s*(?:g|kg|ml|l)\b.*\b(?:r\$|rs)""").containsMatchIn(line.text)
            ) {
                continue
            }

            val match = WEIGHT_UNIT_REGEX.find(sanitized) ?: continue
            val valueStr = match.groupValues[1].replace('.', ',')
            val unitRaw = match.groupValues[2].lowercase()

            // Avoid matching "100g" when it's strictly a price-per-100g reference line
            if (valueStr == "100" && (unitRaw == "g" || unitRaw == "ml") &&
                (sanitized.contains("R$", ignoreCase = true) || sanitized.contains("RS", ignoreCase = true))
            ) {
                continue
            }

            val unitDisplay = when (unitRaw) {
                "gr" -> "g"
                "litro", "litros", "lt", "l" -> "L"
                "unid", "und", "un" -> "un"
                "capsulas", "cápsulas" -> "cáps."
                "saches", "sachês" -> "sachês"
                else -> unitRaw
            }
            return "$valueStr $unitDisplay"
        }
        return ""
    }

    private fun extractPricePerUnitLabel(lines: List<RecognizedLine>): String {
        for (line in lines) {
            val sanitized = sanitizeForPriceScan(line.text)

            PRICE_PER_UNIT_AFTER_REGEX.find(sanitized)?.let { match ->
                val intPart = match.groupValues[1].replace(".", "")
                val decPart = match.groupValues[2]
                val cents = toValidCents(intPart, decPart) ?: return@let
                val unit = normalizeReferenceUnit(match.groupValues[3])
                return "${formatBrCurrency(cents)}/$unit"
            }

            PRICE_PER_UNIT_BEFORE_REGEX.find(sanitized)?.let { match ->
                val unit = normalizeReferenceUnit(match.groupValues[1])
                val intPart = match.groupValues[2].replace(".", "")
                val decPart = match.groupValues[3]
                val cents = toValidCents(intPart, decPart) ?: return@let
                return "${formatBrCurrency(cents)}/$unit"
            }
        }
        return ""
    }

    /**
     * If the tag has a net weight (like "500 g" or "250 ml") and a price (like R$ 18,90),
     * automatically calculates R$/kg or R$/L so the shopper always sees the reference cost!
     */
    private fun computePricePerUnitFromWeight(priceCents: Long, weightOrUnit: String): String {
        if (weightOrUnit.isBlank()) return ""
        val match = Regex("""^(\d+(?:[.,]\d+)?)\s*(kg|g|ml|L)$""").matchEntire(weightOrUnit.trim())
            ?: return ""
        val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return ""
        if (amount <= 0.0) return ""
        val unit = match.groupValues[2]

        val (refCents, refLabel) = when (unit) {
            "g" -> if (amount < 10.0) return "" else Pair(Math.round(priceCents * (1000.0 / amount)), "kg")
            "kg" -> if (amount == 1.0) return "" else Pair(Math.round(priceCents / amount), "kg")
            "ml" -> if (amount < 10.0) return "" else Pair(Math.round(priceCents * (1000.0 / amount)), "L")
            "L" -> if (amount == 1.0) return "" else Pair(Math.round(priceCents / amount), "L")
            else -> return ""
        }
        if (refCents !in 10L..9_999_900L) return ""
        return "${formatBrCurrency(refCents)}/$refLabel"
    }

    private fun extractBarcodeOrCode(lines: List<RecognizedLine>): String {
        for (line in lines) {
            COD_REGEX.find(line.text)?.let { match ->
                return match.groupValues[1]
            }
        }
        for (line in lines) {
            EAN_BARCODE_REGEX.find(line.text)?.let { match ->
                return match.groupValues[1]
            }
        }
        return ""
    }

    private fun extractExtraDetails(lines: List<RecognizedLine>, primaryPriceCents: Long): String {
        val notes = mutableListOf<String>()

        for (line in lines) {
            val sanitized = sanitizeForPriceScan(line.text)

            OLD_PRICE_REGEX.find(sanitized)?.let { match ->
                val cents = toValidCents(match.groupValues[1].replace(".", ""), match.groupValues[2])
                if (cents != null && cents != primaryPriceCents) {
                    val label = "De ${formatBrCurrency(cents)}"
                    if (label !in notes) notes += label
                }
            }

            PROMO_KEYWORD_REGEX.find(line.text)?.let { match ->
                val word = match.value.lowercase().replaceFirstChar { it.uppercase() }
                if (notes.none { it.equals(word, ignoreCase = true) }) {
                    notes += word
                }
            }

            VALIDITY_DATE_REGEX.find(line.text)?.let { match ->
                val date = "Val. ${match.groupValues[1]}"
                if (line.text.contains("val", ignoreCase = true) && date !in notes) {
                    notes += date
                }
            }
        }

        return notes.take(3).joinToString(" • ")
    }

    private fun normalizeReferenceUnit(raw: String): String {
        val clean = raw.lowercase().replace("\\s+".toRegex(), "")
        return when {
            clean.contains("100g") -> "100g"
            clean.contains("100ml") -> "100ml"
            clean.contains("kg") || clean.contains("quilo") -> "kg"
            clean.contains("litro") || clean == "lt" || clean == "l" -> "L"
            else -> "un"
        }
    }

    private fun formatBrCurrency(cents: Long): String {
        val reais = cents / 100
        val centavos = abs(cents % 100)
        return "R$ $reais,${centavos.toString().padStart(2, '0')}"
    }

    private fun extractProductName(lines: List<RecognizedLine>, priceLine: RecognizedLine): String {
        val scoredLines = lines.mapNotNull { line ->
            if (line === priceLine) return@mapNotNull null
            val raw = line.text.trim()
            if (raw.length < 3) return@mapNotNull null
            if (CURRENCY_PRICE_REGEX.containsMatchIn(sanitizeForPriceScan(raw))) return@mapNotNull null
            if (BARCODE_OR_DATE_REGEX.containsMatchIn(raw)) return@mapNotNull null
            if (WEIGHT_ONLY_REGEX.matches(raw)) return@mapNotNull null
            if (isReferenceUnitPriceLine(raw)) return@mapNotNull null

            val lettersCount = raw.count { it.isLetter() }
            if (lettersCount < 3) return@mapNotNull null

            val letterRatio = lettersCount.toFloat() / raw.length
            if (letterRatio < 0.45f) return@mapNotNull null

            val cleaned = cleanProductText(raw)
            if (cleaned.length < 3) return@mapNotNull null

            val isNoiseHeavy = NOISE_PRODUCT_WORDS.findAll(cleaned).count() >= 1 &&
                cleaned.replace(NOISE_PRODUCT_WORDS, "").replace(Regex("""[^A-Za-zÀ-ÿ]"""), "").length < 3
            if (isNoiseHeavy) return@mapNotNull null

            var score = letterRatio * 40f + cleaned.length.coerceAtMost(32) * 1.1f

            if (priceLine.top > 0 || line.top > 0) {
                val verticalGap = priceLine.top - line.bottom
                score += when {
                    verticalGap in -20..220 -> 35f - (verticalGap.coerceAtLeast(0) / 10f)
                    line.top < priceLine.top -> 18f
                    else -> -10f
                }
            } else {
                val priceIdx = lines.indexOf(priceLine)
                val lineIdx = lines.indexOf(line)
                if (lineIdx in 0 until priceIdx) {
                    score += 25f - (priceIdx - lineIdx) * 3f
                }
            }

            if (UNIT_PRICE_LINE_REGEX.containsMatchIn(raw)) {
                score -= 18f
            }

            Pair(toDisplayCase(cleaned), score)
        }

        return scoredLines
            .maxByOrNull { it.second }
            ?.first
            ?: ""
    }

    private fun cleanProductText(raw: String): String {
        return raw
            .replace(Regex("""^\s*[-•*:./]+\s*"""), "")
            .replace(Regex("""\s*[-•*:./]+\s*$"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
            .take(48)
    }

    private fun toDisplayCase(text: String): String {
        val letters = text.filter { it.isLetter() }
        val isMostlyUpper = letters.isNotEmpty() && letters.count { it.isUpperCase() } > letters.length * 0.75
        if (!isMostlyUpper) return text

        val smallWords = setOf("de", "da", "do", "das", "dos", "e", "em", "com", "sem", "c/", "s/", "a", "o")
        return text.lowercase()
            .split(" ")
            .mapIndexed { index, word ->
                when {
                    word.matches(Regex("""\d+(?:g|kg|ml|l|lt|un)""")) -> word
                    index > 0 && word in smallWords -> word
                    else -> word.replaceFirstChar { it.uppercase() }
                }
            }
            .joinToString(" ")
    }

    private fun sanitizeForPriceScan(raw: String): String {
        return raw
            .replace(Regex("""(?<=R\s?[${'$'}S5]\s?)O"""), "0")
            .replace(Regex("""(?<=\d)O(?=\d|[,.])"""), "0")
            .replace(Regex("""(?<=[,.])O(?=\d)"""), "0")
            .replace(Regex("""(?<=\d)l(?=\d|[,.])"""), "1")
            .replace(Regex("""(?<=[,.])l(?=\d)"""), "1")
    }

    private fun centerBonus(
        line: RecognizedLine,
        centerX: Float,
        centerY: Float,
        frameWidth: Int,
        frameHeight: Int
    ): Float {
        val dx = abs(line.centerX - centerX) / (frameWidth / 2f)
        val dy = abs(line.centerY - centerY) / (frameHeight / 2f)
        val dist = kotlin.math.sqrt(dx * dx + dy * dy).coerceIn(0f, 1.5f)
        return (1.2f - dist) * 20f
    }

    private fun toValidCents(intPart: String, decPart: String): Long? {
        val reais = intPart.toLongOrNull() ?: return null
        val centavos = decPart.padEnd(2, '0').take(2).toLongOrNull() ?: return null
        val total = reais * 100L + centavos
        if (total < 10L || total > 9_999_900L) return null
        return total
    }
}
