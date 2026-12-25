package io.github.filipbe.besave.access.applock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Duration

private val UNLOCKED_OUT_OF_SIGHT = Duration.ofMinutes(5)

/** Locked at first, and again after the app was out of sight for a while. [clock] must keep running in sleep. */
class AppLock(private val clock: () -> Duration) {
    var locked by mutableStateOf(true)
        private set

    private var leftAt: Duration? = null

    fun unlock() {
        locked = false
    }

    fun onOutOfSight() {
        leftAt = clock()
    }

    fun onBackInSight() {
        leftAt?.let { if (clock() - it >= UNLOCKED_OUT_OF_SIGHT) locked = true }
        leftAt = null
    }
}
