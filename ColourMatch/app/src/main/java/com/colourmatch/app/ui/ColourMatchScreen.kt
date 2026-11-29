@file:OptIn(ExperimentalMaterial3Api::class)

package com.colourmatch.app.ui

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.colourmatch.app.Garment
import com.colourmatch.app.ImageTools
import com.colourmatch.app.MatchViewModel
import com.colourmatch.app.Slot
import com.colourmatch.app.colour.ColourMath
import com.colourmatch.app.colour.ColourNames
import com.colourmatch.app.colour.TieAdvisor
import com.colourmatch.app.colour.Verdict
import kotlin.math.min

@Composable
fun ColourMatchScreen(vm: MatchViewModel = viewModel()) {
    Scaffold(topBar = { TopAppBar(title = { Text("Colour Match") }) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GarmentCard(
                title = "1. Your suit",
                hint = "Photograph the suit in daylight, filling the frame with fabric. " +
                    "The main colour is picked automatically; tap the photo to choose an exact spot.",
                garment = vm.suit,
                slot = Slot.SUIT,
                vm = vm,
            )

            vm.suit.colour?.let { SuggestionsCard(it) }

            GarmentCard(
                title = "2. Tie to check",
                hint = "In the shop, photograph a tie and tap it. Your suit colour is remembered, " +
                    "so you can check as many ties as you like.",
                garment = vm.tie,
                slot = Slot.TIE,
                vm = vm,
            )

            val suit = vm.suit.colour
            val tie = vm.tie.colour
            if (suit != null && tie != null) ResultCard(suit, tie)

            TipsCard()
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ------------------------------------------------------------------ garment card

private enum class TapMode { COLOUR, WHITE }

@Composable
private fun GarmentCard(title: String, hint: String, garment: Garment, slot: Slot, vm: MatchViewModel) {
    val context = LocalContext.current
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var tapMode by remember { mutableStateOf(TapMode.COLOUR) }
    var editingHex by remember { mutableStateOf(false) }

    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) {
            tapMode = TapMode.COLOUR
            vm.loadPhoto(slot, uri)
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            tapMode = TapMode.COLOUR
            vm.loadPhoto(slot, uri)
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val uri = ImageTools.newCameraUri(context)
                    cameraUri = uri
                    try {
                        takePicture.launch(uri)
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Take photo") }
                OutlinedButton(onClick = {
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text("Choose photo") }
            }

            if (garment.loading) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            garment.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            val bitmap = garment.bitmap
            if (bitmap != null && !garment.loading) {
                PhotoPicker(
                    bitmap = bitmap,
                    marker = garment.marker,
                    markerColour = garment.rawColour,
                    onPick = { x, y ->
                        if (tapMode == TapMode.WHITE) {
                            vm.pickWhiteAt(slot, x, y)
                            tapMode = TapMode.COLOUR
                        } else {
                            vm.pickColourAt(slot, x, y)
                        }
                    },
                )
                Text(
                    if (tapMode == TapMode.WHITE) {
                        "Now tap something white or light grey in the photo (shirt, price tag, paper)."
                    } else {
                        "Tap to pick a colour. Long-press and drag to fine-tune."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (tapMode == TapMode.WHITE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = tapMode == TapMode.WHITE || garment.whiteRef != null,
                        onClick = {
                            tapMode = if (tapMode == TapMode.WHITE) TapMode.COLOUR else TapMode.WHITE
                        },
                        label = {
                            Text(if (garment.whiteRef != null) "Lighting corrected ✓" else "Correct for lighting")
                        },
                    )
                    if (garment.whiteRef != null) {
                        TextButton(onClick = { vm.resetWhite(slot) }) { Text("Undo") }
                    }
                }
            }

            val colour = garment.colour
            if (colour != null) {
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Swatch(colour, 56)
                    Column(Modifier.weight(1f)) {
                        Text(ColourNames.nameOf(colour), style = MaterialTheme.typography.titleMedium)
                        Text(ColourMath.toHex(colour), fontFamily = FontFamily.Monospace)
                        if (bitmap == null && slot == Slot.SUIT) {
                            Text("Saved from last time", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    TextButton(onClick = { editingHex = true }) { Text("Edit") }
                    TextButton(onClick = { vm.clear(slot); tapMode = TapMode.COLOUR }) { Text("Clear") }
                }
            } else if (!garment.loading) {
                TextButton(onClick = { editingHex = true }) { Text("Or enter a hex colour code") }
            }
        }
    }

    if (editingHex) {
        HexDialog(
            initial = garment.colour?.let(ColourMath::toHex) ?: "#",
            onDismiss = { editingHex = false },
            onConfirm = {
                vm.setManualColour(slot, it)
                editingHex = false
            },
        )
    }
}

@Composable
private fun PhotoPicker(bitmap: Bitmap, marker: Offset?, markerColour: Int?, onPick: (Float, Float) -> Unit) {
    val image: ImageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val currentOnPick by rememberUpdatedState(onPick)

    // Maps between screen positions and bitmap pixels for an image drawn with ContentScale.Fit.
    fun layout(): Triple<Float, Float, Float> {
        val scale = min(boxSize.width / bitmap.width.toFloat(), boxSize.height / bitmap.height.toFloat())
        val left = (boxSize.width - bitmap.width * scale) / 2f
        val top = (boxSize.height - bitmap.height * scale) / 2f
        return Triple(scale, left, top)
    }

    fun toBitmap(p: Offset): Offset? {
        if (boxSize == IntSize.Zero) return null
        val (scale, left, top) = layout()
        val x = (p.x - left) / scale
        val y = (p.y - top) / scale
        return if (x in 0f..bitmap.width - 1f && y in 0f..bitmap.height - 1f) Offset(x, y) else null
    }

    Box(
        Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onSizeChanged { boxSize = it }
            .pointerInput(bitmap) {
                detectTapGestures { p -> toBitmap(p)?.let { currentOnPick(it.x, it.y) } }
            }
            .pointerInput(bitmap) {
                detectDragGesturesAfterLongPress { change, _ ->
                    change.consume()
                    toBitmap(change.position)?.let { currentOnPick(it.x, it.y) }
                }
            },
    ) {
        Image(image, contentDescription = "Photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        if (marker != null) {
            Canvas(Modifier.fillMaxSize()) {
                val (scale, left, top) = layout()
                val c = Offset(left + marker.x * scale, top + marker.y * scale)
                val r = 16.dp.toPx()
                markerColour?.let { drawCircle(Color(it), r, c) }
                drawCircle(Color.White, r, c, style = Stroke(3.dp.toPx()))
                drawCircle(Color.Black, r + 2.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
            }
        }
    }
}

@Composable
private fun HexDialog(initial: String, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val parsed = ColourMath.parseHex(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Colour code") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(7) },
                    label = { Text("Hex, e.g. #1D2B4A") },
                    singleLine = true,
                    isError = text.length > 1 && parsed == null,
                    modifier = Modifier.weight(1f),
                )
                if (parsed != null) Swatch(parsed, 40)
            }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onConfirm) }) { Text("Use colour") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ------------------------------------------------------------------ suggestions

@Composable
private fun SuggestionsCard(suit: Int) {
    val suggestions = remember(suit) { TieAdvisor.suggestionsFor(suit) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tie colours to look for", style = MaterialTheme.typography.titleLarge)
            Text(
                "Suggestions for a ${ColourNames.nameOf(suit).lowercase()} suit:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            suggestions.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TiePreview(suit, s.colour, Modifier.size(width = 44.dp, height = 52.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                ColourMath.toHex(s.colour),
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(s.why, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ result

@Composable
private fun ResultCard(suit: Int, tie: Int) {
    val result = remember(suit, tie) { TieAdvisor.evaluate(suit, tie) }
    val verdictColour = when (result.verdict) {
        Verdict.GREAT -> Color(0xFF2E7D32)
        Verdict.GOOD -> Color(0xFF689F38)
        Verdict.BOLD -> Color(0xFFEF6C00)
        Verdict.AVOID -> Color(0xFFC62828)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Does it match?", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TiePreview(suit, tie, Modifier.size(width = 110.dp, height = 130.dp))
                Column {
                    Text(
                        "${result.score}",
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = verdictColour,
                    )
                    Text(result.verdict.label, style = MaterialTheme.typography.titleMedium, color = verdictColour)
                    Text(
                        "${ColourNames.nameOf(tie)} tie with ${ColourNames.nameOf(suit).lowercase()} suit",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            result.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** A little drawing of a suit, white shirt and tie, to preview the combination. */
@Composable
private fun TiePreview(suit: Int, tie: Int, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(8.dp))) {
        val w = size.width
        val h = size.height
        drawRect(Color(suit))
        val shirt = Path().apply {
            moveTo(0.28f * w, 0f); lineTo(0.72f * w, 0f); lineTo(0.5f * w, 0.8f * h); close()
        }
        drawPath(shirt, Color(0xFFF7F7F7))
        val knot = Path().apply {
            moveTo(0.43f * w, 0.02f * h); lineTo(0.57f * w, 0.02f * h)
            lineTo(0.545f * w, 0.14f * h); lineTo(0.455f * w, 0.14f * h); close()
        }
        val blade = Path().apply {
            moveTo(0.455f * w, 0.14f * h); lineTo(0.545f * w, 0.14f * h)
            lineTo(0.6f * w, 0.66f * h); lineTo(0.5f * w, 0.76f * h); lineTo(0.4f * w, 0.66f * h); close()
        }
        drawPath(knot, Color(tie))
        drawPath(blade, Color(tie))
    }
}

@Composable
private fun Swatch(colour: Int, sizeDp: Int) {
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(colour))
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

// ------------------------------------------------------------------ tips

@Composable
private fun TipsCard() {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Tips for accurate colours", style = MaterialTheme.typography.titleMedium)
            listOf(
                "Photograph in natural daylight where possible, and don't use the flash.",
                "Shop lighting is often warm or yellow. Use \"Correct for lighting\" and tap a white shirt or price tag in the same photo.",
                "Fill the frame with the fabric and avoid shadows and shiny highlights.",
                "Phone screens show colours slightly differently, so treat the result as a strong guide rather than a guarantee.",
            ).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
