package com.drcmind.cleaapp

import android.app.Application
import com.drcmind.cleaapp.di.appModule
import com.drcmind.cleaapp.di.networkModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin

class CleaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // SQLCipher n'expose pas de chargement implicite : sans cet appel, la
        // base Room chiffrée (#3) ne peut pas s'ouvrir.
        System.loadLibrary("sqlcipher")
        startKoin {
            androidLogger()
            androidContext(this@CleaApp)
            modules(
                networkModule,
                appModule
            )
        }
    }
}
