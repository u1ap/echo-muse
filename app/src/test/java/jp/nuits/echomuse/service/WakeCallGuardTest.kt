package jp.nuits.echomuse.service

import org.junit.Assert.*
import org.junit.Test

class WakeCallGuardTest {
    private val gate = WakeCallGuard()

    @Test fun toggleOffAndOnInvalidatesAnInFlightDetection() {
        val detected = gate.generation
        assertNull(gate.disable(0))
        assertFalse(gate.register(1, gate.generation, enabled = false))
        gate.reset()
        assertFalse(gate.register(2, detected, enabled = true))
        assertTrue(gate.register(3, gate.generation, enabled = true))
        assertEquals(3L, gate.disable(3))
    }

    @Test fun disableTargetsOnlyTheActiveWakeCall() {
        assertTrue(gate.register(1, gate.generation, enabled = true))
        gate.reset() // A detector reset on call start does not change the call's origin.
        assertEquals(1L, gate.disable(1))
        assertNull(gate.disable(0))
        assertTrue(gate.register(2, null, enabled = false))
        assertNull(gate.disable(2))
    }

    @Test fun idleDetectorReleaseSkipsTransientChimesAndReleasesForCallAndTraining() {
        assertFalse(
            shouldReleaseIdleDetectors(
                willFeed = true,
                callActive = false,
                trainingActive = false,
                soundSuppressed = false,
                inCooldown = false,
                testOrCaptureConfigured = false,
            ),
        )
        // Transient chime / sound suppression or active capture/live-test must keep sessions warm.
        assertFalse(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = false,
                trainingActive = false,
                soundSuppressed = true,
                inCooldown = false,
                testOrCaptureConfigured = false,
            ),
        )
        assertFalse(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = false,
                trainingActive = true,
                soundSuppressed = true,
                inCooldown = false,
                testOrCaptureConfigured = true,
            ),
        )
        assertFalse(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = false,
                trainingActive = false,
                soundSuppressed = false,
                inCooldown = false,
                testOrCaptureConfigured = true,
            ),
        )
        assertFalse(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = false,
                trainingActive = false,
                soundSuppressed = false,
                inCooldown = true,
                testOrCaptureConfigured = false,
            ),
        )
        // Call, training, and idle disabled/settings states must release detectors even during chimes.
        assertTrue(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = true,
                trainingActive = false,
                soundSuppressed = true,
                inCooldown = false,
                testOrCaptureConfigured = false,
            ),
        )
        assertTrue(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = false,
                trainingActive = true,
                soundSuppressed = true,
                inCooldown = false,
                testOrCaptureConfigured = false,
            ),
        )
        assertTrue(
            shouldReleaseIdleDetectors(
                willFeed = false,
                callActive = false,
                trainingActive = false,
                soundSuppressed = false,
                inCooldown = false,
                testOrCaptureConfigured = false,
            ),
        )
    }
}
