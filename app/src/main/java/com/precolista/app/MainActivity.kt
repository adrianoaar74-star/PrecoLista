package com.precolista.app

import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.precolista.app.data.ShoppingListRepository
import com.precolista.app.model.ShoppingItem
import com.precolista.app.tts.PriceSpeaker
import com.precolista.app.ui.AddEditItemDialog
import com.precolista.app.ui.ItemDraft
import com.precolista.app.ui.ScannerScreen
import com.precolista.app.ui.ShoppingListScreen
import com.precolista.app.ui.theme.PrecoListaTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = ShoppingListRepository(applicationContext)

        setContent {
            PrecoListaTheme {
                val items by repository.items.collectAsState()
                val voiceEnabled by repository.voiceEnabled.collectAsState()
                val speaker = remember { PriceSpeaker(applicationContext) }

                DisposableEffect(Unit) {
                    onDispose { speaker.shutdown() }
                }

                var showingScanner by remember { mutableStateOf(false) }
                var dialogDraft by remember { mutableStateOf<ItemDraft?>(null) }
                var dialogTitle by remember { mutableStateOf("Adicionar item") }
                var dialogConfirmLabel by remember { mutableStateOf("Adicionar") }

                BackHandler(enabled = showingScanner && dialogDraft == null) {
                    showingScanner = false
                }

                if (showingScanner) {
                    ScannerScreen(
                        cartCount = items.size,
                        voiceEnabled = voiceEnabled,
                        onToggleVoice = { repository.setVoiceEnabled(!voiceEnabled) },
                        onBack = { showingScanner = false },
                        onAddScanned = { tag, chosenPriceCents ->
                            val cleanName = tag.suggestedName.ifBlank { "Produto sem nome" }
                            repository.addItem(
                                name = cleanName,
                                unitPriceCents = chosenPriceCents,
                                quantity = 1,
                                weightOrUnit = tag.weightOrUnit,
                                pricePerUnitLabel = tag.pricePerUnitLabel,
                                tagDetails = tag.tagDetails,
                                barcodeOrCode = tag.barcodeOrCode
                            )
                            vibrateShort()
                            if (voiceEnabled) {
                                speaker.speakAdded(cleanName, chosenPriceCents, tag.weightOrUnit)
                            }
                        },
                        onEditScanned = { tag, chosenPriceCents ->
                            dialogTitle = "Confirmar item escaneado"
                            dialogConfirmLabel = "Adicionar"
                            dialogDraft = ItemDraft(
                                id = null,
                                name = tag.suggestedName,
                                priceCents = chosenPriceCents,
                                quantity = 1,
                                weightOrUnit = tag.weightOrUnit,
                                pricePerUnitLabel = tag.pricePerUnitLabel,
                                tagDetails = tag.tagDetails,
                                barcodeOrCode = tag.barcodeOrCode
                            )
                        }
                    )
                } else {
                    ShoppingListScreen(
                        items = items,
                        voiceEnabled = voiceEnabled,
                        onToggleVoice = { repository.setVoiceEnabled(!voiceEnabled) },
                        onOpenScanner = { showingScanner = true },
                        onAddManual = {
                            dialogTitle = "Adicionar item"
                            dialogConfirmLabel = "Adicionar"
                            dialogDraft = ItemDraft()
                        },
                        onEditItem = { item ->
                            dialogTitle = "Detalhes do item"
                            dialogConfirmLabel = "Salvar"
                            dialogDraft = ItemDraft(
                                id = item.id,
                                name = item.name,
                                priceCents = item.unitPriceCents,
                                quantity = item.quantity,
                                weightOrUnit = item.weightOrUnit,
                                pricePerUnitLabel = item.pricePerUnitLabel,
                                tagDetails = item.tagDetails,
                                barcodeOrCode = item.barcodeOrCode
                            )
                        },
                        onToggleChecked = { repository.toggleChecked(it) },
                        onChangeQuantity = { id, delta -> repository.changeQuantity(id, delta) },
                        onClearAll = { repository.clearAll() }
                    )
                }

                val currentDraft = dialogDraft
                if (currentDraft != null) {
                    val editingExisting = currentDraft.id != null
                    AddEditItemDialog(
                        title = dialogTitle,
                        confirmLabel = dialogConfirmLabel,
                        initial = currentDraft,
                        onDismiss = { dialogDraft = null },
                        onDelete = if (editingExisting) {
                            {
                                repository.removeItem(currentDraft.id!!)
                                dialogDraft = null
                            }
                        } else null,
                        onConfirm = { name, priceCents, quantity, weightOrUnit, pricePerUnitLabel, tagDetails, barcodeOrCode ->
                            if (editingExisting) {
                                val existing = items.find { it.id == currentDraft.id }
                                repository.updateItem(
                                    (existing ?: ShoppingItem(
                                        id = currentDraft.id!!,
                                        name = name,
                                        unitPriceCents = priceCents
                                    )).copy(
                                        name = name,
                                        unitPriceCents = priceCents,
                                        quantity = quantity,
                                        weightOrUnit = weightOrUnit,
                                        pricePerUnitLabel = pricePerUnitLabel,
                                        tagDetails = tagDetails,
                                        barcodeOrCode = barcodeOrCode
                                    )
                                )
                            } else {
                                repository.addItem(
                                    name = name,
                                    unitPriceCents = priceCents,
                                    quantity = quantity,
                                    weightOrUnit = weightOrUnit,
                                    pricePerUnitLabel = pricePerUnitLabel,
                                    tagDetails = tagDetails,
                                    barcodeOrCode = barcodeOrCode
                                )
                                vibrateShort()
                                if (voiceEnabled) {
                                    speaker.speakAdded(name, priceCents, weightOrUnit)
                                }
                            }
                            dialogDraft = null
                        }
                    )
                }
            }
        }
    }

    private fun vibrateShort() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as? Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(45)
            }
        }
    }
}
