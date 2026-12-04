package com.rasya.animeapp.data.repository

import com.rasya.animeapp.data.local.HistoryDao
import com.rasya.animeapp.data.local.WatchHistory
import com.rasya.animeapp.data.remote.ApiService
import com.rasya.animeapp.domain.model.Anime
import com.rasya.animeapp.domain.model.Episode
import com.rasya.animeapp.domain.model.ServerOption
import com.rasya.animeapp.domain.model.StreamSource
import kotlinx.coroutines.flow.Flow

/**
 * Repository — satu pintu untuk UI. Menggabungkan:
 * - AniList untuk metadata (stabil, resmi),
 * - HiAnime untuk episode + streaming (utama),
 * - Sokuja untuk fallback (WebView, kalau HiAnime gagal).
 *
 * Hasil dibungkus Result<T> supaya UI bisa bedakan loading / sukses /
 * error dengan pesan yang jujur (bukan data palsu).
 */
class AnimeRepository(
    private val api: ApiService,
    private val historyDao: HistoryDao,
) {
    fun observeHistory(): Flow<List<WatchHistory>> = historyDao.observeAll()

    suspend fun saveHistory(item: WatchHistory) = historyDao.upsert(item)

    suspend fun getTrending(): Result<List<Anime>> = runCatching { api.getTrending() }

    suspend fun searchAnilist(q: String): Result<List<Anime>> =
        runCatching { api.searchAnilist(q) }

    suspend fun getAnimeDetail(id: Int): Result<Anime> =
        runCatching { api.getAnilistAnime(id) }

    suspend fun searchHianime(q: String) = runCatching { api.searchHianime(q) }

    /**
     * Nama provider-agnostik (perbaikan bug #9, 2026-12-04).
     * Layar StreamingDataScreen memanggil ini supaya tidak terikat ke
     * HiAnime — provider bisa diganti tanpa ubah UI.
     * Saat ini mendelegasikan ke HiAnime. Pemetaan yang aman adalah
     * berdasarkan AniList ID di sisi backend (bukan firstOrNull dari
     * hasil search judul) — itu perbaikan backend berikutnya, bukan
     * di file ini.
     */
    suspend fun searchProvider(q: String) = searchHianime(q)

    // Perbaikan bug #9: ambil episode lewat AniList ID, bukan judul.
    // Backend yang memetakan ID -> slug (override manual / auto-match
    // dengan skor). Kalau backend 404, tampilkan error — jangan tebak.
    suspend fun resolveByAnilistId(anilistId: Int) =
        runCatching { api.resolveByAnilist(anilistId) }

    suspend fun getEpisodesByAnilist(anilistId: Int) =
        runCatching { api.getEpisodesByAnilist(anilistId) }

    suspend fun getEpisodes(slug: String, base: String? = null): Result<List<Episode>> =
        runCatching { api.getEpisodes(slug, base) }

    suspend fun getServers(episodeId: String, base: String? = null): Result<List<ServerOption>> =
        runCatching { api.getServers(episodeId, base) }

    suspend fun getSources(
        episodeId: String,
        server: String = "hd-1",
        category: String = "sub",
        base: String? = null,
    ): Result<StreamSource> = runCatching {
        api.getSources(episodeId, server, category, base = base)
    }

    /**
     * Fallback Sokuja: kembalikan URL WebView episode. Dipakai PlayerScreen
     * hanya kalau getSources gagal / isEncrypted tanpa .m3u8.
     */
    suspend fun getSokujaFallback(slug: String) = runCatching { api.getSokujaAnime(slug) }
}
