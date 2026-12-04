package com.rasya.animeapp.domain.usecase

import com.rasya.animeapp.data.repository.AnimeRepository
import com.rasya.animeapp.domain.model.StreamSource

/**
 * Ambil stream untuk satu episode, dengan urutan yang jelas:
 * 1. HiAnime hd-1 sub (utama).
 * 2. Kalau gagal, hd-2 sub, hd-3 sub, lalu hd-1 dub — otomatis,
 *    tanpa pengguna memilih server.
 * 3. Kalau tetap gagal, kembalikan error — UI yang memutuskan untuk
 *    menawarkan fallback Sokuja (WebView), bukan use case ini yang
 *    diam-diam mengganti sumber.
 *
 * UI hanya menampilkan 1 server (yang akhirnya dipakai, di
 * `StreamSource.serverUsed`) — failover jalan diam-diam di sini.
 * `base` opsional: pin ke base HiAnime tempat slug ditemukan
 * (ID episode itu per-base clone); kalau null, backend coba semua base.
 */
class GetStreamUseCase(private val repository: AnimeRepository) {
    suspend operator fun invoke(episodeId: String, base: String? = null): Result<StreamSource> {
        val attempts = listOf("hd-1" to "sub", "hd-2" to "sub", "hd-3" to "sub", "hd-1" to "dub")
        var lastError: Throwable? = null
        for ((server, category) in attempts) {
            val result = repository.getSources(episodeId, server, category, base = base)
            if (result.isSuccess) {
                val source = result.getOrThrow()
                // Terima kalau ada .m3u8, atau embedUrl untuk WebView.
                if (source.bestUrl != null || source.embedUrl != null) {
                    return Result.success(source.copy(serverUsed = "$server ($category)", base = source.base ?: base))
                }
            }
            lastError = result.exceptionOrNull()
        }
        return Result.failure(lastError ?: IllegalStateException("Stream tidak ditemukan"))
    }
}
