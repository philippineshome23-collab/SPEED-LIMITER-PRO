package com.alphynia.pakomo.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonolabsDnsServersTest {
    @Test
    fun combinedPublicDnsProfileStaysTheDefaultResolverSet() {
        val expected = listOf("1.1.1.1", "1.0.0.1", "8.8.8.8", "8.8.4.4", "9.9.9.9", "149.112.112.112")
        assertEquals(expected, MonolabsDnsServers.forProfile("public-dns"))
        assertEquals(expected, MonolabsDnsServers.STRICT_AD_BLOCKING)
        assertEquals("public-dns", MonolabsDnsServers.profile("unknown").id)
    }

    @Test
    fun settingsProfilesExposeNamedResolvers() {
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), MonolabsDnsServers.forProfile("cloudflare"))
        assertEquals(listOf("8.8.8.8", "8.8.4.4"), MonolabsDnsServers.forProfile("google"))
        assertEquals(listOf("9.9.9.9", "149.112.112.112"), MonolabsDnsServers.forProfile("quad9"))
        assertEquals(listOf("94.140.14.14", "94.140.15.15"), MonolabsDnsServers.forProfile("adguard"))
        assertTrue(MonolabsDnsServers.profiles.map { it.id }.containsAll(listOf("cloudflare", "google", "quad9", "adguard")))
    }

    @Test
    fun combinedResolverDescribesAllDefaultProviders() {
        assertTrue(MonolabsDnsServers.profile("public-dns").description.contains("Cloudflare"))
        assertTrue(MonolabsDnsServers.profile("public-dns").description.contains("Google"))
        assertTrue(MonolabsDnsServers.profile("public-dns").description.contains("Quad9"))
    }

    @Test
    fun requestedPublicAndFamilyDnsProfilesUseVerifiedResolverAddresses() {
        assertEquals(listOf("84.200.69.80", "84.200.70.40"), MonolabsDnsServers.forProfile("dns-watch-germany"))
        assertEquals(listOf("91.239.100.100"), MonolabsDnsServers.forProfile("uncensored-dns"))
        assertEquals(listOf("185.228.168.168", "185.228.169.168"), MonolabsDnsServers.forProfile("cleanbrowsing-family"))
        assertEquals(listOf("94.140.14.15", "94.140.15.16"), MonolabsDnsServers.forProfile("adguard-family"))
    }
}
