package com.rasya.animeapp.ui.player

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.domain.model.StreamSource
import com.rasya.animeapp.domain.usecase.GetStreamUseCase
import com.rasya.animeapp.player.PlayerManager

/**
 * Player — tiga mode, urutannya jelas:
 * 1. ExoPlayer HLS (utama): .m3u8 dari HiAnime + header Referer.
 *    Subtitle: Indo (auto-translate via backend) kalau tersedia,
 *    kalau tidak Inggris asli. Tombol "Lewati Intro" muncul saat
 *    posisi di dalam intro/outro dari API.
 * 2. WebView fallback: kalau sumber terenkripsi (isEncrypted, tidak ada
 *    .m3u8) tapi ada embedUrl — buka embed di WebView.
 * 3. Sokuja fallback: kalau HiAnime gagal total, tampilkan tombol
 *    "Buka di Sokuja (WebView)" — URL dari /api/sokuja/anime/:slug.
 *    (Slug Sokuja tidak selalu sama dengan slug HiAnime; v1 memakai
 *    judul episode sebagai petunjuk, perbaiki di wiring DetailScreen
 *    kalau kamu menyimpan slug Sokuja terpisah.)
 */
@Composable
fun PlayerScreen(
    episodeId: String,
    episodeTitle: String,
    repository: AnimeRepository,
    playerManager: PlayerManager,
    onBack: () -> Unit,
) {
    var source by remember { mutableStateOf<StreamSource?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var subtitleLang by remember { mutableStateOf("id") } // id = auto-translate, en = asli
    var currentPositionMs by remember { mutableStateOf(0L) }

    val useCase = remember { GetStreamUseCase(repository) }

    LaunchedEffect(episodeId) {
        // 1 server di UI: GetStreamUseCase mencoba HD-1 sub -> HD-2 sub ->
        // HD-3 sub -> HD-1 dub diam-diam; yang dipakai ada di source.serverUsed.
        useCase(episodeId)
            .onSuccess { s ->
                source = s
                loading = false
                // Putar HLS kalau ada .m3u8; kalau tidak, UI di bawah pakai WebView.
                s.bestUrl?.let { url ->
                    val subUrl = if (subtitleLang == "id") {
                        s.englishSubtitleUrl?.let { playerManager.indonesianSubtitleUrl(it) }
                    } else {
                        s.englishSubtitleUrl
                    }
                    playerManager.playHls(s, subUrl, subtitleLang)
                }
            }
            .onFailure { error = it.message; loading = false }
    }

    // Poll posisi untuk tombol Lewati Intro (sederhana, 1 detik).
    LaunchedEffect(source) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            currentPositionMs = playerManager.player.currentPosition
        }
    }

    DisposableEffect(Unit) {
        onDispose { playerManager.player.stop() }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onBack) { Text("Kembali") }
        Text(episodeTitle)
        Spacer(Modifier.height(8.dp))

        when {
            loading -> CircularProgressIndicator()
            error != null -> {
                Text("Gagal memuat stream: $error")
                Text("Coba fallback: buka episode ini di Sokuja (WebView, sub Indo fansub).")
            }
            source?.bestUrl != null -> {
                // ExoPlayer view (Media3 1.4.x: androidx.media3.ui.PlayerView).
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = playerManager.player
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                )
                // Tombol Lewati Intro / Outro.
                val intro = source?.intro
                val outro = source?.outro
                val posSec = currentPositionMs / 1000
                if (intro != null && posSec in intro.start..intro.end) {
                    Button(onClick = { playerManager.player.seekTo(intro.end * 1000) }) {
                        Text("Lewati Intro")
                    }
                }
                if (outro != null && posSec in outro.start..outro.end) {
                    Button(onClick = { playerManager.player.seekTo(outro.end * 1000) }) {
                        Text("Lewati Outro")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    Button(onClick = { subtitleLang = "id" }) { Text("Sub Indo (auto)") }
                    Button(onClick = { subtitleLang = "en" }) { Text("Sub English") }
                }
                Text("Server: ${source?.serverUsed ?: "-"} — otomatis pindah kalau mati")
                Text("Kualitas: ${source?.sources?.joinToString { it.quality } ?: "-"}")
            }
            source?.embedUrl != null -> {
                // Mode WebView — sumber terenkripsi, tidak ada .m3u8.
                Text("Sumber ini terenkripsi, diputar lewat WebView (embed).")
                WebViewEmbed(source!!.embedUrl!!, source.headers)
            }
            else -> Text("Tidak ada stream yang bisa diputar untuk episode ini.")
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewEmbed(
    url: String,
    headers: Map<String, String> = emptyMap(),
    modifier: Modifier = Modifier.fillMaxWidth().height(240.dp),
) {
    AndroidView(factory = { ctx ->
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // PENTING (bug 2026-12-04, The Ramparts of Ice S2 ep 2): MegaPlay
            // mengecek Referer — tanpa Referer hianimex, embed-nya malah
            // menampilkan "We're Sorry! We can't find the file..." padahal
            // file-nya ada (dicek live: tanpa Referer -> halaman Error,
            // dengan Referer https://hianimex.com.in/ -> "File 180358").
            // loadUrl(url) polos TIDAK mengirim header apa pun, jadi kirim
            // Referer (+ User-Agent backend) secara eksplisit di sini.
            headers["User-Agent"]?.let { settings.userAgentString = it }
            webViewClient = WebViewClient()
            val extraHeaders = buildMap {
                headers["Referer"]?.let { put("Referer", it) }
            }
            if (extraHeaders.isEmpty()) loadUrl(url) else loadUrl(url, extraHeaders)
        }
    }, modifier = modifier)
}

/**
 * Episode pengisi dari Sokuja — episode yang tidak ada di HiAnime
 * (mis. The Ramparts of Ice S2 ep 1, 2026-12-04). Halaman episode
 * Sokuja dibuka langsung di WebView: sub Indo fansub asli, player
 * di-render JS di halaman itu. Tidak lewat backend (rute /api/sokuja
 * dari Vercel kena 403 Cloudflare) dan tidak lewat Player HiAnime.
 */
@Composable
fun SokujaPlayerScreen(
    url: String,
    episodeTitle: String,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onBack) { Text("Kembali") }
        Text(episodeTitle)
        Text("Sokuja — sub Indo fansub (WebView).")
        Spacer(Modifier.height(8.dp))
        WebViewEmbed(url = url, modifier = Modifier.fillMaxWidth().weight(1f))
    }
}
