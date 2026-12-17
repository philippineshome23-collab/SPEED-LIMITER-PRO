package com.alphynia.pakomo.vpn

/** Public resolver set used by the MONOLABS global VPN tunnel. */
internal data class MonolabsDnsProfile(
    val id: String,
    val label: String,
    val servers: List<String>,
    val description: String,
)

/** A single hidden resolver set; no DNS provider picker is exposed in the app. */
internal object MonolabsDnsServers {
    private val PUBLIC_DNS = listOf(
        "1.1.1.1", "1.0.0.1",
        "8.8.8.8", "8.8.4.4",
        "9.9.9.9", "149.112.112.112",
    )

    internal val STRICT_AD_BLOCKING: List<String> = PUBLIC_DNS

    val profiles: List<MonolabsDnsProfile> = listOf(
        MonolabsDnsProfile(
            id = "public-dns",
            label = "Public DNS",
            servers = PUBLIC_DNS,
            description = "Cloudflare, Google, and Quad9 public DNS resolvers.",
        ),
    )

    fun forProfile(profile: String): List<String> = PUBLIC_DNS

    fun profile(profile: String): MonolabsDnsProfile = profiles.first()
}
