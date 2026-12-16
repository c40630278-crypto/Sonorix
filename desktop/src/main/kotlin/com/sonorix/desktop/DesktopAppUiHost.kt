package com.sonorix.desktop

import androidx.compose.runtime.Composable
import com.sonorix.androidx.data.settings.LibrarySort
import com.sonorix.androidx.ui.AppUiHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the shared pages ask of the app around them, answered from defaults. */
class DesktopAppUiHost : AppUiHost {
    override val swipeToPlayNext: StateFlow<Boolean> = MutableStateFlow(false)
    override val pinnedPlaylists: StateFlow<List<String>> = MutableStateFlow(emptyList())
    override val librarySort: StateFlow<LibrarySort> = MutableStateFlow(LibrarySort.DEFAULT)

    @Composable
    override fun downloadedIds(): Set<String> = emptySet()
}
