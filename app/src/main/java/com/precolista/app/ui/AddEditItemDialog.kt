package com.precolista.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.precolista.app.model.CurrencyFormatter

data class ItemDraft(
    val id: String? = null,
    val name: String = "",
    val priceCents: Long? = null,
    val quantity: Int = 1,
    val weightOrUnit: String = "",
    val pricePerUnitLabel: String = "",
    val tagDetails: String = "",
    val barcodeOrCode: String = ""
)

@Composable
fun AddEditItemDialog(
    title: String,
    confirmLabel: String,
    initial: ItemDraft,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
    onConfirm: (
        name: String,
        priceCents: Long,
        quantity: Int,
        weightOrUnit: String,
        pricePerUnitLabel: String,
        tagDetails: String,
        barcodeOrCode: String
    ) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var priceText by remember(initial) {
        mutableStateOf(
            initial.priceCents?.let { CurrencyFormatter.formatPlainDecimal(it) } ?: ""
        )
    }
    var qtyText by remember(initial) { mutableStateOf(initial.quantity.coerceAtLeast(1).toString()) }
    var weightOrUnit by remember(initial) { mutableStateOf(initial.weightOrUnit) }
    var pricePerUnitLabel by remember(initial) { mutableStateOf(initial.pricePerUnitLabel) }
    var tagDetails by remember(initial) { mutableStateOf(initial.tagDetails) }
    var barcodeOrCode by remember(initial) { mutableStateOf(initial.barcodeOrCode) }
    var priceError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome do produto") },
                    placeholder = { Text("Ex.: Café Pilão Tradicional") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = {
                            priceText = it
                            priceError = false
                        },
                        label = { Text("Preço (R$)") },
                        placeholder = { Text("0,00") },
                        prefix = { Text("R$ ") },
                        isError = priceError,
                        supportingText = if (priceError) {
                            { Text("Informe um valor válido") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.4f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { value ->
                            if (value.all { it.isDigit() } && value.length <= 3) {
                                qtyText = value
                            }
                        },
                        label = { Text("Qtd") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = weightOrUnit,
                        onValueChange = { weightOrUnit = it },
                        label = { Text("Peso / Volume") },
                        placeholder = { Text("500 g, 1 kg") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = pricePerUnitLabel,
                        onValueChange = { pricePerUnitLabel = it },
                        label = { Text("Valor p/ kg ou L") },
                        placeholder = { Text("R$ 37,80/kg") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                OutlinedTextField(
                    value = tagDetails,
                    onValueChange = { tagDetails = it },
                    label = { Text("Oferta / Detalhes da etiqueta") },
                    placeholder = { Text("Ex.: Atacado, De R$ 21,90, Validade") },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = barcodeOrCode,
                    onValueChange = { barcodeOrCode = it },
                    label = { Text("Código / EAN (opcional)") },
                    placeholder = { Text("789...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                if (onDelete != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.padding(top = 0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Remover da lista",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = CurrencyFormatter.parseInputToCents(priceText)
                    if (cents == null) {
                        priceError = true
                        return@Button
                    }
                    val qty = qtyText.toIntOrNull()?.coerceIn(1, 999) ?: 1
                    onConfirm(
                        name.trim().ifEmpty { "Produto sem nome" },
                        cents,
                        qty,
                        weightOrUnit.trim(),
                        pricePerUnitLabel.trim(),
                        tagDetails.trim(),
                        barcodeOrCode.trim()
                    )
                }
            ) {
                Text(confirmLabel)
            }
        }
    )
}
