package com.alphynia.pakomo.vpn

/** Hidden resolver profiles selected by server region; no provider table is shown in the UI. */
internal object MonolabsDnsServers {
    private val GOOGLE = listOf("8.8.8.8", "8.8.4.4")

    /** Kept separate and never assigned to normal server profiles because it can break app trackers. */
    internal val STRICT_AD_BLOCKING = listOf("94.140.14.14", "94.140.15.15")

    fun forProfile(profile: String): List<String> = when (profile.lowercase()) {
        else -> GOOGLE
    }
}
