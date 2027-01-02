package jp.nuits.echomuse.ui

import jp.nuits.echomuse.service.WakeTest
import org.junit.Assert.*
import org.junit.Test

class SensitivityTest {
    @Test fun presetsLightOneToThreeBars() {
        val at = listOf(WakeTest.LOW, WakeTest.DEFAULT, WakeTest.HIGH).map { Sensitivity.of(null, it) }
        assertEquals(listOf(0, 1, 2), at.map { it.preset })
        assertEquals(listOf(1, 2, 3), at.map { it.bars })
        assertNull(Sensitivity.of(null, WakeTest.DEFAULT + 1).preset)
    }
}
