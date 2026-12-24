package com.drcmind.cleaapp.di

import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.datastore.HomeCacheDataStore
import com.drcmind.cleaapp.data.local.network.AndroidConnectivityProvider
import com.drcmind.cleaapp.data.local.room.CleaDatabase
import com.drcmind.cleaapp.data.local.room.EncryptedDatabaseFactory
import com.drcmind.cleaapp.data.local.security.DatabaseKeyProvider
import com.drcmind.cleaapp.data.local.session.SessionPurger
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.api.HomeApiService
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.data.remote.auth.AuthDataStoreTokenProvider
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.data.remote.auth.TokenProvider
import com.drcmind.cleaapp.data.repository.AuthRepositoryImpl
import com.drcmind.cleaapp.data.repository.HomeCache
import com.drcmind.cleaapp.data.repository.HomeRepositoryImpl
import com.drcmind.cleaapp.data.repository.MenstrualRepositoryImpl
import com.drcmind.cleaapp.data.repository.RemoteSessionValidator
import com.drcmind.cleaapp.data.sync.ApiSyncRemote
import com.drcmind.cleaapp.data.sync.LocalSyncStatusProvider
import com.drcmind.cleaapp.data.sync.RoomOutboxStore
import com.drcmind.cleaapp.data.sync.WorkManagerSyncScheduler
import com.drcmind.cleaapp.domain.repository.AuthRepository
import com.drcmind.cleaapp.domain.repository.ConnectivityProvider
import com.drcmind.cleaapp.domain.repository.HomeRepository
import com.drcmind.cleaapp.domain.repository.LocalSessionPurger
import com.drcmind.cleaapp.domain.repository.MenstrualRepository
import com.drcmind.cleaapp.domain.repository.SessionIdentityWriter
import com.drcmind.cleaapp.domain.repository.SessionStateProvider
import com.drcmind.cleaapp.domain.repository.SessionValidator
import com.drcmind.cleaapp.domain.repository.SyncScheduler
import com.drcmind.cleaapp.domain.repository.SyncStatusProvider
import com.drcmind.cleaapp.domain.sync.SyncEngine
import com.drcmind.cleaapp.ui.auth.login.LoginViewModel
import com.drcmind.cleaapp.ui.auth.login.SignInViewModel
import com.drcmind.cleaapp.ui.auth.splash.SplashViewModel
import com.drcmind.cleaapp.ui.home.HomeViewModel
import com.drcmind.cleaapp.ui.menstrual.MenstrualViewModel
import com.drcmind.cleaapp.ui.profile.ProfileViewModel
import com.drcmind.cleaapp.ui.session.StartupSessionStatus
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule = module {
    // Data Layer - Local
    single { AuthDataStore(androidContext()) }
    single { DatabaseKeyProvider(androidContext()) }
    single { EncryptedDatabaseFactory(androidContext(), get()).create() }
    single { get<CleaDatabase>().menstrualDao }

    // Session & authentification réseau
    single<TokenProvider> { AuthDataStoreTokenProvider(get()) }
    single { SessionPurger(get(), get(), get(), get()) }
    single { AuthSessionManager(get(), get()) }
    single<LocalSessionPurger> { get<SessionPurger>() }

    // Validation du jeton au démarrage (#13)
    single<SessionStateProvider> { get<AuthDataStore>() }
    single<SessionIdentityWriter> { get<AuthDataStore>() }
    single<SessionValidator> { RemoteSessionValidator(get(), get(), get()) }
    single { StartupSessionStatus() }

    // Data Layer - Remote
    single { AuthApi(get()) }
    single { MenstrualApiService(get()) }
    single { HomeApiService(get()) }
    single<HomeCache> { HomeCacheDataStore(androidContext()) }

    // Synchronisation hors ligne (#6)
    single<ConnectivityProvider> { AndroidConnectivityProvider(androidContext()) }
    single<SyncScheduler> { WorkManagerSyncScheduler(androidContext()) }
    single { RoomOutboxStore(get()) }
    single { ApiSyncRemote(get(), get()) }
    single { SyncEngine(get(), get()) }
    single<SyncStatusProvider> { LocalSyncStatusProvider(get(), get(), get()) }

    // Repositories
    single<AuthRepository> { AuthRepositoryImpl(get(), get(), get(), get()) }
    single<MenstrualRepository> { MenstrualRepositoryImpl(get(), get(), get()) }
    single<HomeRepository> { HomeRepositoryImpl(get(), get()) }

    // UI Layer - ViewModels
    viewModelOf(::SplashViewModel)
    viewModelOf(::LoginViewModel)
    viewModelOf(::SignInViewModel)
    viewModelOf(::ProfileViewModel)
    viewModelOf(::MenstrualViewModel)
    viewModelOf(::HomeViewModel)
}
