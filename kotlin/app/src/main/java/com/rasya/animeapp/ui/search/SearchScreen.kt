package com.rasya.animeapp.ui.search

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.domain.model.Anime
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    repository: AnimeRepository,
    onOpenDetail: (anilistId: Int, hianimeSlug: String?) -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Anime>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(onClick = onBack) { Text("Kembali") }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Cari anime (contoh: attack on titan)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            scope.launch {
                loading = true; error = null
                repository.searchAnilist(query)
                    .onSuccess { results = it; loading = false }
                    .onFailure { error = it.message; loading = false }
            }
        }) { Text("Cari") }
        Spacer(Modifier.height(12.dp))
        if (loading) CircularProgressIndicator()
        error?.let { Text("Gagal: $it") }
        LazyColumn {
            items(results) { anime ->
                Text(
                    text = "${anime.displayTitle} — skor ${anime.score ?: "-"}",
                    modifier = Modifier.fillMaxWidth().clickable {
                        onOpenDetail(anime.id, null)
                    }.padding(vertical = 8.dp),
                )
            }
        }
    }
}
