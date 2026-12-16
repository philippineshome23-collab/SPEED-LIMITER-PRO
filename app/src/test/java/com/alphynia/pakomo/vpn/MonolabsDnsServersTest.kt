package com.alphynia.pakomo.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonolabsDnsServersTest {
    @Test
    fun adGuardRemainsTheDefaultAndLegacyStrictList() {
        assertEquals(listOf("94.140.14.14", "94.140.15.15"), MonolabsDnsServers.forProfile("adguard"))
        assertEquals(MonolabsDnsServers.forProfile("adguard"), MonolabsDnsServers.STRICT_AD_BLOCKING)
        assertEquals("adguard", MonolabsDnsServers.profile("unknown").id)
    }

    @Test
    fun publicDnsProfilesUseTheirCorrectPrimaryAndSecondaryResolvers() {
        assertEquals(listOf("8.8.8.8", "8.8.4.4"), MonolabsDnsServers.forProfile("google"))
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), MonolabsDnsServers.forProfile("cloudflare"))
        assertEquals(listOf("9.9.9.9", "149.112.112.112"), MonolabsDnsServers.forProfile("quad9"))
    }

    @Test
    fun adGuardIsTheOnlyProfileDescribedAsGeneralAdFiltering() {
        val adGuard = MonolabsDnsServers.profile("adguard")
        assertTrue(adGuard.description.contains("ad and tracker"))
        assertTrue(adGuard.description.contains("YouTube"))
        MonolabsDnsServers.profiles.filter { it.id != "adguard" }.forEach { profile ->
            assertTrue(profile.description.contains("does not provide general ad blocking"))
        }
    }
}
