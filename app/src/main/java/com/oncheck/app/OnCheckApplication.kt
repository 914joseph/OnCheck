package com.oncheck.app

import android.app.Application
import android.os.Build
import com.google.firebase.FirebaseApp
import com.oncheck.app.data.notification.NotificationChannels
import com.oncheck.app.data.sync.SyncStartup
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent

@HiltAndroidApp
class OnCheckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Canais existem antes de qualquer notificação. A permissão só é pedida na tela de lembretes.
        NotificationChannels.ensure(this)
        FirebaseApp.initializeApp(this)
        AppCheckInitializer.install()
        // O Robolectric inicializa o WorkManager nos testes; agendar aqui disputa com esse init.
        if (Build.FINGERPRINT == "robolectric") return
        EntryPointAccessors
            .fromApplication(this, SyncStartupEntryPoint::class.java)
            .startup()
            .start()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SyncStartupEntryPoint {
        fun startup(): SyncStartup
    }
}
