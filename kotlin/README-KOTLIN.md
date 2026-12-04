# App Android — README-KOTLIN

Package: `com.rasya.animeapp` (menggantikan starter Wibuku 2026-11-21 yang
masih WebView saja — starter ini pakai Retrofit + Media3 ExoPlayer + HLS).

## Yang harus kamu lakukan dulu

1. **Deploy backend** (lihat `../README.md`). Catat URL Vercel-nya, contoh:
   `https://anime-starter-xxxx.vercel.app/`
2. **Isi BACKEND_URL** di `app/build.gradle.kts`, di `defaultConfig`:
   ```kotlin
   buildConfigField("String", "BACKEND_URL", "\"https://anime-starter-xxxx.vercel.app/\"")
   ```
   Harus diakhiri slash. Jangan isi URL demo orang lain — semuanya sudah
   mati (dicek 2026-12-04).
3. **Buka di Android Studio** (Windows, laptop kamu):
   File > Open > pilih folder `kotlin/` > tunggu Gradle sync.
   `gradlew` tidak disertakan — biarkan Android Studio yang generate
   wrapper saat pertama sync, atau jalankan `gradle wrapper` kalau Gradle
   sudah terpasang.
4. **Build & run** di emulator / HP (minSdk 24, targetSdk 34).

## Tes pertama (5 menit)

1. Buka app > Home harus menampilkan Trending dari AniList.
   Kalau kosong + ada pesan error, cek BACKEND_URL dan cek backend di
   browser: `https://<vercel-kamu>/api/health` harus `{"ok":true,...}`.
2. Cari "attack on titan" > buka Attack on Titan (AniList ID 16498).
3. Pilih Episode 1 ("To You Two Thousand Years Later").
   Yang diharapkan: server hd-1 sub, .m3u8 1080p, subtitle Indo
   (auto-translate) atau Inggris, tombol "Lewati Intro" di 02:18–03:35.
4. Kalau HiAnime 502 / terenkripsi: app menampilkan WebView embed atau
   pesan fallback Sokuja. Itu perilaku yang disengaja — lihat
   `ui/player/PlayerScreen.kt` (mode 1 ExoPlayer, mode 2 WebView,
   mode 3 Sokuja).

## File penting

| File | Isi |
|---|---|
| `data/remote/ApiService.kt` | Kontrak Retrofit — harus sama dengan `backend/api/index.js` |
| `data/repository/AnimeRepository.kt` | Gabung AniList + HiAnime + fallback Sokuja |
| `player/PlayerManager.kt` | ExoPlayer HLS, header Referer + User-Agent, subtitle .vtt |
| `ui/player/PlayerScreen.kt` | Picker server/subtitle, Skip Intro/Outro, WebView fallback |
| `ui/detail/DetailScreen.kt` | Detail AniList + cari slug HiAnime dari judul |
| `data/local/AppDatabase.kt` | Room: riwayat tonton (dipakai Library nanti) |

## Versi library (sudah rilis, saling cocok)

AGP 8.5.2, Kotlin 2.0.20, Compose BOM 2024.09.00, Retrofit 2.11.0,
OkHttp 4.12.0, Media3 1.4.1, Room 2.6.1, Coil 2.7.0,
Navigation Compose 2.7.7, KSP 2.0.20-1.0.25.

## Yang belum ada di v1 (sengaja)

- Manga (MangaIndo) — skip, fokus anime dulu.
- Library screen penuh — baru placeholder, sambungkan ke
  `AnimeRepository.observeHistory()`.
- Login / akun, download offline, Chromecast.
- Full Gradle build di VM ini tidak dilakukan — Android SDK tidak ada
  di sini. Build pertama di laptop kamu adalah tes sebenarnya.
  Kalau ada error compile, kirim pesan error persisnya (bukan
  screenshot setengah), nanti diperbaiki file yang bersangkutan.
