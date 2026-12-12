package com.kulykp47.m3eplayer

import android.app.Application
import com.kulykp47.m3eplayer.data.db.AppDatabase
import com.kulykp47.m3eplayer.data.local.LocalMusicScanner
import com.kulykp47.m3eplayer.data.prefs.SettingsRepository
import com.kulykp47.m3eplayer.data.remote.MetadataApiClient
import com.kulykp47.m3eplayer.data.repository.MusicRepository
import com.kulykp47.m3eplayer.player.PlayerController
import com.kulykp47.m3eplayer.ui.theme.ColorSchemeGenerator

class M3EPlayerApp : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var musicRepository: MusicRepository
        private set
    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        settingsRepository = SettingsRepository(this)
        val scanner = LocalMusicScanner(this)
        val apiClient = MetadataApiClient()
        musicRepository = MusicRepository(
            context = this,
            database = database,
            scanner = scanner,
            apiClient = apiClient,
            extractSeedColor = ColorSchemeGenerator::extractSeedColorFromFile
        )
        playerController = PlayerController(this)
    }
}
