package com.rasya.animeapp.ui.streaming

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.domain.model.Anime
import com.rasya.animeapp.domain.model.Episode
import com.rasya.animeapp.domain.model.ServerOption
import com.rasya.animeapp.domain.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StreamingUiState(
    val trending: List<Anime> = emptyList(),
    val selectedAnime: Anime? = null,
    // Base HiAnime tempat slug anime ini ditemukan — ID episode/server
    // itu per-base, jadi servers/sources harus pakai base yang sama
    // (2026-12-04: id 240 = Primal S3 di hianimex, AoT di hianime.fm).
    val providerBase: String? = null,
    val episodes: List<Episode> = emptyList(),
    val selectedEpisode: Episode? = null,
    val servers: List<ServerOption> = emptyList(),
    val selectedServer: ServerOption? = null,
    val source: StreamSource? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

/**
 * Semua panggilan jaringan ada di ViewModel (bukan di composable), jadi
 * tidak hilang saat layar diputar dan bisa dibatalkan kalau pengguna
 * pindah pilihan sebelum request lama selesai.
 *
 * Perbaikan yang sudah masuk (2026-12-04, dari review AI lain + diterapkan):
 * 1. Request balapan: job lama dibatalkan dulu (episodesJob / sourceJob).
 * 2. Data basi: episodes, servers, source, dan error direset saat pilihan berganti.
 * 3. Network call di composable dipindah ke ViewModel, satu StreamingUiState.
 * 4. Server hardcode "hd-1"/"sub" dihapus: default diambil dari daftar nyata,
 *    bisa diganti lewat selectServer.
 * 5. Alur error: kalau getServers gagal, getSources tidak dipanggil.
 * 6. Tombol putar disembunyikan untuk stream terenkripsi.
 * 7. Tampilan: Intro null tidak ditampilkan, deskripsi AniList dibersihkan
 *    dari tag HTML dan dibatasi 6 baris, LazyColumn pakai key.
 * 8. Tombol "Muat Episode" duplikat dihapus. Info debug (episodeId, AniList
 *    ID, header Referer) tidak ditampilkan di UI.
 * 9. Pencocokan judul: SUDAH DIPERBAIKI 2026-12-04 di backend
 *    (src/mapping.js) + Kotlin (getEpisodesByAnilist). Alur baru:
 *    AniList ID -> /api/resolve -> slug HiAnime (override manual,
 *    atau auto-match skor >= 0.6, kalau tidak lolos 404 + kandidat).
 *    firstOrNull dari judul sudah tidak dipakai di sini.
 *    searchProvider() tetap ada di Repository untuk fallback manual,
 *    tapi bukan jalur utama lagi.
 * 10. Base-pinning (2026-12-04): slug/episodeId itu per-base clone
 *    HiAnime (HiAnime asli mati Maret 2026), jadi `providerBase` dari
 *    /api/resolve disimpan di state dan dipakai getServers/getSources.
 *    Override 16498 -> attack-on-titan-173 dihapus karena slug itu
 *    dari HiAnime asli; auto-match menemukan slug clone yang hidup.
 */
class StreamingViewModel(private val repository: AnimeRepository) : ViewModel() {

    private val _state = MutableStateFlow(StreamingUiState())
    val state: StateFlow<StreamingUiState> = _state.asStateFlow()

    private var episodesJob: Job? = null
    private var sourceJob: Job? = null

    init {
        loadTrending()
    }

    private fun fail(t: Throwable) {
        if (t is CancellationException) throw t
        _state.update { it.copy(loading = false, error = t.message ?: "Terjadi kesalahan") }
    }

    private fun loadTrending() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repository.getTrending()
                .onSuccess { list -> _state.update { it.copy(trending = list, loading = false) } }
                .onFailure(::fail)
        }
    }

    fun selectAnime(anime: Anime) {
        episodesJob?.cancel()
        sourceJob?.cancel()
        _state.update {
            it.copy(
                selectedAnime = anime,
                providerBase = null,
                episodes = emptyList(),
                selectedEpisode = null,
                servers = emptyList(),
                selectedServer = null,
                source = null,
                loading = true,
                error = null,
            )
        }
        episodesJob = viewModelScope.launch {
            // Perbaikan bug #9: pakai AniList ID, bukan search judul +
            // firstOrNull. Backend memetakan ID -> slug (override manual
            // atau auto-match dengan skor >= 0.6). Kalau
            // backend 404, tampilkan error-nya — jangan tebak anime lain.
            repository.getEpisodesByAnilist(anime.id)
                .onSuccess { out ->
                    _state.update { it.copy(episodes = out.episodes, providerBase = out.base, loading = false) }
                }
                .onFailure(::fail)
        }
    }

    fun selectEpisode(ep: Episode) {
        sourceJob?.cancel()
        _state.update {
            it.copy(
                selectedEpisode = ep,
                servers = emptyList(),
                selectedServer = null,
                source = null,
                loading = true,
                error = null,
            )
        }
        sourceJob = viewModelScope.launch {
            val servers = repository.getServers(ep.episodeId, base = _state.value.providerBase)
                .getOrElse { return@launch fail(it) }
            // Pilih server dari daftar nyata, jangan hardcode "hd-1".
            val default = servers.firstOrNull { it.category == "sub" } ?: servers.firstOrNull()
            _state.update { it.copy(servers = servers, selectedServer = default) }
            if (default == null) {
                _state.update { it.copy(loading = false, error = "Tidak ada server untuk episode ini") }
                return@launch
            }
            loadSource(ep, default)
        }
    }

    fun selectServer(server: ServerOption) {
        val ep = _state.value.selectedEpisode ?: return
        sourceJob?.cancel()
        _state.update { it.copy(selectedServer = server, source = null, loading = true, error = null) }
        sourceJob = viewModelScope.launch { loadSource(ep, server) }
    }

    private suspend fun loadSource(ep: Episode, server: ServerOption) {
        repository.getSources(
            ep.episodeId,
            server = server.server,
            category = server.category,
            base = _state.value.providerBase,
        )
            .onSuccess { s -> _state.update { it.copy(source = s, loading = false) } }
            .onFailure(::fail)
    }
}

class StreamingViewModelFactory(
    private val repository: AnimeRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StreamingViewModel::class.java)) {
            return StreamingViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

@Composable
fun StreamingDataScreen(
    viewModel: StreamingViewModel,
    onPlay: (StreamSource, Episode) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            Text("Streaming Anime — Data")
            Spacer(Modifier.height(12.dp))
            if (state.loading) CircularProgressIndicator()
            state.error?.let { Text("Gagal: $it") }
            Spacer(Modifier.height(8.dp))
            Text("Trending (AniList):")
        }

        items(state.trending, key = { it.id }) { anime ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.selectAnime(anime) }
                    .padding(vertical = 8.dp),
            ) {
                Text("${anime.displayTitle} — skor ${anime.score ?: "-"}")
                Text("${anime.format ?: "-"} • ${anime.season.orEmpty()} ${anime.seasonYear ?: ""}".trim())
                Text("Genre: ${anime.genres.joinToString(", ")}")
            }
        }

        state.selectedAnime?.let { anime ->
            item {
                Spacer(Modifier.height(16.dp))
                Text("Detail: ${anime.displayTitle}")
                // Deskripsi AniList berisi tag HTML (<br>, <i>), bersihkan dulu.
                val plain = remember(anime.description) {
                    HtmlCompat.fromHtml(anime.description.orEmpty(), HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
                }
                Text(plain, maxLines = 6, overflow = TextOverflow.Ellipsis)
                Text("Studio: ${anime.studios.joinToString(", ")}")
            }
        }

        items(state.episodes, key = { it.episodeId }) { ep ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.selectEpisode(ep) }
                    .padding(vertical = 6.dp),
            ) {
                Text("Episode ${ep.episode}: ${ep.title ?: "-"}")
            }
        }

        state.selectedEpisode?.let { ep ->
            item {
                Spacer(Modifier.height(16.dp))
                Text("Server untuk Episode ${ep.episode}:")
            }
            items(state.servers, key = { "${it.server}-${it.category}" }) { s ->
                val active = s == state.selectedServer
                Text(
                    text = (if (active) "● " else "○ ") + "${s.server} (${s.category})",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.selectServer(s) }
                        .padding(vertical = 6.dp),
                )
            }
            state.source?.let { s ->
                item {
                    Text("Kualitas: ${s.sources.joinToString { it.quality }}")
                    Text("Subtitle: ${s.subtitles.joinToString { it.lang }}")
                    val intro = s.intro
                    val outro = s.outro
                    if (intro != null) Text("Intro: ${intro.start}–${intro.end} dtk")
                    if (outro != null) Text("Outro: ${outro.start}–${outro.end} dtk")
                    if (s.isEncrypted) {
                        Text("Terenkripsi — tidak bisa diputar ExoPlayer langsung.")
                    } else {
                        Button(onClick = { onPlay(s, ep) }) { Text("Putar Episode Ini") }
                    }
                }
            }
        }
    }
}
