package com.collapse.browser.ui.widget

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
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
 * O planeta do Collapse Browser (imagem realista da Terra), desenhado em Canvas.
 *
 * [explosion]: 0 = Terra inteira com atmosfera azul; 0..0.3 = racha com energia azul;
 * 0.3..1 = os pedaços (com a lateral de rocha) se separam e o núcleo de plasma aparece.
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

    private val earth: Bitmap? = earthBitmap(resources)
    private val earthRect = RectF(30f, 30f, 78f, 78f)
    private val disc = path("M54,30a24,24 0 1,1 0,48a24,24 0 1,1 0,-48z")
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

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fallbackPaint = fill(0xFF1E5BB8.toInt())
    private val atmospherePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            54f, 54f, 28f,
            intArrayOf(0x003AA0FF, 0x003AA0FF, 0x8C3AA0FF.toInt(), 0x003AA0FF),
            floatArrayOf(0f, 0.86f, 0.92f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val crackOuter = stroke(0xFF1E8BFF.toInt(), 2.2f)
    private val crackInner = stroke(0xFFE6F8FF.toInt(), 0.8f)
    private val crustPaint = fill(0xFF2E2925.toInt())
    private val crustLine = stroke(0xFF0A0A0A.toInt(), 0.6f)
    private val edgeGlow = stroke(0xFF5FC2FF.toInt(), 0.9f)
    private val burstPaint = fill(0xFF1E7BFF.toInt())
    private val burstInnerPaint = fill(0xFFA8ECFF.toInt())
    private val ringPaint = stroke(0xFF3AA0FF.toInt(), 1.2f)
    private val shockPaint = stroke(0xFF6CC8FF.toInt(), 2.6f)
    private val debrisPaint = fill(0xFF3A332D.toInt())
    private val debrisLine = stroke(0xFF5FC2FF.toInt(), 0.4f)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
        val s = sep.coerceAtMost(1f)

        canvas.save()
        canvas.translate(width / 2f - 54f * scale, height / 2f - 54f * scale)
        canvas.scale(scale, scale)

        if (s < 0.02f) {
            atmospherePaint.alpha = ((1f - s) * 255).toInt()
            canvas.drawCircle(54f, 54f, 28f, atmospherePaint)
        }
        if (sep > 0f) {
            ringPaint.alpha = (115 * s).toInt()
            canvas.drawCircle(54f, 54f, 37f, ringPaint)
            canvas.drawCircle(54f, 54f, 48f, ringPaint)
        }

        val burst = crack * (1f - s) * 0.75f
        if (burst > 0.01f) {
            val k = 0.6f + 0.4f * crack
            canvas.save()
            canvas.scale(k, k, 54f, 54f)
            burstPaint.alpha = (burst * 255).toInt()
            burstInnerPaint.alpha = (burst * 255).toInt()
            canvas.drawPath(burstOuter, burstPaint)
            canvas.drawPath(burstInner, burstInnerPaint)
            canvas.restore()
        }

        if (sep > 0f) drawCore(canvas, s)

        if (sep <= 0.001f) {
            drawBody(canvas)
            if (crack > 0f) {
                val alpha = (crack * 255).toInt()
                crackOuter.alpha = alpha
                crackInner.alpha = alpha
                canvas.save()
                canvas.clipPath(disc)
                for (p in pieces) {
                    canvas.drawPath(p.path, crackOuter)
                    canvas.drawPath(p.path, crackInner)
                }
                canvas.restore()
            }
        } else {
            for (p in pieces) {
                canvas.save()
                canvas.translate(p.dirX * p.distance * sep, p.dirY * p.distance * sep)
                canvas.rotate(p.rotation * sep, p.pivotX, p.pivotY)
                // Lateral de rocha do pedaço, um pouco abaixo da superfície
                canvas.save()
                canvas.translate(0f, 3f * s)
                canvas.clipPath(disc)
                canvas.drawPath(p.path, crustPaint)
                canvas.drawPath(p.path, crustLine)
                canvas.restore()
                // Superfície (a foto da Terra)
                canvas.save()
                canvas.clipPath(p.path)
                drawBody(canvas)
                canvas.restore()
                // Borda brilhando em azul
                canvas.save()
                canvas.clipPath(disc)
                canvas.drawPath(p.path, edgeGlow)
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
        val bmp = earth
        if (bmp != null) {
            canvas.drawBitmap(bmp, null, earthRect, bitmapPaint)
        } else {
            canvas.drawPath(disc, fallbackPaint)
        }
    }

    private fun drawCore(canvas: Canvas, s: Float) {
        val glowR = 6f + 18f * s
        glowPaint.shader = RadialGradient(
            54f, 54f, glowR,
            intArrayOf(0xE63AA0FF.toInt(), 0x003AA0FF),
            null,
            Shader.TileMode.CLAMP
        )
        glowPaint.alpha = (255 * s).toInt()
        canvas.drawCircle(54f, 54f, glowR, glowPaint)
        val r = 2f + 6f * s
        corePaint.shader = RadialGradient(
            54f, 54f, r,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFF8FE3FF.toInt(), 0xFF1E6BFF.toInt()),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        corePaint.alpha = ((s * 2f).coerceAtMost(1f) * 255).toInt()
        canvas.drawCircle(54f, 54f, r, corePaint)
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
        const val DEBRIS = 16

        /** A imagem da Terra é carregada uma vez e compartilhada por todas as instâncias. */
        @Volatile
        private var cachedEarth: Bitmap? = null

        fun earthBitmap(res: Resources): Bitmap? =
            cachedEarth ?: synchronized(this) {
                cachedEarth ?: try {
                    BitmapFactory.decodeResource(res, R.drawable.earth)?.also { cachedEarth = it }
                } catch (e: OutOfMemoryError) {
                    null
                }
            }
    }
}
