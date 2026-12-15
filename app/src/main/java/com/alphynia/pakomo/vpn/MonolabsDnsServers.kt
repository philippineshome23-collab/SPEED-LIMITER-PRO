package com.alphynia.pakomo.vpn

/** DNS resolvers configured for the MONOLABS VPN tunnel; they are shared, not region-specific. */
internal object MonolabsDnsServers {
    // AdGuard filtering and Control D Ads & Tracking resolvers.
    val VPN_DNS_SERVERS = listOf(
        "94.140.14.14",
        "94.140.15.15",
        "76.76.2.2",
        "76.76.10.2",
    )
}
