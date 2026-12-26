package com.example

import android.app.Application
import com.example.data.PreferencesRepository
import com.example.data.SnopxDatabase
import com.example.data.SnopxRepository
import com.example.network.SnopxLanEngine

class SnopxApplication : Application() {

    lateinit var database: SnopxDatabase
        private set

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var repository: SnopxRepository
        private set

    lateinit var lanEngine: SnopxLanEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = SnopxDatabase.getInstance(this)
        preferencesRepository = PreferencesRepository(this)
        repository = SnopxRepository(
            messageDao = database.messageDao(),
            peerDao = database.peerDao(),
            preferencesRepository = preferencesRepository
        )
        lanEngine = SnopxLanEngine(this)
    }
}
