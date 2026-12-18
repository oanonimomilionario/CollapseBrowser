package com.collapse.browser.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.PathParser
import com.collapse.browser.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * A Terra do Collapse Browser, em estilo desenho, desenhada em Canvas.
 *
 * [explosion]: 0 = Terra inteira; 0..0.3 = racha com fogo laranja e explosão em estrela;
 * 0.3..1 = os pedaços (com a "casca" marrom) se separam e o núcleo laranja aparece.
 * Acima de 1 os pedaços se afastam um pouco mais (usado na "respiração" da tela inicial).
 * [shockwave] desenha a onda de choque (0..1).
 *
 * Toda a geometria usa um espaço de 108×108 (o mesmo do ícone do app), centro 54,54.
 */
class PlanetView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var explosion: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    var shockwave: Float = 0f
        set(value) {
            field = value
            invalidate()
        }

    private class Piece(
        data: String,
        val dirX: Float,
        val dirY: Float,
        val pivotX: Float,
        val pivotY: Float,
        val distance: Float,
        val rotation: Float
    ) {
        val path: Path = PathParser.createPathFromPathData(data)
    }

    private val ocean = path("M54,30a24,24 0 1,1 0,48a24,24 0 1,1 0,-48z")
    private val lands = listOf(
        "M33,42 C34,36 40,32 46,32 C50,32 53,34 52,37 C51,40 47,39 46,42 C45,45 48,46 47,49 C46,52 42,51 40,54 C38,56 35,55 34,52 C33,49 32,46 33,42 Z",
        "M49.5,30.8 C52,30 55.5,30.6 55.6,32.2 C55.7,33.8 52.5,34.4 50.6,33.4 C49.4,32.8 48.8,31.4 49.5,30.8 Z",
        "M41,55 C44,54 46,56 48,57 C51,58 53,60 53,63 C53,67 50,70 49,73 C48,76 46,78 45,76 C44,73 45,69 44,66 C43,63 40,61 40,58 C40,56 40,55.5 41,55 Z",
        "M61,38 C62,35 65,33 68,34 C70,34.5 72,33 74,35 C75,37 73,39 71,39 C69,39 68,41 66,42 C64,43 62,42 61,40 Z",
        "M60,49 C61,46 65,45 69,46 C72,46.5 75,48 76,51 C77,54 74,56 73,59 C72,63 71,67 68,70 C66,72 64,71 64,68 C64,65 62,62 61,59 C60,56 59,52 60,49 Z",
        "M74.5,40 C77,38.5 80,40 80.5,44 C80.8,47 78.5,49 76.5,48 C75,47 76,44.5 74.8,42.5 Z"
    ).map { path(it) }
    private val shine = path("M36.5,45 A19,19 0 0,1 44,35.5")
    private val shineDot = path("M46.2,33.6a1.3,1.3 0 1,0 2.6,0a1.3,1.3 0 1,0 -2.6,0z")
    private val burstOuter = path("M83.40,59.96 L76.60,64.69 L75.28,71.33 L69.05,73.97 L67.74,86.13 L58.04,78.67 L52.18,76.93 L46.12,77.72 L33.42,86.65 L35.99,71.34 L36.36,64.22 L30.00,60.99 L14.04,55.67 L29.50,49.03 L35.66,45.33 L34.61,38.22 L30.65,23.02 L44.17,31.01 L50.33,31.58 L55.98,29.08 L65.13,20.51 L67.33,32.85 L73.48,35.23 L75.63,41.47 L83.19,45.50 L78.98,52.96 Z")
    private val burstInner = path("M78.26,58.92 L76.60,64.69 L71.56,68.30 L69.05,73.97 L65.34,80.50 L58.04,78.67 L52.50,72.92 L46.12,77.72 L37.02,80.93 L35.99,71.34 L39.45,62.43 L30.00,60.99 L21.03,55.37 L29.50,49.03 L38.87,46.85 L34.61,38.22 L34.74,28.44 L44.17,31.01 L50.97,35.51 L55.98,29.08 L63.18,26.37 L67.33,32.85 L70.08,38.52 L75.63,41.47 L78.09,46.99 L78.98,52.96 Z")
    private val pieces = listOf(
        Piece("M52.00,42.67 L53.40,43.14 L54.68,43.46 L56.13,42.57 L57.99,41.29 L59.73,41.29 L60.76,42.81 L61.41,44.52 L63.64,39.36 L69.97,37.42 L70.24,30.57 L74.93,27.21 L71.58,24.90 L67.98,23.01 L64.18,21.56 L60.24,20.58 L56.20,20.07 L52.14,20.05 L48.10,20.52 L50.77,25.81 L47.74,32.12 L52.35,36.95 Z", 0.2419f, -0.9703f, 59.37f, 32.81f, 13.0f, -16.0f),
        Piece("M61.41,44.52 L62.30,45.49 L63.33,46.33 L63.77,47.62 L63.49,49.20 L63.43,50.46 L64.51,51.32 L66.31,52.27 L71.79,53.00 L76.54,48.43 L82.50,51.53 L87.67,49.27 L86.95,45.61 L85.83,42.05 L84.33,38.64 L82.47,35.41 L80.26,32.41 L77.74,29.66 L74.93,27.21 L70.24,30.57 L69.97,37.42 L63.64,39.36 Z", 0.8660f, -0.5000f, 72.88f, 43.08f, 15.5f, 11.0f),
        Piece("M66.31,52.27 L67.48,53.66 L67.18,55.19 L66.28,56.55 L65.84,57.91 L65.61,59.38 L64.57,60.46 L62.69,60.79 L68.05,63.15 L70.24,69.59 L77.10,70.27 L80.79,74.93 L83.01,71.73 L84.85,68.29 L86.28,64.67 L87.29,60.90 L87.86,57.05 L87.99,53.15 L87.67,49.27 L82.50,51.53 L76.54,48.43 L71.79,53.00 Z", 0.9659f, 0.2588f, 75.36f, 59.64f, 18.0f, -9.0f),
        Piece("M62.69,60.79 L61.19,60.95 L60.54,61.79 L60.37,63.44 L59.90,65.10 L58.82,65.93 L57.46,66.06 L56.17,66.30 L54.91,67.00 L53.66,72.27 L57.99,77.17 L54.70,82.75 L56.37,87.92 L59.90,87.48 L63.37,86.68 L66.74,85.52 L69.96,84.02 L73.01,82.19 L75.85,80.05 L78.46,77.62 L80.79,74.93 L77.10,70.27 L70.24,69.59 L68.05,63.15 Z", 0.4695f, 0.8829f, 64.09f, 73.29f, 13.0f, 18.0f),
        Piece("M54.91,67.00 L53.41,67.45 L52.01,66.57 L51.03,64.71 L50.23,63.34 L49.00,63.21 L47.35,63.50 L45.95,63.10 L45.10,62.01 L42.12,66.83 L35.47,67.61 L33.64,73.93 L28.73,76.75 L31.47,79.46 L34.50,81.85 L37.78,83.88 L41.26,85.52 L44.91,86.76 L48.68,87.58 L52.52,87.97 L56.37,87.92 L54.70,82.75 L57.99,77.17 L53.66,72.27 Z", -0.3746f, 0.9272f, 45.95f, 74.13f, 15.5f, -13.0f),
        Piece("M45.10,62.01 L44.21,61.05 L42.76,60.36 L41.30,59.46 L40.94,57.99 L41.94,56.29 L43.18,54.85 L43.50,53.68 L43.01,52.46 L37.63,50.12 L31.47,53.06 L26.17,49.02 L20.33,49.27 L20.02,52.96 L20.10,56.67 L20.60,60.34 L21.49,63.94 L22.76,67.42 L24.41,70.74 L26.41,73.86 L28.73,76.75 L33.64,73.93 L35.47,67.61 L42.12,66.83 Z", -0.9563f, 0.2924f, 33.22f, 60.44f, 18.0f, 10.0f),
        Piece("M43.01,52.46 L42.78,51.09 L43.39,49.91 L44.04,48.79 L43.98,47.19 L43.73,45.16 L44.45,43.66 L46.26,43.41 L48.22,43.85 L49.64,43.77 L50.75,43.05 L52.00,42.67 L49.44,37.49 L52.22,31.32 L48.14,26.24 L48.10,20.52 L44.32,21.41 L40.67,22.72 L37.19,24.45 L33.93,26.56 L30.93,29.02 L28.23,31.82 L25.87,34.90 L23.88,38.23 L22.28,41.77 L21.09,45.46 L20.33,49.27 L26.17,49.02 L31.47,53.06 L37.63,50.12 Z", -0.7193f, -0.6947f, 39.14f, 39.61f, 13.0f, -7.0f),
        Piece("M54.00,54.00 L54.23,51.14 L55.54,48.46 L55.21,45.47 L56.00,42.68 L57.71,41.43 L59.42,41.14 L60.55,42.32 L61.18,44.01 L61.95,45.21 L63.03,46.03 L63.73,47.19 L63.59,48.78 L63.36,50.19 L64.16,51.14 L65.95,52.05 L67.35,53.33 L67.35,54.83 L66.49,56.20 L63.32,55.93 L60.32,54.51 L57.06,54.85 Z", 0.8192f, -0.5736f, 60.98f, 49.13f, 6.5f, 12.0f),
        Piece("M54.00,54.00 L57.06,54.85 L60.32,54.51 L63.32,55.93 L66.49,56.20 L65.91,57.51 L65.73,58.94 L65.03,60.19 L63.38,60.74 L61.58,60.86 L60.62,61.50 L60.40,63.14 L59.97,64.97 L58.85,65.92 L57.39,66.06 L56.02,66.37 L54.66,67.14 L53.16,67.41 L51.83,66.32 L52.60,63.28 L52.35,60.03 L53.76,57.12 Z", 0.5736f, 0.8192f, 58.84f, 61.04f, 6.5f, -10.0f),
        Piece("M54.00,54.00 L53.76,57.12 L52.35,60.03 L52.60,63.28 L51.83,66.32 L50.97,64.57 L50.23,63.34 L49.12,63.19 L47.61,63.48 L46.22,63.27 L45.33,62.37 L44.59,61.35 L43.40,60.62 L41.87,59.92 L40.93,58.76 L41.30,57.17 L42.54,55.61 L43.45,54.37 L43.37,53.26 L42.86,52.04 L45.67,52.35 L48.36,53.52 L51.28,53.23 Z", -0.8192f, 0.5736f, 47.11f, 58.83f, 6.5f, 9.0f),
        Piece("M54.00,54.00 L51.28,53.23 L48.36,53.52 L45.67,52.35 L42.86,52.04 L42.89,50.72 L43.61,49.62 L44.10,48.45 L43.89,46.73 L43.78,44.75 L44.74,43.51 L46.63,43.48 L48.50,43.89 L49.81,43.69 L50.89,42.96 L52.15,42.68 L53.46,43.17 L54.66,43.46 L56.00,42.68 L55.21,45.47 L55.54,48.46 L54.23,51.14 Z", -0.5736f, -0.8192f, 49.19f, 47.27f, 6.5f, -14.0f)
    )

    private val oceanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(48.2f, 45.4f, 36f, OCEAN_HI, OCEAN, Shader.TileMode.CLAMP)
    }
    private val landPaint = fill(LAND)
    private val outline = stroke(LINE, 1.3f)
    private val rim = stroke(LINE, 2.4f)
    private val shadePaint = stroke(0x24000000, 9f)
    private val shinePaint = stroke(Color.WHITE, 2.2f).apply { alpha = 230 }
    private val shineDotPaint = fill(Color.WHITE).apply { alpha = 230 }
    private val crackOuter = stroke(0xFFFF7A00.toInt(), 2f)
    private val crackInner = stroke(0xFFFFE066.toInt(), 0.8f)
    private val crustPaint = fill(CRUST)
    private val pieceLine = stroke(LINE, 1.2f)
    private val burstPaint = fill(ORANGE)
    private val burstInnerPaint = fill(0xFFFFC53D.toInt())
    private val burstLine = stroke(LINE, 1.2f)
    private val ringPaint = stroke(0xFFFF8A1F.toInt(), 1.6f)
    private val shockPaint = stroke(0xFFFF8A1F.toInt(), 2.6f)
    private val debrisPaint = fill(0xFF9C6B3E.toInt())
    private val debrisLine = stroke(LINE, 0.7f)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val coreLine = stroke(LINE, 1.3f)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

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
        val crack = smooth(e / 0.3f)
        // Separação dos pedaços; passa de 1 quando explosion > 1 (deriva extra)
        val sep = if (e <= 1f) smooth((e - 0.3f) / 0.7f) else 1f + (e - 1f) * 1.5f
        val sepClamped = sep.coerceAtMost(1f)

        canvas.save()
        canvas.translate(width / 2f - 54f * scale, height / 2f - 54f * scale)
        canvas.scale(scale, scale)

        if (sep > 0f) {
            ringPaint.alpha = (115 * sepClamped).toInt()
            canvas.drawCircle(54f, 54f, 37f, ringPaint)
            canvas.drawCircle(54f, 54f, 48f, ringPaint)
        }

        val burst = crack * (1f - sepClamped)
        if (burst > 0.01f) {
            val k = 0.6f + 0.4f * crack
            val alpha = (burst * 255).toInt()
            canvas.save()
            canvas.scale(k, k, 54f, 54f)
            burstPaint.alpha = alpha
            burstInnerPaint.alpha = alpha
            burstLine.alpha = alpha
            canvas.drawPath(burstOuter, burstPaint)
            canvas.drawPath(burstOuter, burstLine)
            canvas.drawPath(burstInner, burstInnerPaint)
            canvas.restore()
        }

        if (sep > 0f) drawCore(canvas, sepClamped)

        if (sep <= 0.001f) {
            drawBody(canvas)
            if (crack > 0f) {
                val alpha = (crack * 255).toInt()
                crackOuter.alpha = alpha
                crackInner.alpha = alpha
                canvas.save()
                canvas.clipPath(ocean)
                for (p in pieces) {
                    canvas.drawPath(p.path, crackOuter)
                    canvas.drawPath(p.path, crackInner)
                }
                canvas.restore()
            }
            canvas.drawPath(ocean, rim)
        } else {
            for (p in pieces) {
                canvas.save()
                canvas.translate(p.dirX * p.distance * sep, p.dirY * p.distance * sep)
                canvas.rotate(p.rotation * sep, p.pivotX, p.pivotY)
                // Lateral do pedaço (casca marrom), um pouco abaixo da superfície
                canvas.save()
                canvas.translate(0f, 3f * sepClamped)
                canvas.clipPath(ocean)
                canvas.drawPath(p.path, crustPaint)
                canvas.drawPath(p.path, pieceLine)
                canvas.restore()
                // Superfície (oceano e continentes)
                canvas.save()
                canvas.clipPath(p.path)
                drawBody(canvas)
                canvas.drawPath(ocean, rim)
                canvas.restore()
                canvas.save()
                canvas.clipPath(ocean)
                canvas.drawPath(p.path, pieceLine)
                canvas.restore()
                canvas.restore()
            }
            drawDebris(canvas, sep)
        }

        if (shockwave > 0f && shockwave < 1f) {
            shockPaint.alpha = ((1f - shockwave) * 255).toInt()
            shockPaint.strokeWidth = 2.6f * (1f - shockwave)
            canvas.drawCircle(54f, 54f, 24f + shockwave * 34f, shockPaint)
        }
        canvas.restore()
    }

    private fun drawBody(canvas: Canvas) {
        canvas.drawPath(ocean, oceanPaint)
        canvas.save()
        canvas.clipPath(ocean)
        for (land in lands) {
            canvas.drawPath(land, landPaint)
            canvas.drawPath(land, outline)
        }
        canvas.drawCircle(63f, 63f, 26f, shadePaint)
        canvas.restore()
        canvas.drawPath(shine, shinePaint)
        canvas.drawPath(shineDot, shineDotPaint)
    }

    private fun drawCore(canvas: Canvas, s: Float) {
        val glowR = 6f + 16f * s
        glowPaint.shader = RadialGradient(
            54f, 54f, glowR,
            intArrayOf(0xE6FF8A1F.toInt(), 0x00FF8A1F),
            null,
            Shader.TileMode.CLAMP
        )
        glowPaint.alpha = (255 * s).toInt()
        canvas.drawCircle(54f, 54f, glowR, glowPaint)
        val r = 2f + 6f * s
        corePaint.shader = RadialGradient(
            54f, 54f, r,
            intArrayOf(0xFFFFF1A8.toInt(), 0xFFFFB020.toInt(), ORANGE),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        val a = ((s * 2f).coerceAtMost(1f) * 255).toInt()
        corePaint.alpha = a
        coreLine.alpha = a
        canvas.drawCircle(54f, 54f, r, corePaint)
        canvas.drawCircle(54f, 54f, r, coreLine)
    }

    private fun drawDebris(canvas: Canvas, s: Float) {
        val alpha = ((s * 1.5f).coerceAtMost(1f) * 255).toInt()
        debrisPaint.alpha = alpha
        debrisLine.alpha = alpha
        for (k in 0 until DEBRIS) {
            val angle = Math.toRadians(k * 360.0 / DEBRIS + (k * 37 % 17))
            val dist = 30f + s * (8f + (k % 4) * 4.5f)
            val r = 0.9f + (k % 3) * 0.55f
            val x = 54f + dist * cos(angle).toFloat()
            val y = 54f + dist * sin(angle).toFloat()
            canvas.save()
            canvas.rotate(k * 29f, x, y)
            canvas.drawRoundRect(x - r, y - r, x + r, y - r + 2f * r * 0.8f, 0.5f, 0.5f, debrisPaint)
            canvas.drawRoundRect(x - r, y - r, x + r, y - r + 2f * r * 0.8f, 0.5f, 0.5f, debrisLine)
            canvas.restore()
        }
    }

    private fun smooth(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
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
        const val OCEAN = 0xFF2F8FEA.toInt()
        const val OCEAN_HI = 0xFF5DB8FF.toInt()
        const val LAND = 0xFF7ED957.toInt()
        const val LINE = 0xFF141414.toInt()
        const val ORANGE = 0xFFFF6B00.toInt()
        const val CRUST = 0xFF8B5A2B.toInt()
        const val DEBRIS = 16
    }
}
