package com.monolabs.speedlimiter

import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateReminderReceiverTest {
    @Test
    fun randomizedReminderIntervalsStayBetweenThreeSecondsAndFifteenMinutes() {
        val random = Random(20261216)
        val delays = List(1_000) { randomizedWhatsNewDelayMs(random) }

        assertTrue(delays.all { it in MIN_WHATS_NEW_DELAY_MS..MAX_WHATS_NEW_DELAY_MS })
        assertTrue(delays.toSet().size > 100)
    }
}
