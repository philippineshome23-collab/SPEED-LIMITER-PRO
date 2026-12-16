package com.monolabs.speedlimiter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestProvidersTest {
    @Test
    fun parsesLibreSpeedEndpointsWithTheirConfiguredRelativePaths() {
        val json = """
            [
              {
                "name":"Tokyo Test",
                "server":"https://tokyo.example/backend",
                "id":12,
                "dlURL":"garbage.php",
                "ulURL":"empty.php",
                "pingURL":"empty.php"
              },
              {
                "name":"Incomplete server",
                "server":"https://broken.example"
              }
            ]
        """.trimIndent()

        val servers = parseLibreSpeedServers(json)

        assertEquals(1, servers.size)
        assertEquals("Tokyo Test", servers.single().name)
        assertEquals("https://tokyo.example/backend", servers.single().server)
        assertEquals("garbage.php", servers.single().downloadUrl)
        assertEquals("empty.php", servers.single().uploadUrl)
        assertEquals("empty.php", servers.single().pingUrl)
    }

    @Test
    fun throughputConversionUsesMegabitsPerSecondAndRejectsInvalidDurations() {
        assertEquals(8.0, speedMbpsFromBytes(1_000_000L, 1_000_000_000L)!!, 0.0001)
        assertNull(speedMbpsFromBytes(0L, 1_000_000_000L))
        assertNull(speedMbpsFromBytes(1_000L, 0L))
        assertTrue(SpeedTestProvider.entries.map { it.label }.containsAll(listOf("Cloudflare", "M-Lab", "LibreSpeed")))
    }
}
