package dev.unscroll

enum class LockState { OFF, LOCKED, COOLING_DOWN, UNLOCK_READY }

/**
 * Everything Lockdown remembers. Times come from SystemClock.elapsedRealtime (time since boot,
 * deep sleep included), never the wall clock, so changing the phone's clock does nothing.
 */
data class LockData(
    val state: LockState = LockState.OFF,
    val cooldownMs: Long = LockMachine.CHOICES.first(),
    val remainingMs: Long = 0,
    val lastElapsed: Long = 0,
    val lastBoot: Int? = null,
)

/** The Lockdown rules, free of Android so every transition is unit-tested. Null = not allowed. */
object LockMachine {
    private const val HOUR = 60 * 60 * 1000L
    val CHOICES = listOf(1 * HOUR, 6 * HOUR, 24 * HOUR, 72 * HOUR)

    /** Enabled apps can't be switched off and the cooldown can't be shortened. */
    fun isLocked(d: LockData) = d.state == LockState.LOCKED || d.state == LockState.COOLING_DOWN

    /**
     * Catches the countdown up to [now]. Second value: must be saved right away (after a reboot,
     * to re-base the timer, or when the countdown just finished).
     * A reboot (boot count changed, or time-since-boot went backwards) credits nothing for the
     * gap: powered-off time doesn't count.
     */
    fun advance(d: LockData, now: Long, boot: Int?): Pair<LockData, Boolean> {
        if (d.state != LockState.COOLING_DOWN) return d to false
        val rebooted = now < d.lastElapsed || (boot != null && d.lastBoot != null && boot != d.lastBoot)
        val spent = if (rebooted) 0 else now - d.lastElapsed
        val left = (d.remainingMs - spent).coerceAtLeast(0)
        val next = d.copy(
            state = if (left == 0L) LockState.UNLOCK_READY else LockState.COOLING_DOWN,
            remainingMs = left,
            lastElapsed = now,
            lastBoot = boot,
        )
        return next to (rebooted || left == 0L)
    }

    /** Locking a blocker that isn't running would lock nothing, so it must be on first. */
    fun arm(d: LockData, serviceRunning: Boolean): LockData? =
        if ((d.state == LockState.OFF || d.state == LockState.UNLOCK_READY) && serviceRunning) {
            d.copy(state = LockState.LOCKED, remainingMs = 0)
        } else {
            null
        }

    fun requestUnlock(d: LockData, now: Long, boot: Int?): LockData? =
        if (d.state == LockState.LOCKED) {
            d.copy(state = LockState.COOLING_DOWN, remainingMs = d.cooldownMs, lastElapsed = now, lastBoot = boot)
        } else {
            null
        }

    fun cancelUnlock(d: LockData): LockData? =
        if (d.state == LockState.COOLING_DOWN) d.copy(state = LockState.LOCKED, remainingMs = 0) else null

    fun finish(d: LockData): LockData? =
        if (d.state == LockState.UNLOCK_READY) d.copy(state = LockState.OFF) else null

    /** Under Lockdown the delay can only get longer. */
    fun setCooldown(d: LockData, ms: Long): LockData? =
        if (ms in CHOICES && (!isLocked(d) || ms >= d.cooldownMs)) d.copy(cooldownMs = ms) else null

    /** Under Lockdown a blocked app can't be switched off (switching one on is fine). */
    fun canSwitchAppOff(d: LockData) = !isLocked(d)
}

