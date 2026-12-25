package jp.nuits.echomuse.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/** Current-weather categories mapped from Open-Meteo WMO weather codes. */
internal enum class WeatherKind(val label: String) {
    UNKNOWN("天気"),
    CLEAR("快晴"),
    PARTLY("晴れ時々曇り"),
    CLOUDY("曇り"),
    FOG("霧"),
    RAIN("雨"),
    SNOW("雪"),
    THUNDER("雷雨"),
}

internal fun weatherKindForCode(code: Int): WeatherKind = when (code) {
    0, 1 -> WeatherKind.CLEAR
    2 -> WeatherKind.PARTLY
    3 -> WeatherKind.CLOUDY
    45, 48 -> WeatherKind.FOG
    51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> WeatherKind.RAIN
    71, 73, 75, 77, 85, 86 -> WeatherKind.SNOW
    95, 96, 99 -> WeatherKind.THUNDER
    else -> WeatherKind.UNKNOWN
}

/**
 * Weather button content drawn with plain Canvas shapes (no emoji font
 * dependency). Falls back to the text "天気" until a fetch succeeds.
 * Designed for the fixed 54x54 px button on the 960x480 panel; drawing
 * scales with the actual view size.
 */
internal class WeatherIconView(context: Context) : View(context) {
    var kind: WeatherKind = WeatherKind.UNKNOWN
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = minOf(width, height) / 54f
        if (s <= 0f) return
        canvas.save()
        canvas.translate((width - 54f * s) / 2f, (height - 54f * s) / 2f)
        canvas.scale(s, s)
        when (kind) {
            WeatherKind.UNKNOWN -> {
                textPaint.textSize = 20f
                val baseline = 27f - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText("天気", 27f, baseline, textPaint)
            }
            WeatherKind.CLEAR -> drawSun(canvas, 27f, 27f, 11f)
            WeatherKind.PARTLY -> {
                drawSun(canvas, 19f, 19f, 8f)
                drawCloud(canvas, 0xFFE8EDF9.toInt(), top = 24f)
            }
            WeatherKind.CLOUDY -> drawCloud(canvas, 0xFFE8EDF9.toInt(), top = 18f)
            WeatherKind.FOG -> {
                drawCloud(canvas, 0xFFC7D2E8.toInt(), top = 12f)
                stroke.color = 0xFF9AA8C7.toInt()
                stroke.strokeWidth = 3f
                canvas.drawLine(15f, 40f, 39f, 40f, stroke)
                canvas.drawLine(19f, 46f, 35f, 46f, stroke)
            }
            WeatherKind.RAIN -> {
                drawCloud(canvas, 0xFFE8EDF9.toInt(), top = 10f)
                stroke.color = 0xFF7DA2F5.toInt()
                stroke.strokeWidth = 3.5f
                for (x in listOf(19f, 27f, 35f)) {
                    canvas.drawLine(x, 37f, x - 3f, 46f, stroke)
                }
            }
            WeatherKind.SNOW -> {
                drawCloud(canvas, 0xFFE8EDF9.toInt(), top = 10f)
                stroke.color = 0xFFBFE3FF.toInt()
                stroke.strokeWidth = 2.5f
                for (x in listOf(19f, 27f, 35f)) {
                    drawFlake(canvas, x, 42f, 4f)
                }
            }
            WeatherKind.THUNDER -> {
                drawCloud(canvas, 0xFFC7D2E8.toInt(), top = 8f)
                fill.color = 0xFFF5C97D.toInt()
                val bolt = Path().apply {
                    moveTo(30f, 32f)
                    lineTo(21f, 45f)
                    lineTo(27f, 45f)
                    lineTo(24f, 53f)
                    lineTo(35f, 40f)
                    lineTo(29f, 40f)
                    close()
                }
                canvas.drawPath(bolt, fill)
            }
        }
        canvas.restore()
    }

    private fun drawSun(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        stroke.color = 0xFFF5C97D.toInt()
        stroke.strokeWidth = 3.5f
        for (i in 0 until 8) {
            val a = i * Math.PI / 4
            val inner = r + 3f
            val outer = r + 8f
            canvas.drawLine(
                cx + (inner * cos(a)).toFloat(), cy + (inner * sin(a)).toFloat(),
                cx + (outer * cos(a)).toFloat(), cy + (outer * sin(a)).toFloat(),
                stroke,
            )
        }
        fill.color = 0xFFF5C97D.toInt()
        canvas.drawCircle(cx, cy, r, fill)
    }

    /** Cloud body: two bumps over a rounded base. [top] is the bump top. */
    private fun drawCloud(canvas: Canvas, color: Int, top: Float) {
        fill.color = color
        canvas.drawCircle(21f, top + 12f, 9f, fill)
        canvas.drawCircle(32f, top + 9f, 11f, fill)
        canvas.drawRoundRect(RectF(12f, top + 12f, 43f, top + 24f), 6f, 6f, fill)
    }

    private fun drawFlake(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        for (i in 0 until 3) {
            val a = i * Math.PI / 3
            val dx = (r * cos(a)).toFloat()
            val dy = (r * sin(a)).toFloat()
            canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, stroke)
        }
    }
}
