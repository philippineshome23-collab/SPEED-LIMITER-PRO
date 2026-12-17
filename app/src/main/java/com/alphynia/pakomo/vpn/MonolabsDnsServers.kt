package com.alphynia.pakomo.vpn

/** Public resolver profiles used by the MONOLABS global VPN tunnel. */
internal data class MonolabsDnsProfile(
    val id: String,
    val label: String,
    val servers: List<String>,
    val description: String,
)

/**
 * DNS choices are exposed only in Settings. They are resolver profiles, not IP Location rows.
 * The combined public profile remains the default and is used for strict blocking compatibility.
 */
internal object MonolabsDnsServers {
    private val CLOUDFLARE = listOf("1.1.1.1", "1.0.0.1")
    private val GOOGLE = listOf("8.8.8.8", "8.8.4.4")
    private val QUAD9 = listOf("9.9.9.9", "149.112.112.112")
    private val ADGUARD = listOf("94.140.14.14", "94.140.15.15")
    private val PUBLIC_DNS = CLOUDFLARE + GOOGLE + QUAD9

    internal val STRICT_AD_BLOCKING: List<String> = PUBLIC_DNS

    val profiles: List<MonolabsDnsProfile> = listOf(
        MonolabsDnsProfile(
            id = "public-dns",
            label = "Public DNS (Combined)",
            servers = PUBLIC_DNS,
            description = "Cloudflare, Google, and Quad9 public DNS resolvers.",
        ),
        MonolabsDnsProfile(
            id = "cloudflare",
            label = "Cloudflare",
            servers = CLOUDFLARE,
            description = "Privacy-focused public resolver · 1.1.1.1 / 1.0.0.1",
        ),
        MonolabsDnsProfile(
            id = "google",
            label = "Google",
            servers = GOOGLE,
            description = "Broad-reliability public resolver · 8.8.8.8 / 8.8.4.4",
        ),
        MonolabsDnsProfile(
            id = "quad9",
            label = "Quad9",
            servers = QUAD9,
            description = "Security-focused public resolver · 9.9.9.9 / 149.112.112.112",
        ),
        MonolabsDnsProfile(
            id = "adguard",
            label = "AdGuard",
            servers = ADGUARD,
            description = "Public resolver with ad-blocking support · 94.140.14.14 / 94.140.15.15",
        ),
    )

    fun forProfile(profile: String): List<String> = profile(profile).servers

    fun profile(profile: String): MonolabsDnsProfile =
        profiles.firstOrNull { it.id == profile } ?: profiles.first()
}
