package com.example

import android.app.Application
import android.content.Context
import com.example.data.AppDatabase
import com.example.data.GasRepository

class GasManagerApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: GasRepository by lazy {
        GasRepository(database, getSharedPreferences("gas_manager_prefs", Context.MODE_PRIVATE))
    }

    override fun onCreate() {
        super.onCreate()
        // Immediately begin background auto-sync from Firebase RTDB ("Gas Manager BD")
        repository.rtdb.refreshOnline()
    }
}
