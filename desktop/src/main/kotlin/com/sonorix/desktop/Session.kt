package com.sonorix.desktop

import com.sonorix.androidx.data.innertube.Innertube
import com.sonorix.androidx.data.innertube.StreamResolver
import java.io.File

internal fun appDataDir(): File {
    val base = System.getenv("APPDATA") ?: System.getProperty("user.home")
    return File(base, "Sonorix").apply { mkdirs() }
}

/** The YouTube Music session, kept as the Cookie header the user pasted in. */
object Session {
    private val file get() = File(appDataDir(), "session.txt")

    fun restore() {
        Innertube.cookie = file.takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }
    }

    fun signIn(cookieHeader: String) {
        val value = cookieHeader.trim().removePrefix("Cookie:").trim()
        file.writeText(value)
        Innertube.cookie = value
        StreamResolver.onSessionChanged()
    }

    fun signOut() {
        file.delete()
        Innertube.cookie = null
        StreamResolver.onSessionChanged()
    }
}
