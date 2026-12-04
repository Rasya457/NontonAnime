package com.rasya.animeapp

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rasya.animeapp.ui.detail.DetailScreen
import com.rasya.animeapp.ui.home.HomeScreen
import com.rasya.animeapp.ui.player.PlayerScreen
import com.rasya.animeapp.ui.player.SokujaPlayerScreen
import com.rasya.animeapp.ui.search.SearchScreen
import com.rasya.animeapp.ui.streaming.StreamingDataScreen
import com.rasya.animeapp.ui.streaming.StreamingViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as AnimeApp
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val nav = rememberNavController()
                    NavHost(navController = nav, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                repository = app.repository,
                                onOpenDetail = { id, slug -> nav.navigate("detail/$id?slug=$slug") },
                                onOpenSearch = { nav.navigate("search") },
                            )
                        }
                        composable("search") {
                            SearchScreen(
                                repository = app.repository,
                                onOpenDetail = { id, slug -> nav.navigate("detail/$id?slug=$slug") },
                                onBack = { nav.popBackStack() },
                            )
                        }
                        composable("detail/{id}?slug={slug}") { backStack ->
                            val id = backStack.arguments?.getString("id")?.toIntOrNull() ?: 0
                            val slug = backStack.arguments?.getString("slug")
                            DetailScreen(
                                animeId = id,
                                hianimeSlug = slug,
                                repository = app.repository,
                                onPlay = { episodeId, title ->
                                    nav.navigate("player/$episodeId?title=$title")
                                },
                                onPlaySokuja = { url, title ->
                                    nav.navigate("player-sokuja/${Uri.encode(url)}?title=${Uri.encode(title)}")
                                },
                                onBack = { nav.popBackStack() },
                            )
                        }
                        composable("player/{episodeId}?title={title}") { backStack ->
                            val episodeId = backStack.arguments?.getString("episodeId") ?: ""
                            val title = backStack.arguments?.getString("title") ?: ""
                            PlayerScreen(
                                episodeId = episodeId,
                                episodeTitle = title,
                                repository = app.repository,
                                playerManager = app.playerManager,
                                onBack = { nav.popBackStack() },
                            )
                        }
                        // Episode pengisi dari Sokuja (tidak ada di HiAnime):
                        // WebView langsung ke halaman episode Sokuja, tanpa
                        // lewat Player HiAnime. URL di-encode supaya slash
                        // di dalamnya tidak memecah rute navigasi.
                        composable("player-sokuja/{url}?title={title}") { backStack ->
                            val url = backStack.arguments?.getString("url")?.let { Uri.decode(it) } ?: ""
                            val title = backStack.arguments?.getString("title")?.let { Uri.decode(it) } ?: ""
                            SokujaPlayerScreen(
                                url = url,
                                episodeTitle = title,
                                onBack = { nav.popBackStack() },
                            )
                        }
                        // Layar streaming (ViewModel + factory, bukan network di composable).
                        composable("streaming") {
                            val vm: com.rasya.animeapp.ui.streaming.StreamingViewModel = viewModel(
                                factory = StreamingViewModelFactory(app.repository),
                            )
                            StreamingDataScreen(
                                viewModel = vm,
                                onPlay = { _, episode ->
                                    if (episode.source == "sokuja" && episode.webviewUrl != null) {
                                        nav.navigate("player-sokuja/${Uri.encode(episode.webviewUrl)}?title=${Uri.encode(episode.title ?: "")}")
                                    } else {
                                        nav.navigate("player/${episode.episodeId}?title=${episode.title ?: ""}")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
