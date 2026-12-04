package com.rasya.animeapp.domain.model

import com.google.gson.annotations.SerializedName

// Model domain — dipakai UI, bukan DTO mentah. AniList score sudah
// dibagi 10 di backend (85 -> 8.5), jadi di sini tinggal tampilkan.

data class Anime(
    val id: Int = 0,
    val title: Title = Title(),
    val cover: String? = null,
    val banner: String? = null,
    val score: Float? = null,
    val format: String? = null,
    val status: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val episodes: Int? = null,
    val duration: Int? = null,
    val genres: List<String> = emptyList(),
    val description: String? = null,
    val studios: List<String> = emptyList(),
    val recommendations: List<Anime> = emptyList(),
) {
    // Judul tampil: English kalau ada, kalau tidak Romaji.
    val displayTitle: String
        get() = title.english ?: title.romaji ?: title.native ?: "Tanpa judul"
}

data class Title(
    val romaji: String? = null,
    val english: String? = null,
    val native: String? = null,
)

data class Episode(
    val episode: Int = 0,
    @SerializedName("episodeId") val episodeId: String = "",
    val title: String? = null,
    // Sumber episode: "hianime" (default) atau "sokuja". Episode Sokuja
    // adalah pengisi episode yang hilang dari HiAnime (lihat backend
    // mapping.js fillMissingEpisodes) — diputar lewat WebView Sokuja,
    // bukan ExoPlayer; webviewUrl adalah URL halaman episode Sokuja.
    val source: String? = null,
    val webviewUrl: String? = null,
)

data class ServerOption(
    @SerializedName("serverId") val serverId: String = "",
    val server: String = "hd-1",
    val category: String = "sub", // sub | dub | raw
    val label: String? = null,
)

data class StreamSource(
    val base: String? = null,
    // Server yang akhirnya dipakai, mis. "hd-1 (sub)" — diisi use case /
    // ViewModel setelah failover, supaya UI cukup menampilkan 1 server.
    val serverUsed: String? = null,
    @SerializedName("embedUrl") val embedUrl: String? = null,
    @SerializedName("isEncrypted") val isEncrypted: Boolean = false,
    val sources: List<VideoSource> = emptyList(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val intro: TimeRange? = null,
    val outro: TimeRange? = null,
    val headers: Map<String, String> = emptyMap(),
) {
    // .m3u8 terbaik: yang isM3U8, kalau tidak ada ambil yang pertama.
    val bestUrl: String?
        get() = sources.firstOrNull { it.isM3U8 }?.url ?: sources.firstOrNull()?.url
    val englishSubtitleUrl: String?
        get() = subtitles.firstOrNull { it.lang?.contains("English", ignoreCase = true) == true }?.url
            ?: subtitles.firstOrNull()?.url
}

data class VideoSource(
    val url: String = "",
    val quality: String = "auto",
    @SerializedName("isM3U8") val isM3U8: Boolean = false,
)

data class SubtitleTrack(
    val lang: String? = null,
    val url: String? = null,
    val kind: String? = null,
)

data class TimeRange(
    val start: Long = 0, // detik
    val end: Long = 0,
)

data class SokujaEpisode(
    val title: String = "",
    val url: String? = null,
    @SerializedName("webviewUrl") val webviewUrl: String? = null,
)

// Hasil /api/resolve — mapping AniList ID -> HiAnime slug (bug #9).
data class ResolveResult(
    @SerializedName("anilistId") val anilistId: Int = 0,
    val slug: String = "",
    val title: String? = null,
    // Base HiAnime tempat slug ini ditemukan — ID anime/episode itu
    // per-base, jadi episode/server/sources harus pakai base yang sama.
    val base: String? = null,
    val confidence: Float = 0f,
    val method: String? = null, // "override" | "auto-match"
)

data class EpisodesByAnilist(
    @SerializedName("anilistId") val anilistId: Int = 0,
    val slug: String = "",
    val title: String? = null,
    val base: String? = null,
    val confidence: Float = 0f,
    val method: String? = null,
    val episodes: List<Episode> = emptyList(),
)
