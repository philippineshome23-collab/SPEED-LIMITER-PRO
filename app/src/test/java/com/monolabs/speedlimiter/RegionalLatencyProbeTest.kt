package com.monolabs.speedlimiter

import org.junit.Assert.assertEquals
import org.junit.Test

class RegionalLatencyProbeTest {
    @Test
    fun lowLatencyUsesFourGreenBars() {
        assertEquals(4, latencyBarsFor(0L))
        assertEquals(4, latencyBarsFor(79L))
    }

    @Test
    fun latencyThresholdsReduceBarsAsDelayIncreases() {
        assertEquals(3, latencyBarsFor(80L))
        assertEquals(3, latencyBarsFor(149L))
        assertEquals(2, latencyBarsFor(150L))
        assertEquals(2, latencyBarsFor(249L))
        assertEquals(1, latencyBarsFor(250L))
    }

    @Test
    fun unavailableProbeShowsOneRedBar() {
        assertEquals(1, latencyBarsFor(null))
    }
}
