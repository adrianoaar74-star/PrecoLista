package com.precolista.app.data

import android.content.Context
import com.precolista.app.model.ShoppingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class ShoppingListRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _items = MutableStateFlow(loadItems())
    val items: StateFlow<List<ShoppingItem>> = _items.asStateFlow()

    private val _voiceEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOICE_ENABLED, true))
    val voiceEnabled: StateFlow<Boolean> = _voiceEnabled.asStateFlow()

    fun addItem(
        name: String,
        unitPriceCents: Long,
        quantity: Int = 1,
        weightOrUnit: String = "",
        pricePerUnitLabel: String = "",
        tagDetails: String = "",
        barcodeOrCode: String = ""
    ): ShoppingItem {
        val cleanName = name.trim().ifEmpty { "Produto sem nome" }
        val newItem = ShoppingItem(
            name = cleanName,
            unitPriceCents = unitPriceCents.coerceAtLeast(1L),
            quantity = quantity.coerceAtLeast(1),
            weightOrUnit = weightOrUnit.trim(),
            pricePerUnitLabel = pricePerUnitLabel.trim(),
            tagDetails = tagDetails.trim(),
            barcodeOrCode = barcodeOrCode.trim(),
            checked = false
        )
        val updated = listOf(newItem) + _items.value
        persistAndEmit(updated)
        return newItem
    }

    fun updateItem(updatedItem: ShoppingItem) {
        val updated = _items.value.map { item ->
            if (item.id == updatedItem.id) {
                updatedItem.copy(
                    name = updatedItem.name.trim().ifEmpty { "Produto sem nome" },
                    unitPriceCents = updatedItem.unitPriceCents.coerceAtLeast(1L),
                    quantity = updatedItem.quantity.coerceAtLeast(1),
                    weightOrUnit = updatedItem.weightOrUnit.trim(),
                    pricePerUnitLabel = updatedItem.pricePerUnitLabel.trim(),
                    tagDetails = updatedItem.tagDetails.trim(),
                    barcodeOrCode = updatedItem.barcodeOrCode.trim()
                )
            } else {
                item
            }
        }
        persistAndEmit(updated)
    }

    fun toggleChecked(id: String) {
        val updated = _items.value.map { item ->
            if (item.id == id) item.copy(checked = !item.checked) else item
        }
        persistAndEmit(updated)
    }

    fun changeQuantity(id: String, delta: Int) {
        val updated = _items.value.map { item ->
            if (item.id == id) {
                item.copy(quantity = (item.quantity + delta).coerceIn(1, 999))
            } else {
                item
            }
        }
        persistAndEmit(updated)
    }

    fun removeItem(id: String) {
        persistAndEmit(_items.value.filterNot { it.id == id })
    }

    fun clearAll() {
        persistAndEmit(emptyList())
    }

    fun setVoiceEnabled(enabled: Boolean) {
        _voiceEnabled.value = enabled
        prefs.edit().putBoolean(KEY_VOICE_ENABLED, enabled).apply()
    }

    private fun persistAndEmit(list: List<ShoppingItem>) {
        _items.value = list
        val array = JSONArray()
        list.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("unitPriceCents", item.unitPriceCents)
                    put("quantity", item.quantity)
                    put("weightOrUnit", item.weightOrUnit)
                    put("pricePerUnitLabel", item.pricePerUnitLabel)
                    put("tagDetails", item.tagDetails)
                    put("barcodeOrCode", item.barcodeOrCode)
                    put("checked", item.checked)
                    put("addedAtMillis", item.addedAtMillis)
                }
            )
        }
        prefs.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    private fun loadItems(): List<ShoppingItem> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        ShoppingItem(
                            id = obj.getString("id"),
                            name = obj.optString("name", "Produto"),
                            unitPriceCents = obj.getLong("unitPriceCents"),
                            quantity = obj.optInt("quantity", 1).coerceAtLeast(1),
                            weightOrUnit = obj.optString("weightOrUnit", ""),
                            pricePerUnitLabel = obj.optString("pricePerUnitLabel", ""),
                            tagDetails = obj.optString("tagDetails", ""),
                            barcodeOrCode = obj.optString("barcodeOrCode", ""),
                            checked = obj.optBoolean("checked", false),
                            addedAtMillis = obj.optLong("addedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "precolista_prefs"
        private const val KEY_ITEMS = "shopping_items_json"
        private const val KEY_VOICE_ENABLED = "voice_enabled"
    }
}
