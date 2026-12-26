package io.github.filipbe.besave.access.applock

import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    // @id:access/app-lock/depends-on-time-out-of-sight
    @Test
    fun `locks after 5 minutes out of sight`() {
        for ((time, locked) in mapOf(Duration.ofSeconds(299) to false, Duration.ofSeconds(300) to true)) {
            var now = Duration.ofHours(1)
            val lock = AppLock { now }
            assertTrue(lock.locked)
            lock.unlock()
            now += Duration.ofHours(1) // Time in the app does not count.

            lock.onOutOfSight()
            now += time
            lock.onBackInSight()

            assertEquals("after $time", locked, lock.locked)
        }
    }
}
