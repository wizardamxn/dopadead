package dev.unscroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockMachineTest {
    private val hour = 60 * 60 * 1000L
    private val armed = LockData(state = LockState.LOCKED, cooldownMs = hour)

    @Test fun armNeedsRunningBlocker() {
        val off = LockData()
        assertNull(LockMachine.arm(off, serviceRunning = false))
        assertEquals(LockState.LOCKED, LockMachine.arm(off, serviceRunning = true)?.state)
    }

    @Test fun countdownRunsAndFinishes() {
        val cooling = LockMachine.requestUnlock(armed, now = 1_000, boot = 5)!!
        val (half, save1) = LockMachine.advance(cooling, now = 1_000 + hour / 2, boot = 5)
        assertEquals(LockState.COOLING_DOWN, half.state)
        assertEquals(hour / 2, half.remainingMs)
        assertFalse(save1)
        val (done, save2) = LockMachine.advance(half, now = 1_000 + hour, boot = 5)
        assertEquals(LockState.UNLOCK_READY, done.state)
        assertTrue(save2)
    }

    @Test fun advancingTwiceChangesNothing() {
        val cooling = LockMachine.requestUnlock(armed, 1_000, 5)!!
        val (a, _) = LockMachine.advance(cooling, 5_000, 5)
        val (b, _) = LockMachine.advance(a, 5_000, 5)
        assertEquals(a, b)
    }

    @Test fun rebootByBootCountCreditsNothing() {
        val cooling = LockMachine.requestUnlock(armed, 50_000, 5)!!
        // After reboot, time-since-boot happens to be larger again, but the boot count changed.
        val (after, save) = LockMachine.advance(cooling, 900_000, 6)
        assertEquals(hour, after.remainingMs)
        assertTrue(save)
        // From then on it counts normally from the new boot.
        val (later, _) = LockMachine.advance(after, 960_000, 6)
        assertEquals(hour - 60_000, later.remainingMs)
    }

    @Test fun rebootWithoutBootCountIsDetectedByTimeGoingBackwards() {
        val cooling = LockMachine.requestUnlock(armed, 500_000, null)!!
        val (after, save) = LockMachine.advance(cooling, 20_000, null)
        assertEquals(hour, after.remainingMs)
        assertTrue(save)
    }

    @Test fun cancelAndFinish() {
        val cooling = LockMachine.requestUnlock(armed, 0, null)!!
        assertEquals(LockState.LOCKED, LockMachine.cancelUnlock(cooling)?.state)
        assertNull(LockMachine.finish(cooling))
        val ready = LockMachine.advance(cooling, hour, null).first
        assertEquals(LockState.OFF, LockMachine.finish(ready)?.state)
        assertNull(LockMachine.requestUnlock(ready, 0, null))
    }

    @Test fun reArmFromReady() {
        val ready = LockData(state = LockState.UNLOCK_READY)
        assertNull(LockMachine.arm(ready, serviceRunning = false))
        assertNotNull(LockMachine.arm(ready, serviceRunning = true))
        assertNull(LockMachine.arm(LockData(state = LockState.LOCKED), serviceRunning = true))
    }

    @Test fun cooldownOnlyGrowsUnderLockdown() {
        val day = LockData(state = LockState.LOCKED, cooldownMs = 24 * hour)
        assertNull(LockMachine.setCooldown(day, 6 * hour))
        assertEquals(72 * hour, LockMachine.setCooldown(day, 72 * hour)?.cooldownMs)
        assertEquals(hour, LockMachine.setCooldown(LockData(cooldownMs = 24 * hour), hour)?.cooldownMs)
        assertNull(LockMachine.setCooldown(LockData(), 5_000)) // not one of the choices
    }

    @Test fun appsLockedOnlyWhileLocked() {
        assertFalse(LockMachine.canSwitchAppOff(armed))
        assertFalse(LockMachine.canSwitchAppOff(armed.copy(state = LockState.COOLING_DOWN)))
        assertTrue(LockMachine.canSwitchAppOff(armed.copy(state = LockState.UNLOCK_READY)))
        assertTrue(LockMachine.canSwitchAppOff(LockData()))
    }
}

