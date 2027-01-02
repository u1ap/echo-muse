package jp.nuits.echomuse.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import jp.nuits.echomuse.service.ErrorSeverity

/** Colors the double ring around Muse on the standby screen when there is a connection problem. */
internal class MuseRingView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val bounds = RectF()
    private var problem = ErrorSeverity.NONE
    private var dimFactor = 1f

    fun showProblem(severity: ErrorSeverity, nightDim: Boolean = false) {
        val nextDim = if (nightDim) NIGHT_DIM_FACTOR else 1f
        if (problem == severity && dimFactor == nextDim) return
        problem = severity
        dimFactor = nextDim
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val color = when (problem) {
            ErrorSeverity.NONE -> return
            ErrorSeverity.NETWORK_WARNING -> WARNING
            ErrorSeverity.AUTH_REQUIRED -> ERROR
        }
        drawRing(canvas, color, ALPHA * OUTER_ALPHA, 0f, OUTER)
        // The rim reaches 1 px under the circle so that no gap shows between them.
        drawRing(canvas, color, ALPHA, OUTER, RIM + 1f)
    }

    private fun drawRing(canvas: Canvas, color: Int, alpha: Float, inset: Float, thickness: Float) {
        val edge = inset + thickness / 2f
        bounds.set(edge, edge, width - edge, height - edge)
        paint.strokeWidth = thickness
        paint.color = color or ((255 * alpha * dimFactor).toInt() shl 24)
        canvas.drawOval(bounds, paint)
    }

    private companion object {
        const val RIM = 4f
        const val OUTER = 10f
        const val ALPHA = 0.95f
        const val OUTER_ALPHA = 0.4f
        const val NIGHT_DIM_FACTOR = 0.55f
        const val WARNING = 0xF59E0B
        const val ERROR = 0xEF4444
    }
}
