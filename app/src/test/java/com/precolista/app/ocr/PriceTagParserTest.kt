package com.precolista.app.ocr

import com.precolista.app.model.CurrencyFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceTagParserTest {

    @Test
    fun parsesCompleteBrazilianCoffeeTagWithWeightAndRefPrice() {
        val lines = listOf(
            RecognizedLine("CAFE PILAO TRADICIONAL 500G", 20, 10, 400, 45),
            RecognizedLine("R$ 18,90", 60, 70, 320, 160),
            RecognizedLine("PRECO/KG R$ 37,80/kg", 20, 175, 280, 200),
            RecognizedLine("COD. 7896005800012", 20, 210, 240, 230)
        )

        val parsed = PriceTagParser.parse(lines, frameWidth = 500, frameHeight = 300)
        assertNotNull(parsed)
        parsed!!
        assertEquals(1890L, parsed.primaryPriceCents)
        assertTrue(parsed.suggestedName.contains("Cafe Pilao", ignoreCase = true))
        assertEquals("500 g", parsed.weightOrUnit)
        assertEquals("R$ 37,80/kg", parsed.pricePerUnitLabel)
        assertEquals("7896005800012", parsed.barcodeOrCode)
    }

    @Test
    fun autoComputesPricePerKgWhenWeightIsPresent() {
        val lines = listOf(
            RecognizedLine("ARROZ TIPO 1 CAMIL 5KG", 20, 10, 380, 45),
            RecognizedLine("R$ 29,90", 50, 70, 320, 160)
        )

        val parsed = PriceTagParser.parse(lines, frameWidth = 450, frameHeight = 250)
        assertNotNull(parsed)
        parsed!!
        assertEquals(2990L, parsed.primaryPriceCents)
        assertEquals("5 kg", parsed.weightOrUnit)
        assertEquals("R$ 5,98/kg", parsed.pricePerUnitLabel)
    }

    @Test
    fun parsesSplitIntegerAndCentsLayout() {
        val lines = listOf(
            RecognizedLine("LEITE INTEGRAL 1L", 20, 10, 300, 40),
            RecognizedLine("R$ 5", 80, 70, 200, 170),
            RecognizedLine(",49", 205, 80, 260, 125)
        )

        val parsed = PriceTagParser.parse(lines, frameWidth = 400, frameHeight = 250)
        assertNotNull(parsed)
        parsed!!
        assertEquals(549L, parsed.primaryPriceCents)
        assertEquals("1 L", parsed.weightOrUnit)
        assertTrue(parsed.suggestedName.contains("Leite Integral", ignoreCase = true))
    }

    @Test
    fun handlesPromoOldPriceAndAtacadoDetails() {
        val lines = listOf(
            RecognizedLine("DETERGENTE YPE NEUTRO 500ML", 20, 10, 380, 40),
            RecognizedLine("OFERTA", 20, 48, 120, 70),
            RecognizedLine("De R$ 3,49", 20, 78, 150, 100),
            RecognizedLine("POR R$ 2,39", 40, 110, 320, 195),
            RecognizedLine("Val. 15/01/2027", 20, 205, 180, 225)
        )

        val parsed = PriceTagParser.parse(lines, frameWidth = 450, frameHeight = 260)
        assertNotNull(parsed)
        parsed!!
        assertEquals(239L, parsed.primaryPriceCents)
        assertEquals("500 ml", parsed.weightOrUnit)
        assertEquals("R$ 4,78/L", parsed.pricePerUnitLabel)
        assertTrue(parsed.tagDetails.contains("De R$ 3,49"))
        assertTrue(parsed.tagDetails.contains("Oferta"))
        assertTrue(parsed.tagDetails.contains("Val. 15/01/2027"))
    }

    @Test
    fun handlesOcrTypoRsPrefixAndMultiplePrices() {
        val lines = listOf(
            RecognizedLine("REFRIGERANTE GUARANA 2L", 20, 10, 360, 40),
            RecognizedLine("RS 9,99", 50, 70, 260, 155),
            RecognizedLine("ATACADO R$ 8,49", 50, 170, 260, 200)
        )

        val parsed = PriceTagParser.parse(lines, frameWidth = 400, frameHeight = 250)
        assertNotNull(parsed)
        parsed!!
        assertEquals(999L, parsed.primaryPriceCents)
        assertTrue(parsed.candidatePricesCents.contains(849L))
        assertTrue(parsed.tagDetails.contains("Atacado"))
    }

    @Test
    fun returnsNullWhenNoPriceExists() {
        val lines = listOf(
            RecognizedLine("PROMOCAO DO DIA"),
            RecognizedLine("SETOR DE BEBIDAS")
        )
        assertNull(PriceTagParser.parse(lines))
    }

    @Test
    fun parsesUserTypedPriceInputs() {
        assertEquals(1290L, CurrencyFormatter.parseInputToCents("12,90"))
        assertEquals(1290L, CurrencyFormatter.parseInputToCents("R$ 12.90"))
        assertEquals(123456L, CurrencyFormatter.parseInputToCents("1.234,56"))
        assertEquals(900L, CurrencyFormatter.parseInputToCents("9"))
        assertNull(CurrencyFormatter.parseInputToCents("abc"))
        assertNull(CurrencyFormatter.parseInputToCents("0,00"))
    }
}
