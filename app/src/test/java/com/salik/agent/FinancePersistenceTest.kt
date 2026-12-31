package com.salik.agent

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.salik.agent.data.finance.ManualTransactionStore
import com.salik.agent.data.finance.ParsedTransaction
import com.salik.agent.data.finance.TxCategory
import com.salik.agent.data.finance.TxType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinancePersistenceTest {

    @Test
    fun manualInrEntries_persistAcrossStoreRecreation() = runBlocking {
        val tempFile = File.createTempFile("salik_finance_test", ".preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore = PreferenceDataStoreFactory.create(scope = scope) { tempFile }
            val storeA = ManualTransactionStore(dataStore)
            val income = ParsedTransaction(
                id = "manual_inc_1",
                type = TxType.INCOME,
                amount = 45000.0,
                currency = "INR",
                merchant = "Freelance Client",
                category = TxCategory.TRANSFER,
                timestampMs = 1_735_000_000_000L,
                sender = "Manual",
                redactedPreview = "Manually entered"
            )
            val expense = ParsedTransaction(
                id = "manual_exp_1",
                type = TxType.EXPENSE,
                amount = 1250.5,
                currency = "INR",
                merchant = "Swiggy Dinner",
                category = TxCategory.FOOD,
                timestampMs = 1_735_000_100_000L,
                sender = "Manual",
                redactedPreview = "Manually entered"
            )

            storeA.add(income)
            storeA.add(expense)

            // Recreate store instance reading from the same backing DataStore
            val storeB = ManualTransactionStore(dataStore)
            val loaded = storeB.transactionsFlow.first()

            assertEquals(2, loaded.size)
            assertEquals("manual_exp_1", loaded[0].id)
            assertEquals(1250.5, loaded[0].amount, 0.001)
            assertEquals("INR", loaded[0].currency)
            assertEquals("Swiggy Dinner", loaded[0].merchant)
            assertEquals("manual_inc_1", loaded[1].id)
            assertEquals(TxType.INCOME, loaded[1].type)

            // Verify remove persists
            storeB.remove("manual_inc_1")
            val afterRemove = ManualTransactionStore(dataStore).transactionsFlow.first()
            assertEquals(1, afterRemove.size)
            assertEquals("manual_exp_1", afterRemove.first().id)

            // Verify corrupted JSON decodes safely
            assertTrue(ManualTransactionStore.decode("{broken json").isEmpty())
        } finally {
            scope.cancel()
            tempFile.delete()
        }
    }
}
