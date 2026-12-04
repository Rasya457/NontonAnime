package com.rasya.animeapp.data.remote

import com.google.gson.annotations.SerializedName

// DTO backend — field harus sama dengan yang dikirim backend/api/index.js.
// Kalau backend menambah field, Gson mengabaikannya (aman).

data class HiAnimeSearchResult(
    val slug: String = "",
    val title: String = "",
    val cover: String? = null,
    val url: String? = null,
    val base: String? = null,
)

data class SokujaDetail(
    val base: String = "",
    val slug: String = "",
    val episodes: List<SokujaEpisode> = emptyList(),
    val note: String? = null,
)

// Response error generik backend: { "error": "...", "triedBases": [...] }
data class ApiError(
    val error: String? = null,
    @SerializedName("triedBases") val triedBases: List<String>? = null,
)
