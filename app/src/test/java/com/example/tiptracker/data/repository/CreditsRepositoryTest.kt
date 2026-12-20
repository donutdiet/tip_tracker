package com.example.tiptracker.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class CreditsRepositoryTest {

    private class InMemoryDataStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private val friday = LocalDate.of(2026, 12, 18)
    private var today = friday.minusDays(3)
    private val logCount = MutableStateFlow(10)
    private val premium = MutableStateFlow<Boolean?>(false)
    private val dataStore = InMemoryDataStore()
    private val logRepository = mockk<LogRepository> {
        coEvery { getLogCount() } answers { logCount.value }
        every { observeLogCount() } returns logCount
    }
    private val premiumRepository = object : PremiumRepository {
        override val isPremium = premium
        override val plan = MutableStateFlow<PremiumPlan?>(null)
        override suspend fun refresh() = Unit
        override suspend fun restorePurchases() = Unit
    }

    private fun TestScope.repository() =
        CreditsRepository(dataStore, logRepository, premiumRepository, backgroundScope) { today }
            .also { runCurrent() }

    private fun CreditsRepository.balance() = (credits.value as Credits.Limited).balance

    @Test
    fun `a free user starts with one week's credits and can spend them down to 0`() = runTest {
        val repository = repository()
        assertEquals(Credits.Limited(balance = 2, nextRefill = friday, logCount = 10), repository.credits.value)

        repeat(3) { repository.spend() }
        runCurrent()
        assertEquals(0, repository.balance())
    }

    @Test
    fun `opening the app again keeps the balance, and adds refills due since`() = runTest {
        repository().spend()
        assertEquals(1, repository().balance())

        today = friday
        assertEquals(3, repository().balance())
    }

    @Test
    fun `a refill due while the app stays open is added on refresh and before spending`() = runTest {
        val repository = repository()
        repeat(2) { repository.spend() }
        today = friday
        repository.spend()
        runCurrent()
        assertEquals(1, repository.balance())

        today = friday.plusWeeks(1)
        repository.refresh()
        runCurrent()
        assertEquals(3, repository.balance())
    }

    @Test
    fun `premium isn't charged, and starts over with one week's credits when it ends`() = runTest {
        val repository = repository()
        today = friday
        repository.refresh()
        runCurrent()
        assertEquals(4, repository.balance())

        premium.value = true
        runCurrent()
        repository.spend()
        runCurrent()
        assertEquals(Credits.Unlimited, repository.credits.value)

        today = friday.plusWeeks(20)
        premium.value = false
        runCurrent()
        assertEquals(2, repository.balance())
    }

    @Test
    fun `nothing is given or charged until premium status is known`() = runTest {
        premium.value = null
        val repository = repository()
        repository.spend()
        runCurrent()
        assertEquals(Credits.Loading, repository.credits.value)
        assertEquals(emptyPreferences(), dataStore.data.value)
    }
}
