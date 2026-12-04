package com.rasya.animeapp.di

// DI manual — sengaja tanpa Hilt di v1.
// Semua dependensi dibuat di AnimeApp (Application) dan diteruskan ke
// screen lewat MainActivity. Kalau nanti mau Hilt, ganti file ini +
// AnimeApp, jangan ubah screen-nya.
object AppModule {
    const val NOTE = "Lihat AnimeApp.kt — repository & playerManager dibuat di sana."
}
