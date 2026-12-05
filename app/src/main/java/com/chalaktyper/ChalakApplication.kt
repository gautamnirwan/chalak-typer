package com.chalaktyper

import android.app.Application
import com.chalaktyper.ai.GeminiService
import com.chalaktyper.data.SettingsRepository

class AppContainer(application: Application) {
    val settingsRepository: SettingsRepository = SettingsRepository(application.applicationContext)
    val geminiService: GeminiService = GeminiService()
}

class ChalakApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
