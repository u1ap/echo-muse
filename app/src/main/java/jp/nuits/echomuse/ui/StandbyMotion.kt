package jp.nuits.echomuse.ui

import android.os.SystemClock
import android.view.View

/**
 * Burn-in protection for the standby screen.
 *
 * The avatar/clock layout is fixed (avatar right, clock left) per user
 * request: the former left/right swap ("walk") animation was removed and
 * replaced by automatic standby/dashboard screen switching in
 * MainActivity. Only a small pixel shift of the whole panel remains here.
 */
internal class StandbyMotion(
    private val panel: View,
) {
    private var held = false
    private var nextShift = 0L
    private var drift = 0
    private val shifts = listOf(4f to -3f, -3f to 4f, 3f to 3f, -4f to -4f)

    fun touch(down: Boolean) {
        held = down
    }

    fun stop() {
        panel.animate().cancel()
        held = false
        nextShift = 0L
    }

    fun tick(active: Boolean, @Suppress("UNUSED_PARAMETER") night: Boolean) {
        if (!active) {
            stop()
            return
        }
        if (held) return
        val now = SystemClock.uptimeMillis()
        if (nextShift == 0L) {
            nextShift = now + 30_000
        } else if (now >= nextShift) {
            val (x, y) = shifts[drift]
            drift = (drift + 1) % shifts.size
            panel.animate().translationX(x).translationY(y).setDuration(2000).start()
            nextShift = now + 30_000
        }
    }
}
