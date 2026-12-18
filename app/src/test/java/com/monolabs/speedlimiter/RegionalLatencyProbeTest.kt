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
    fun dashboardUsesThirtySecondRefreshCadence() {
        assertEquals(30_000L, REGIONAL_LATENCY_AUTO_REFRESH_MS)
    }

    @Test
    fun dashboardCatalogContainsExpandedPublicLatencyLocations() {
        assertEquals(164, REGIONAL_LATENCY_TARGETS.count { it.hostname != null })
        assertEquals(REGIONAL_LATENCY_TARGETS.size, REGIONAL_LATENCY_TARGETS.map { it.regionCode }.toSet().size)
        assertEquals(164, REGIONAL_LATENCY_TARGETS.mapNotNull { it.hostname }.toSet().size)
        assertTrue(REGIONAL_LATENCY_TARGETS.map { it.flag }.toSet().size >= 252)
        assertTrue(REGIONAL_LATENCY_TARGETS.all { it.country.isNotBlank() && it.city.isNotBlank() && it.flag.isNotBlank() })
        assertTrue(REGIONAL_LATENCY_TARGETS.any { it.id == "country-EU" && it.flag == "🇪🇺" })
        assertTrue(REGIONAL_LATENCY_TARGETS.any { it.id == "country-UN" && it.flag == "🇺🇳" })
        val philippines = REGIONAL_LATENCY_TARGETS.single { it.id == "ph" }
        assertEquals("Makati", philippines.city)
        assertEquals("🇵🇭", philippines.flag)
        assertEquals(8080, philippines.port)
        val newTargets = REGIONAL_LATENCY_TARGETS.filter { it.id.endsWith("-ookla") }
        assertEquals(8, newTargets.size)
        assertTrue(newTargets.all { it.port == 8080 })
        assertEquals(4, newTargets.count { it.id in VIP_LATENCY_TARGET_IDS })
        assertEquals(4, newTargets.count { it.id in PRO_LATENCY_TARGET_IDS })
    }

    @Test
    fun publicDnsPhilippinesAndUltraTargetsHaveExplicitLatencyTestEndpoints() {
        val publicDns = REGIONAL_LATENCY_TARGETS.single { it.id == "ph-publicdns" }
        assertEquals("Muntinlupa City · Public DNS", publicDns.city)
        assertEquals("180.193.183.230", publicDns.hostname)
        assertEquals(53, publicDns.port)
        val ultra = REGIONAL_LATENCY_TARGETS.single { it.id == "cloudflare-ultra" }
        assertEquals("Ultra Speed · Anycast", ultra.city)
        assertEquals("1.1.1.1", ultra.hostname)
        assertEquals("8.8.8.8", REGIONAL_LATENCY_TARGETS.single { it.id == "global-google-dns" }.hostname)
        assertEquals("9.9.9.9", REGIONAL_LATENCY_TARGETS.single { it.id == "global-quad9-dns" }.hostname)
    }

    @Test
    fun failedRefreshRetainsLastSuccessfulLatencyAndMarksItStale() {
        val target = REGIONAL_LATENCY_TARGETS.single { it.id == "sg" }
        val previous = mapOf(
            target.id to RegionalLatencyResult(ipAddress = "192.0.2.1", latencyMs = 45L),
        )
        val refreshed = mapOf(
            target.id to RegionalLatencyResult(ipAddress = "192.0.2.1", latencyMs = null),
        )

        val retained = retainSuccessfulLatencyResults(listOf(target), previous, refreshed).getValue(target.id)

        assertEquals(45L, retained.latencyMs)
        assertEquals("192.0.2.1", retained.ipAddress)
        assertTrue(retained.isStale)
    }

    @Test
    fun successfulRefreshReplacesStaleReading() {
        val target = REGIONAL_LATENCY_TARGETS.single { it.id == "sg" }
        val previous = mapOf(
            target.id to RegionalLatencyResult(ipAddress = "192.0.2.1", latencyMs = 45L, isStale = true),
        )
        val refreshed = mapOf(
            target.id to RegionalLatencyResult(ipAddress = "192.0.2.2", latencyMs = 51L),
        )

        val result = retainSuccessfulLatencyResults(listOf(target), previous, refreshed).getValue(target.id)

        assertEquals(51L, result.latencyMs)
        assertEquals("192.0.2.2", result.ipAddress)
        assertTrue(!result.isStale)
    }
}
