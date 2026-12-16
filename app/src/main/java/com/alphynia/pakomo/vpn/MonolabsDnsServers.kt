package com.alphynia.pakomo.vpn

/** Hidden resolver pool shared by every server location; no provider table is shown in the UI. */
internal object MonolabsDnsServers {
    private val ALL_PROVIDERS = listOf(
        "8.8.8.8", "8.8.4.4",                 // Google
        "94.140.14.14", "94.140.15.15",       // AdGuard
        "77.88.8.8", "77.88.8.1",             // Yandex
        "1.1.1.1", "1.0.0.1",                 // Cloudflare
        "9.9.9.9", "149.112.112.112",         // Quad9
        "208.67.222.222", "208.67.220.220",   // OpenDNS
    )

    /** Kept for compatibility with stored profiles; the provider addresses remain hidden from UI. */
    internal val STRICT_AD_BLOCKING = listOf("94.140.14.14", "94.140.15.15")

    fun forProfile(profile: String): List<String> = ALL_PROVIDERS
}
