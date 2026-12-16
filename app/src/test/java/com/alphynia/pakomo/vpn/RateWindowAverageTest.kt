package com.alphynia.pakomo.vpn

import org.junit.Assert.assertEquals
import org.junit.Test

class RateWindowAverageTest {
    @Test
    fun averagesRecentSamplesToSmoothShortBursts() {
        val average = RateWindowAverage(windowSize = 5)

        repeat(4) { assertEquals(100L, average.add(100L)) }
        assertEquals(300L, average.add(1_100L))
        assertEquals(300L, average.add(100L))
    }

    @Test
    fun onlyKeepsConfiguredWindowAndClampsNegativeRatesToZero() {
        val average = RateWindowAverage(windowSize = 2)

        assertEquals(0L, average.add(-1L))
        assertEquals(100L, average.add(200L))
        assertEquals(300L, average.add(400L))
        average.reset()
        assertEquals(80L, average.add(80L))
    }
}
