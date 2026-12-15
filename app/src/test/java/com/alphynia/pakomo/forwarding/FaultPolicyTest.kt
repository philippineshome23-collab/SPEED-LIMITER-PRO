package com.alphynia.pakomo.forwarding

import com.alphynia.pakomo.core.model.SpecialFaultConfig
import com.alphynia.pakomo.core.model.TargetScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaultPolicyTest {
    @Test
    fun blockedDomainsRejectMatchingDnsAndTcpHostsButLeaveOtherHostsAlone() {
        val policy = FaultRuntime(
            scope = TargetScope.APPLICATIONS,
            config = SpecialFaultConfig(),
            selectedAppDomains = emptyMap(),
            addressDomains = emptyList(),
            attributor = null,
            blockedDomains = listOf("example.com"),
        )
        val fault = policy.resolve(null)

        assertTrue(fault.usesDomainFilter)
        assertEquals(
            UdpFault.Dns(com.alphynia.pakomo.core.model.DnsFailureResult.NXDOMAIN),
            fault.decideUdp("1.1.1.1", 53, "sub.example.com"),
        )
        assertEquals(TcpFault.Reset, fault.decideTcp("sub.example.com", 443, TcpDecisionPhase.POST_CONNECT))
        assertEquals(TcpFault.None, fault.decideTcp("notexample.com", 443, TcpDecisionPhase.POST_CONNECT))
        assertEquals(UdpFault.None, fault.decideUdp("1.1.1.1", 53, "allowed.net"))
    }
}
