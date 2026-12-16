package com.sonorix.desktop

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.res.painterResource
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.sonorix.androidx.data.innertube.InnerTubeXResolver
import com.sonorix.androidx.ui.AppUi
import java.io.File
import java.util.Properties

/** The remote player config, kept in a properties file beside the app's data. */
private class FileConfigStore(private val file: File) : InnerTubeXResolver.ConfigStore {
    private val props = Properties().apply { if (file.isFile) file.inputStream().use(::load) }

    @Synchronized private fun save() = file.outputStream().use { props.store(it, "Sonorix") }
    override fun getString(key: String): String? = props.getProperty(key)
    override fun getLong(key: String): Long? = props.getProperty(key)?.toLongOrNull()
    @Synchronized override fun putString(key: String, value: String) { props.setProperty(key, value); save() }
    @Synchronized override fun putLong(key: String, value: Long) { props.setProperty(key, value.toString()); save() }
}

fun main() {
    val dir = appDataDir()
    InnerTubeXResolver.init(dir, FileConfigStore(File(dir, "config.properties")), null)
    Session.restore()
    AppUi.install(DesktopAppUiHost())

    application {
        setSingletonImageLoaderFactory { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory()) }
                .build()
        }
        val state: WindowState = rememberWindowState(width = 1280.dp, height = 820.dp)
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            title = "Sonorix",
            icon = painterResource("icon.png"),
        ) {
            DesktopApp(onExit = ::exitApplication)
        }
    }
}
