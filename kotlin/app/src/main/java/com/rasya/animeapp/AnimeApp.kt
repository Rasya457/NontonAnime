package com.rasya.animeapp

import android.app.Application
import com.rasya.animeapp.data.local.AppDatabase
import com.rasya.animeapp.data.remote.ApiService
import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.player.PlayerManager

/**
 * DI manual (tanpa Hilt) — cukup untuk starter, satu tempat untuk semua
 * dependensi. Kalau nanti butuh Hilt, ganti kelas ini, bukan pemanggilnya.
 */
class AnimeApp : Application() {
    lateinit var repository: AnimeRepository
        private set
    lateinit var playerManager: PlayerManager
        private set

    override fun onCreate() {
        super.onCreate()
        val api = ApiService.create()
        val db = AppDatabase.create(this)
        repository = AnimeRepository(api, db.historyDao())
        playerManager = PlayerManager(this)
    }
}
