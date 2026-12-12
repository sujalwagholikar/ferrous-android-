package com.sujalwagholikar.ferrous.ui.screens.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sujalwagholikar.ferrous.bridge.PythonBridge
import com.sujalwagholikar.ferrous.ui.theme.FerrousFonts

/**
 * Discover is deliberately NOT engine-ranked by the user's own taste —
 * that's what Home's "Made For You" is for. This screen is the explicit
 * "show me something outside my usual" surface: a genre grid the user
 * browses directly, same curated genre list as onboarding (read from
 * the same Python source of truth, ferrous_core/onboarding_sources.py,
 * via PythonBridge.getCuratedGenres — see that function's docstring)
 * but with no personalization filtering.
 */
@Composable
fun DiscoverScreen(onGenreClick: (String) -> Unit) {
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        genres = runCatching { PythonBridge.getCuratedGenres() }.getOrDefault(emptyList())
        isLoading = false
    }

    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Discover",
            style = MaterialTheme.typography.headlineLarge,
            fontFamily = FerrousFonts.fraunces,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(genres) { genre ->
                    GenreTile(genre = genre, onClick = { onGenreClick(genre) })
                }
            }
        }
    }
}

@Composable
private fun GenreTile(genre: String, onClick: () -> Unit) {
    // Flat brand-color tiles for now — keeps this screen functional even
    // before per-genre artwork is wired up (a natural follow-on: swap
    // the gradient Box below for an AsyncImage once genre cover art is
    // sourced, e.g. from the same seed-playlist cover used in onboarding).
    val baseColor = MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.aspectRatio(1.6f).clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(1.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(baseColor.copy(alpha = 0.85f), MaterialTheme.colorScheme.surfaceVariant),
                    )
                ),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(
                text = genre,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(14.dp),
            )
        }
    }
}
