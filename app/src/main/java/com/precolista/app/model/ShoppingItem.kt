package com.precolista.app.model

import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

data class ShoppingItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val unitPriceCents: Long,
    val quantity: Int = 1,
    val weightOrUnit: String = "",
    val pricePerUnitLabel: String = "",
    val tagDetails: String = "",
    val barcodeOrCode: String = "",
    val checked: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    val totalCents: Long
        get() = unitPriceCents * quantity.coerceAtLeast(1)

    val unitPriceReais: Double
        get() = unitPriceCents / 100.0
}

object CurrencyFormatter {
    private val ptBr = Locale("pt", "BR")

    fun formatCents(cents: Long): String {
        val formatter = NumberFormat.getCurrencyInstance(ptBr)
        return formatter.format(cents / 100.0)
    }

    fun formatPlainDecimal(cents: Long): String {
        val reais = cents / 100
        val centavos = kotlin.math.abs(cents % 100)
        return "%d,%02d".format(ptBr, reais, centavos)
    }

    /**
     * Parses user-typed Brazilian price strings like "12,90", "12.90", "R$ 1.234,56", "9".
     * Returns price in cents, or null if invalid.
     */
    fun parseInputToCents(raw: String): Long? {
        val cleaned = raw
            .replace("R$", "", ignoreCase = true)
            .replace("RS", "", ignoreCase = true)
            .replace("\\s".toRegex(), "")
            .trim()
        if (cleaned.isEmpty()) return null

        val normalized = when {
            cleaned.contains(',') && cleaned.contains('.') -> {
                if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                    cleaned.replace(".", "").replace(',', '.')
                } else {
                    cleaned.replace(",", "")
                }
            }
            cleaned.contains(',') -> cleaned.replace(',', '.')
            cleaned.contains('.') -> {
                val parts = cleaned.split('.')
                if (parts.size == 2 && parts[1].length <= 2) cleaned
                else cleaned.replace(".", "")
            }
            else -> cleaned
        }

        val value = normalized.toDoubleOrNull() ?: return null
        if (value <= 0.0 || value > 99999.99) return null
        return Math.round(value * 100.0)
    }
}
