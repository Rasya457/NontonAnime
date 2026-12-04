package com.rasya.animeapp.domain.usecase

import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.domain.model.Anime

class SearchAnimeUseCase(private val repository: AnimeRepository) {
    suspend operator fun invoke(query: String): Result<List<Anime>> {
        if (query.isBlank()) return Result.success(emptyList())
        return repository.searchAnilist(query.trim())
    }
}
