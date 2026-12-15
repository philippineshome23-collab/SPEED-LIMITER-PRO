package com.monolabs.speedlimiter

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

internal data class RegionalLatencyTarget(
    val id: String,
    val country: String,
    val city: String,
    val flag: String,
    val regionCode: String,
    val hostname: String,
)

internal data class RegionalLatencyResult(
    val ipAddress: String?,
    val latencyMs: Long?,
)

/**
 * Public regional service endpoints used only for a TCP-connect latency check. These are not VPN
 * nodes, and selecting one never changes where app traffic is routed.
 */
internal val REGIONAL_LATENCY_TARGETS = listOf(
    RegionalLatencyTarget("sg", "Singapore", "Singapore", "🇸🇬", "ap-southeast-1", "s3.ap-southeast-1.amazonaws.com"),
    RegionalLatencyTarget("uk", "United Kingdom", "London", "🇬🇧", "eu-west-2", "s3.eu-west-2.amazonaws.com"),
    RegionalLatencyTarget("us", "United States", "N. Virginia", "🇺🇸", "us-east-1", "s3.us-east-1.amazonaws.com"),
    RegionalLatencyTarget("de", "Germany", "Frankfurt", "🇩🇪", "eu-central-1", "s3.eu-central-1.amazonaws.com"),
    RegionalLatencyTarget("jp", "Japan", "Tokyo", "🇯🇵", "ap-northeast-1", "s3.ap-northeast-1.amazonaws.com"),
    RegionalLatencyTarget("au", "Australia", "Sydney", "🇦🇺", "ap-southeast-2", "s3.ap-southeast-2.amazonaws.com"),
    RegionalLatencyTarget("in", "India", "Mumbai", "🇮🇳", "ap-south-1", "s3.ap-south-1.amazonaws.com"),
    RegionalLatencyTarget("fr", "France", "Paris", "🇫🇷", "eu-west-3", "s3.eu-west-3.amazonaws.com"),
)

/** Four bars <80ms, three <150ms, two <250ms, and one red bar for higher or failed probes. */
internal fun latencyBarsFor(latencyMs: Long?): Int = when {
    latencyMs == null -> 1
    latencyMs < 80L -> 4
    latencyMs < 150L -> 3
    latencyMs < 250L -> 2
    else -> 1
}

internal suspend fun measureRegionalLatencies(context: Context): Map<String, RegionalLatencyResult> =
    coroutineScope {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val activeUnderlyingNetwork = connectivity.activeNetwork?.takeIf { network ->
            val capabilities = connectivity.getNetworkCapabilities(network)
            capabilities != null &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        }
        val candidateNetworks = connectivity.allNetworks.mapNotNull { network ->
            val capabilities = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            ) {
                network to capabilities
            } else {
                null
            }
        }
        val underlyingNetwork = activeUnderlyingNetwork ?: candidateNetworks.firstOrNull {
            it.second.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }?.first ?: candidateNetworks.firstOrNull()?.first

        if (underlyingNetwork == null) {
            return@coroutineScope REGIONAL_LATENCY_TARGETS.associate {
                it.id to RegionalLatencyResult(ipAddress = null, latencyMs = null)
            }
        }

        REGIONAL_LATENCY_TARGETS.map { target ->
            async(Dispatchers.IO) {
                target.id to probeTarget(underlyingNetwork, target)
            }
        }.awaitAll().toMap()
    }

private fun probeTarget(
    network: Network,
    target: RegionalLatencyTarget,
): RegionalLatencyResult {
    val address = runCatching {
        network.getAllByName(target.hostname).firstOrNull { it is Inet4Address } as? Inet4Address
    }.getOrNull() ?: return RegionalLatencyResult(ipAddress = null, latencyMs = null)

    val samples = ArrayList<Long>(PROBE_ATTEMPTS)
    repeat(PROBE_ATTEMPTS) {
        val startedAt = System.nanoTime()
        try {
            network.socketFactory.createSocket().use { socket ->
                socket.connect(InetSocketAddress(address, HTTPS_PORT), CONNECT_TIMEOUT_MS)
            }
            samples += (System.nanoTime() - startedAt) / 1_000_000L
        } catch (_: IOException) {
            // Keep the successful samples; a missing result appears as NO REPLY in the dashboard.
        }
    }

    return RegionalLatencyResult(
        ipAddress = address.hostAddress,
        latencyMs = samples.sorted().getOrNull(samples.size / 2),
    )
}

private const val HTTPS_PORT = 443
private const val CONNECT_TIMEOUT_MS = 1_800
private const val PROBE_ATTEMPTS = 3
