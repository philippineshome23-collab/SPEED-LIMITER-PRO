package com.alphynia.pakomo.vpn

/** Shared public DNS resolvers configured for every MONOLABS global VPN profile. */
internal object MonolabsDnsServers {
    // These resolver addresses are kept out of the latency-location rows; the VPN applies them
    // uniformly to global traffic. Public-DNS source: https://public-dns.info/
    val VPN_DNS_SERVERS = listOf(
        "1.1.1.1",
        "1.0.0.1",
        "8.8.8.8",
        "8.8.4.4",
        "9.9.9.9",
        "149.112.112.112",
    )
}
