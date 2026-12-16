package com.alphynia.pakomo.vpn

/** Hidden AdGuard resolver shared by every server location; no provider table is shown in the UI. */
internal object MonolabsDnsServers {
    // dns.adguard.com is a Private DNS hostname; VpnService requires its IP endpoints.
    private val ADGUARD = listOf("94.140.14.14", "94.140.15.15")

    /** Kept for compatibility with stored profiles; the provider addresses remain hidden from UI. */
    internal val STRICT_AD_BLOCKING = ADGUARD

    fun forProfile(profile: String): List<String> = ADGUARD
}
