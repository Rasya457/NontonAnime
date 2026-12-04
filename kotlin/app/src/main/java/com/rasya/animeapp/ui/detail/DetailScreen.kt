package com.rasya.animeapp.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.domain.model.Anime
import com.rasya.animeapp.domain.model.Episode

/**
 * Detail: metadata dari AniList (ID 16498 = Attack on Titan) + episode
 * dari HiAnime. Slug HiAnime dicari dari judul — kalau `hianimeSlug`
 * sudah diisi dari navigasi, pakai itu; kalau tidak, cari dulu lewat
 * /api/hianime/search?q=<judul>.
 */
@Composable
fun DetailScreen(
    animeId: Int,
    hianimeSlug: String?,
    repository: AnimeRepository,
    onPlay: (episodeId: String, episodeTitle: String) -> Unit,
    onPlaySokuja: (webviewUrl: String, episodeTitle: String) -> Unit,
    onBack: () -> Unit,
) {
    var anime by remember { mutableStateOf<Anime?>(null) }
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(animeId) {
        repository.getAnimeDetail(animeId)
            .onSuccess { detail ->
                anime = detail
                // Cari slug HiAnime dari judul tampil.
                val slug = hianimeSlug ?: repository.searchHianime(detail.displayTitle)
                    .getOrNull()?.firstOrNull()?.slug
                if (slug != null) {
                    repository.getEpisodes(slug)
                        .onSuccess { episodes = it }
                        .onFailure { error = "Episode gagal: ${it.message}" }
                } else {
                    error = "Tidak ditemukan di HiAnime — coba fallback Sokuja dari Player."
                }
                loading = false
            }
            .onFailure { error = it.message; loading = false }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onBack) { Text("Kembali") }
        Spacer(Modifier.height(12.dp))
        when {
            loading -> CircularProgressIndicator()
            error != null && anime == null -> Text("Gagal: $error")
            else -> {
                anime?.let { a ->
                    AsyncImage(model = a.banner ?: a.cover, contentDescription = a.displayTitle, modifier = Modifier.fillMaxWidth().height(180.dp))
                    Text(a.displayTitle)
                    Text("Skor: ${a.score ?: "-"} • ${a.format ?: ""} • ${a.status ?: ""}")
                    Text(a.genres.joinToString(", "))
                    Text("Studio: ${a.studios.joinToString(", ")}")
                }
                error?.let { Text(it) }
                Spacer(Modifier.height(12.dp))
                Text("Episode (${episodes.size})")
                LazyColumn {
                    items(episodes) { ep ->
                        // Episode pengisi dari Sokuja (source == "sokuja"):
                        // tidak ada di HiAnime, jadi jangan lempar episodeId
                        // "sokuja:N" ke Player HiAnime — buka WebView Sokuja.
                        val isSokuja = ep.source == "sokuja" && ep.webviewUrl != null
                        Text(
                            text = "Episode ${ep.episode} — ${ep.title ?: ""}" + if (isSokuja) " • Sokuja (sub Indo)" else "",
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (isSokuja) onPlaySokuja(ep.webviewUrl!!, "Episode ${ep.episode}")
                                else onPlay(ep.episodeId, "Episode ${ep.episode}")
                            }.padding(vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
