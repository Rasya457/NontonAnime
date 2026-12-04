package com.rasya.animeapp.data.remote

import com.rasya.animeapp.BuildConfig
import com.rasya.animeapp.domain.model.Anime
import com.rasya.animeapp.domain.model.Episode
import com.rasya.animeapp.domain.model.EpisodesByAnilist
import com.rasya.animeapp.domain.model.ResolveResult
import com.rasya.animeapp.domain.model.ServerOption
import com.rasya.animeapp.domain.model.SokujaEpisode
import com.rasya.animeapp.domain.model.StreamSource
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/**
 * Kontrak backend — harus sama persis dengan backend/api/index.js.
 * Base URL dari BuildConfig.BACKEND_URL (isi di app/build.gradle.kts
 * setelah deploy Vercel). Jangan hardcode URL demo orang lain.
 */
interface ApiService {

    @GET("api/health")
    suspend fun health(): Map<String, Any>

    // --- AniList ---
    @GET("api/anilist/search")
    suspend fun searchAnilist(@Query("q") q: String): List<Anime>

    @GET("api/anilist/anime/{id}")
    suspend fun getAnilistAnime(@Path("id") id: Int): Anime

    @GET("api/anilist/trending")
    suspend fun getTrending(): List<Anime>

    // --- HiAnime ---
    @GET("api/hianime/search")
    suspend fun searchHianime(@Query("q") q: String): List<HiAnimeSearchResult>

    @GET("api/hianime/anime/{slug}/episodes")
    suspend fun getEpisodes(
        @Path("slug") slug: String,
        @Query("base") base: String? = null,
    ): List<Episode>

    // Resolve AniList ID -> HiAnime slug (perbaikan bug #9, backend).
    // Pakai ini, jangan search judul + firstOrNull.
    @GET("api/resolve")
    suspend fun resolveByAnilist(@Query("anilistId") anilistId: Int): ResolveResult

    @GET("api/hianime/anime/by-anilist/{anilistId}/episodes")
    suspend fun getEpisodesByAnilist(@Path("anilistId") anilistId: Int): EpisodesByAnilist

    @GET("api/hianime/episode/servers")
    suspend fun getServers(
        @Query("animeEpisodeId") episodeId: String,
        @Query("base") base: String? = null,
    ): List<ServerOption>

    @GET("api/hianime/episode/sources")
    suspend fun getSources(
        @Query("animeEpisodeId") episodeId: String,
        @Query("server") server: String = "hd-1",
        @Query("category") category: String = "sub",
        @Query("serverId") serverId: String? = null,
        @Query("base") base: String? = null,
    ): StreamSource

    // --- Sokuja fallback (WebView) ---
    @GET("api/sokuja/search")
    suspend fun searchSokuja(@Query("q") q: String): List<SokujaEpisode>

    @GET("api/sokuja/anime/{slug}")
    suspend fun getSokujaAnime(@Path("slug") slug: String): SokujaDetail

    companion object {
        fun create(baseUrl: String = BuildConfig.BACKEND_URL): ApiService {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
            // Timeout default OkHttp cuma 10 detik — resolve + episode dari
            // Vercel bisa 17 detik lebih pas cold start (dicek 2026-12-04 di
            // The Ramparts of Ice S2, AniList 213805), dan aplikasi langsung
            // lempar "timeout" padahal backend masih kerja. Naikkan.
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(ApiService::class.java)
        }
    }
}
