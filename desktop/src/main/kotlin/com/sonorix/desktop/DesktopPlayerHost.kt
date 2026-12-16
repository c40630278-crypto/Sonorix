package com.sonorix.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.sonorix.androidx.data.canvas.CanvasArtwork
import com.sonorix.androidx.data.lyrics.LyricLine
import com.sonorix.androidx.data.lyrics.LyricsSource
import com.sonorix.androidx.data.model.Song
import com.sonorix.androidx.data.settings.AudioQuality
import com.sonorix.androidx.data.settings.LastPlayerScreen
import com.sonorix.androidx.data.settings.MixBlend
import com.sonorix.androidx.data.settings.MixTransitionView
import com.sonorix.androidx.data.settings.PlayerTheme
import com.sonorix.androidx.data.settings.SmartAnalysis
import com.sonorix.androidx.data.settings.TransitionWindow
import com.sonorix.androidx.ui.player.*
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Short notices ("Toast" on the phone), shown by the window as a snackbar. */
object DesktopMessages {
    val message = MutableStateFlow<String?>(null)
}

class DesktopSettings : PlayerSettingsSource {
    override val animatedCanvas = MutableStateFlow(false)
    override val audioQualityCellular = MutableStateFlow(AudioQuality.entries.last())
    override val audioQualityWifi = MutableStateFlow(AudioQuality.entries.last())
    override val canvasOverCellular = MutableStateFlow(false)
    override val fullBleedArtwork = MutableStateFlow(false)
    override val showTotalDuration = MutableStateFlow(true)
    override val hideSongStatus = MutableStateFlow(false)
    override val hideLyricsPreview = MutableStateFlow(false)
    override val showQueueHistory = MutableStateFlow(true)
    override val hideVolumeBar = MutableStateFlow(false)
    override val hideStatusBar = MutableStateFlow(false)
    override val lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)
    override val playerTheme = MutableStateFlow(PlayerTheme.DEFAULT)
    override val lyricsBlur = MutableStateFlow(true)
    override val lyricsOffsetMs = MutableStateFlow(0)
    override val lyricsSourceOrder = MutableStateFlow(LyricsSource.offered)
    override val meteredConnection = MutableStateFlow<Boolean?>(false)
    override val streamCeilingOverride = MutableStateFlow<AudioQuality?>(null)
    override val preferUsbDac = MutableStateFlow(false)
    override val disableSpotifyCanvas = MutableStateFlow(true)
    override val prioritizeSpotifyCanvas = MutableStateFlow(false)
    override val reduceAnimation = MutableStateFlow(false)
    override val reduceDynamicBlur = MutableStateFlow(false)
    override val disableBlendEffects = MutableStateFlow(false)
    override val showNerdStats = MutableStateFlow(false)
    override val showBestPart = MutableStateFlow(false)
    override val showListenTogetherButton = MutableStateFlow(false)
    override val smartAnalysis = MutableStateFlow(SmartAnalysis())
    override val automixDetail = MutableStateFlow<String?>(null)
    override val smartFadeEnabled = MutableStateFlow(false)
    override val smartMixInProgress = MutableStateFlow(false)
    override val smartMixBlend = MutableStateFlow<MixBlend?>(null)
    override val smartMixView = MutableStateFlow<MixTransitionView?>(null)
    override val smartMixProgress = MutableStateFlow(0f)
    override val smartMixPreview = MutableStateFlow<MixTransitionView?>(null)
    override val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)
    override val spotifyCanvasAutoHide = MutableStateFlow(false)
    override val syncedLyrics = MutableStateFlow(true)
    override val translationLanguage = MutableStateFlow("es")
    override val versionAlignmentInProgress = MutableStateFlow(false)

    override fun setLastPlayerScreen(value: LastPlayerScreen) { lastPlayerScreen.value = value }
    override fun setLyricsOffsetMs(value: Int) { lyricsOffsetMs.value = value }
    override fun setMixViewOpen(open: Boolean) = Unit
}

/** The desktop's answers to what the shared player takes from its application. */
class DesktopPlayerHost(private val controller: PlayerController) : PlayerHost {
    override val settings: PlayerSettingsSource = DesktopSettings()

    override fun cachedCanvas(song: Song): CanvasArtwork? = null
    override suspend fun canvasFor(song: Song): CanvasArtwork? = null

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = Unit

    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? = song?.thumbnailUrl

    override val volume: SystemVolume = object : SystemVolume {
        override val level: StateFlow<Float> get() = controller.volume
        override fun set(level: Float) = controller.setVolume(level)
        override fun refresh() = Unit
    }

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> =
        listOf(AudioOutputDevice(0, "Altavoces predeterminados de Windows", AudioOutputKind.OTHER, isActive = true))

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = onOpen

    override fun selectAudioOutput(id: Int?) = Unit

    override val outputFormat: StateFlow<OutputFormatUi> =
        MutableStateFlow(OutputFormatUi(summary = "16-bit PCM · 44.1 kHz"))

    override val party: StateFlow<PartyUi> = MutableStateFlow(PartyUi())

    override suspend fun translateLyrics(
        trackId: String, lines: List<LyricLine>, targetLanguageTag: String,
    ): LyricsTranslationResult = LyricsTranslationResult.Unavailable

    override suspend fun romanizeLyrics(
        trackId: String, lines: List<LyricLine>, targetLanguageTag: String,
    ): LyricsRomanizationResult = LyricsRomanizationResult.Unavailable

    override fun showMessage(message: String) { DesktopMessages.message.value = message }

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) {
        LaunchedEffect(Unit) { onDismiss() }
    }
}
