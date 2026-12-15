package com.monolabs.speedlimiter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun unavailableProbeShowsNoFabricatedStrengthBars() {
        assertEquals(0, latencyBarsFor(null))
    }

    @Test
    fun rewardedAccessLastsExactlyTwoHoursAndFiftyNineMinutes() {
        assertEquals(10_740_000L, BONUS_TARGET_ACCESS_DURATION_MS)
        assertEquals(10_740L, bonusAccessSecondsRemaining(BONUS_TARGET_ACCESS_DURATION_MS, 0L))
    }

    @Test
    fun rewardedAccessCountdownRoundsUpAndExpiresAtDeadline() {
        assertEquals(2L, bonusAccessSecondsRemaining(2_000L, 1L))
        assertEquals(1L, bonusAccessSecondsRemaining(1_001L, 1L))
        assertEquals(0L, bonusAccessSecondsRemaining(1_000L, 1_000L))
        assertEquals(0L, bonusAccessSecondsRemaining(500L, 1_000L))
    }

    @Test
    fun bonusVipAndProTargetsAreRewardGatedAndDistinct() {
        assertEquals(4, BONUS_LATENCY_TARGET_IDS.size)
        assertEquals(8, VIP_LATENCY_TARGET_IDS.size)
        assertEquals(8, PRO_LATENCY_TARGET_IDS.size)
        assertEquals(20, REWARDED_LATENCY_TARGET_IDS.size)
        assertEquals(20, (BONUS_LATENCY_TARGET_IDS + VIP_LATENCY_TARGET_IDS + PRO_LATENCY_TARGET_IDS).size)
        assertTrue(REGIONAL_LATENCY_TARGETS.map { it.id }.containsAll(REWARDED_LATENCY_TARGET_IDS))
        assertFalse("sg" in REWARDED_LATENCY_TARGET_IDS)
    }

    @Test
    fun adCooldownIsTwentySeconds() {
        assertEquals(20_000L, REWARDED_AD_COOLDOWN_MS)
        assertEquals(20L, bonusAccessSecondsRemaining(REWARDED_AD_COOLDOWN_MS, 0L))
    }

    @Test
    fun dashboardWaitsTwoSecondsBetweenCompletedRefreshes() {
        assertEquals(2_000L, REGIONAL_LATENCY_AUTO_REFRESH_MS)
    }

    @Test
    fun dashboardCatalogContainsThirtyFourAwsRegionsPhilippinesAndEightNewOoklaLocations() {
        assertEquals(43, REGIONAL_LATENCY_TARGETS.size)
        assertEquals(43, REGIONAL_LATENCY_TARGETS.map { it.regionCode }.toSet().size)
        assertEquals(43, REGIONAL_LATENCY_TARGETS.map { it.hostname }.toSet().size)
        assertTrue(REGIONAL_LATENCY_TARGETS.all { it.country.isNotBlank() && it.city.isNotBlank() && it.flag.isNotBlank() })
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
}
