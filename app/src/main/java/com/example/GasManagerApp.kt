package com.example

import android.app.Application
import android.content.Context
import com.example.core.AppNotificationHelper
import com.example.core.NetworkMonitor
import com.example.data.AppDatabase
import com.example.data.GasRepository

class GasManagerApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val networkMonitor: NetworkMonitor by lazy {
        NetworkMonitor(this) {
            repository.rtdb.refreshOnline()
        }
    }
    val repository: GasRepository by lazy {
        GasRepository(
            database,
            getSharedPreferences("gas_manager_prefs", Context.MODE_PRIVATE),
        ).also { repo ->
            repo.rtdb.attachNetworkMonitor(networkMonitor)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AppNotificationHelper.ensureChannel(this)
        networkMonitor.start()
        // Immediately begin background auto-sync from Firebase RTDB ("Gas Manager BD")
        repository.rtdb.refreshOnline()
    }
}
