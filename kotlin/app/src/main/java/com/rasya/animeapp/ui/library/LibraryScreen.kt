package com.rasya.animeapp.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// Placeholder v1 — isi dengan history dari Room (AnimeRepository.observeHistory()).
@Composable
fun LibraryScreen() {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Library — Lanjutkan menonton")
        Text("Belum diisi di v1. Sambungkan ke AnimeRepository.observeHistory().")
    }
}
