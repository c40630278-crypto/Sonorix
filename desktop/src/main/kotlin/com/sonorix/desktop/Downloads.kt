package com.sonorix.desktop

import com.sonorix.androidx.data.innertube.StreamResolver
import com.sonorix.androidx.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Tracks saved to the Windows Music folder, written by ffmpeg straight from the resolved stream. */
object Downloads {
    val dir: File = File(System.getProperty("user.home"), "Music/Sonorix").apply { mkdirs() }

    private val _files = MutableStateFlow(scan())
    val files: StateFlow<List<File>> = _files
    private val _active = MutableStateFlow<Set<String>>(emptySet())
    val active: StateFlow<Set<String>> = _active

    /** Highest bitrate a download may take; follows the quality setting. */
    @Volatile var maxKbps: Int = Int.MAX_VALUE

    private fun scan(): List<File> =
        dir.listFiles { f -> f.isFile && f.extension in setOf("m4a", "webm") }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun isDownloaded(song: Song) = _files.value.any { it.name.startsWith(safe("${song.artist} - ${song.title}")) }

    fun delete(file: File) { file.delete(); _files.value = scan() }

    suspend fun download(song: Song): Result<File> = runCatching {
        _active.value += song.videoId
        try {
            withContext(Dispatchers.IO) {
                val stream = StreamResolver.resolveForDownload(song.videoId, maxKbps)
                val out = File(dir, safe("${song.artist} - ${song.title}") + "." + stream.downloadExtension)
                val args = mutableListOf(PcmPlayer.ffmpegPath(), "-y", "-hide_banner", "-loglevel", "error", "-nostdin")
                val headers = StreamResolver.mediaHeadersFor(stream.url)
                if (headers.isNotEmpty()) args += listOf("-headers", headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" })
                args += listOf("-i", stream.url, "-vn", "-c", "copy", "-metadata", "title=${song.title}", "-metadata", "artist=${song.artist}", out.absolutePath)
                val p = ProcessBuilder(args).redirectErrorStream(true).start()
                val log = p.inputStream.bufferedReader().readText()
                check(p.waitFor() == 0) { log.trim().lines().lastOrNull() ?: "ffmpeg falló" }
                out
            }
        } finally {
            _active.value -= song.videoId
            _files.value = scan()
        }
    }

    private fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120)
}
