package com.rasya.animeapp.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

/**
 * Home: Trending dari AniList. Ketuk item -> Detail (AniList ID).
 * Slug HiAnime dicari di DetailScreen lewat /api/hianime/search.
 */
@Composable
fun HomeScreen(
    repository: AnimeRepository,
    onOpenDetail: (anilistId: Int, hianimeSlug: String?) -> Unit,
    onOpenSearch: () -> Unit,
) {
    var items by remember { mutableStateOf<List<Anime>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        repository.getTrending()
            .onSuccess { items = it; loading = false }
            .onFailure { error = it.message; loading = false }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("AnimeApp", modifier = Modifier.weight(1f))
            Button(onClick = onOpenSearch) { Text("Cari") }
        }
        Spacer(Modifier.height(12.dp))
        when {
            loading -> CircularProgressIndicator()
            error != null -> Text("Gagal memuat trending: $error\nCek BACKEND_URL di build.gradle.kts dan pastikan backend sudah deploy.")
            else -> LazyColumn {
                items(items) { anime ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            onOpenDetail(anime.id, null)
                        }.padding(vertical = 8.dp)
                    ) {
                        AsyncImage(
                            model = anime.cover,
                            contentDescription = anime.displayTitle,
                            modifier = Modifier.size(64, 96),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(anime.displayTitle)
                            Text("Skor: ${anime.score ?: "-"} • ${anime.format ?: ""} • ${anime.season ?: ""} ${anime.seasonYear ?: ""}")
                            Text(anime.genres.joinToString(", "))
                        }
                    }
                }
            }
        }
    }
}
