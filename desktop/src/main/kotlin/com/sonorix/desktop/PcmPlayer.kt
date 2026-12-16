package com.sonorix.desktop

import java.io.File
import java.io.InputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/**
 * Plays one stream URL: ffmpeg decodes whatever YouTube serves (m4a, opus/webm)
 * to raw PCM and a [SourceDataLine] plays it. Seeking restarts ffmpeg at the
 * new offset, so a [PcmPlayer] is one-shot: build another to seek.
 */
class PcmPlayer(
    private val url: String,
    private val headers: Map<String, String>,
    private val startMs: Long,
    @Volatile var volume: Float,
    private val filter: String? = null,
    private val onEnded: () -> Unit,
    private val onError: (String) -> Unit,
) {
    private val format = AudioFormat(SAMPLE_RATE, 16, 2, true, false)
    private var line: SourceDataLine? = null
    private var process: Process? = null
    @Volatile private var stopped = false
    @Volatile private var paused = false

    fun start() {
        val args = mutableListOf(
            ffmpegPath(), "-hide_banner", "-loglevel", "error", "-nostdin",
            "-reconnect", "1", "-reconnect_streamed", "1", "-reconnect_delay_max", "5",
        )
        if (headers.isNotEmpty()) {
            args += listOf("-headers", headers.entries.joinToString("") { "${it.key}: ${it.value}\r\n" })
        }
        if (startMs > 0) args += listOf("-ss", "%.3f".format(startMs / 1000.0))
        args += listOf("-i", url, "-vn")
        if (!filter.isNullOrBlank()) args += listOf("-af", filter)
        args += listOf("-f", "s16le", "-ac", "2", "-ar", SAMPLE_RATE.toInt().toString(), "pipe:1")

        val p = ProcessBuilder(args).redirectErrorStream(false).start()
        process = p
        val out = AudioSystem.getSourceDataLine(format).also { it.open(format, BUFFER_BYTES); it.start() }
        line = out

        Thread({ pump(p.inputStream, out) }, "sonorix-pcm").apply { isDaemon = true }.start()
        Thread({
            val msg = p.errorStream.bufferedReader().readText().trim()
            if (msg.isNotEmpty() && !stopped) onError(msg.lines().last())
        }, "sonorix-ffmpeg-err").apply { isDaemon = true }.start()
    }

    private fun pump(input: InputStream, out: SourceDataLine) {
        val buf = ByteArray(8192)
        var gotAudio = false
        try {
            while (!stopped) {
                val n = input.read(buf)
                if (n < 0) break
                if (n > 0) gotAudio = true
                scale(buf, n)
                var off = 0
                while (off < n && !stopped) off += out.write(buf, off, n - off)
            }
            if (!stopped && gotAudio) {
                out.drain()
                if (!stopped) onEnded()
            }
        } catch (_: Exception) {
            // Closed under us by stop().
        }
    }

    private fun scale(buf: ByteArray, n: Int) {
        val v = volume
        if (v >= 0.999f) return
        var i = 0
        while (i + 1 < n) {
            val s = ((buf[i + 1].toInt() shl 8) or (buf[i].toInt() and 0xFF)).toShort().toInt()
            val r = (s * v).toInt()
            buf[i] = r.toByte()
            buf[i + 1] = (r shr 8).toByte()
            i += 2
        }
    }

    fun pause() {
        paused = true
        line?.stop()
    }

    fun resume() {
        paused = false
        line?.start()
    }

    fun positionMs(): Long = startMs + (line?.microsecondPosition ?: 0L) / 1000

    fun stop() {
        stopped = true
        process?.destroy()
        line?.let { runCatching { it.stop(); it.flush(); it.close() } }
    }

    companion object {
        const val SAMPLE_RATE = 44100f
        private const val BUFFER_BYTES = 64 * 1024

        /** ffmpeg.exe shipped beside the app by the installer; the PATH one when run from Gradle. */
        fun ffmpegPath(): String {
            val dir = System.getProperty("compose.application.resources.dir")
            if (dir != null) {
                val exe = File(dir, if (System.getProperty("os.name").startsWith("Windows")) "ffmpeg.exe" else "ffmpeg")
                if (exe.isFile) return exe.absolutePath
            }
            return "ffmpeg"
        }
    }
}
