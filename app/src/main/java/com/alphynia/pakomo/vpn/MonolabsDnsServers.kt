package com.alphynia.pakomo.vpn

/** A classic DNS resolver profile applied by the MONOLABS VPN tunnel. */
internal data class MonolabsDnsProfile(
    val id: String,
    val label: String,
    val servers: List<String>,
    val description: String,
)

/** Resolver profiles are user-selectable; AdGuard remains the default ad/tracker-filtering option. */
internal object MonolabsDnsServers {
    private val ADGUARD = listOf("94.140.14.14", "94.140.15.15")

    internal val STRICT_AD_BLOCKING: List<String> = ADGUARD

    val profiles: List<MonolabsDnsProfile> = listOf(
        MonolabsDnsProfile(
            id = "adguard",
            label = "AdGuard DNS",
            servers = ADGUARD,
            description = "Default. Filters many ad and tracker domains in apps; YouTube ads are not reliably blocked.",
        ),
        MonolabsDnsProfile(
            id = "google",
            label = "Google Public DNS",
            servers = listOf("8.8.8.8", "8.8.4.4"),
            description = "General-purpose resolver; does not provide general ad blocking.",
        ),
        MonolabsDnsProfile(
            id = "cloudflare",
            label = "Cloudflare DNS",
            servers = listOf("1.1.1.1", "1.0.0.1"),
            description = "General-purpose resolver; does not provide general ad blocking. DNS choice may affect lookups, not raw connection speed.",
        ),
        MonolabsDnsProfile(
            id = "quad9",
            label = "Quad9 DNS",
            servers = listOf("9.9.9.9", "149.112.112.112"),
            description = "Malware-domain protection; does not provide general ad blocking.",
        ),
        MonolabsDnsProfile(
            id = "mullvad",
            label = "Mullvad DNS · Privacy",
            servers = listOf("194.242.2.2"),
            description = "Privacy-focused public resolver; does not provide general ad blocking.",
        ),
    )

    fun forProfile(profile: String): List<String> =
        profiles.firstOrNull { it.id == profile }?.servers ?: ADGUARD

    fun profile(profile: String): MonolabsDnsProfile =
        profiles.firstOrNull { it.id == profile } ?: profiles.first()
}
