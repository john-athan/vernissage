package dev.kaleve.vernissage.ui

import android.graphics.Bitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.kaleve.vernissage.R
import dev.kaleve.vernissage.paint.PAPER
import dev.kaleve.vernissage.paint.Stroke
import dev.kaleve.vernissage.paint.drawStrokes

/** A gallery by day, the same gallery after closing time. */
data class Pal(val night: Boolean, val wall: Int, val text: Int, val muted: Int, val gold: Int, val red: Int, val card: Int)

val DAY = Pal(false, 0xFFEDE6D8.toInt(), 0xFF2B2520.toInt(), 0xFF7A6E62.toInt(), 0xFFA8824A.toInt(), 0xFFA6372A.toInt(), 0xFFF6F1E7.toInt())
val NIGHT = Pal(true, 0xFF1C1916.toInt(), 0xFFEFE6D6.toInt(), 0xFFA39784.toInt(), 0xFFC9A46A.toInt(), 0xFFD86A50.toInt(), 0xFF27231F.toInt())

val LocalPal = staticCompositionLocalOf { DAY }

fun col(argb: Int) = Color(argb)

@OptIn(ExperimentalTextApi::class)
private fun face(w: Int, italic: Boolean = false) = Font(R.font.alegreya, FontWeight(w), if (italic) FontStyle.Italic else FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Alegreya = FontFamily(face(400), face(500), face(700), face(800))

@Composable
fun T(text: String, size: TextUnit = 18.sp, modifier: Modifier = Modifier, weight: Int = 400, color: Int = LocalPal.current.text,
      align: TextAlign = TextAlign.Start, italic: Boolean = false, lines: Float = 1.3f) =
    BasicText(text, modifier, TextStyle(color = col(color), fontSize = size, fontFamily = Alegreya, fontWeight = FontWeight(weight),
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, textAlign = align, lineHeight = size * lines))

/** The main action: a red museum label. */
@Composable
fun Act(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val pal = LocalPal.current
    Box(modifier.heightIn(min = 52.dp).background(col(if (enabled) pal.red else pal.muted))
        .clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 22.dp, vertical = 12.dp), Alignment.Center) {
        T(text, 19.sp, weight = 700, color = PAPER, align = TextAlign.Center)
    }
}

/** A quieter action: words with a gold rule beneath. */
@Composable
fun Word(text: String, modifier: Modifier = Modifier, size: TextUnit = 18.sp, color: Int = LocalPal.current.text, enabled: Boolean = true, onClick: () -> Unit) {
    val gold = col(LocalPal.current.gold)
    Box(modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick), Alignment.CenterStart) {
        T(text, size, Modifier.drawBehind { drawRect(gold, Offset(0f, this.size.height + 2.dp.toPx()), androidx.compose.ui.geometry.Size(this.size.width, 1.5f.dp.toPx())) },
            weight = 500, color = if (enabled) color else LocalPal.current.muted)
    }
}

/** A gilt frame with a white mat. */
@Composable
fun Frame(modifier: Modifier = Modifier, thick: Dp = 7.dp, content: @Composable () -> Unit) {
    val pal = LocalPal.current
    Box(modifier.background(col(pal.gold)).padding(thick).border(1.dp, col(0x55000000)).background(col(PAPER)).padding(thick * 0.8f)) { content() }
}

/** Opens a picture large; provided by the app, so every framed picture can be tapped. */
val LocalZoom = staticCompositionLocalOf<(Bitmap) -> Unit> { {} }

@Composable
fun Picture(b: Bitmap?, side: Dp, modifier: Modifier = Modifier) {
    val zoom = LocalZoom.current
    // [side] is the height; a portrait sheet hangs as narrow as it was drawn.
    val ratio = if (b != null) b.width.toFloat() / b.height else 1f
    Frame(modifier.height(side).aspectRatio(ratio).then(if (b != null) Modifier.clickable(role = Role.Image, onClickLabel = stringResource(R.string.enlarge)) { zoom(b) } else Modifier)) {
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize())
    }
}

/**
 * The drawing sheet. Strokes are kept as fractions of the sheet's width, so the
 * critic gets the same picture at any size. One finger draws; two fingers zoom
 * (up to 4x) and pan, and drop the stroke they interrupted.
 */
@Composable
fun Pad(strokes: SnapshotStateList<Stroke>, ink: Int, width: Float, modifier: Modifier = Modifier) {
    var tick by remember { mutableIntStateOf(0) }
    val live = remember { ArrayList<Float>() }
    var drawing by remember { androidx.compose.runtime.mutableStateOf(false) }
    var scale by remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var pan by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
    Canvas(modifier.clipToBounds().systemGestureExclusion().background(col(PAPER)).pointerInput(ink, width) {
        val w = size.width.toFloat(); val h = size.height.toFloat()
        fun keep(o: Offset, k: Float) = Offset(o.x.coerceIn(w - w * k, 0f), o.y.coerceIn(h - h * k, 0f))
        fun add(o: Offset) {
            live.add(((o.x - pan.x) / scale / w).coerceIn(0f, 1f)); live.add(((o.y - pan.y) / scale / w).coerceIn(0f, h / w))
        }
        awaitEachGesture {
            val down = awaitFirstDown(); down.consume()
            live.clear(); add(down.position); drawing = true; tick++
            var pinching = false
            while (true) {
                val ev = awaitPointerEvent()
                val pressed = ev.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    if (!pinching) { pinching = true; live.clear(); drawing = false; tick++ }
                    val (p1, p2) = pressed
                    val c = (p1.position + p2.position) / 2f; val pc = (p1.previousPosition + p2.previousPosition) / 2f
                    val d = (p1.position - p2.position).getDistance(); val pd = (p1.previousPosition - p2.previousPosition).getDistance()
                    val k = (scale * if (pd > 0f) d / pd else 1f).coerceIn(1f, 4f)
                    // The point under the fingers stays under them while the sheet scales and follows them.
                    pan = keep(c - (pc - pan) * (k / scale), k); scale = k
                    ev.changes.forEach { it.consume() }; tick++
                } else if (!pinching) {
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    ch.historical.forEach { add(it.position) }
                    add(ch.position); ch.consume(); tick++
                    if (!ch.pressed) break
                }
                if (ev.changes.none { it.pressed }) break
            }
            if (!pinching && live.size >= 2) strokes.add(Stroke(ink, width, live.toFloatArray()))
            live.clear(); drawing = false; tick++
        }
    }) {
        tick
        drawIntoCanvas { c ->
            val all = if (drawing && live.size >= 2) strokes + Stroke(ink, width, live.toFloatArray()) else strokes
            c.nativeCanvas.save(); c.nativeCanvas.translate(pan.x, pan.y); c.nativeCanvas.scale(scale, scale)
            drawStrokes(c.nativeCanvas, all, size.width)
            c.nativeCanvas.restore()
        }
    }
}

/** Recognition as three dots, filled for each point. */
@Composable
fun Dots(n: Int, max: Int = 3) {
    val pal = LocalPal.current
    T("●".repeat(n) + "○".repeat(max - n), 18.sp, color = pal.gold)
}
