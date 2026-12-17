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
        MonolabsDnsProfile(
            id = "opendns",
            label = "OpenDNS",
            servers = listOf("208.67.222.222", "208.67.220.220"),
            description = "Filtering and reliability options · 208.67.222.222 / 208.67.220.220",
        ),
        MonolabsDnsProfile(
            id = "dns-sb",
            label = "DNS.SB",
            servers = listOf("185.222.222.222", "45.11.45.11"),
            description = "Public resolver option · 185.222.222.222 / 45.11.45.11",
        ),
        MonolabsDnsProfile(
            id = "yandex",
            label = "Yandex DNS",
            servers = listOf("77.88.8.8", "77.88.8.1"),
            description = "Public resolver option · 77.88.8.8 / 77.88.8.1",
        ),
        MonolabsDnsProfile(
            id = "control-d",
            label = "Control D",
            servers = listOf("76.76.2.0"),
            description = "Public resolver option · 76.76.2.0",
        ),
        MonolabsDnsProfile(
            id = "dns0",
            label = "dns0.eu",
            servers = listOf("193.110.81.0", "185.253.5.0"),
            description = "European privacy and security resolver · 193.110.81.0 / 185.253.5.0",
        ),
        MonolabsDnsProfile(
            id = "dns-watch-germany",
            label = "DNS.Watch · Germany",
            servers = listOf("84.200.69.80", "84.200.70.40"),
            description = "Germany-based public resolver · 84.200.69.80 / 84.200.70.40",
        ),
        MonolabsDnsProfile(
            id = "uncensored-dns",
            label = "UncensoredDNS · Denmark",
            servers = listOf("91.239.100.100"),
            description = "UncensoredDNS anycast resolver · 91.239.100.100 (DoH/DoT also available from the provider)",
        ),
        MonolabsDnsProfile(
            id = "cleanbrowsing-family",
            label = "CleanBrowsing · Family Filter",
            servers = listOf("185.228.168.168", "185.228.169.168"),
            description = "Family filter for adult content · 185.228.168.168 / 185.228.169.168",
        ),
        MonolabsDnsProfile(
            id = "nextdns",
            label = "NextDNS",
            servers = listOf("45.90.28.0", "5.182.208.0"),
            description = "Customizable filtering examples · 45.90.28.0 / 5.182.208.0",
        ),
        MonolabsDnsProfile(
            id = "adguard-family",
            label = "AdGuard Family",
            servers = listOf("94.140.14.15", "94.140.15.16"),
            description = "Family Protection · family.adguard-dns.com · 94.140.14.15 / 94.140.15.16",
        ),
    )

    fun forProfile(profile: String): List<String> = profile(profile).servers

    fun profile(profile: String): MonolabsDnsProfile =
        profiles.firstOrNull { it.id == profile } ?: profiles.first()
}
