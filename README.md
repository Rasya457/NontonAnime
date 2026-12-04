# Anime Starter — ala Anibeam (AniList + HiAnime + Sub Indo Auto-Translate)

Buat Rasya — SMK RPL, Kotlin Jetpack Compose. Starter, bukan app jadi.
No manga di v1. No auth, no pembayaran.

## Modelnya (sudah ditelusuri 2026-12-04)

Anibeam itu bukan satu sumber:

| Bagian | Sumber | Bukti |
|---|---|---|
| Metadata (judul, cover, skor) | AniList GraphQL | Cover `s4.anilist.co`, skor 8.5 = averageScore 85/10, SPRING 2013, WIT STUDIO |
| Streaming | HiAnime / AniWatch | AoT ep1 25:56, Intro 02:18–03:35, Outro 24:12–25:42, Server 1/2/3, SUB/DUB, 1080p — sama persis dengan `hianimex.com.in/watch/attack-on-titan-bgaoa-173?ep=1259` |
| Subtitle Indo | **Auto-Translate** dari Inggris | Player Anibeam tulisannya "Bahasa Indonesia (Auto-Translate)" — bukan fansub |
| Fallback | Sokuja (sub Indo fansub, 1080p) | Dipakai kalau HiAnime gagal. Player via WebView di v1 |

**Bukan Samehadaku.** Samehadaku hardsub Indo, maks 720p, durasi 24 menit, tanpa dub / skip intro. Otakudesu sama modelnya, plus kena Cloudflare 403 di curl biasa.

## Struktur

```
anime-starter/
├── README.md                  <- file ini
├── backend/                   <- Node 20, Express, deploy Vercel gratis
│   ├── package.json
│   ├── vercel.json
│   ├── .env.example
│   ├── server.js              <- lokal saja (npm run dev)
│   ├── api/index.js           <- entry Vercel + semua route
│   └── src/
│       ├── anilist.js         <- POST graphql.anilist.co
│       ├── hianime.js         <- search / episodes / servers / sources
│       ├── translate.js       <- VTT Inggris -> Indo (Google Translate gtx)
│       ├── sokuja.js          <- fallback, WebView URL
│       ├── proxy.js           <- proxy gambar saja (bukan video!)
│       └── cache.js           <- cache in-memory 10-30 menit
└── kotlin/                    <- app Android, package com.rasya.animeapp
    ├── settings.gradle.kts, build.gradle.kts
    ├── app/build.gradle.kts   <- ISI BACKEND_URL di sini setelah deploy
    ├── app/src/main/AndroidManifest.xml
    └── app/src/main/java/com/rasya/animeapp/
        ├── MainActivity.kt, AnimeApp.kt, di/AppModule.kt
        ├── data/remote/ApiService.kt, data/remote/Models.kt
        ├── data/repository/AnimeRepository.kt
        ├── data/local/AppDatabase.kt
        ├── domain/model/Models.kt, domain/usecase/*.kt
        ├── ui/home, ui/search, ui/detail, ui/player, ui/library
        └── player/PlayerManager.kt   <- ExoPlayer HLS + header Referer
```

## Endpoint backend (kontrak, jangan diubah sepihak)

```
GET /api/health
GET /api/anilist/search?q=attack%20on%20titan
GET /api/anilist/anime/16498
GET /api/anilist/trending
GET /api/hianime/search?q=attack%20on%20titan
GET /api/resolve?anilistId=16498
  -> { anilistId: 16498, slug: "attack-on-titan-173", title: "Attack on Titan", confidence: 1, method: "override" }
GET /api/hianime/anime/by-anilist/16498/episodes
  -> resolve dulu pakai AniList ID, baru ambil episode (jalur utama Kotlin sekarang)
GET /api/hianime/anime/attack-on-titan-173/episodes
GET /api/hianime/episode/servers?animeEpisodeId=1259
GET /api/hianime/episode/sources?animeEpisodeId=1259&server=hd-1&category=sub
GET /api/subtitle/translate?url=<vtt Inggris>&lang=id   -> text/vtt
GET /api/sokuja/search?q=psyren
GET /api/sokuja/anime/psyren
GET /api/proxy?url=<gambar>
```

## Deploy backend ke Vercel (gratis, 5 menit)

```bash
cd backend
npm install
npm run dev          # tes lokal dulu: http://localhost:3001/api/health
# lalu:
npx vercel           # atau: vercel deploy (install Vercel CLI sekali)
# Di Vercel Dashboard > Settings > Environment Variables, isi:
# HIANIME_BASES=https://hianime.to,https://hianimex.com.in
# SOKUJA_BASES=https://sokuja.net,https://sokuja.id,https://x6.sokuja.uk
```

Vercel Hobby gratis: 100 GB transfer/bulan, 1 juta invocation — **aman buat 10 user HANYA kalau Vercel cuma melayani JSON**. Video diputar app langsung dari CDN upstream (lihat PlayerManager.kt), bukan lewat Vercel. Kalau video di-proxy lewat Vercel, 10 user x 1 episode 1080p/hari bisa jebol 100 GB.

## Buka app di Android Studio (Windows)

1. Buka Android Studio > Open > pilih folder `kotlin/`.
2. Tunggu Gradle sync. Kalau ditanya Gradle wrapper, biarkan Studio yang generate (file `gradlew` tidak disertakan di starter ini).
3. Isi `BACKEND_URL` di `kotlin/app/build.gradle.kts` dengan URL Vercel kamu, diakhiri slash. Contoh: `"https://anime-starter-xxxx.vercel.app/"`
4. Run di emulator / HP. Tes pertama: cari "attack on titan", buka Attack on Titan (AniList ID 16498), episode 1.

Detail langkah Kotlin ada di `kotlin/README-KOTLIN.md`.

## Hasil tes LIVE dari Vercel (2026-12-04, https://nontonanime-eta.vercel.app/)

Backend sudah deploy dan rantai penuh terverifikasi dari URL Vercel — bukan cuma dari VM:

- `GET /api/health`: 200, `hianimeBases` = hianimex.com.in, hianimes.se, hianime.to.
- `GET /api/anilist/search?q=attack on titan`: 200 — AniList **tidak** diblokir dari IP Vercel.
- `GET /api/hianime/anime/by-anilist/16498/episodes`: 200 — Attack on Titan, **25 episode**, ep 1 id `1259` "To You Two Thousand Years Later".
- `GET /api/hianime/anime/by-anilist/21/episodes`: 200 — One Piece, **1180 episode**, ep 264 id `1559` "Landing Operations Start! Charge in, Straw Hats!".
- `GET /api/hianime/episode/servers?animeEpisodeId=1259`: 200 — HD-1/2/3, sub + dub.
- `GET /api/hianime/episode/sources?...`: 200 — tapi `isEncrypted: true`, `embedUrl` megaplay.buzz, **tanpa .m3u8 langsung**. Player pakai fallback WebView (sudah ada di PlayerScreen), atau Sokuja untuk sub Indo asli.

Bug yang diperbaiki setelah deploy (lihat git log): TDZ `base` di hianime.js; HiAnime asli mati Maret 2026 jadi base diganti clone; base-pinning (ID per-base clone); parser episode/server (data-id di elemen itu sendiri); search kosong dilempar sebagai error; override mapping terverifikasi 16498 + 21. Catatan: `/api/hianime/search` dari Vercel kadang kena halaman verifikasi Cloudflare (intermiten) — anime yang sudah di-override tidak kena masalah ini.

## Hasil tes (dilakukan di VM ini, 2026-12-04 — baca bagian ini)

> Lihat juga log lengkap di bawah. Intinya: kode backend lolos `node --check` semua file, server lokal jalan, `/api/health` OK. AniList dari VM ini **diblokir Cloudflare** (sudah diketahui sejak 2026-11-21), jadi `/api/anilist/search` dari VM ini mengembalikan 502 dengan pesan asli — itu bukan bug starter, itu blokir IP datacenter. Dari laptop / Vercel biasanya lolos. HiAnime juga belum terverifikasi live dari VM ini karena Cloudflare yang sama; kode `hianime.js` mencoba base berurutan dan mengembalikan error yang jelas + fallback Sokuja, bukan data palsu.

**Hasil tes nyata — 2026-12-04, VM ini (UTC 08:03–08:08, WIB 15:03–15:08):**

- `node --check` semua 8 file backend: **LULUS** (`server.js`, `api/index.js`, `src/cache.js`, `src/anilist.js`, `src/hianime.js`, `src/translate.js`, `src/sokuja.js`, `src/proxy.js`).
- `npm install`: **LULUS** (express 4.21.2, axios 1.7.9, cheerio 1.0.0 terpasang).
- `GET /api/health` lokal: **LULUS** — `{"ok":true,"service":"anime-starter-backend","hianimeBases":["https://hianime.to","https://hianimex.com.in"],"sokujaBases":["https://sokuja.net","https://sokuja.id","https://x6.sokuja.uk"],"time":"2026-12-04T08:03:56.614Z"}`.
- `GET /api/anilist/search?q=attack%20on%20titan`: **GAGAL upstream, bukan bug kode** — HTTP 502 `{"error":"Request failed with status code 403"}`. Curl langsung ke `graphql.anilist.co` dari VM ini juga 403. Ini blokir Cloudflare terhadap IP datacenter (sudah diketahui sejak 2026-11-21). Dari laptop / Vercel biasanya lolos — Rasya harus tes ulang dari sana.
- `GET /api/hianime/search?q=attack%20on%20titan`: **GAGAL upstream, bukan bug kode** — HTTP 502 setelah 24 detik: `{"error":"Semua base HiAnime gagal (https://hianime.to, https://hianimex.com.in). Terakhir: Timeout 12 detik ke https://hianimex.com.in","triedBases":[...]}`. Curl langsung ke `hianime.to` dari VM ini juga tidak nyambung (000). **Perbaikan yang dilakukan saat tes:** percobaan pertama menggantung 80 detik karena timeout axios tidak menghentikan DNS/koneksi yang menggantung — ditambah hard timeout 12 detik/base via `Promise.race` di `src/hianime.js` (dan pola sama di `src/sokuja.js`). Setelah itu endpoint mengembalikan 502 yang jelas dalam 24 detik, dan `/api/health` tetap responsif.
- `GET /api/sokuja/search?q=psyren`: **LULUS (parsial)** — HTTP 200 dalam ~1 detik, mengembalikan daftar episode nyata, contoh: `{"title":"Hyouken no Majutsushi ga Sekai wo S… Ep 9","url":"https://sokuja.net/hyouken-no-majutsushi-ga-sekai-wo-suberu-ii-episode-9-subtitle-indonesia/"}`. **Catatan:** hasil yang kembali tampaknya daftar episode terbaru, bukan khusus "psyren" — query `?s=` Sokuja tampaknya tidak memfilter seketat yang diharapkan. Parsing link berfungsi, filter pencarian Sokuja perlu diperbaiki di iterasi berikut.
- `POST /api/subtitle/translate` (VTT "Hello, good morning."): **GAGAL upstream** — HTTP 502 `{"error":"Request failed with status code 429"}`. Endpoint Google Translate tidak resmi (`client=gtx`) me-rate-limit IP VM ini. App harus fallback ke subtitle Inggris kalau ini terjadi (sudah ditulis di `PlayerManager.kt` / `PlayerScreen.kt`).
- **Kesimpulan tes:** server + routing + Sokuja parsing terbukti jalan. AniList, HiAnime, dan Google Translate gtx semuanya dibatasi dari IP VM ini — tiga-tiganya harus dites ulang dari laptop Rasya / setelah deploy Vercel, karena dari jaringan itu hasilnya bisa beda. **Tidak ada klaim sukses palsu di sini.**
- **Perbaikan bug #9 (2026-12-04, dites):** mapping AniList ID -> HiAnime slug di `backend/src/mapping.js` — 3 lapis: (1) override manual kurasi (`16498 -> attack-on-titan-173`, terverifikasi), (2) auto-match dari semua varian judul AniList (english/romaji/native) dengan skor token, ambang 0.6, kalau tidak lolos 404 + kandidat (bukan `firstOrNull`), (3) cache 24 jam. Endpoint baru `/api/resolve` + `/api/hianime/anime/by-anilist/:id/episodes`. Kotlin `StreamingViewModel.selectAnime` sekarang pakai `getEpisodesByAnilist(anime.id)`. Tes 2026-12-04: `node --check` lulus, skor judul persis 1.0 / salah 0 / season 0.75, `/api/resolve?anilistId=16498` HTTP 200 tanpa panggil upstream, `/api/resolve` tanpa id 400. `/api/hianime/anime/by-anilist/16498/episodes` mapping-nya lolos tapi HiAnime upstream 502 dari VM ini (Cloudflare, sudah diketahui) — harus dites ulang dari laptop/Vercel. Tambah mapping baru tinggal edit `OVERRIDES` di `src/mapping.js`.
- Kotlin: dicek konsistensi package/import/API via grep (bukan compile penuh — Android SDK tidak ada di VM ini). Semua 16 file `.kt` package-nya cocok dengan folder, semua class yang dirujuk ada, kurung kurawal seimbang di semua file, API Media3 (`ExoPlayer`, `HlsMediaSource`, `SubtitleConfiguration`, `PlayerView`) konsisten dengan Media3 1.4.1.

## Batasan jujur

- HiAnime bisa diblokir Cloudflare dari IP Vercel / datacenter tertentu. Kalau `/api/hianime/*` 502, coba ganti `HIANIME_BASES`, atau pakai fallback Sokuja.
- Kunci dekripsi HiAnime berubah-ubah. Kalau `sources` kosong tapi `embedUrl` ada (`isEncrypted: true`), app jatuh ke WebView — itu disengaja, bukan bug.
- Subtitle Indo = auto-translate mesin, kadang kaku. Itu sama seperti Anibeam.
- Demo publik orang lain sudah mati (dicek 2026-12-04): `api-aniwatch.onrender.com` = "Service Suspended", `api-anime-rouge.vercel.app` = kosong, `api.consumet.org` = 451. Jangan pakai itu, deploy sendiri.
- **Prototipe belajar saja, bukan untuk Play Store / publikasi.** Kontennya tidak berlisensi. Jangan pasang iklan / monetisasi di atasnya.
- Maintenance wajib: domain HiAnime/Sokuja ganti, selector HTML berubah, kunci dekripsi berubah. Taruh base URL di env backend, jangan di app, supaya ganti domain tidak perlu update APK.
