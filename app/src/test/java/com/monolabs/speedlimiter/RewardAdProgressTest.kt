package com.monolabs.speedlimiter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RewardAdProgressTest {
    @Test
    fun bonusTierRequiresFiveCompletedRewards() {
        assertEquals(4, rewardAdTierProgress(4).completed)
        assertEquals(5, rewardAdTierProgress(4).required)
        assertFalse(rewardAdTierProgress(4).bonusUnlocked)
        assertEquals("VIP SERVER", rewardAdTierProgress(5).label)
        assertTrue(rewardAdTierProgress(5).bonusUnlocked)
        assertEquals(0, rewardAdTierProgress(5).completed)
        assertEquals(10, rewardAdTierProgress(5).required)
    }

    @Test
    fun vipAndProTiersAdvanceAtTenAndFifteenAdditionalRewards() {
        assertEquals("VIP SERVER", rewardAdTierProgress(14).label)
        assertEquals(9, rewardAdTierProgress(14).completed)
        assertEquals("PRO SERVER", rewardAdTierProgress(15).label)
        assertEquals(0, rewardAdTierProgress(15).completed)
        assertEquals(15, rewardAdTierProgress(15).required)
        assertEquals(15, rewardAdTierProgress(30).completed)
    }

    @Test
    fun accessCountdownIncludesDaysWhenMoreThanOneDayRemain() {
        assertEquals("02:59:00", formatRewardAccessTime(10_740L))
        assertEquals("1d 01:01:01", formatRewardAccessTime(90_061L))
        assertTrue(formatRewardAccessTime(-10L).startsWith("00:00:00"))
    }
}
