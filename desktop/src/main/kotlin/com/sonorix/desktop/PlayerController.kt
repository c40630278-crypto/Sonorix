package com.sonorix.desktop

import com.sonorix.androidx.data.YtMusicRepository
import com.sonorix.androidx.data.innertube.StreamResolver
import com.sonorix.androidx.data.model.Song
import com.sonorix.androidx.playback.EqualizerPreset
import com.sonorix.androidx.playback.PlaybackPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Queue, transport and position for the desktop window. */
class PlayerController(private val scope: CoroutineScope) {
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue
    private val _index = MutableStateFlow(-1)
    val index: StateFlow<Int> = _index
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs
    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs
    private val _volume = MutableStateFlow(0.8f)
    val volume: StateFlow<Float> = _volume
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle
    private val _repeatAll = MutableStateFlow(false)
    val repeatAll: StateFlow<Boolean> = _repeatAll

    private val _autoplay = MutableStateFlow(true)
    val autoplay: StateFlow<Boolean> = _autoplay
    /** The playhead as the shared player draws it. */
    val position = PlaybackPosition()

    private val _eq = MutableStateFlow(EqualizerPreset.FLAT.bands)
    val eq: StateFlow<List<Float>> = _eq

    private var player: PcmPlayer? = null
    private var loadJob: Job? = null

    val current: Song? get() = _queue.value.getOrNull(_index.value)

    init {
        scope.launch {
            while (true) {
                delay(250)
                val p = player
                if (p != null && _playing.value) _positionMs.value = p.positionMs()
                position.report(_positionMs.value, isPlaying = _playing.value)
            }
        }
    }

    fun play(songs: List<Song>, start: Int) {
        _queue.value = songs
        load(start, 0)
    }

    /** One tapped track: play it now and fill the queue with its radio. */
    fun playSingle(song: Song) {
        play(listOf(song), 0)
        scope.launch {
            YtMusicRepository.radio(song.videoId).onSuccess { radio ->
                if (current?.videoId == song.videoId) {
                    _queue.value = listOf(song) + radio.filter { it.videoId != song.videoId }
                }
            }
        }
    }

    fun playNext(song: Song) {
        val q = _queue.value.toMutableList()
        q.add((_index.value + 1).coerceAtMost(q.size), song)
        _queue.value = q
    }

    fun addToQueue(song: Song) {
        _queue.value = _queue.value + song
    }

    private fun load(i: Int, startMs: Long) {
        val song = _queue.value.getOrNull(i) ?: return
        _index.value = i
        _loading.value = true
        _error.value = null
        _positionMs.value = startMs
        _durationMs.value = parseDuration(song.durationText)
        loadJob?.cancel()
        player?.stop()
        loadJob = scope.launch {
            try {
                val local = song.videoId.removePrefix("local:").takeIf { song.videoId.startsWith("local:") }
                val url = local ?: withContext(Dispatchers.IO) { StreamResolver.resolve(song.videoId) }
                val headers = if (local != null) emptyMap() else StreamResolver.mediaHeadersFor(url)
                val p = PcmPlayer(
                    url = url, headers = headers, startMs = startMs, volume = _volume.value, filter = eqFilter(_eq.value),
                    onEnded = { scope.launch { onTrackEnded() } },
                    onError = { msg -> scope.launch { _error.value = msg } },
                )
                withContext(Dispatchers.IO) { p.start() }
                player = p
                _playing.value = true
                _loading.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _loading.value = false
                _playing.value = false
                _error.value = e.message ?: "No se pudo reproducir"
            }
        }
    }

    private fun onTrackEnded() {
        val last = _index.value >= _queue.value.lastIndex
        when {
            !last -> next()
            _repeatAll.value -> load(0, 0)
            else -> _playing.value = false
        }
    }

    fun toggle() {
        val p = player ?: return
        if (_playing.value) { p.pause(); _playing.value = false } else { p.resume(); _playing.value = true }
    }

    fun next() {
        val q = _queue.value
        if (q.isEmpty()) return
        val n = if (_shuffle.value && q.size > 1) (q.indices - _index.value).random() else _index.value + 1
        if (n in q.indices) load(n, 0) else if (_repeatAll.value) load(0, 0)
    }

    fun previous() {
        if (_positionMs.value > 3000 || _index.value <= 0) seek(0) else load(_index.value - 1, 0)
    }

    fun seek(ms: Long) = load(_index.value, ms.coerceAtLeast(0))

    fun jumpTo(i: Int) = load(i, 0)

    fun removeAt(i: Int) {
        val q = _queue.value.toMutableList()
        if (i !in q.indices || i == _index.value) return
        q.removeAt(i)
        if (i < _index.value) _index.value -= 1
        _queue.value = q
    }

    fun setVolume(v: Float) {
        _volume.value = v.coerceIn(0f, 1f)
        player?.volume = _volume.value
    }

    /** Seven bands, applied by ffmpeg: takes effect by reloading the track at the same spot. */
    fun setEq(bands: List<Float>) {
        _eq.value = bands
        if (current != null) load(_index.value, _positionMs.value)
    }

    private fun eqFilter(bands: List<Float>): String? {
        if (bands.all { kotlin.math.abs(it) < 0.05f }) return null
        val freqs = listOf(60, 150, 400, 1000, 2400, 6000, 15000)
        val preamp = -(bands.maxOrNull() ?: 0f).coerceAtLeast(0f)
        val eqs = bands.zip(freqs).filter { kotlin.math.abs(it.first) >= 0.05f }
            .joinToString(",") { (g, f) -> "equalizer=f=$f:t=q:w=1.0:g=$g" }
        return "volume=${preamp}dB,$eqs"
    }

    fun toggleAutoplay() { _autoplay.value = !_autoplay.value }

    fun move(from: Int, to: Int) {
        val q = _queue.value.toMutableList()
        if (from !in q.indices || to !in q.indices || from == to) return
        val playingId = current?.queueEntryId ?: current?.videoId
        q.add(to, q.removeAt(from))
        _queue.value = q
        _index.value = q.indexOfFirst { (it.queueEntryId ?: it.videoId) == playingId }.coerceAtLeast(0)
    }

    fun clearUpcoming() {
        val i = _index.value
        if (i < 0) return
        _queue.value = _queue.value.take(i + 1)
    }

    fun toggleShuffle() { _shuffle.value = !_shuffle.value }
    fun toggleRepeat() { _repeatAll.value = !_repeatAll.value }

    fun shutdown() { loadJob?.cancel(); player?.stop() }

    private fun parseDuration(text: String?): Long {
        val parts = text?.trim()?.split(":")?.mapNotNull { it.toLongOrNull() } ?: return 0
        return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
    }
}
