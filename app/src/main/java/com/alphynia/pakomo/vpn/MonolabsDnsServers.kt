package com.alphynia.pakomo.vpn

/** Internal Cloudflare resolver used by the MONOLABS VPN tunnel. */
internal data class MonolabsDnsProfile(
    val id: String,
    val label: String,
    val servers: List<String>,
    val description: String,
)

/** A single fixed resolver; no DNS provider picker is exposed in the app. */
internal object MonolabsDnsServers {
    private val CLOUDFLARE = listOf("1.1.1.1", "1.0.0.1")

    internal val STRICT_AD_BLOCKING: List<String> = CLOUDFLARE

    val profiles: List<MonolabsDnsProfile> = listOf(
        MonolabsDnsProfile(
            id = "cloudflare",
            label = "Cloudflare",
            servers = CLOUDFLARE,
            description = "Cloudflare public DNS resolver.",
        ),
    )

    fun forProfile(profile: String): List<String> = CLOUDFLARE

    fun profile(profile: String): MonolabsDnsProfile = profiles.first()
}
