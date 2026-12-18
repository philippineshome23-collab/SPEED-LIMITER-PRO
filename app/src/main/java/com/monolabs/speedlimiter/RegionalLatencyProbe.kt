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
import java.net.DatagramPacket
import java.net.DatagramSocket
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
internal val CLOUDFLARE_SECONDARY_TARGET =
    RegionalLatencyTarget("cloudflare-secondary", "Cloudflare", "Cloudflare Anycast 1.0.0.1", "☁️", "CLOUDFLARE-1.0.0.1", "1.0.0.1")
internal val CLOUDFLARE_EDGE_TARGET =
    RegionalLatencyTarget("cloudflare-edge", "Global", "Cloudflare Edge", "M", "CLOUDFLARE-EDGE", "one.one.one.one")
internal val CLOUDFLARE_LOS_ANGELES_TARGET =
    RegionalLatencyTarget("cloudflare-los-angeles", "Cloudflare", "America/Los_Angeles (PST)", "M", "CLOUDFLARE-LAX-PST", "103.21.244.0")

private val VERIFIED_LATENCY_TARGETS = listOf(
    CLOUDFLARE_ULTRA_TARGET.copy(city = "Ultra Speed · Anycast"),
    CLOUDFLARE_SECONDARY_TARGET.copy(city = "Ultra Speed · Anycast Backup"),
    CLOUDFLARE_EDGE_TARGET,
    CLOUDFLARE_LOS_ANGELES_TARGET,
    RegionalLatencyTarget("global-google-dns", "Global", "Google Public DNS", "G", "GOOGLE-DNS-8.8.8.8", "8.8.8.8", port = DNS_PORT),
    RegionalLatencyTarget("global-quad9-dns", "Global", "Quad9 Secure DNS", "Q", "QUAD9-DNS-9.9.9.9", "9.9.9.9", port = DNS_PORT),
    RegionalLatencyTarget("global-adguard-dns", "Global", "AdGuard DNS", "A", "ADGUARD-DNS-94.140.14.14", "94.140.14.14", port = DNS_PORT),
    RegionalLatencyTarget("global-opendns", "Global", "OpenDNS", "O", "OPENDNS-208.67.222.222", "208.67.222.222", port = DNS_PORT),
    RegionalLatencyTarget("ph-publicdns", "Philippines", "Muntinlupa City · Public DNS", "🇵🇭", "PUBLIC-DNS.INFO-PH", "180.193.183.230", port = DNS_PORT),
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
    RegionalLatencyTarget("ca-toronto-ookla", "Canada", "Toronto", "🇨🇦", "OOKLA-CA-TORONTO", "speedtest.nexicom.net.prod.hosts.ooklaserver.net", port = 8080),
    RegionalLatencyTarget("ca-montreal-ookla", "Canada", "Montréal", "🇨🇦", "OOKLA-CA-MONTREAL", "srv12.mtlcx03.fibrenoire.ca.prod.hosts.ooklaserver.net", port = 8080),
    RegionalLatencyTarget("ca-kitchener-ookla", "Canada", "Kitchener", "🇨🇦", "OOKLA-CA-KITCHENER", "speedtest.netflash.net", port = 8080),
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

    // Additional public IP endpoints supplied for the live server dashboard.
    RegionalLatencyTarget("ph-masaya", "Philippines", "Masaya", "🇵🇭", "PH-9658", "203.167.92.254", port = 53),
    RegionalLatencyTarget("ph-paranaque-1", "Philippines", "Parañaque City", "🇵🇭", "PH-PLDT-9299-1", "210.1.83.201", port = 53),
    RegionalLatencyTarget("ph-san-juan", "Philippines", "San Juan", "🇵🇭", "PH-PLDT-9299-2", "210.5.89.193", port = 53),
    RegionalLatencyTarget("ph-penaranda", "Philippines", "Peñaranda", "🇵🇭", "PH-PLDT-9299-3", "58.69.193.62", port = 53),
    RegionalLatencyTarget("ph-makati", "Philippines", "Makati City", "🇵🇭", "PH-PLDT-9299-4", "122.54.17.114", port = 53),
    RegionalLatencyTarget("ph-pldt-5", "Philippines", "Philippines", "🇵🇭", "PH-PLDT-9299-5", "119.92.223.242", port = 53),
    RegionalLatencyTarget("ph-pasig-1", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-6", "122.54.69.130", port = 53),
    RegionalLatencyTarget("ph-malaybalay", "Philippines", "Malaybalay", "🇵🇭", "PH-PLDT-9299-7", "122.2.5.42", port = 53),
    RegionalLatencyTarget("ph-carmona", "Philippines", "Carmona", "🇵🇭", "PH-PLDT-9299-8", "58.69.9.25", port = 53),
    RegionalLatencyTarget("ph-pldt-9", "Philippines", "Philippines", "🇵🇭", "PH-PLDT-9299-9", "27.110.232.161", port = 53),
    RegionalLatencyTarget("ph-mandaluyong", "Philippines", "Mandaluyong", "🇵🇭", "PH-PLDT-9299-10", "124.83.72.92", port = 53),
    RegionalLatencyTarget("ph-pldt-11", "Philippines", "Philippines", "🇵🇭", "PH-PLDT-9299-11", "124.106.13.147", port = 53),
    RegionalLatencyTarget("ph-muntinlupa-1", "Philippines", "Muntinlupa", "🇵🇭", "PH-PLDT-9299-12", "180.193.179.138", port = 53),
    RegionalLatencyTarget("ph-paranaque-2", "Philippines", "Parañaque City", "🇵🇭", "PH-PLDT-9299-13", "210.14.13.209", port = 53),
    RegionalLatencyTarget("ph-pasig-2", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-14", "122.54.69.14", port = 53),
    RegionalLatencyTarget("ph-muntinlupa-2", "Philippines", "Muntinlupa", "🇵🇭", "PH-PLDT-9299-15", "180.193.187.209", port = 53),
    RegionalLatencyTarget("ph-muntinlupa-3", "Philippines", "Muntinlupa", "🇵🇭", "PH-PLDT-9299-16", "119.92.163.10", port = 53),
    RegionalLatencyTarget("ph-manila-ip", "Philippines", "Manila", "🇵🇭", "PH-PLDT-9299-17", "115.146.249.49", port = 53),
    RegionalLatencyTarget("ph-pasig-3", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-18", "210.213.74.129", port = 53),
    RegionalLatencyTarget("ph-quezon-city", "Philippines", "Quezon City", "🇵🇭", "PH-PLDT-9299-19", "122.55.204.113", port = 53),
    RegionalLatencyTarget("ph-paco", "Philippines", "Paco", "🇵🇭", "PH-PLDT-9299-20", "119.93.121.146", port = 53),
    RegionalLatencyTarget("ph-pasig-4", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-21", "210.213.65.118", port = 53),
    RegionalLatencyTarget("ph-paranaque-3", "Philippines", "Parañaque City", "🇵🇭", "PH-PLDT-9299-22", "210.1.94.54", port = 53),
    RegionalLatencyTarget("ph-baguio", "Philippines", "Baguio City", "🇵🇭", "PH-PLDT-9299-23", "122.52.229.125", port = 53),
    RegionalLatencyTarget("ph-manila-ip-2", "Philippines", "Manila", "🇵🇭", "PH-PLDT-9299-24", "124.106.235.59", port = 53),
    RegionalLatencyTarget("ph-pasig-5", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-25", "210.213.242.242", port = 53),
    RegionalLatencyTarget("ph-munoz", "Philippines", "Science City of Muñoz", "🇵🇭", "PH-PLDT-9299-26", "122.53.148.193", port = 53),
    RegionalLatencyTarget("ph-muntinlupa-4", "Philippines", "Muntinlupa", "🇵🇭", "PH-PLDT-9299-27", "180.193.170.33", port = 53),
    RegionalLatencyTarget("ph-mandaluyong-2", "Philippines", "Mandaluyong", "🇵🇭", "PH-PLDT-9299-28", "124.105.212.146", port = 53),
    RegionalLatencyTarget("ph-pasig-eastern", "Philippines", "Pasig", "🇵🇭", "PH-EASTERN-9658", "116.50.230.138", port = 53),
    RegionalLatencyTarget("ph-pasig-6", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-29", "58.69.125.152", port = 53),
    RegionalLatencyTarget("ph-mandaluyong-3", "Philippines", "Mandaluyong", "🇵🇭", "PH-PLDT-9299-30", "124.105.214.110", port = 53),
    RegionalLatencyTarget("ph-quezon-city-2", "Philippines", "Quezon City", "🇵🇭", "PH-PLDT-9299-31", "122.52.117.51", port = 53),
    RegionalLatencyTarget("ph-makati-2", "Philippines", "Makati City", "🇵🇭", "PH-PLDT-9299-32", "210.5.98.130", port = 53),
    RegionalLatencyTarget("ph-magalang", "Philippines", "Magalang", "🇵🇭", "PH-PLDT-9299-33", "119.92.65.97", port = 53),
    RegionalLatencyTarget("ph-pldt-34", "Philippines", "Philippines", "🇵🇭", "PH-PLDT-9299-34", "122.55.158.66", port = 53),
    RegionalLatencyTarget("ph-manila-ip-3", "Philippines", "Manila", "🇵🇭", "PH-PLDT-9299-35", "115.146.254.38", port = 53),
    RegionalLatencyTarget("ph-makati-3", "Philippines", "Makati City", "🇵🇭", "PH-PLDT-9299-36", "122.54.23.49", port = 53),
    RegionalLatencyTarget("ph-makati-4", "Philippines", "Makati City", "🇵🇭", "PH-PLDT-9299-37", "122.55.242.174", port = 53),
    RegionalLatencyTarget("ph-quezon-city-3", "Philippines", "Quezon City", "🇵🇭", "PH-PLDT-9299-38", "210.5.64.10", port = 53),
    RegionalLatencyTarget("ph-pasig-7", "Philippines", "Pasig", "🇵🇭", "PH-PLDT-9299-39", "58.69.78.37", port = 53),
    RegionalLatencyTarget("ph-cagayan-de-oro", "Philippines", "Cagayan de Oro", "🇵🇭", "PH-PLDT-9299-40", "27.110.185.10", port = 53),
    RegionalLatencyTarget("sg-linode-1", "Singapore", "Singapore", "🇸🇬", "SG-63949-1", "139.162.50.49", port = 53),
    RegionalLatencyTarget("sg-linode-2", "Singapore", "Singapore", "🇸🇬", "SG-63949-2", "172.236.154.162", port = 53),
    RegionalLatencyTarget("sg-linode-3", "Singapore", "Singapore", "🇸🇬", "SG-63949-3", "139.162.25.221", port = 53),
    RegionalLatencyTarget("sg-linode-4", "Singapore", "Singapore", "🇸🇬", "SG-63949-4", "172.236.150.140", port = 53),
    RegionalLatencyTarget("sg-linode-5", "Singapore", "Singapore", "🇸🇬", "SG-63949-5", "139.162.23.11", port = 53),
    RegionalLatencyTarget("sg-linode-6", "Singapore", "Singapore", "🇸🇬", "SG-63949-6", "139.162.30.195", port = 53),
    RegionalLatencyTarget("sg-linode-7", "Singapore", "Singapore", "🇸🇬", "SG-63949-7", "139.162.49.7", port = 53),
    RegionalLatencyTarget("sg-linode-8", "Singapore", "Singapore", "🇸🇬", "SG-63949-8", "139.162.4.47", port = 53),
    RegionalLatencyTarget("sg-vultr-1", "Singapore", "Singapore", "🇸🇬", "SG-20473-1", "139.180.191.175", port = 53),
    RegionalLatencyTarget("sg-vultr-2", "Singapore", "Singapore", "🇸🇬", "SG-20473-2", "139.180.220.143", port = 53),
    RegionalLatencyTarget("sg-vultr-3", "Singapore", "Singapore", "🇸🇬", "SG-20473-3", "45.77.44.188", port = 53),
    RegionalLatencyTarget("sg-vultr-4", "Singapore", "Singapore", "🇸🇬", "SG-20473-4", "45.77.39.17", port = 53),
    RegionalLatencyTarget("sg-vultr-5", "Singapore", "Singapore", "🇸🇬", "SG-20473-5", "139.180.159.50", port = 53),
    RegionalLatencyTarget("sg-vultr-6", "Singapore", "Singapore", "🇸🇬", "SG-20473-6", "139.180.210.235", port = 53),
    RegionalLatencyTarget("sg-vultr-7", "Singapore", "Singapore", "🇸🇬", "SG-20473-7", "45.77.32.7", port = 53),
    RegionalLatencyTarget("sg-level3", "Singapore", "Singapore", "🇸🇬", "SG-3356", "192.221.176.16", port = 53),
    RegionalLatencyTarget("sg-starhub", "Singapore", "Singapore", "🇸🇬", "SG-4657", "111.223.91.163", port = 53),
    RegionalLatencyTarget("sg-linode-9", "Singapore", "Singapore", "🇸🇬", "SG-63949-9", "172.104.57.181", port = 53),
    RegionalLatencyTarget("sg-microsoft", "Singapore", "Singapore", "🇸🇬", "SG-8075", "20.44.248.67", port = 53),
    RegionalLatencyTarget("sg-singnet", "Singapore", "Singapore", "🇸🇬", "SG-3758", "42.61.73.150", port = 53),
    RegionalLatencyTarget("sg-godaddy", "Singapore", "Singapore", "🇸🇬", "SG-26496", "97.74.86.124", port = 53),
    RegionalLatencyTarget("sg-microsoft-2", "Singapore", "Singapore", "🇸🇬", "SG-8075-2", "13.76.130.172", port = 53),
    RegionalLatencyTarget("bg-sliven", "Bulgaria", "Sliven", "🇧🇬", "BG-29084", "84.54.131.65", port = 53),
    RegionalLatencyTarget("th-bangkok", "Thailand", "Bangkok", "🇹🇭", "TH-136906", "103.164.85.56", port = 53),
    RegionalLatencyTarget("au-noosa", "Australia", "Noosa", "🇦🇺", "AU-136580", "103.95.110.105", port = 53),
    RegionalLatencyTarget("cn-guangzhou", "China", "Guangzhou", "🇨🇳", "CN-132203", "119.29.29.29", port = 53),
    RegionalLatencyTarget("tw-taichung", "Taiwan", "Taichung", "🇹🇼", "TW-HINET", "59.125.7.96", port = 53),
    RegionalLatencyTarget("hk-hgc", "Hong Kong", "Hong Kong", "🇭🇰", "HK-9304", "118.140.0.238", port = 53),
    RegionalLatencyTarget("kr-skb", "South Korea", "South Korea", "🇰🇷", "KR-9318", "218.234.18.181", port = 53),
    RegionalLatencyTarget("kz-almaty", "Kazakhstan", "Almaty", "🇰🇿", "KZ-43994", "79.142.50.30", port = 53),
    RegionalLatencyTarget("kr-inet", "South Korea", "South Korea", "🇰🇷", "KR-17881", "203.231.233.131", port = 53),
    RegionalLatencyTarget("us-spirit", "United States", "United States", "🇺🇸", "US-2711", "204.116.57.2", port = 53),
    RegionalLatencyTarget("br-recife", "Brazil", "Recife", "🇧🇷", "BR-GVT", "186.215.192.243", port = 53),

    // Global catalog locations requested by the user. These are displayed in the dashboard,
    // but remain probe-disabled until a verified public endpoint exists for that location.
        RegionalLatencyTarget("catalog-af", "Afghanistan", "Afghanistan", "🇦🇫", "AF", null),
    RegionalLatencyTarget("catalog-ax", "Åland Islands", "Åland Islands", "🇦🇽", "AX", null),
    RegionalLatencyTarget("catalog-al", "Albania", "Albania", "🇦🇱", "AL", null),
    RegionalLatencyTarget("catalog-dz", "Algeria", "Algeria", "🇩🇿", "DZ", null),
    RegionalLatencyTarget("catalog-as", "American Samoa", "American Samoa", "🇦🇸", "AS", null),
    RegionalLatencyTarget("catalog-ad", "Andorra", "Andorra", "🇦🇩", "AD", null),
    RegionalLatencyTarget("catalog-ao", "Angola", "Angola", "🇦🇴", "AO", null),
    RegionalLatencyTarget("catalog-ai", "Anguilla", "Anguilla", "🇦🇮", "AI", null),
    RegionalLatencyTarget("catalog-aq", "Antarctica", "Antarctica", "🇦🇶", "AQ", null),
    RegionalLatencyTarget("catalog-ag", "Antigua & Barbuda", "Antigua & Barbuda", "🇦🇬", "AG", null),
    RegionalLatencyTarget("catalog-ar", "Argentina", "Argentina", "🇦🇷", "AR", null),
    RegionalLatencyTarget("catalog-am", "Armenia", "Armenia", "🇦🇲", "AM", null),
    RegionalLatencyTarget("catalog-aw", "Aruba", "Aruba", "🇦🇼", "AW", null),
    RegionalLatencyTarget("catalog-au", "Australia", "Australia", "🇦🇺", "AU", null),
    RegionalLatencyTarget("catalog-at", "Austria", "Austria", "🇦🇹", "AT", null),
    RegionalLatencyTarget("catalog-az", "Azerbaijan", "Azerbaijan", "🇦🇿", "AZ", null),
    RegionalLatencyTarget("catalog-bs", "Bahamas", "Bahamas", "🇧🇸", "BS", null),
    RegionalLatencyTarget("catalog-bh", "Bahrain", "Bahrain", "🇧🇭", "BH", null),
    RegionalLatencyTarget("catalog-bd", "Bangladesh", "Bangladesh", "🇧🇩", "BD", null),
    RegionalLatencyTarget("catalog-bb", "Barbados", "Barbados", "🇧🇧", "BB", null),
    RegionalLatencyTarget("catalog-by", "Belarus", "Belarus", "🇧🇾", "BY", null),
    RegionalLatencyTarget("catalog-be", "Belgium", "Belgium", "🇧🇪", "BE", null),
    RegionalLatencyTarget("catalog-bz", "Belize", "Belize", "🇧🇿", "BZ", null),
    RegionalLatencyTarget("catalog-bj", "Benin", "Benin", "🇧🇯", "BJ", null),
    RegionalLatencyTarget("catalog-bm", "Bermuda", "Bermuda", "🇧🇲", "BM", null),
    RegionalLatencyTarget("catalog-bt", "Bhutan", "Bhutan", "🇧🇹", "BT", null),
    RegionalLatencyTarget("catalog-bo", "Bolivia", "Bolivia", "🇧🇴", "BO", null),
    RegionalLatencyTarget("catalog-ba", "Bosnia & Herzegovina", "Bosnia & Herzegovina", "🇧🇦", "BA", null),
    RegionalLatencyTarget("catalog-bw", "Botswana", "Botswana", "🇧🇼", "BW", null),
    RegionalLatencyTarget("catalog-bv", "Bouvet Island", "Bouvet Island", "🇧🇻", "BV", null),
    RegionalLatencyTarget("catalog-br", "Brazil", "Brazil", "🇧🇷", "BR", null),
    RegionalLatencyTarget("catalog-io", "British Indian Ocean Territory", "British Indian Ocean Territory", "🇮🇴", "IO", null),
    RegionalLatencyTarget("catalog-bn", "Brunei", "Brunei", "🇧🇳", "BN", null),
    RegionalLatencyTarget("catalog-bg", "Bulgaria", "Bulgaria", "🇧🇬", "BG", null),
    RegionalLatencyTarget("catalog-bf", "Burkina Faso", "Burkina Faso", "🇧🇫", "BF", null),
    RegionalLatencyTarget("catalog-bi", "Burundi", "Burundi", "🇧🇮", "BI", null),
    RegionalLatencyTarget("catalog-kh", "Cambodia", "Cambodia", "🇰🇭", "KH", null),
    RegionalLatencyTarget("catalog-cm", "Cameroon", "Cameroon", "🇨🇲", "CM", null),
    RegionalLatencyTarget("catalog-ca", "Canada", "Canada", "🇨🇦", "CA", null),
    RegionalLatencyTarget("catalog-cv", "Cape Verde", "Cape Verde", "🇨🇻", "CV", null),
    RegionalLatencyTarget("catalog-ky", "Cayman Islands", "Cayman Islands", "🇰🇾", "KY", null),
    RegionalLatencyTarget("catalog-cf", "Central African Republic", "Central African Republic", "🇨🇫", "CF", null),
    RegionalLatencyTarget("catalog-td", "Chad", "Chad", "🇹🇩", "TD", null),
    RegionalLatencyTarget("catalog-cl", "Chile", "Chile", "🇨🇱", "CL", null),
    RegionalLatencyTarget("catalog-cn", "China", "China", "🇨🇳", "CN", null),
    RegionalLatencyTarget("catalog-cx", "Christmas Island", "Christmas Island", "🇨🇽", "CX", null),
    RegionalLatencyTarget("catalog-cc", "Cocos (Keeling) Islands", "Cocos (Keeling) Islands", "🇨🇨", "CC", null),
    RegionalLatencyTarget("catalog-co", "Colombia", "Colombia", "🇨🇴", "CO", null),
    RegionalLatencyTarget("catalog-km", "Comoros", "Comoros", "🇰🇲", "KM", null),
    RegionalLatencyTarget("catalog-cg", "Congo - Brazzaville", "Congo - Brazzaville", "🇨🇬", "CG", null),
    RegionalLatencyTarget("catalog-cd", "Congo - Kinshasa", "Congo - Kinshasa", "🇨🇩", "CD", null),
    RegionalLatencyTarget("catalog-ck", "Cook Islands", "Cook Islands", "🇨🇰", "CK", null),
    RegionalLatencyTarget("catalog-cr", "Costa Rica", "Costa Rica", "🇨🇷", "CR", null),
    RegionalLatencyTarget("catalog-ci", "Côte d’Ivoire", "Côte d’Ivoire", "🇨🇮", "CI", null),
    RegionalLatencyTarget("catalog-hr", "Croatia", "Croatia", "🇭🇷", "HR", null),
    RegionalLatencyTarget("catalog-cu", "Cuba", "Cuba", "🇨🇺", "CU", null),
    RegionalLatencyTarget("catalog-cw", "Curaçao", "Curaçao", "🇨🇼", "CW", null),
    RegionalLatencyTarget("catalog-cy", "Cyprus", "Cyprus", "🇨🇾", "CY", null),
    RegionalLatencyTarget("catalog-cz", "Czechia", "Czechia", "🇨🇿", "CZ", null),
    RegionalLatencyTarget("catalog-dk", "Denmark", "Denmark", "🇩🇰", "DK", null),
    RegionalLatencyTarget("catalog-dj", "Djibouti", "Djibouti", "🇩🇯", "DJ", null),
    RegionalLatencyTarget("catalog-dm", "Dominica", "Dominica", "🇩🇲", "DM", null),
    RegionalLatencyTarget("catalog-do", "Dominican Republic", "Dominican Republic", "🇩🇴", "DO", null),
    RegionalLatencyTarget("catalog-ec", "Ecuador", "Ecuador", "🇪🇨", "EC", null),
    RegionalLatencyTarget("catalog-eg", "Egypt", "Egypt", "🇪🇬", "EG", null),
    RegionalLatencyTarget("catalog-sv", "El Salvador", "El Salvador", "🇸🇻", "SV", null),
    RegionalLatencyTarget("catalog-gq", "Equatorial Guinea", "Equatorial Guinea", "🇬🇶", "GQ", null),
    RegionalLatencyTarget("catalog-er", "Eritrea", "Eritrea", "🇪🇷", "ER", null),
    RegionalLatencyTarget("catalog-ee", "Estonia", "Estonia", "🇪🇪", "EE", null),
    RegionalLatencyTarget("catalog-sz", "Eswatini", "Eswatini", "🇸🇿", "SZ", null),
    RegionalLatencyTarget("catalog-et", "Ethiopia", "Ethiopia", "🇪🇹", "ET", null),
    RegionalLatencyTarget("catalog-fk", "Falkland Islands", "Falkland Islands", "🇫🇰", "FK", null),
    RegionalLatencyTarget("catalog-fo", "Faroe Islands", "Faroe Islands", "🇫🇴", "FO", null),
    RegionalLatencyTarget("catalog-fj", "Fiji", "Fiji", "🇫🇯", "FJ", null),
    RegionalLatencyTarget("catalog-fi", "Finland", "Finland", "🇫🇮", "FI", null),
    RegionalLatencyTarget("catalog-fr", "France", "France", "🇫🇷", "FR", null),
    RegionalLatencyTarget("catalog-gf", "French Guiana", "French Guiana", "🇬🇫", "GF", null),
    RegionalLatencyTarget("catalog-pf", "French Polynesia", "French Polynesia", "🇵🇫", "PF", null),
    RegionalLatencyTarget("catalog-tf", "French Southern Territories", "French Southern Territories", "🇹🇫", "TF", null),
    RegionalLatencyTarget("catalog-ga", "Gabon", "Gabon", "🇬🇦", "GA", null),
    RegionalLatencyTarget("catalog-gm", "Gambia", "Gambia", "🇬🇲", "GM", null),
    RegionalLatencyTarget("catalog-ge", "Georgia", "Georgia", "🇬🇪", "GE", null),
    RegionalLatencyTarget("catalog-de", "Germany", "Germany", "🇩🇪", "DE", null),
    RegionalLatencyTarget("catalog-gh", "Ghana", "Ghana", "🇬🇭", "GH", null),
    RegionalLatencyTarget("catalog-gi", "Gibraltar", "Gibraltar", "🇬🇮", "GI", null),
    RegionalLatencyTarget("catalog-gr", "Greece", "Greece", "🇬🇷", "GR", null),
    RegionalLatencyTarget("catalog-gl", "Greenland", "Greenland", "🇬🇱", "GL", null),
    RegionalLatencyTarget("catalog-gd", "Grenada", "Grenada", "🇬🇩", "GD", null),
    RegionalLatencyTarget("catalog-gp", "Guadeloupe", "Guadeloupe", "🇬🇵", "GP", null),
    RegionalLatencyTarget("catalog-gu", "Guam", "Guam", "🇬🇺", "GU", null),
    RegionalLatencyTarget("catalog-gt", "Guatemala", "Guatemala", "🇬🇹", "GT", null),
    RegionalLatencyTarget("catalog-gg", "Guernsey", "Guernsey", "🇬🇬", "GG", null),
    RegionalLatencyTarget("catalog-gn", "Guinea", "Guinea", "🇬🇳", "GN", null),
    RegionalLatencyTarget("catalog-gw", "Guinea-Bissau", "Guinea-Bissau", "🇬🇼", "GW", null),
    RegionalLatencyTarget("catalog-gy", "Guyana", "Guyana", "🇬🇾", "GY", null),
    RegionalLatencyTarget("catalog-ht", "Haiti", "Haiti", "🇭🇹", "HT", null),
    RegionalLatencyTarget("catalog-hm", "Heard & McDonald Islands", "Heard & McDonald Islands", "🇭🇲", "HM", null),
    RegionalLatencyTarget("catalog-va", "Vatican City", "Vatican City", "🇻🇦", "VA", null),
    RegionalLatencyTarget("catalog-hn", "Honduras", "Honduras", "🇭🇳", "HN", null),
    RegionalLatencyTarget("catalog-hk", "Hong Kong SAR China", "Hong Kong SAR China", "🇭🇰", "HK", null),
    RegionalLatencyTarget("catalog-hu", "Hungary", "Hungary", "🇭🇺", "HU", null),
    RegionalLatencyTarget("catalog-is", "Iceland", "Iceland", "🇮🇸", "IS", null),
    RegionalLatencyTarget("catalog-in", "India", "India", "🇮🇳", "IN", null),
    RegionalLatencyTarget("catalog-id", "Indonesia", "Indonesia", "🇮🇩", "ID", null),
    RegionalLatencyTarget("catalog-ir", "Iran", "Iran", "🇮🇷", "IR", null),
    RegionalLatencyTarget("catalog-iq", "Iraq", "Iraq", "🇮🇶", "IQ", null),
    RegionalLatencyTarget("catalog-ie", "Ireland", "Ireland", "🇮🇪", "IE", null),
    RegionalLatencyTarget("catalog-im", "Isle of Man", "Isle of Man", "🇮🇲", "IM", null),
    RegionalLatencyTarget("catalog-il", "Israel", "Israel", "🇮🇱", "IL", null),
    RegionalLatencyTarget("catalog-it", "Italy", "Italy", "🇮🇹", "IT", null),
    RegionalLatencyTarget("catalog-jm", "Jamaica", "Jamaica", "🇯🇲", "JM", null),
    RegionalLatencyTarget("catalog-jp", "Japan", "Japan", "🇯🇵", "JP", null),
    RegionalLatencyTarget("catalog-je", "Jersey", "Jersey", "🇯🇪", "JE", null),
    RegionalLatencyTarget("catalog-jo", "Jordan", "Jordan", "🇯🇴", "JO", null),
    RegionalLatencyTarget("catalog-kz", "Kazakhstan", "Kazakhstan", "🇰🇿", "KZ", null),
    RegionalLatencyTarget("catalog-ke", "Kenya", "Kenya", "🇰🇪", "KE", null),
    RegionalLatencyTarget("catalog-ki", "Kiribati", "Kiribati", "🇰🇮", "KI", null),
    RegionalLatencyTarget("catalog-kp", "North Korea", "North Korea", "🇰🇵", "KP", null),
    RegionalLatencyTarget("catalog-kr", "South Korea", "South Korea", "🇰🇷", "KR", null),
    RegionalLatencyTarget("catalog-kw", "Kuwait", "Kuwait", "🇰🇼", "KW", null),
    RegionalLatencyTarget("catalog-kg", "Kyrgyzstan", "Kyrgyzstan", "🇰🇬", "KG", null),
    RegionalLatencyTarget("catalog-la", "Laos", "Laos", "🇱🇦", "LA", null),
    RegionalLatencyTarget("catalog-lv", "Latvia", "Latvia", "🇱🇻", "LV", null),
    RegionalLatencyTarget("catalog-lb", "Lebanon", "Lebanon", "🇱🇧", "LB", null),
    RegionalLatencyTarget("catalog-ls", "Lesotho", "Lesotho", "🇱🇸", "LS", null),
    RegionalLatencyTarget("catalog-lr", "Liberia", "Liberia", "🇱🇷", "LR", null),
    RegionalLatencyTarget("catalog-ly", "Libya", "Libya", "🇱🇾", "LY", null),
    RegionalLatencyTarget("catalog-li", "Liechtenstein", "Liechtenstein", "🇱🇮", "LI", null),
    RegionalLatencyTarget("catalog-lt", "Lithuania", "Lithuania", "🇱🇹", "LT", null),
    RegionalLatencyTarget("catalog-lu", "Luxembourg", "Luxembourg", "🇱🇺", "LU", null),
    RegionalLatencyTarget("catalog-mo", "Macao SAR China", "Macao SAR China", "🇲🇴", "MO", null),
    RegionalLatencyTarget("catalog-mg", "Madagascar", "Madagascar", "🇲🇬", "MG", null),
    RegionalLatencyTarget("catalog-mw", "Malawi", "Malawi", "🇲🇼", "MW", null),
    RegionalLatencyTarget("catalog-my", "Malaysia", "Malaysia", "🇲🇾", "MY", null),
    RegionalLatencyTarget("catalog-mv", "Maldives", "Maldives", "🇲🇻", "MV", null),
    RegionalLatencyTarget("catalog-ml", "Mali", "Mali", "🇲🇱", "ML", null),
    RegionalLatencyTarget("catalog-mt", "Malta", "Malta", "🇲🇹", "MT", null),
    RegionalLatencyTarget("catalog-mh", "Marshall Islands", "Marshall Islands", "🇲🇭", "MH", null),
    RegionalLatencyTarget("catalog-mq", "Martinique", "Martinique", "🇲🇶", "MQ", null),
    RegionalLatencyTarget("catalog-mr", "Mauritania", "Mauritania", "🇲🇷", "MR", null),
    RegionalLatencyTarget("catalog-mu", "Mauritius", "Mauritius", "🇲🇺", "MU", null),
    RegionalLatencyTarget("catalog-yt", "Mayotte", "Mayotte", "🇾🇹", "YT", null),
    RegionalLatencyTarget("catalog-mx", "Mexico", "Mexico", "🇲🇽", "MX", null),
    RegionalLatencyTarget("catalog-fm", "Micronesia", "Micronesia", "🇫🇲", "FM", null),
    RegionalLatencyTarget("catalog-md", "Moldova", "Moldova", "🇲🇩", "MD", null),
    RegionalLatencyTarget("catalog-mc", "Monaco", "Monaco", "🇲🇨", "MC", null),
    RegionalLatencyTarget("catalog-mn", "Mongolia", "Mongolia", "🇲🇳", "MN", null),
    RegionalLatencyTarget("catalog-me", "Montenegro", "Montenegro", "🇲🇪", "ME", null),
    RegionalLatencyTarget("catalog-ms", "Montserrat", "Montserrat", "🇲🇸", "MS", null),
    RegionalLatencyTarget("catalog-ma", "Morocco", "Morocco", "🇲🇦", "MA", null),
    RegionalLatencyTarget("catalog-mz", "Mozambique", "Mozambique", "🇲🇿", "MZ", null),
    RegionalLatencyTarget("catalog-mm", "Myanmar (Burma)", "Myanmar (Burma)", "🇲🇲", "MM", null),
    RegionalLatencyTarget("catalog-na", "Namibia", "Namibia", "🇳🇦", "NA", null),
    RegionalLatencyTarget("catalog-nr", "Nauru", "Nauru", "🇳🇷", "NR", null),
    RegionalLatencyTarget("catalog-np", "Nepal", "Nepal", "🇳🇵", "NP", null),
    RegionalLatencyTarget("catalog-nl", "Netherlands", "Netherlands", "🇳🇱", "NL", null),
    RegionalLatencyTarget("catalog-nc", "New Caledonia", "New Caledonia", "🇳🇨", "NC", null),
    RegionalLatencyTarget("catalog-nz", "New Zealand", "New Zealand", "🇳🇿", "NZ", null),
    RegionalLatencyTarget("catalog-ni", "Nicaragua", "Nicaragua", "🇳🇮", "NI", null),
    RegionalLatencyTarget("catalog-ne", "Niger", "Niger", "🇳🇪", "NE", null),
    RegionalLatencyTarget("catalog-ng", "Nigeria", "Nigeria", "🇳🇬", "NG", null),
    RegionalLatencyTarget("catalog-nu", "Niue", "Niue", "🇳🇺", "NU", null),
    RegionalLatencyTarget("catalog-nf", "Norfolk Island", "Norfolk Island", "🇳🇫", "NF", null),
    RegionalLatencyTarget("catalog-mk", "North Macedonia", "North Macedonia", "🇲🇰", "MK", null),
    RegionalLatencyTarget("catalog-mp", "Northern Mariana Islands", "Northern Mariana Islands", "🇲🇵", "MP", null),
    RegionalLatencyTarget("catalog-no", "Norway", "Norway", "🇳🇴", "NO", null),
    RegionalLatencyTarget("catalog-om", "Oman", "Oman", "🇴🇲", "OM", null),
    RegionalLatencyTarget("catalog-pk", "Pakistan", "Pakistan", "🇵🇰", "PK", null),
    RegionalLatencyTarget("catalog-pw", "Palau", "Palau", "🇵🇼", "PW", null),
    RegionalLatencyTarget("catalog-ps", "Palestinian Territories", "Palestinian Territories", "🇵🇸", "PS", null),
    RegionalLatencyTarget("catalog-pa", "Panama", "Panama", "🇵🇦", "PA", null),
    RegionalLatencyTarget("catalog-pg", "Papua New Guinea", "Papua New Guinea", "🇵🇬", "PG", null),
    RegionalLatencyTarget("catalog-py", "Paraguay", "Paraguay", "🇵🇾", "PY", null),
    RegionalLatencyTarget("catalog-pe", "Peru", "Peru", "🇵🇪", "PE", null),
    RegionalLatencyTarget("catalog-ph", "Philippines", "Philippines", "🇵🇭", "PH", null),
    RegionalLatencyTarget("catalog-pn", "Pitcairn Islands", "Pitcairn Islands", "🇵🇳", "PN", null),
    RegionalLatencyTarget("catalog-pl", "Poland", "Poland", "🇵🇱", "PL", null),
    RegionalLatencyTarget("catalog-pt", "Portugal", "Portugal", "🇵🇹", "PT", null),
    RegionalLatencyTarget("catalog-pr", "Puerto Rico", "Puerto Rico", "🇵🇷", "PR", null),
    RegionalLatencyTarget("catalog-qa", "Qatar", "Qatar", "🇶🇦", "QA", null),
    RegionalLatencyTarget("catalog-re", "Réunion", "Réunion", "🇷🇪", "RE", null),
    RegionalLatencyTarget("catalog-ro", "Romania", "Romania", "🇷🇴", "RO", null),
    RegionalLatencyTarget("catalog-ru", "Russia", "Russia", "🇷🇺", "RU", null),
    RegionalLatencyTarget("catalog-rw", "Rwanda", "Rwanda", "🇷🇼", "RW", null),
    RegionalLatencyTarget("catalog-bl", "St. Barthélemy", "St. Barthélemy", "🇧🇱", "BL", null),
    RegionalLatencyTarget("catalog-sh", "St. Helena", "St. Helena", "🇸🇭", "SH", null),
    RegionalLatencyTarget("catalog-kn", "St. Kitts & Nevis", "St. Kitts & Nevis", "🇰🇳", "KN", null),
    RegionalLatencyTarget("catalog-lc", "St. Lucia", "St. Lucia", "🇱🇨", "LC", null),
    RegionalLatencyTarget("catalog-mf", "St. Martin", "St. Martin", "🇲🇫", "MF", null),
    RegionalLatencyTarget("catalog-pm", "St. Pierre & Miquelon", "St. Pierre & Miquelon", "🇵🇲", "PM", null),
    RegionalLatencyTarget("catalog-vc", "St. Vincent & Grenadines", "St. Vincent & Grenadines", "🇻🇨", "VC", null),
    RegionalLatencyTarget("catalog-ws", "Samoa", "Samoa", "🇼🇸", "WS", null),
    RegionalLatencyTarget("catalog-sm", "San Marino", "San Marino", "🇸🇲", "SM", null),
    RegionalLatencyTarget("catalog-st", "São Tomé & Príncipe", "São Tomé & Príncipe", "🇸🇹", "ST", null),
    RegionalLatencyTarget("catalog-sa", "Saudi Arabia", "Saudi Arabia", "🇸🇦", "SA", null),
    RegionalLatencyTarget("catalog-sn", "Senegal", "Senegal", "🇸🇳", "SN", null),
    RegionalLatencyTarget("catalog-rs", "Serbia", "Serbia", "🇷🇸", "RS", null),
    RegionalLatencyTarget("catalog-sc", "Seychelles", "Seychelles", "🇸🇨", "SC", null),
    RegionalLatencyTarget("catalog-sl", "Sierra Leone", "Sierra Leone", "🇸🇱", "SL", null),
    RegionalLatencyTarget("catalog-sg", "Singapore", "Singapore", "🇸🇬", "SG", null),
    RegionalLatencyTarget("catalog-sx", "Sint Maarten", "Sint Maarten", "🇸🇽", "SX", null),
    RegionalLatencyTarget("catalog-sk", "Slovakia", "Slovakia", "🇸🇰", "SK", null),
    RegionalLatencyTarget("catalog-si", "Slovenia", "Slovenia", "🇸🇮", "SI", null),
    RegionalLatencyTarget("catalog-sb", "Solomon Islands", "Solomon Islands", "🇸🇧", "SB", null),
    RegionalLatencyTarget("catalog-so", "Somalia", "Somalia", "🇸🇴", "SO", null),
    RegionalLatencyTarget("catalog-za", "South Africa", "South Africa", "🇿🇦", "ZA", null),
    RegionalLatencyTarget("catalog-gs", "South Georgia & South Sandwich Islands", "South Georgia & South Sandwich Islands", "🇬🇸", "GS", null),
    RegionalLatencyTarget("catalog-ss", "South Sudan", "South Sudan", "🇸🇸", "SS", null),
    RegionalLatencyTarget("catalog-es", "Spain", "Spain", "🇪🇸", "ES", null),
    RegionalLatencyTarget("catalog-lk", "Sri Lanka", "Sri Lanka", "🇱🇰", "LK", null),
    RegionalLatencyTarget("catalog-sd", "Sudan", "Sudan", "🇸🇩", "SD", null),
    RegionalLatencyTarget("catalog-sr", "Suriname", "Suriname", "🇸🇷", "SR", null),
    RegionalLatencyTarget("catalog-sj", "Svalbard & Jan Mayen", "Svalbard & Jan Mayen", "🇸🇯", "SJ", null),
    RegionalLatencyTarget("catalog-se", "Sweden", "Sweden", "🇸🇪", "SE", null),
    RegionalLatencyTarget("catalog-ch", "Switzerland", "Switzerland", "🇨🇭", "CH", null),
    RegionalLatencyTarget("catalog-sy", "Syria", "Syria", "🇸🇾", "SY", null),
    RegionalLatencyTarget("catalog-tw", "Taiwan", "Taiwan", "🇹🇼", "TW", null),
    RegionalLatencyTarget("catalog-tj", "Tajikistan", "Tajikistan", "🇹🇯", "TJ", null),
    RegionalLatencyTarget("catalog-tz", "Tanzania", "Tanzania", "🇹🇿", "TZ", null),
    RegionalLatencyTarget("catalog-th", "Thailand", "Thailand", "🇹🇭", "TH", null),
    RegionalLatencyTarget("catalog-tl", "Timor-Leste", "Timor-Leste", "🇹🇱", "TL", null),
    RegionalLatencyTarget("catalog-tg", "Togo", "Togo", "🇹🇬", "TG", null),
    RegionalLatencyTarget("catalog-tk", "Tokelau", "Tokelau", "🇹🇰", "TK", null),
    RegionalLatencyTarget("catalog-to", "Tonga", "Tonga", "🇹🇴", "TO", null),
    RegionalLatencyTarget("catalog-tt", "Trinidad & Tobago", "Trinidad & Tobago", "🇹🇹", "TT", null),
    RegionalLatencyTarget("catalog-tn", "Tunisia", "Tunisia", "🇹🇳", "TN", null),
    RegionalLatencyTarget("catalog-tr", "Türkiye", "Türkiye", "🇹🇷", "TR", null),
    RegionalLatencyTarget("catalog-tm", "Turkmenistan", "Turkmenistan", "🇹🇲", "TM", null),
    RegionalLatencyTarget("catalog-tc", "Turks & Caicos Islands", "Turks & Caicos Islands", "🇹🇨", "TC", null),
    RegionalLatencyTarget("catalog-tv", "Tuvalu", "Tuvalu", "🇹🇻", "TV", null),
    RegionalLatencyTarget("catalog-ug", "Uganda", "Uganda", "🇺🇬", "UG", null),
    RegionalLatencyTarget("catalog-ua", "Ukraine", "Ukraine", "🇺🇦", "UA", null),
    RegionalLatencyTarget("catalog-ae", "United Arab Emirates", "United Arab Emirates", "🇦🇪", "AE", null),
    RegionalLatencyTarget("catalog-gb", "United Kingdom", "United Kingdom", "🇬🇧", "GB", null),
    RegionalLatencyTarget("catalog-us", "United States", "United States", "🇺🇸", "US", null),
    RegionalLatencyTarget("catalog-um", "U.S. Outlying Islands", "U.S. Outlying Islands", "🇺🇲", "UM", null),
    RegionalLatencyTarget("catalog-uy", "Uruguay", "Uruguay", "🇺🇾", "UY", null),
    RegionalLatencyTarget("catalog-uz", "Uzbekistan", "Uzbekistan", "🇺🇿", "UZ", null),
    RegionalLatencyTarget("catalog-vu", "Vanuatu", "Vanuatu", "🇻🇺", "VU", null),
    RegionalLatencyTarget("catalog-ve", "Venezuela", "Venezuela", "🇻🇪", "VE", null),
    RegionalLatencyTarget("catalog-vn", "Vietnam", "Vietnam", "🇻🇳", "VN", null),
    RegionalLatencyTarget("catalog-vg", "British Virgin Islands", "British Virgin Islands", "🇻🇬", "VG", null),
    RegionalLatencyTarget("catalog-vi", "U.S. Virgin Islands", "U.S. Virgin Islands", "🇻🇮", "VI", null),
    RegionalLatencyTarget("catalog-wf", "Wallis & Futuna", "Wallis & Futuna", "🇼🇫", "WF", null),
    RegionalLatencyTarget("catalog-eh", "Western Sahara", "Western Sahara", "🇪🇭", "EH", null),
    RegionalLatencyTarget("catalog-ye", "Yemen", "Yemen", "🇾🇪", "YE", null),
    RegionalLatencyTarget("catalog-zm", "Zambia", "Zambia", "🇿🇲", "ZM", null),
    RegionalLatencyTarget("catalog-zw", "Zimbabwe", "Zimbabwe", "🇿🇼", "ZW", null),
    RegionalLatencyTarget("country-EU", "European Union", "European Union", "🇪🇺", "EU", null),
    RegionalLatencyTarget("country-UN", "United Nations", "United Nations", "🇺🇳", "UN", null),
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
// The dashboard contains over 150 endpoints; live scans repeat at a measured, resource-conscious interval.
// A 30-second cadence keeps the dashboard current without repeatedly waking the radio or
// overloading public probe endpoints while the user is watching the live list.
internal const val REGIONAL_LATENCY_AUTO_REFRESH_MS = 30_000L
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

    // Some AWS/Ookla edges resolve correctly but reject a raw-IP socket probe because the
    // endpoint expects the original hostname/SNI. Retry once through HTTPS with the hostname
    // before marking the server as unavailable.
    if (samples.isEmpty() && target.port == DNS_PORT) {
        measureDnsUdpLatency(network, address)?.let { samples += it }
    } else if (samples.isEmpty() && target.port == HTTPS_PORT) {
        measureHttpsLatency(network, hostname)?.let { samples += it }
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

private fun measureHttpsLatency(network: Network, hostname: String): Long? = runCatching {
    val connection = network.openConnection(URL("https://$hostname/")).let {
        (it as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = CONNECT_TIMEOUT_MS
            requestMethod = "HEAD"
            instanceFollowRedirects = false
            useCaches = false
            setRequestProperty("User-Agent", "MONOLABS-SpeedLimiter/1.0")
        }
    }
    val startedAt = System.nanoTime()
    try {
        connection.responseCode
        (System.nanoTime() - startedAt) / 1_000_000L
    } finally {
        connection.disconnect()
    }
}.getOrNull()

private fun measureDnsUdpLatency(network: Network, address: Inet4Address): Long? = runCatching {
    DatagramSocket().use { socket ->
        network.bindSocket(socket)
        socket.soTimeout = CONNECT_TIMEOUT_MS
        val transactionId = ((System.nanoTime() ushr 8) and 0xFFFF).toInt()
        val query = byteArrayOf(
            (transactionId ushr 8).toByte(), transactionId.toByte(),
            0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
            0x07, 0x65, 0x78, 0x61, 0x6D, 0x70, 0x6C, 0x65, 0x03, 0x63, 0x6F, 0x6D,
            0x00, 0x00, 0x01, 0x00, 0x01,
        )
        val startedAt = System.nanoTime()
        socket.send(DatagramPacket(query, query.size, address, DNS_PORT))
        val response = ByteArray(512)
        socket.receive(DatagramPacket(response, response.size))
        (System.nanoTime() - startedAt) / 1_000_000L
    }
}.getOrNull()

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
private const val DNS_PORT = 53
private const val CONNECT_TIMEOUT_MS = 1_800
private const val DNS_TIMEOUT_MS = 2_200
private const val PROBE_ATTEMPTS = 3
