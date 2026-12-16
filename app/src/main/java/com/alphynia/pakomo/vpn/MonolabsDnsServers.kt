package com.alphynia.pakomo.vpn

/** Mixed public resolver pool configured for every MONOLABS VPN server profile. */
internal object MonolabsDnsServers {
    // Provider names and addresses are intentionally not rendered in the user-facing dashboard.
    val VPN_DNS_SERVERS = listOf(
        "1.1.1.1",
        "1.0.0.1",
        "8.8.8.8",
        "8.8.4.4",
        "76.76.2.0",
        "76.76.10.0",
        "9.9.9.9",
        "149.112.112.112",
        "94.140.14.14",
        "94.140.15.15",
        "208.67.222.222",
        "208.67.220.220",
    )
}
