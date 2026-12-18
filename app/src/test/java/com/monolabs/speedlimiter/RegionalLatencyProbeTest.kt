package com.monolabs.speedlimiter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionalLatencyProbeTest {
    @Test
    fun lowestLatencyUsesFourStrongestBars() {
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
    fun highSpeedLatencyCategoryUsesTheMeasured150MillisecondCutoff() {
        assertEquals(150L, HIGH_SPEED_LATENCY_THRESHOLD_MS)
        assertTrue(149L < HIGH_SPEED_LATENCY_THRESHOLD_MS)
        assertTrue(150L >= HIGH_SPEED_LATENCY_THRESHOLD_MS)
    }

    @Test
    fun unavailableProbeShowsNoFabricatedStrengthBars() {
        assertEquals(0, latencyBarsFor(null))
    }

    @Test
    fun singaporeUsesNearbyRegionalStrengthBandsWithoutFabricatingLatency() {
        assertEquals(4, latencyBarsForTarget("sg", 119L))
        assertEquals(3, latencyBarsForTarget("sg", 120L))
        assertEquals(2, latencyBarsForTarget("sg-leaseweb", 240L))
        assertEquals(2, latencyBarsForTarget("sg", 399L))
        assertEquals(1, latencyBarsForTarget("sg", 400L))
        assertEquals(0, latencyBarsForTarget("sg", null))
    }

    @Test
    fun dashboardWaitsTwoSecondsBetweenCompletedRefreshes() {
        assertEquals(30_000L, REGIONAL_LATENCY_AUTO_REFRESH_MS)
    }

    @Test
    fun dashboardCatalogContainsExpandedPublicLatencyLocations() {
        assertTrue(REGIONAL_LATENCY_TARGETS.size > 400)
        assertEquals(REGIONAL_LATENCY_TARGETS.size, REGIONAL_LATENCY_TARGETS.map { it.regionCode }.toSet().size)
        val verifiedTargets = REGIONAL_LATENCY_TARGETS.filter { it.hostname != null }
        assertEquals(verifiedTargets.size, verifiedTargets.map { it.hostname }.toSet().size)
        assertTrue(REGIONAL_LATENCY_TARGETS.all { it.country.isNotBlank() && it.city.isNotBlank() && it.flag.isNotBlank() })
        val philippines = REGIONAL_LATENCY_TARGETS.single { it.id == "ph" }
        assertEquals("Makati", philippines.city)
        assertEquals("🇵🇭", philippines.flag)
        assertEquals(8080, philippines.port)
        val newTargets = REGIONAL_LATENCY_TARGETS.filter { it.id.endsWith("-ookla") }
        assertEquals(11, newTargets.size)
        assertTrue(newTargets.all { it.port == 8080 })
        assertEquals(4, newTargets.count { it.id in VIP_LATENCY_TARGET_IDS })
        assertEquals(4, newTargets.count { it.id in PRO_LATENCY_TARGET_IDS })
        val canada = REGIONAL_LATENCY_TARGETS.filter { it.country == "Canada" }
        assertTrue(canada.any { it.city == "Toronto" && it.port == 8080 })
        assertTrue(canada.any { it.city == "Montréal" && it.port == 8080 })
        assertTrue(REGIONAL_LATENCY_TARGETS.any { it.country == "South Korea" && it.city == "Seoul" })
    }
}
