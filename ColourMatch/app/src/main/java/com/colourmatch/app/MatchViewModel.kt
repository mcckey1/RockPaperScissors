package com.colourmatch.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.colourmatch.app.colour.ColourMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Slot { SUIT, TIE }

/** One item of clothing: its photo, the colour picked from it and optional lighting correction. */
data class Garment(
    val bitmap: Bitmap? = null,
    /** Colour as it appears in the photo. */
    val rawColour: Int? = null,
    /** How something white looks under this photo's lighting, if the user calibrated. */
    val whiteRef: Int? = null,
    /** Where in the bitmap the colour was picked (bitmap pixels), for the on-screen marker. */
    val marker: Offset? = null,
    val loading: Boolean = false,
    val error: String? = null,
) {
    /** The colour used for matching, with lighting correction applied. */
    val colour: Int?
        get() = rawColour?.let { c -> whiteRef?.let { ColourMath.applyWhiteBalance(c, it) } ?: c }
}

class MatchViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("colour_match", Context.MODE_PRIVATE)

    var suit by mutableStateOf(
        Garment(rawColour = if (prefs.contains(KEY_SUIT)) prefs.getInt(KEY_SUIT, 0) else null),
    )
        private set

    var tie by mutableStateOf(Garment())
        private set

    fun get(slot: Slot) = if (slot == Slot.SUIT) suit else tie

    private fun set(slot: Slot, g: Garment) {
        if (slot == Slot.SUIT) {
            suit = g
            // Remember the suit colour so it is still there when you open the app in the shop.
            val c = g.colour
            prefs.edit().apply { if (c != null) putInt(KEY_SUIT, c) else remove(KEY_SUIT) }.apply()
        } else {
            tie = g
        }
    }

    fun loadPhoto(slot: Slot, uri: Uri) {
        val previous = get(slot)
        set(slot, previous.copy(loading = true, error = null))
        viewModelScope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) { ImageTools.load(getApplication(), uri) }
                val colour = withContext(Dispatchers.Default) { ImageTools.dominantColour(bitmap) }
                set(slot, Garment(bitmap = bitmap, rawColour = colour))
            } catch (e: Exception) {
                set(slot, previous.copy(loading = false, error = "Couldn't open that photo (${e.message ?: e.javaClass.simpleName})."))
            }
        }
    }

    /** Pick the garment colour at a point in the photo. */
    fun pickColourAt(slot: Slot, x: Float, y: Float) {
        val g = get(slot)
        val bitmap = g.bitmap ?: return
        set(slot, g.copy(rawColour = ImageTools.sampleAt(bitmap, x, y), marker = Offset(x, y)))
    }

    /** Tap on something white in the photo to correct for the lighting. */
    fun pickWhiteAt(slot: Slot, x: Float, y: Float) {
        val g = get(slot)
        val bitmap = g.bitmap ?: return
        set(slot, g.copy(whiteRef = ImageTools.sampleAt(bitmap, x, y)))
    }

    fun resetWhite(slot: Slot) = set(slot, get(slot).copy(whiteRef = null))

    fun setManualColour(slot: Slot, colour: Int) =
        set(slot, get(slot).copy(rawColour = colour, whiteRef = null, marker = null, error = null))

    fun clear(slot: Slot) = set(slot, Garment())

    private companion object {
        const val KEY_SUIT = "suit_colour"
    }
}
