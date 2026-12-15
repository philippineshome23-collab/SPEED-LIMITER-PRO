package com.alphynia.pakomo.vpn

/** Shared DNS resolver configured for every MONOLABS VPN server profile. */
internal object MonolabsDnsServers {
    // AdGuard DNS is applied uniformly to all server profiles.
    val VPN_DNS_SERVERS = listOf(
        "94.140.14.14",
    )
}
