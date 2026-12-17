package com.alphynia.pakomo.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonolabsDnsServersTest {
    @Test
    fun combinedPublicDnsProfileStaysHiddenFromTheProviderPicker() {
        val expected = listOf("1.1.1.1", "1.0.0.1", "8.8.8.8", "8.8.4.4", "9.9.9.9", "149.112.112.112")
        assertEquals(expected, MonolabsDnsServers.forProfile("public-dns"))
        assertEquals(expected, MonolabsDnsServers.STRICT_AD_BLOCKING)
        assertEquals("public-dns", MonolabsDnsServers.profile("unknown").id)
        assertEquals(listOf("public-dns"), MonolabsDnsServers.profiles.map { it.id })
    }

    @Test
    fun combinedResolverDescribesAllRequestedProviders() {
        assertTrue(MonolabsDnsServers.profile("public-dns").description.contains("Cloudflare"))
        assertTrue(MonolabsDnsServers.profile("public-dns").description.contains("Google"))
        assertTrue(MonolabsDnsServers.profile("public-dns").description.contains("Quad9"))
    }
}
