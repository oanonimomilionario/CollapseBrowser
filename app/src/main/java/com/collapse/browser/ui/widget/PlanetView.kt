package com.collapse.browser.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.PathParser
import com.collapse.browser.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * O planeta do Collapse Browser, desenhado em Canvas.
 *
 * [explosion] = 0 → planetinha Terra fofo, com rostinho.
 * [explosion] = 1 → planeta rachado em pedaços, núcleo verde-limão brilhando e detritos.
 * Valores intermediários formam a animação do colapso; [shockwave] desenha a onda de choque.
 *
 * Toda a geometria usa um espaço de 108×108 (o mesmo do ícone do app), centro 54,54.
 */
class PlanetView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    /** 0 = inteiro, 1 = explodido (aceita um pouco acima de 1 para a "respiração"). */
    var explosion: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    /** 0..1: progresso da onda de choque (0 = sem onda). */
    var shockwave: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    private val ocean = path("M54,30a24,24 0 1,1 0,48a24,24 0 1,1 0,-48z")
    private val lands = listOf(
        "M31,45 C33,37 42,33 49,35.5 C54,37.5 52.5,43 47.5,44 C43,45 44,50 39,51.5 C34.5,53 30,50 31,45 Z",
        "M63,36.5 C69.5,36 76.5,41.5 77.5,49 C78.2,54.5 74.5,57.5 71,55 C68,53 64.5,54 62.5,50.5 C60.5,47 58.5,37.5 63,36.5 Z",
        "M42,70 C46.5,65.5 56,65.5 62,69 C66.5,71.5 64,77.5 56,78.8 C48.5,80 39,76 42,70 Z"
    ).map { path(it) }
    private val shine = path("M35.5,47 A20,20 0 0,1 45.5,35.5")
    private val blush = path("M39.5,61.5a3.2,1.9 0 1,0 6.4,0a3.2,1.9 0 1,0 -6.4,0z M62.1,61.5a3.2,1.9 0 1,0 6.4,0a3.2,1.9 0 1,0 -6.4,0z")
    private val eyes = path("M44.6,56.5a2.6,2.6 0 1,0 5.2,0a2.6,2.6 0 1,0 -5.2,0z M58.2,56.5a2.6,2.6 0 1,0 5.2,0a2.6,2.6 0 1,0 -5.2,0z")
    private val smile = path("M50.5,62 Q54,65.5 57.5,62")

    private val pieces: List<Piece> = buildPieces()

    private val oceanPaint = fill(OCEAN_COLOR)
    private val landPaint = fill(LIME)
    private val facePaint = fill(FACE_COLOR)
    private val blushPaint = fill(BLUSH_COLOR)
    private val shinePaint = stroke(Color.WHITE, 2.4f)
    private val smilePaint = stroke(FACE_COLOR, 2f)
    private val crackPaint = stroke(LIME, 1.1f)
    private val shockPaint = stroke(LIME, 2f)
    private val debrisPaint = fill(LIME)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.PlanetView)
            explosion = a.getFloat(R.styleable.PlanetView_planetExplosion, 0f)
            a.recycle()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val half = min(width, height) / 2f
        if (half <= 0f) return
        val scale = half / 54f
        val e = explosion.coerceAtLeast(0f)

        canvas.save()
        canvas.translate(width / 2f - 54f * scale, height / 2f - 54f * scale)
        canvas.scale(scale, scale)

        if (e <= 0.001f) {
            drawBody(canvas, 1f)
        } else {
            drawCore(canvas, e)
            val faceAlpha = (1f - e * 4f).coerceIn(0f, 1f)
            val glow = (e * 2f).coerceAtMost(1f)
            for (p in pieces) {
                canvas.save()
                canvas.translate(p.dirX * e * p.distance, p.dirY * e * p.distance)
                canvas.rotate(e * p.rotation, p.pivotX, p.pivotY)
                canvas.save()
                canvas.clipPath(p.path)
                drawBody(canvas, faceAlpha)
                canvas.restore()
                canvas.save()
                canvas.clipPath(ocean)
                crackPaint.alpha = (glow * 230).toInt()
                canvas.drawPath(p.path, crackPaint)
                canvas.restore()
                canvas.restore()
            }
            drawDebris(canvas, e)
        }
        if (shockwave > 0f && shockwave < 1f) {
            shockPaint.alpha = ((1f - shockwave) * 255).toInt()
            shockPaint.strokeWidth = 2.2f * (1f - shockwave)
            canvas.drawCircle(54f, 54f, 24f + shockwave * 34f, shockPaint)
        }
        canvas.restore()
    }

    private fun drawBody(canvas: Canvas, faceAlpha: Float) {
        canvas.drawPath(ocean, oceanPaint)
        canvas.save()
        canvas.clipPath(ocean)
        for (land in lands) canvas.drawPath(land, landPaint)
        canvas.restore()
        shinePaint.alpha = 190
        canvas.drawPath(shine, shinePaint)
        if (faceAlpha > 0f) {
            blushPaint.alpha = (faceAlpha * 180).toInt()
            facePaint.alpha = (faceAlpha * 255).toInt()
            smilePaint.alpha = (faceAlpha * 255).toInt()
            canvas.drawPath(blush, blushPaint)
            canvas.drawPath(eyes, facePaint)
            canvas.drawPath(smile, smilePaint)
        }
    }

    private fun drawCore(canvas: Canvas, e: Float) {
        val radius = 4f + min(e, 1f) * 13f
        corePaint.shader = RadialGradient(
            54f, 54f, radius,
            intArrayOf(CORE_HOT, LIME, LIME and 0x00FFFFFF),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP
        )
        corePaint.alpha = ((e * 2f).coerceAtMost(1f) * 255).toInt()
        canvas.drawCircle(54f, 54f, radius, corePaint)
    }

    private fun drawDebris(canvas: Canvas, e: Float) {
        val alpha = ((e * 1.5f).coerceAtMost(1f) * 255).toInt()
        for (k in 0 until DEBRIS) {
            val angle = Math.toRadians((k * 360.0 / DEBRIS) + (k * 37 % 17))
            val dist = 27f + e * (10f + (k % 4) * 5f)
            val r = 0.7f + (k % 3) * 0.45f
            debrisPaint.color = DEBRIS_COLORS[k % DEBRIS_COLORS.size]
            debrisPaint.alpha = alpha
            canvas.drawCircle(
                54f + dist * cos(angle).toFloat(),
                54f + dist * sin(angle).toFloat(),
                r,
                debrisPaint
            )
        }
    }

    // ------------------------------------------------------------------ geometria dos pedaços

    private class Piece(
        val path: Path,
        val dirX: Float,
        val dirY: Float,
        val pivotX: Float,
        val pivotY: Float,
        val distance: Float,
        val rotation: Float
    )

    private fun crack(boundary: Float, sign: Int): List<Pair<Float, Float>> =
        CRACK_JITTER.map { (radius, jitter) ->
            val a = Math.toRadians((boundary + jitter * sign).toDouble())
            Pair(54f + radius * cos(a).toFloat(), 54f + radius * sin(a).toFloat())
        }

    private fun buildPieces(): List<Piece> {
        val arcRect = RectF(54f - 33f, 54f - 33f, 54f + 33f, 54f + 33f)
        return BOUNDARIES.indices.map { i ->
            val start = BOUNDARIES[i]
            val next = (i + 1) % BOUNDARIES.size
            val end = BOUNDARIES[next] + if (next == 0) 360f else 0f
            val c0 = crack(BOUNDARIES[i], if (i % 2 == 0) 1 else -1)
            val c1 = crack(BOUNDARIES[next], if (next % 2 == 0) 1 else -1)
            val path = Path().apply {
                moveTo(c0[0].first, c0[0].second)
                for (k in 1 until c0.size) lineTo(c0[k].first, c0[k].second)
                arcTo(arcRect, start, end - start, false)
                for (k in c1.size - 2 downTo 0) lineTo(c1[k].first, c1[k].second)
                close()
            }
            val mid = Math.toRadians(((start + end) / 2f).toDouble())
            val dx = cos(mid).toFloat()
            val dy = sin(mid).toFloat()
            Piece(path, dx, dy, 54f + 12f * dx, 54f + 12f * dy, DISTANCES[i], ROTATIONS[i])
        }
    }

    private fun path(data: String): Path = PathParser.createPathFromPathData(data)

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private companion object {
        const val OCEAN_COLOR = 0xFF8B5CF6.toInt()
        const val LIME = 0xFFC6FF4D.toInt()
        const val FACE_COLOR = 0xFF1A1033.toInt()
        const val BLUSH_COLOR = 0xFFF0ABFC.toInt()
        const val CORE_HOT = 0xFFF7FFE0.toInt()
        const val DEBRIS = 14
        val DEBRIS_COLORS = intArrayOf(LIME, 0xFFA78BFA.toInt(), Color.WHITE)
        val BOUNDARIES = floatArrayOf(-95f, -28f, 22f, 88f, 152f, 205f)
        val DISTANCES = floatArrayOf(11f, 13f, 10f, 12f, 11f, 13f)
        val ROTATIONS = floatArrayOf(-14f, 10f, -8f, 16f, -12f, 9f)
        val CRACK_JITTER = listOf(0f to 0f, 9f to 8f, 18f to -7f, 33f to 0f)
    }
}
