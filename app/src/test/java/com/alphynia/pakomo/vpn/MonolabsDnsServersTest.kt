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
        assertEquals(listOf("cloudflare", "google"), MonolabsDnsServers.forProfile("cloudflare"))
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
}
