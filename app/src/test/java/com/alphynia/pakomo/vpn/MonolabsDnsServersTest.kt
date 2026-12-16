package com.alphynia.pakomo.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MonolabsDnsServersTest {
    @Test
    fun cloudflareIsTheOnlyAvailableResolver() {
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), MonolabsDnsServers.forProfile("cloudflare"))
        assertEquals(MonolabsDnsServers.forProfile("cloudflare"), MonolabsDnsServers.STRICT_AD_BLOCKING)
        assertEquals("cloudflare", MonolabsDnsServers.profile("unknown").id)
        assertEquals(listOf("cloudflare"), MonolabsDnsServers.profiles.map { it.id })
    }

    @Test
    fun cloudflareResolverUsesItsPublicPrimaryAndSecondaryAddresses() {
        assertEquals(listOf("1.1.1.1", "1.0.0.1"), MonolabsDnsServers.forProfile("cloudflare"))
        assertTrue(MonolabsDnsServers.profile("cloudflare").description.contains("Cloudflare"))
    }
}
