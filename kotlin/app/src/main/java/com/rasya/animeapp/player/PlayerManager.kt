package com.rasya.animeapp.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import com.rasya.animeapp.BuildConfig
import com.rasya.animeapp.domain.model.StreamSource

/**
 * PlayerManager — Media3 ExoPlayer untuk HLS.
 *
 * PENTING (pola Anibeam):
 * - Video TIDAK lewat backend Vercel. ExoPlayer memutar .m3u8 langsung
 *   dari CDN upstream, dengan header Referer + User-Agent dari backend.
 *   Kalau header ini tidak dikirim, CDN menolak (403).
 * - Subtitle: .vtt Inggris dari HiAnime, atau .vtt Indo dari backend
 *   /api/subtitle/translate?url=<vtt Inggris>&lang=id (auto-translate).
 * - Kalau sumber terenkripsi (isEncrypted=true, tidak ada .m3u8),
 *   PlayerScreen harus jatuh ke WebView dengan embedUrl — jangan paksa
 *   ExoPlayer memutar URL embed.
 */
class PlayerManager(context: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()

    fun playHls(source: StreamSource, subtitleUrl: String? = null, subtitleLang: String = "id") {
        val videoUrl = source.bestUrl ?: return
        val referer = source.headers["Referer"] ?: ""
        val userAgent = source.headers["User-Agent"] ?: "Mozilla/5.0"

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(mapOf("Referer" to referer))

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(videoUrl)
            .setMimeType(MimeTypes.APPLICATION_M3U8)

        // Subtitle opsional — MediaItem.SubtitleConfiguration (Media3 1.4.x).
        if (subtitleUrl != null) {
            val subtitle = MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(subtitleUrl))
                .setMimeType(MimeTypes.TEXT_VTT)
                .setLanguage(subtitleLang)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subtitle))
        }

        val mediaSource: MediaSource = HlsMediaSource.Factory(httpFactory)
            .createMediaSource(mediaItemBuilder.build())
        player.setMediaSource(mediaSource)
        player.prepare()
        player.play()
    }

    /** URL subtitle Indo (auto-translate) untuk satu episode. */
    fun indonesianSubtitleUrl(englishSubtitleUrl: String): String {
        val base = BuildConfig.BACKEND_URL.trimEnd('/')
        val encoded = java.net.URLEncoder.encode(englishSubtitleUrl, "UTF-8")
        return "$base/api/subtitle/translate?url=$encoded&lang=id"
    }

    fun release() {
        player.release()
    }
}
