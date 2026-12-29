package io.github.andreche42.solco.ui

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.andreche42.solco.data.Album
import io.github.andreche42.solco.data.Barcode
import io.github.andreche42.solco.data.Disc
import io.github.andreche42.solco.data.Format
import io.github.andreche42.solco.data.Found
import io.github.andreche42.solco.data.Match
import io.github.andreche42.solco.solco
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface Scan {
    /** Waiting for a barcode. */
    data object Ready : Scan
    data class Looking(val code: String) : Scan
    data class Added(val disc: Disc) : Scan
    data class Already(val disc: Disc) : Scan
    data class Choose(val code: String, val found: List<Found>) : Scan
    data class NotFound(val code: String) : Scan
    data class Offline(val code: String, val retry: () -> Unit) : Scan
}

/** From a barcode to a disc in the collection. */
class ScanModel(app: Application) : AndroidViewModel(app) {
    private val collection = app.solco.collection
    private val archive = app.solco.archive

    private val mutableState = MutableStateFlow<Scan>(Scan.Ready)
    val state = mutableState.asStateFlow()

    private var handled: String? = null
    private var seen: String? = null
    private var seenAt = 0L
    private var work: Job? = null

    /** Called for every picture with a barcode in it. */
    fun onSeen(raw: String) {
        val code = Barcode.clean(raw) ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - seenAt > AWAY_MS) handled = null // taken away and brought back: it's meant
        seenAt = now
        val twice = code == seen // a misread rarely repeats itself
        seen = code
        val busy = state.value is Scan.Looking || state.value is Scan.Choose
        if (twice && !busy && code != handled) lookUp(code)
    }

    /** @return false when the digits can't be a barcode */
    fun onTyped(raw: String): Boolean {
        lookUp(Barcode.clean(raw) ?: return false)
        return true
    }

    private fun lookUp(code: String) {
        handled = code
        attempt(code, { lookUp(code) }) {
            val mine = collection.withBarcode(code)
            if (mine != null) return@attempt Scan.Already(mine)
            when (val match = archive.byBarcode(code)) {
                Match.None -> Scan.NotFound(code)
                is Match.Many -> Scan.Choose(code, match.found)
                is Match.One -> add(match.found, match.found.format!!, code)
            }
        }
    }

    fun choose(code: String, found: Found, format: Format) {
        attempt(code, { choose(code, found, format) }) { add(found, format, code) }
    }

    private suspend fun add(found: Found, format: Format, code: String): Scan =
        collection.withRelease(found.releaseId)?.let { Scan.Already(it) }
            ?: Scan.Added(collection.add(archive.album(found, format, code)))

    private fun attempt(code: String, retry: () -> Unit, action: suspend () -> Scan) {
        work?.cancel()
        mutableState.value = Scan.Looking(code)
        work = viewModelScope.launch {
            mutableState.value = try {
                action()
            } catch (e: IOException) {
                Log.w("Solco", "Can't look up $code", e)
                Scan.Offline(code, retry)
            }
        }
    }

    fun undo(disc: Disc) {
        viewModelScope.launch { collection.remove(disc.id) }
        reset()
    }

    /** Back to waiting. The code just handled is ignored while it stays in front of the camera. */
    fun reset() {
        work?.cancel()
        mutableState.value = Scan.Ready
    }

    private companion object {
        const val AWAY_MS = 1500L
    }
}
