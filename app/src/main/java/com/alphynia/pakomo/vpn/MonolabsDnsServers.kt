package com.alphynia.pakomo.vpn

/** Hidden resolver profiles selected by server region; no provider table is shown in the UI. */
internal object MonolabsDnsServers {
    private val SINGAPORE = listOf("1.1.1.1", "1.0.0.1", "8.8.8.8", "8.8.4.4")
    private val UNITED_STATES = listOf("8.8.8.8", "8.8.4.4", "208.67.222.222", "208.67.220.220")
    private val OTHER_REGIONS = listOf("9.9.9.9", "149.112.112.112", "1.1.1.1", "1.0.0.1")

    /** Kept separate and never assigned to normal server profiles because it can break app trackers. */
    internal val STRICT_AD_BLOCKING = listOf("94.140.14.14", "94.140.15.15")

    fun forProfile(profile: String): List<String> = when (profile.lowercase()) {
        "singapore" -> SINGAPORE
        "united_states" -> UNITED_STATES
        else -> OTHER_REGIONS
    }
}
