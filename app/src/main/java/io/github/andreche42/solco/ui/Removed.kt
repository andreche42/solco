package io.github.andreche42.solco.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Collection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Takes discs out of the collection, with a moment to think again that outlives the page of the disc. */
class Removed(
    private val collection: Collection,
    private val scope: CoroutineScope,
    val snackbar: SnackbarHostState,
    private val message: (String) -> String,
    private val undo: () -> String,
) {
    fun remove(album: Album) {
        scope.launch {
            val gone = collection.remove(album.disc.id) ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            val answer = snackbar.showSnackbar(message(gone.disc.title), undo(), duration = SnackbarDuration.Long)
            if (answer == SnackbarResult.ActionPerformed) collection.restore(gone)
        }
    }
}

val LocalRemoved = staticCompositionLocalOf<Removed> { error("No Removed here") }
