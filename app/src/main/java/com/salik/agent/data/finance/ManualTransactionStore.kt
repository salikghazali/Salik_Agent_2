package com.salik.agent.data.finance

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

val Context.salikFinanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "salik_finance"
)

/**
 * Durable on-device DataStore persistence for manual INR (₹) / currency income & expense entries
 * on [com.salik.agent.ui.finance.FinanceDashboardScreen].
 * Keeps zero Room schema churn while guaranteeing entries survive navigation and app restarts.
 */
class ManualTransactionStore(
    private val dataStore: DataStore<Preferences>
) {
    val transactionsFlow: Flow<List<ParsedTransaction>> = dataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            decode(prefs[KEY_MANUAL_TRANSACTIONS].orEmpty())
        }

    suspend fun add(transaction: ParsedTransaction) {
        dataStore.edit { prefs ->
            val current = decode(prefs[KEY_MANUAL_TRANSACTIONS].orEmpty())
            val updated = (listOf(transaction) + current.filterNot { it.id == transaction.id })
                .take(MAX_MANUAL_ENTRIES)
            prefs[KEY_MANUAL_TRANSACTIONS] = encode(updated)
        }
    }

    suspend fun remove(transactionId: String) {
        dataStore.edit { prefs ->
            val current = decode(prefs[KEY_MANUAL_TRANSACTIONS].orEmpty())
            prefs[KEY_MANUAL_TRANSACTIONS] = encode(current.filterNot { it.id == transactionId })
        }
    }

    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_MANUAL_TRANSACTIONS)
        }
    }

    companion object {
        private val KEY_MANUAL_TRANSACTIONS = stringPreferencesKey("manual_transactions_json")
        private const val MAX_MANUAL_ENTRIES = 500

        fun encode(transactions: List<ParsedTransaction>): String {
            val arr = JSONArray()
            transactions.forEach { tx ->
                arr.put(
                    JSONObject()
                        .put("id", tx.id)
                        .put("type", tx.type.name)
                        .put("amount", tx.amount)
                        .put("currency", tx.currency)
                        .put("merchant", tx.merchant)
                        .put("category", tx.category.name)
                        .put("timestampMs", tx.timestampMs)
                        .put("sender", tx.sender)
                        .put("redactedPreview", tx.redactedPreview)
                )
            }
            return arr.toString()
        }

        fun decode(rawJson: String): List<ParsedTransaction> {
            if (rawJson.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(rawJson)
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").ifBlank { continue }
                        val type = runCatching { TxType.valueOf(obj.optString("type")) }.getOrDefault(TxType.EXPENSE)
                        val category = runCatching { TxCategory.valueOf(obj.optString("category")) }.getOrDefault(TxCategory.OTHER)
                        val amount = obj.optDouble("amount", Double.NaN)
                        if (amount.isNaN() || amount <= 0.0) continue
                        add(
                            ParsedTransaction(
                                id = id,
                                type = type,
                                amount = amount,
                                currency = obj.optString("currency").ifBlank { "INR" },
                                merchant = obj.optString("merchant").ifBlank { "Manual Entry" },
                                category = category,
                                timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                                sender = obj.optString("sender").ifBlank { "Manual" },
                                redactedPreview = obj.optString("redactedPreview").ifBlank { "Manually entered" }
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
