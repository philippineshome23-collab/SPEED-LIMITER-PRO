package com.monolabs.speedlimiter

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import java.util.Locale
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
    val hostname: String?,
    val port: Int = HTTPS_PORT,
)

internal data class RegionalLatencyResult(
    val ipAddress: String?,
    val latencyMs: Long?,
    val isStale: Boolean = false,
    val city: String? = null,
    val region: String? = null,
    val country: String? = null,
)

/**
 * Public AWS S3 endpoints and public Ookla test endpoints used for TCP latency checks. These are
 * not VPN nodes, and selecting one never changes where app traffic is routed.
 * Endpoint IPs are resolved at runtime because addresses can change and vary by network.
 */
internal val CLOUDFLARE_ULTRA_TARGET =
    RegionalLatencyTarget("cloudflare-ultra", "Cloudflare", "Cloudflare Server", "☁️", "CLOUDFLARE-1.1.1.1", "1.1.1.1")

private val VERIFIED_LATENCY_TARGETS = listOf(
    RegionalLatencyTarget("us", "United States", "N. Virginia", "🇺🇸", "us-east-1", "s3.us-east-1.amazonaws.com"),
    RegionalLatencyTarget("ph", "Philippines", "Makati", "🇵🇭", "PH-Makati", "speedtest.globe.com.ph.prod.hosts.ooklaserver.net", port = 8080),
    RegionalLatencyTarget("ph-manila", "Philippines", "Manila 1", "🇵🇭", "PH-Manila-1", "speedtest1.smart.com.ph", port = 8080),
    RegionalLatencyTarget("ph-manila2", "Philippines", "Manila 2", "🇵🇭", "PH-Manila-2", "speedtest2.smart.com.ph", port = 8080),
    RegionalLatencyTarget("ph-manila3", "Philippines", "Manila 3", "🇵🇭", "PH-Manila-3", "speedtest3.smart.com.ph", port = 8080),
    RegionalLatencyTarget("us2", "United States", "Ohio", "🇺🇸", "us-east-2", "s3.us-east-2.amazonaws.com"),
    RegionalLatencyTarget("usca", "United States", "N. California", "🇺🇸", "us-west-1", "s3.us-west-1.amazonaws.com"),
    RegionalLatencyTarget("usw", "United States", "Oregon", "🇺🇸", "us-west-2", "s3.us-west-2.amazonaws.com"),
    RegionalLatencyTarget("za", "South Africa", "Cape Town", "🇿🇦", "af-south-1", "s3.af-south-1.amazonaws.com"),
    RegionalLatencyTarget("hk", "Hong Kong", "Hong Kong", "🇭🇰", "ap-east-1", "s3.ap-east-1.amazonaws.com"),
    RegionalLatencyTarget("inh", "India", "Hyderabad", "🇮🇳", "ap-south-2", "s3.ap-south-2.amazonaws.com"),
    RegionalLatencyTarget("id", "Indonesia", "Jakarta", "🇮🇩", "ap-southeast-3", "s3.ap-southeast-3.amazonaws.com"),
    RegionalLatencyTarget("my", "Malaysia", "Malaysia", "🇲🇾", "ap-southeast-5", "s3.ap-southeast-5.amazonaws.com"),
    RegionalLatencyTarget("aum", "Australia", "Melbourne", "🇦🇺", "ap-southeast-4", "s3.ap-southeast-4.amazonaws.com"),
    RegionalLatencyTarget("in", "India", "Mumbai", "🇮🇳", "ap-south-1", "s3.ap-south-1.amazonaws.com"),
    RegionalLatencyTarget("nz", "New Zealand", "New Zealand", "🇳🇿", "ap-southeast-6", "s3.ap-southeast-6.amazonaws.com"),
    RegionalLatencyTarget("jp2", "Japan", "Osaka", "🇯🇵", "ap-northeast-3", "s3.ap-northeast-3.amazonaws.com"),
    RegionalLatencyTarget("kr", "South Korea", "Seoul", "🇰🇷", "ap-northeast-2", "s3.ap-northeast-2.amazonaws.com"),
    RegionalLatencyTarget("sg", "Singapore", "Singapore", "🇸🇬", "ap-southeast-1", "s3.ap-southeast-1.amazonaws.com"),
    RegionalLatencyTarget("au", "Australia", "Sydney", "🇦🇺", "ap-southeast-2", "s3.ap-southeast-2.amazonaws.com"),
    RegionalLatencyTarget("tw", "Taiwan", "Taipei", "🇹🇼", "ap-east-2", "s3.ap-east-2.amazonaws.com"),
    RegionalLatencyTarget("th", "Thailand", "Thailand", "🇹🇭", "ap-southeast-7", "s3.ap-southeast-7.amazonaws.com"),
    RegionalLatencyTarget("jp", "Japan", "Tokyo", "🇯🇵", "ap-northeast-1", "s3.ap-northeast-1.amazonaws.com"),
    RegionalLatencyTarget("ca", "Canada", "Central", "🇨🇦", "ca-central-1", "s3.ca-central-1.amazonaws.com"),
    RegionalLatencyTarget("caw", "Canada", "Calgary", "🇨🇦", "ca-west-1", "s3.ca-west-1.amazonaws.com"),
    RegionalLatencyTarget("de", "Germany", "Frankfurt", "🇩🇪", "eu-central-1", "s3.eu-central-1.amazonaws.com"),
    RegionalLatencyTarget("ie", "Ireland", "Dublin", "🇮🇪", "eu-west-1", "s3.eu-west-1.amazonaws.com"),
    RegionalLatencyTarget("uk", "United Kingdom", "London", "🇬🇧", "eu-west-2", "s3.eu-west-2.amazonaws.com"),
    RegionalLatencyTarget("it", "Italy", "Milan", "🇮🇹", "eu-south-1", "s3.eu-south-1.amazonaws.com"),
    RegionalLatencyTarget("fr", "France", "Paris", "🇫🇷", "eu-west-3", "s3.eu-west-3.amazonaws.com"),
    RegionalLatencyTarget("es", "Spain", "Spain", "🇪🇸", "eu-south-2", "s3.eu-south-2.amazonaws.com"),
    RegionalLatencyTarget("se", "Sweden", "Stockholm", "🇸🇪", "eu-north-1", "s3.eu-north-1.amazonaws.com"),
    RegionalLatencyTarget("ch", "Switzerland", "Zurich", "🇨🇭", "eu-central-2", "s3.eu-central-2.amazonaws.com"),
    RegionalLatencyTarget("il", "Israel", "Tel Aviv", "🇮🇱", "il-central-1", "s3.il-central-1.amazonaws.com"),
    RegionalLatencyTarget("mx", "Mexico", "Central", "🇲🇽", "mx-central-1", "s3.mx-central-1.amazonaws.com"),
    RegionalLatencyTarget("bh", "Bahrain", "Manama", "🇧🇭", "me-south-1", "s3.me-south-1.amazonaws.com"),
    RegionalLatencyTarget("ae", "United Arab Emirates", "UAE", "🇦🇪", "me-central-1", "s3.me-central-1.amazonaws.com"),
    RegionalLatencyTarget("br", "Brazil", "São Paulo", "🇧🇷", "sa-east-1", "s3.sa-east-1.amazonaws.com"),
    RegionalLatencyTarget("usgw", "United States", "Oregon Gov", "🇺🇸", "us-gov-west-1", "s3.us-gov-west-1.amazonaws.com"),
    RegionalLatencyTarget("usge", "United States", "Virginia Gov", "🇺🇸", "us-gov-east-1", "s3.us-gov-east-1.amazonaws.com"),
    RegionalLatencyTarget("cn", "China", "Beijing", "🇨🇳", "cn-north-1", "s3.cn-north-1.amazonaws.com.cn"),
    RegionalLatencyTarget("cnw", "China", "Ningxia", "🇨🇳", "cn-northwest-1", "s3.cn-northwest-1.amazonaws.com.cn"),
    RegionalLatencyTarget("gt-ookla", "Guatemala", "Guatemala", "🇬🇹", "OOKLA-252", "speedtest1.tigo.net.gt", port = 8080),
    RegionalLatencyTarget("ar-ookla", "Argentina", "San Carlos de Bariloche", "🇦🇷", "OOKLA-787", "speedtest.gc-group.com.ar", port = 8080),
    RegionalLatencyTarget("bw-ookla", "Botswana", "Gaborone", "🇧🇼", "OOKLA-944", "speedtest.co.bw", port = 8080),
    RegionalLatencyTarget("gh-ookla", "Ghana", "Accra", "🇬🇭", "OOKLA-1160", "speedtest.vodafone.com.gh", port = 8080),
    RegionalLatencyTarget("bo-ookla", "Bolivia", "La Paz", "🇧🇴", "OOKLA-1053", "speedtest.nuevatel.com", port = 8080),
    RegionalLatencyTarget("ps-ookla", "Palestine", "Ramallah", "🇵🇸", "OOKLA-1075", "speedtest2.coolnet.ps", port = 8080),
    RegionalLatencyTarget("sa-ookla", "Saudi Arabia", "Riyadh", "🇸🇦", "OOKLA-608", "speedtest.saudi.net.sa", port = 8080),
    RegionalLatencyTarget("pk-ookla", "Pakistan", "Multan", "🇵🇰", "OOKLA-1321", "multan-speedtest.cyber.net.pk", port = 8080),
    RegionalLatencyTarget("nl-leaseweb", "Netherlands", "Amsterdam", "🇳🇱", "LEASEWEB-AMS", "speedtest.ams1.nl.leaseweb.net", port = 8080),
    RegionalLatencyTarget("us-leaseweb", "United States", "Washington", "🇺🇸", "LEASEWEB-WDC", "speedtest.wdc1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usny-leaseweb", "United States", "New York", "🇺🇸", "LEASEWEB-NYC", "speedtest.nyc1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usmi-leaseweb", "United States", "Miami", "🇺🇸", "LEASEWEB-MIA", "speedtest.mia1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usca-leaseweb", "United States", "San Francisco", "🇺🇸", "LEASEWEB-SFO", "speedtest.sfo12.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usda-leaseweb", "United States", "Dallas", "🇺🇸", "LEASEWEB-DAL", "speedtest.dal13.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("de-leaseweb", "Germany", "Frankfurt", "🇩🇪", "LEASEWEB-FRA", "speedtest.fra1.de.leaseweb.net", port = 8080),
    RegionalLatencyTarget("uk-leaseweb", "United Kingdom", "London", "🇬🇧", "LEASEWEB-LON", "speedtest.lon1.uk.leaseweb.net", port = 8080),
    RegionalLatencyTarget("fr-leaseweb", "France", "Marseille", "🇫🇷", "LEASEWEB-MRS", "speedtest.mrs1.fr.leaseweb.net", port = 8080),
    RegionalLatencyTarget("pl-leaseweb", "Poland", "Warsaw", "🇵🇱", "LEASEWEB-WAW", "speedtest.waw1.pl.leaseweb.net", port = 8080),
    RegionalLatencyTarget("es-leaseweb", "Spain", "Madrid", "🇪🇸", "LEASEWEB-MAD", "speedtest.mad1.es.leaseweb.net", port = 8080),
    RegionalLatencyTarget("it-leaseweb", "Italy", "Milan", "🇮🇹", "LEASEWEB-MIL", "speedtest.mil1.it.leaseweb.net", port = 8080),
    RegionalLatencyTarget("in-leaseweb", "India", "Mumbai", "🇮🇳", "LEASEWEB-BOM", "speedtest.bom1.in.leaseweb.net", port = 8080),
    RegionalLatencyTarget("sg-leaseweb", "Singapore", "Singapore", "🇸🇬", "LEASEWEB-SIN", "speedtest.sin1.sg.leaseweb.net", port = 8080),
    RegionalLatencyTarget("au-leaseweb", "Australia", "Sydney", "🇦🇺", "LEASEWEB-SYD", "speedtest.syd1.au.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usla-leaseweb", "United States", "Los Angeles", "🇺🇸", "LEASEWEB-LAX", "speedtest.lax1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("uschi-leaseweb", "United States", "Chicago", "🇺🇸", "LEASEWEB-CHI", "speedtest.chi1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usat-leaseweb", "United States", "Atlanta", "🇺🇸", "LEASEWEB-ATL", "speedtest.atl1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("usphx-leaseweb", "United States", "Phoenix", "🇺🇸", "LEASEWEB-PHX", "speedtest.phx1.us.leaseweb.net", port = 8080),
    RegionalLatencyTarget("at-leaseweb", "Austria", "Vienna", "🇦🇹", "LEASEWEB-VIE", "speedtest.vie1.at.leaseweb.net", port = 8080),
    RegionalLatencyTarget("cz-leaseweb", "Czechia", "Prague", "🇨🇿", "LEASEWEB-PRG", "speedtest.prg1.cz.leaseweb.net", port = 8080),
    RegionalLatencyTarget("hr-leaseweb", "Croatia", "Zagreb", "🇭🇷", "LEASEWEB-ZAG", "speedtest.zag1.hr.leaseweb.net", port = 8080),
    RegionalLatencyTarget("pt-leaseweb", "Portugal", "Lisbon", "🇵🇹", "LEASEWEB-LIS", "speedtest.lis1.pt.leaseweb.net", port = 8080),
    RegionalLatencyTarget("ro-leaseweb", "Romania", "Bucharest", "🇷🇴", "LEASEWEB-BUH", "speedtest.buh1.ro.leaseweb.net", port = 8080),
    RegionalLatencyTarget("tr-leaseweb", "Türkiye", "Istanbul", "🇹🇷", "LEASEWEB-IST", "speedtest.ist1.tr.leaseweb.net", port = 8080),
    RegionalLatencyTarget("jp-leaseweb", "Japan", "Tokyo", "🇯🇵", "LEASEWEB-TYO", "speedtest.tyo1.jp.leaseweb.net", port = 8080),
    RegionalLatencyTarget("hk-leaseweb", "Hong Kong", "Hong Kong", "🇭🇰", "LEASEWEB-HKG", "speedtest.hkg1.hk.leaseweb.net", port = 8080),
    RegionalLatencyTarget("kr-leaseweb", "South Korea", "Seoul", "🇰🇷", "LEASEWEB-SEL", "speedtest.sel1.kr.leaseweb.net", port = 8080),
    RegionalLatencyTarget("br-leaseweb", "Brazil", "São Paulo", "🇧🇷", "LEASEWEB-SAO", "speedtest.sao1.br.leaseweb.net", port = 8080),
    RegionalLatencyTarget("za-leaseweb", "South Africa", "Johannesburg", "🇿🇦", "LEASEWEB-JNB", "speedtest.jnb1.za.leaseweb.net", port = 8080),
)

/** Cloudflare-published edge ranges supplied for validating resolved Cloudflare locations. */
internal val CLOUDFLARE_EDGE_RANGES = listOf(
    "173.245.48.0/20", "103.21.244.0/22", "103.22.200.0/22", "103.31.4.0/22",
    "141.101.64.0/18", "108.162.192.0/18", "190.93.240.0/20", "188.114.96.0/20",
    "197.234.240.0/22", "198.41.128.0/17", "162.158.0.0/15", "104.16.0.0/13",
    "104.24.0.0/14", "172.64.0.0/13", "2400:cb00::/32", "2606:4700::/32",
    "2803:f800::/32", "2405:b500::/32", "2405:8100::/32", "2a06:98c0::/29",
    "2c0f:f248::/32", "8::/32", "131.0.72.0/22",
)

/**
 * Add every ISO country/territory flag (plus EU and UN) to the dashboard. Rows without a verified
 * public test host are directory entries only and are never presented as measured ping servers.
 */
private val COUNTRY_DIRECTORY_TARGETS: List<RegionalLatencyTarget> = run {
    val codes = Locale.getISOCountries().toSet() + setOf("EU", "UN")
    val verifiedFlags = VERIFIED_LATENCY_TARGETS.mapTo(mutableSetOf()) { it.flag }
    codes.asSequence()
        .filterNot { countryFlag(it) in verifiedFlags }
        .sorted()
        .map { code ->
            val name = when (code) {
                "EU" -> "European Union"
                "UN" -> "United Nations"
                else -> Locale("", code).getDisplayCountry(Locale.ENGLISH).ifBlank { code }
            }
            RegionalLatencyTarget(
                id = "country-$code",
                country = name,
                city = name,
                flag = countryFlag(code),
                regionCode = code,
                hostname = null,
            )
        }
        .toList()
}

internal val REGIONAL_LATENCY_TARGETS: List<RegionalLatencyTarget> =
    VERIFIED_LATENCY_TARGETS + COUNTRY_DIRECTORY_TARGETS

private fun countryFlag(code: String): String = code.uppercase(Locale.ROOT)
    .map { char -> String(Character.toChars(0x1F1E6 + char.code - 'A'.code)) }
    .joinToString("")

/** Verified test endpoints; tiers unlock dashboard probes only and do not route VPN traffic. */
internal val BONUS_LATENCY_TARGET_IDS = setOf("au", "jp", "uk", "us")
internal val VIP_LATENCY_TARGET_IDS = setOf("hk", "my", "id", "kr", "gt-ookla", "ar-ookla", "bw-ookla", "gh-ookla")
internal val PRO_LATENCY_TARGET_IDS = setOf("za", "inh", "nz", "tw", "bo-ookla", "ps-ookla", "sa-ookla", "pk-ookla")
internal val NEW_LATENCY_TARGET_IDS = setOf("ph-manila3", "sg-leaseweb", "usny-leaseweb", "jp-leaseweb", "au-leaseweb")
// Kept for existing unit-test/API compatibility; the UI no longer schedules automatic scans.
internal const val REGIONAL_LATENCY_AUTO_REFRESH_MS = 2_000L
internal const val HIGH_SPEED_LATENCY_THRESHOLD_MS = 150L
private const val SINGAPORE_BLUE_LATENCY_MS = 120L
private const val SINGAPORE_GREEN_LATENCY_MS = 240L
private const val SINGAPORE_RED_LATENCY_MS = 400L

/** Four blue bars <80ms, three green <150ms, two green <250ms, one red for higher, none unavailable. */
internal fun latencyBarsFor(latencyMs: Long?): Int = when {
    latencyMs == null -> 0
    latencyMs < 80L -> 4
    latencyMs < 150L -> 3
    latencyMs < 250L -> 2
    else -> 1
}

/**
 * Singapore targets are nearby regional endpoints for Philippine and Southeast Asian users.
 * Wider bands account for normal mobile-route jitter without changing the measured latency or
 * inventing a successful result. A row is red only when its real TCP median is at least 400ms.
 */
internal fun latencyBarsForTarget(targetId: String, latencyMs: Long?): Int {
    if (targetId != "sg" && targetId != "sg-leaseweb") return latencyBarsFor(latencyMs)
    return when {
        latencyMs == null -> 0
        latencyMs < SINGAPORE_BLUE_LATENCY_MS -> 4
        latencyMs < SINGAPORE_GREEN_LATENCY_MS -> 3
        latencyMs < SINGAPORE_RED_LATENCY_MS -> 2
        else -> 1
    }
}

internal suspend fun measureRegionalLatencies(
    context: Context,
    targets: List<RegionalLatencyTarget> = REGIONAL_LATENCY_TARGETS,
): Map<String, RegionalLatencyResult> =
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
            return@coroutineScope targets.associate {
                it.id to RegionalLatencyResult(ipAddress = null, latencyMs = null)
            }
        }

        targets.map { target ->
            async(Dispatchers.IO) {
                target.id to if (target.hostname == null) {
                    RegionalLatencyResult(ipAddress = null, latencyMs = null)
                } else {
                    probeTarget(underlyingNetwork, target)
                }
            }
        }.awaitAll().toMap()
    }

/** Keep the most recent successful reading when a later refresh cannot reach that endpoint. */
internal fun retainSuccessfulLatencyResults(
    targets: List<RegionalLatencyTarget>,
    previous: Map<String, RegionalLatencyResult>,
    refreshed: Map<String, RegionalLatencyResult>,
): Map<String, RegionalLatencyResult> = targets.associate { target ->
    val latest = refreshed[target.id]
    val prior = previous[target.id]
    val retained = when {
        latest?.latencyMs != null -> latest.copy(
            ipAddress = latest.ipAddress ?: prior?.ipAddress,
            isStale = false,
        )
        prior != null -> prior.copy(
            ipAddress = latest?.ipAddress ?: prior.ipAddress,
            isStale = true,
        )
        else -> latest
    }
    target.id to (retained ?: RegionalLatencyResult(ipAddress = null, latencyMs = null))
}

private fun probeTarget(
    network: Network,
    target: RegionalLatencyTarget,
): RegionalLatencyResult {
    val hostname = target.hostname
        ?: return RegionalLatencyResult(ipAddress = null, latencyMs = null)
    // Always resolve afresh on every scan; prefer the active mobile/Wi-Fi network, then
    // use public DNS-over-HTTPS fallbacks if Android's private DNS returns no address.
    val address = resolveIpv4Address(network, hostname)
        ?: return RegionalLatencyResult(ipAddress = null, latencyMs = null)
    if (target.id in setOf("cloudflare-edge", "cloudflare-los-angeles") && !isInCloudflareIpv4Range(address)) {
        return RegionalLatencyResult(ipAddress = null, latencyMs = null)
    }

    val samples = ArrayList<Long>(PROBE_ATTEMPTS)
    repeat(PROBE_ATTEMPTS) {
        val startedAt = System.nanoTime()
        try {
            network.socketFactory.createSocket().use { socket ->
                socket.connect(InetSocketAddress(address, target.port), CONNECT_TIMEOUT_MS)
            }
            samples += (System.nanoTime() - startedAt) / 1_000_000L
        } catch (_: IOException) {
            // Keep successful samples; the dashboard shows no fabricated IP or latency if none succeed.
        }
    }

    val latency = samples.sorted().getOrNull(samples.size / 2)
    val location = if (target.id == "cloudflare-ultra") fetchCloudflareIpLocation(address.hostAddress ?: target.hostname.orEmpty()) else null
    return RegionalLatencyResult(
        ipAddress = address.hostAddress ?: target.hostname,
        latencyMs = latency,
        city = location?.optString("city")?.takeIf { it.isNotBlank() },
        region = location?.optString("region")?.takeIf { it.isNotBlank() },
        country = location?.optString("country")?.takeIf { it.isNotBlank() },
    )
}

private fun resolveIpv4Address(network: Network?, hostname: String): Inet4Address? {
    fun choose(addresses: Array<InetAddress>?): Inet4Address? {
        val ipv4 = addresses?.filterIsInstance<Inet4Address>().orEmpty()
        if (ipv4.isEmpty()) return null
        // DNS pools may return several valid edges. Rotate the selected address between scans.
        val index = ((System.nanoTime() ushr 8) % ipv4.size).toInt()
        return ipv4[index]
    }

    val fromActiveNetwork = network?.let { active ->
        runCatching { choose(active.getAllByName(hostname)) }.getOrNull()
    }
    if (fromActiveNetwork != null) return fromActiveNetwork

    val fromSystemDns = runCatching { choose(InetAddress.getAllByName(hostname)) }.getOrNull()
    if (fromSystemDns != null) return fromSystemDns

    fun queryDns(url: String): Inet4Address? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = DNS_TIMEOUT_MS
            readTimeout = DNS_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("Accept", "application/dns-json")
            setRequestProperty("User-Agent", "MONOLABS-SpeedLimiter/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            val json = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val answers = json.optJSONArray("Answer") ?: return@runCatching null
            val addresses = (0 until answers.length()).mapNotNull { index ->
                val answer = answers.optJSONObject(index) ?: return@mapNotNull null
                if (answer.optInt("type") != 1) return@mapNotNull null
                runCatching { InetAddress.getByName(answer.optString("data")) }
                    .getOrNull()?.takeIf { it is Inet4Address }
            }.toTypedArray()
            choose(addresses)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    val encodedHost = java.net.URLEncoder.encode(hostname, Charsets.UTF_8.name())
    return queryDns("https://cloudflare-dns.com/dns-query?name=$encodedHost&type=A")
        ?: queryDns("https://dns.google/resolve?name=$encodedHost&type=A")
}

private fun fetchCloudflareIpLocation(ip: String): JSONObject? {
    fun fetchJson(url: String): JSONObject? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3_500
            readTimeout = 3_500
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MONOLABS-SpeedLimiter/1.0")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    val ipInfo = fetchJson("https://ipinfo.io/$ip/json")
    if (ipInfo != null && ipInfo.optString("ip").isNotBlank()) return ipInfo

    val countryName = runCatching {
        val connection = (URL("https://ipapi.co/$ip/country_name/").openConnection() as HttpURLConnection).apply {
            connectTimeout = 3_500
            readTimeout = 3_500
            requestMethod = "GET"
        }
        try {
            if (connection.responseCode !in 200..299) null
            else connection.inputStream.bufferedReader().use { it.readText().trim() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    return countryName?.let { JSONObject().put("ip", ip).put("country", it) }
}

private fun isInCloudflareIpv4Range(address: Inet4Address): Boolean {
    val value = address.address.fold(0L) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF).toLong() }
    return CLOUDFLARE_EDGE_RANGES.any { cidr ->
        if (":" in cidr) return@any false
        val parts = cidr.split('/')
        if (parts.size != 2) return@any false
        val base = parts[0].split('.').fold(0L) { acc, octet -> (acc shl 8) or octet.toLong() }
        val prefix = parts[1].toIntOrNull() ?: return@any false
        val mask = if (prefix == 0) 0L else (0xFFFF_FFFFL shl (32 - prefix)) and 0xFFFF_FFFFL
        (value and mask) == (base and mask)
    }
}

private const val HTTPS_PORT = 443
private const val CONNECT_TIMEOUT_MS = 1_800
private const val DNS_TIMEOUT_MS = 2_200
private const val PROBE_ATTEMPTS = 3
