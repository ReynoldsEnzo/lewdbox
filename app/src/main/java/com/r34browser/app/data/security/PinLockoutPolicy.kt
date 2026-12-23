package com.r34browser.app.data.security

/**
 * Shared brute-force PIN lockout policy enforced across both the launch VaultLockGate
 * and Settings PIN confirmation / ViewModel verification boundaries.
 *
 * Combines wall-clock and monotonic elapsed-realtime deadlines so rolling the system
 * clock backwards cannot bypass an active lockout, while clamping to [MAX_LOCKOUT_CLAMP_MS]
 * so forward clock jumps cannot permanently lock a user out.
 */
object PinLockoutPolicy {
    const val MAX_ATTEMPTS: Int = 5
    const val LOCKOUT_DURATION_MS: Long = 30_000L
    const val MAX_LOCKOUT_CLAMP_MS: Long = 60_000L

    fun remainingLockoutMs(
        lockoutUntilWallMs: Long,
        lockoutUntilElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Long {
        val wallRemMs = if (lockoutUntilWallMs > 0L) {
            (lockoutUntilWallMs - nowWallMs).coerceIn(0L, MAX_LOCKOUT_CLAMP_MS)
        } else {
            0L
        }
        val elapsedDiff = lockoutUntilElapsedMs - nowElapsedMs
        val elapsedRemMs = if (lockoutUntilElapsedMs > 0L && elapsedDiff in 1L..MAX_LOCKOUT_CLAMP_MS) {
            elapsedDiff
        } else {
            0L
        }
        return maxOf(wallRemMs, elapsedRemMs)
    }

    fun remainingLockoutSeconds(
        lockoutUntilWallMs: Long,
        lockoutUntilElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Int {
        val remMs = remainingLockoutMs(lockoutUntilWallMs, lockoutUntilElapsedMs, nowWallMs, nowElapsedMs)
        return ((remMs + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    fun isLockedOut(
        lockoutUntilWallMs: Long,
        lockoutUntilElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long
    ): Boolean = remainingLockoutMs(lockoutUntilWallMs, lockoutUntilElapsedMs, nowWallMs, nowElapsedMs) > 0L
}
