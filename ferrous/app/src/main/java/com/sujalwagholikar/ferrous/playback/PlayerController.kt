package com.sujalwagholikar.ferrous.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.sujalwagholikar.ferrous.bridge.PythonBridge
import com.sujalwagholikar.ferrous.model.FerrousBridgeException
import com.sujalwagholikar.ferrous.model.PlaybackSignal
import com.sujalwagholikar.ferrous.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PlaybackUiState {
    data object Idle : PlaybackUiState
    data class Resolving(val track: Track) : PlaybackUiState
    data class Playing(val track: Track, val isPlaying: Boolean, val positionMs: Long) : PlaybackUiState
    data class Failed(val track: Track, val message: String) : PlaybackUiState
}

/**
 * Sits between the UI layer, the Python bridge, and the Media3
 * [MediaController]. Owns:
 *   - the "what track is loaded / resolving / failed" state the UI reads
 *   - translating raw player position updates into the taste-signal
 *     events the recommendation engine learns from (full listen vs.
 *     early/late skip — see SIGNAL_THRESHOLDS below, which mirror
 *     ferrous_core/engine.py's FULL_LISTEN_RATIO / EARLY_SKIP_RATIO
 *     constants so Kotlin and Python agree on what "counts")
 *   - driving the play-next queue through PythonBridge.getNextTrack
 *     when a track finishes naturally
 *
 * This class deliberately does NOT touch Python for anything except
 * (a) resolving a stream URL and (b) recording/reading taste events —
 * actual audio transport is 100% Media3, per the architecture split
 * confirmed early in this project.
 */
class PlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    // Mirrors ferrous_core/engine.py constants — kept in sync manually;
    // if you change one, change the other (see that file's module docstring).
    private val fullListenRatio = 0.85
    private val earlySkipRatio = 0.20

    private var controller: MediaController? = null
    private var currentTrack: Track? = null
    private var queue: List<Track> = emptyList()
    private var recentlyPlayedIds = ArrayDeque<String>(capacity = 20)
    private var hasFiredCompleteForCurrentTrack = false

    private val _uiState = MutableStateFlow<PlaybackUiState>(PlaybackUiState.Idle)
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    fun connect(onReady: () -> Unit = {}) {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        future.addListener(
            {
                controller = future.get()
                attachPlayerListener()
                onReady()
            },
            MoreExecutors.directExecutor()
        )
    }

    fun release() {
        controller?.release()
        controller = null
    }

    /** Sets the upcoming queue candidates the recommendation engine should rank from. */
    fun setQueueCandidates(tracks: List<Track>) {
        queue = tracks
    }

    fun play(track: Track) {
        currentTrack = track
        hasFiredCompleteForCurrentTrack = false
        _uiState.value = PlaybackUiState.Resolving(track)

        scope.launch {
            try {
                val stream = PythonBridge.resolvePlayableUrl(track.id)
                val mediaItem = MediaItem.Builder()
                    .setMediaId(track.id)
                    .setUri(stream.streamUrl)
                    .build()

                controller?.apply {
                    setMediaItem(mediaItem)
                    prepare()
                    play()
                }
                PythonBridge.recordEvent(track.id, PlaybackSignal.PLAY_START, 0, track.durationMs)
                recentlyPlayedIds.addPlayed(track.id)
            } catch (exc: FerrousBridgeException) {
                // Expected, not exceptional: the resolver module's own docs
                // explain why this path is the most likely to fail. Surface
                // a clean failed state rather than crashing the player.
                _uiState.value = PlaybackUiState.Failed(
                    track, exc.message ?: "Couldn't play this track right now."
                )
            }
        }
    }

    fun togglePlayPause() {
        controller?.let { c -> if (c.isPlaying) c.pause() else c.play() }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
    }

    /** User explicitly tapped "skip" / "next" — distinct from a track finishing naturally. */
    fun skipToNext() {
        val track = currentTrack ?: return
        val position = controller?.currentPosition ?: 0L
        val ratio = if (track.durationMs > 0) position.toFloat() / track.durationMs else 0f

        scope.launch {
            val signal = if (ratio < earlySkipRatio) PlaybackSignal.SKIP_EARLY else PlaybackSignal.SKIP_LATE
            PythonBridge.recordEvent(track.id, signal, position, track.durationMs)
            advanceQueue()
        }
    }

    fun toggleLike(track: Track, isNowLiked: Boolean) {
        scope.launch {
            val signal = if (isNowLiked) PlaybackSignal.LIKE else PlaybackSignal.UNLIKE
            PythonBridge.recordEvent(track.id, signal, controller?.currentPosition ?: 0L, track.durationMs)
        }
    }

    private suspend fun advanceQueue() {
        val candidateIds = queue.map { it.id }
        if (candidateIds.isEmpty()) return

        val excludeIds = recentlyPlayedIds.toSet()
        val next = PythonBridge.getNextTrack(candidateIds, excludeIds) ?: return
        val nextTrack = queue.firstOrNull { it.id == next.trackId } ?: return
        play(nextTrack)
    }

    private fun attachPlayerListener() {
        controller?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val track = currentTrack ?: return
                _uiState.value = PlaybackUiState.Playing(track, isPlaying, controller?.currentPosition ?: 0L)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val track = currentTrack ?: return
                if (playbackState == Player.STATE_ENDED) {
                    onTrackEndedNaturally(track)
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                maybeFireFullListenSignal()
            }
        })
    }

    /** Checked on every position update; fires PLAY_COMPLETE exactly once per track. */
    private fun maybeFireFullListenSignal() {
        val track = currentTrack ?: return
        val c = controller ?: return
        if (hasFiredCompleteForCurrentTrack || track.durationMs <= 0) return

        val ratio = c.currentPosition.toFloat() / track.durationMs
        if (ratio >= fullListenRatio) {
            hasFiredCompleteForCurrentTrack = true
            scope.launch {
                PythonBridge.recordEvent(
                    track.id, PlaybackSignal.PLAY_COMPLETE, c.currentPosition, track.durationMs
                )
            }
        }
    }

    private fun onTrackEndedNaturally(track: Track) {
        scope.launch {
            if (!hasFiredCompleteForCurrentTrack) {
                PythonBridge.recordEvent(track.id, PlaybackSignal.PLAY_COMPLETE, track.durationMs, track.durationMs)
                hasFiredCompleteForCurrentTrack = true
            }
            advanceQueue()
        }
    }

    private fun ArrayDeque<String>.addPlayed(trackId: String) {
        remove(trackId) // move-to-front if already present
        addFirst(trackId)
        while (size > 20) removeLast()
    }
}

/** Convenience factory tying the controller's lifetime to a composable's CoroutineScope. */
fun rememberPlayerControllerScope(): CoroutineScope = CoroutineScope(Dispatchers.Main.immediate)
