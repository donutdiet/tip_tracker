package com.example.tiptracker

import android.app.Application
import android.net.ConnectivityManager
import com.example.tiptracker.data.DatabaseProvider
import com.example.tiptracker.data.TipTrackerDatabase
import com.example.tiptracker.data.dataStore
import com.example.tiptracker.data.helper.ImageStorageHelper
import com.example.tiptracker.data.helper.LocationProvider
import com.example.tiptracker.data.model.Elo
import com.example.tiptracker.data.repository.ConnectivityRepository
import com.example.tiptracker.data.repository.CreditsRepository
import com.example.tiptracker.data.repository.GoogleAccessRepository
import com.example.tiptracker.data.repository.NoBillingPremiumRepository
import com.example.tiptracker.data.repository.PremiumRepository
import com.example.tiptracker.data.repository.RevenueCatPremiumRepository
import com.example.tiptracker.data.repository.TrialRepository
import com.example.tiptracker.data.repository.EloRepository
import com.example.tiptracker.data.repository.LogImageRepository
import com.example.tiptracker.data.repository.LogRepository
import com.example.tiptracker.data.repository.PlacesRepository
import com.example.tiptracker.data.repository.QuickMatchRepository
import com.example.tiptracker.data.repository.SettingsRepository
import com.example.tiptracker.ui.features.matchup.MatchupMode
import com.example.tiptracker.ui.features.matchup.MatchupViewModel
import com.example.tiptracker.ui.tabs.rankings.RankingsViewModel
import com.example.tiptracker.ui.features.unranked.UnrankedViewModel
import com.example.tiptracker.ui.features.matchuphistory.MatchupHistoryViewModel
import com.example.tiptracker.ui.features.editlog.EditLogViewModel
import com.example.tiptracker.ui.features.premium.PlanViewModel
import com.example.tiptracker.ui.features.settings.SettingsViewModel
import com.example.tiptracker.ui.features.logdetail.LogDetailViewModel
import com.example.tiptracker.ui.features.logimagemanager.LogImageManagerViewModel
import com.example.tiptracker.ui.features.map.MapViewModel
import com.example.tiptracker.ui.tabs.home.HomeViewModel
import com.example.tiptracker.ui.tabs.logs.LogsViewModel
import com.example.tiptracker.ui.tabs.profile.ProfileViewModel
import com.google.android.libraries.places.api.Places
import com.revenuecat.purchases.LogLevel
import com.revenuecat.purchases.Purchases
import com.revenuecat.purchases.PurchasesConfiguration
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    // Database and DAO
    single { DatabaseProvider.getDatabase(androidContext()) }
    single { get<TipTrackerDatabase>().logDao() }
    single { get<TipTrackerDatabase>().logImageDao() }
    single { get<TipTrackerDatabase>().matchupDao() }

    // Datastore
    single { androidContext().dataStore }

    // Helpers
    single { ImageStorageHelper(androidContext()) }
    single { LocationProvider(androidContext()) }
    single { Elo() }

    // Repository
    single { LogRepository(get(), get(), get()) }
    single { EloRepository(get(), get(), get()) }
    single { SettingsRepository(get()) }
    single { PlacesRepository(androidContext(), get()) }

    // Premium, the free trial and credits
    single<PremiumRepository> {
        // Purchases is configured in TipTracker.onCreate exactly when there's a key
        if (BuildConfig.REVENUECAT_API_KEY.isNotEmpty()) {
            RevenueCatPremiumRepository(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        } else {
            NoBillingPremiumRepository()
        }
    }
    single { TrialRepository(get(), get()) }
    single { GoogleAccessRepository(get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    // Created at startup, so refills are added then
    single(createdAtStart = true) {
        CreditsRepository(get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
    single(createdAtStart = true) {
        QuickMatchRepository(get(), CoroutineScope(SupervisorJob() + Dispatchers.Default))
    }
    single { LogImageRepository(get(), get()) }
    single {
        ConnectivityRepository(
            androidContext().getSystemService(ConnectivityManager::class.java)
        )
    }

    // ViewModels
    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get()) }
    viewModel { PlanViewModel(get()) }
    viewModel { LogsViewModel(get()) }
    viewModel { (logId: Int) -> LogDetailViewModel(logId, get(), get(), get(), get()) }
    viewModel { (mode: MatchupMode) -> MatchupViewModel(mode, get(), get(), get(), get(), get(), get(), get()) }
    viewModel { RankingsViewModel(get()) }
    viewModel { UnrankedViewModel(get()) }
    viewModel { (logId: Int) -> MatchupHistoryViewModel(logId, get(), get()) }
    viewModel { (logId: Int) -> EditLogViewModel(logId, get(), get(), get(), get(), get()) }
    viewModel { ProfileViewModel(get(), get()) }
    viewModel { (logId: Int) -> LogImageManagerViewModel(logId, get()) }
    viewModel { MapViewModel(get(), get(), get(), get(), get()) }
}

class TipTracker : Application() {
    // Work that should finish even if no screen is open
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        if (!Places.isInitialized() && BuildConfig.PLACES_API_KEY.isNotEmpty()) {
            Places.initializeWithNewPlacesApiEnabled(this, BuildConfig.PLACES_API_KEY)
        }

        // Before Koin, whose PremiumRepository reads from it. Anonymous app user ID for now; an
        // accounts feature would call Purchases.logIn (see docs/monetization-plan.md).
        if (BuildConfig.REVENUECAT_API_KEY.isNotEmpty()) {
            if (BuildConfig.DEBUG) Purchases.logLevel = LogLevel.DEBUG
            Purchases.configure(PurchasesConfiguration.Builder(this, BuildConfig.REVENUECAT_API_KEY).build())
        }

        startKoin {
            androidContext(this@TipTracker)
            modules(appModule)
        }

        // Google's terms allow keeping place coordinates 30 days; clear older ones even if the
        // map isn't opened
        appScope.launch {
            try {
                GlobalContext.get().get<LogRepository>().clearExpiredCoordinates()
            } catch (e: Exception) {
                android.util.Log.e("TipTracker", "Couldn't clear expired coordinates", e)
            }
        }

        // Starts the trial count from existing linked logs, once. Google features stay locked
        // until this has run (see GoogleAccessRepository).
        appScope.launch {
            try {
                GlobalContext.get().get<TrialRepository>().seedIfNeeded()
            } catch (e: Exception) {
                android.util.Log.e("TipTracker", "Couldn't seed the trial count", e)
            }
        }

        // Once per ELO_REPLAY_VERSION, rebuilds every log's Elo from all ratings and matchups, so
        // Elo saved by an older version lines up with how it's worked out now. Otherwise only seeds
        // logs saved before Elo existed (nothing after the first time).
        appScope.launch {
            try {
                val settings = GlobalContext.get().get<SettingsRepository>()
                val eloRepository = GlobalContext.get().get<EloRepository>()
                if (settings.eloReplayVersion() < ELO_REPLAY_VERSION) {
                    eloRepository.replayAll()
                    settings.saveEloReplayVersion(ELO_REPLAY_VERSION)
                } else {
                    eloRepository.seedUnseededLogs()
                }
            } catch (e: Exception) {
                android.util.Log.e("TipTracker", "Couldn't seed Elo", e)
            }
        }
    }

    private companion object {
        // Raise to replay every log's Elo once more on update, e.g. after changing how seeds or
        // matchups are worked out. 1: seeds from all ratings (they had depended on save order).
        const val ELO_REPLAY_VERSION = 1
    }
}