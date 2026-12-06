package com.chalaktyper

import android.app.Application
import com.chalaktyper.ai.GeminiService
import com.chalaktyper.clipboard.ClipboardHistoryManager
import com.chalaktyper.data.SettingsRepository
import com.chalaktyper.dictionary.WordRepository

class AppContainer(application: Application) {
    val settingsRepository: SettingsRepository = SettingsRepository(application.applicationContext)
    val geminiService: GeminiService = GeminiService()
    val wordRepository: WordRepository = WordRepository(application.applicationContext)
    val clipboardHistoryManager: ClipboardHistoryManager = ClipboardHistoryManager(application.applicationContext)
}

class ChalakApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
