package dev.kaleve.vernissage.paint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import java.io.ByteArrayOutputStream

/** One stroke; points and width are fractions of the sheet's side, so any size can be rendered. */
class Stroke(val color: Int, val width: Float, val xy: FloatArray)

const val PAPER = 0xFFFFFDF8.toInt()

/** The inks on offer; the last one is the paper itself, an eraser. */
val INKS = intArrayOf(
    0xFF1F1B18.toInt(), 0xFFC0392B.toInt(), 0xFFE67E22.toInt(), 0xFFF1C40F.toInt(),
    0xFF2E8B57.toInt(), 0xFF2E6FD0.toInt(), 0xFF8E44AD.toInt(), 0xFF8B5A2B.toInt(), PAPER,
)
val WIDTHS = floatArrayOf(0.009f, 0.02f, 0.045f)

/** A smoothed path through the stroke's points, scaled to [side] pixels. */
fun strokePath(s: Stroke, side: Float, into: Path = Path()): Path {
    val p = s.xy; into.reset()
    if (p.size < 2) return into
    into.moveTo(p[0] * side, p[1] * side)
    if (p.size == 2) { into.lineTo(p[0] * side + 0.01f, p[1] * side); return into }
    var i = 2
    while (i < p.size - 2) {
        val mx = (p[i] + p[i + 2]) / 2; val my = (p[i + 1] + p[i + 3]) / 2
        into.quadTo(p[i] * side, p[i + 1] * side, mx * side, my * side); i += 2
    }
    into.lineTo(p[p.size - 2] * side, p[p.size - 1] * side)
    return into
}

fun drawStrokes(c: Canvas, strokes: List<Stroke>, side: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    val path = Path()
    for (s in strokes) { paint.color = s.color; paint.strokeWidth = s.width * side; c.drawPath(strokePath(s, side, path), paint) }
}

/** The sheet [px] wide; [aspect] is its height over its width, as the pad had it on screen. */
fun render(strokes: List<Stroke>, px: Int, aspect: Float = 1f): Bitmap =
    Bitmap.createBitmap(px, Math.round(px * aspect), Bitmap.Config.ARGB_8888).also { b -> Canvas(b).apply { drawColor(PAPER); drawStrokes(this, strokes, px.toFloat()) } }

fun Bitmap.png(): ByteArray = ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

/** Two drawings side by side, labelled A and B, the way the critic is shown them. */
fun pair(a: Bitmap, b: Bitmap): Bitmap {
    val s = 512
    val h = Math.round(s * a.height.toFloat() / a.width)
    val out = Bitmap.createBitmap(2 * s, h, Bitmap.Config.ARGB_8888)
    Canvas(out).apply {
        drawColor(android.graphics.Color.WHITE)
        drawBitmap(Bitmap.createScaledBitmap(a, s, h, true), 0f, 0f, null)
        drawBitmap(Bitmap.createScaledBitmap(b, s, h, true), s.toFloat(), 0f, null)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 4f; color = android.graphics.Color.GRAY }
        drawLine(s.toFloat(), 0f, s.toFloat(), h.toFloat(), p)
        p.textSize = 40f; p.color = 0xFFC0392B.toInt(); p.typeface = Typeface.DEFAULT_BOLD
        drawText("A", 14f, 44f, p); drawText("B", s + 14f, 44f, p)
    }
    return out
}

/** True if nothing was drawn, or only with the eraser. */
fun blank(strokes: List<Stroke>) = strokes.none { it.color != PAPER }
