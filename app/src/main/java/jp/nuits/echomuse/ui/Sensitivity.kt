package jp.nuits.echomuse.ui

import jp.nuits.echomuse.customwake.WakeProfile
import jp.nuits.echomuse.customwake.WakeSensitivity
import jp.nuits.echomuse.service.WakeTest

/** The detection line of the wake word in use, with its three presets. A lower line reacts more easily. */
internal data class Sensitivity(val cutoff: Int, val low: Int, val standard: Int, val high: Int, val range: IntRange) {
    val presets get() = listOf(low, standard, high)

    /** 0..2 for a preset, or null after fine tuning. */
    val preset: Int? get() = if (cutoff == standard) 1 else presets.indexOf(cutoff).takeIf { it >= 0 }

    /** How many of the three bars light up. */
    val bars: Int
        get() = when {
            cutoff * 2 >= low + standard && cutoff != standard -> 1
            cutoff * 2 >= standard + high || cutoff == standard -> 2
            else -> 3
        }

    companion object {
        fun of(active: WakeProfile?, heyMuseThreshold: Int): Sensitivity {
            if (active == null) {
                return Sensitivity(
                    heyMuseThreshold, WakeTest.LOW, WakeTest.DEFAULT, WakeTest.HIGH,
                    WakeTest.MIN_THRESHOLD..WakeTest.MAX_THRESHOLD,
                )
            }
            val recommended = active.recommendedThreshold.coerceIn(20, 98)
            fun level(n: Int) = WakeSensitivity.thresholdForLevel(recommended, n)
            return Sensitivity(active.threshold.coerceIn(10, 98), level(2), level(3), level(4), 10..98)
        }
    }
}
