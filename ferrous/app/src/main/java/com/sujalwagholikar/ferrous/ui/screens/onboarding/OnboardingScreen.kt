package com.sujalwagholikar.ferrous.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sujalwagholikar.ferrous.model.OnboardingArtist
import com.sujalwagholikar.ferrous.ui.theme.FerrousFonts

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onComplete: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(targetState = state.step, label = "onboarding-step") { step ->
                when (step) {
                    OnboardingStep.NAME -> NameStep(
                        name = state.displayName,
                        error = state.errorMessage,
                        onNameChanged = viewModel::onNameChanged,
                        onContinue = viewModel::confirmName,
                    )
                    OnboardingStep.GENRES -> GenreStep(
                        genres = state.availableGenres,
                        selected = state.selectedGenres,
                        error = state.errorMessage,
                        onToggle = viewModel::toggleGenre,
                        onContinue = viewModel::confirmGenres,
                    )
                    OnboardingStep.ARTISTS -> ArtistStep(
                        artistsByGenre = state.artistsByGenre,
                        selectedIds = state.selectedArtistIds,
                        isLoading = state.isLoadingArtists,
                        isSaving = state.isSaving,
                        error = state.errorMessage,
                        onToggleArtist = viewModel::toggleArtist,
                        onFinish = { viewModel.finishOnboarding(onComplete) },
                        onRetryArtistLoading = viewModel::retryArtistLoading,
                    )
                    OnboardingStep.DONE -> { /* onComplete() navigates away before this renders */ }
                }
            }
        }
    }
}

@Composable
private fun NameStep(
    name: String,
    error: String?,
    onNameChanged: (String) -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Welcome to Ferrous",
            style = MaterialTheme.typography.headlineLarge,
            fontFamily = FerrousFonts.fraunces,
        )
        Text(
            text = "What should we call you?",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        OutlinedTextField(
            value = name,
            onValueChange = onNameChanged,
            label = { Text("Your name") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
            Text("Continue")
        }
    }
}

@Composable
private fun GenreStep(
    genres: List<String>,
    selected: Set<String>,
    error: String?,
    onToggle: (String) -> Unit,
    onContinue: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(
            text = "What do you love listening to?",
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = FerrousFonts.fraunces,
        )
        Text(
            text = "Pick as many as you like — this shapes everything we recommend.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(genres) { genre ->
                GenreChip(genre = genre, isSelected = genre in selected, onClick = { onToggle(genre) })
            }
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
        }
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
            Text("Continue")
        }
    }
}

@Composable
private fun GenreChip(genre: String, isSelected: Boolean, onClick: () -> Unit) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val backgroundColor = if (isSelected)
        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    else
        MaterialTheme.colorScheme.surfaceVariant

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = backgroundColor,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor),
        modifier = Modifier.height(56.dp).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = genre,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun ArtistStep(
    artistsByGenre: Map<String, List<OnboardingArtist>>,
    selectedIds: Set<String>,
    isLoading: Boolean,
    isSaving: Boolean,
    error: String?,
    onToggleArtist: (String) -> Unit,
    onFinish: () -> Unit,
    onRetryArtistLoading: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(
            text = "Choose artists (optional)",
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = FerrousFonts.fraunces,
        )
        Text(
            text = "Pick a few if you'd like better first recommendations, or skip this step and start listening.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )

        if (isLoading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (artistsByGenre.values.flatten().distinctBy { it.id }.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Artist suggestions aren't available right now. You can still start listening — your genre choices will be saved.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onRetryArtistLoading) {
                    Text("Try loading artists again")
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f),
            ) {
                artistsByGenre.values.flatten().distinctBy { it.id }.let { artists ->
                    items(artists) { artist ->
                        ArtistAvatar(
                            artist = artist,
                            isSelected = artist.id in selectedIds,
                            onClick = { onToggleArtist(artist.id) },
                        )
                    }
                }
            }
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
        }
        Button(
            onClick = onFinish,
            enabled = !isSaving,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Text("Start listening")
            }
        }
        if (selectedIds.isEmpty() && !isSaving) {
            TextButton(
                onClick = onFinish,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("Skip artist selection")
            }
        }
    }
}

@Composable
private fun ArtistAvatar(artist: OnboardingArtist, isSelected: Boolean, onClick: () -> Unit) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        AsyncImage(
            model = artist.imageUrl,
            contentDescription = artist.name,
            modifier = Modifier
                .aspectRatio(1f)
                .clip(CircleShape)
                .border(3.dp, borderColor, CircleShape),
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
