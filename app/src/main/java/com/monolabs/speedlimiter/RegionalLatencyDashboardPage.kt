package com.monolabs.speedlimiter

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alphynia.pakomo.vpn.MonolabsDnsServers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun RegionalLatencyDashboardPage(
    results: Map<String, RegionalLatencyResult>,
    isRefreshing: Boolean,
    lastUpdatedAtMs: Long?,
    selectedTargetId: String,
    showAllTargets: Boolean,
    darkMode: Boolean,
    onRefresh: () -> Unit,
    onToggleShowAll: () -> Unit,
    onSelectTarget: (String) -> Unit,
) {
    val cardColor = if (darkMode) Color(0xFF20282C) else Color.White
    val panelColor = if (darkMode) Color(0xFF14252B) else Color(0xFFEAF7F8)
    val primaryText = if (darkMode) Color.White else Color(0xFF172126)
    val secondaryText = if (darkMode) Color(0xFFABB8BC) else Color(0xFF52636A)
    val accent = Color(0xFF00C4D8)
    val vpnDnsSummary = MonolabsDnsServers.VPN_DNS_SERVERS.joinToString(" · ")
    val orderedTargets = remember(results) {
        if (results.values.none { it.latencyMs != null }) {
            REGIONAL_LATENCY_TARGETS
        } else {
            REGIONAL_LATENCY_TARGETS.sortedWith(
                compareBy<RegionalLatencyTarget> { results[it.id]?.latencyMs ?: Long.MAX_VALUE }
                    .thenBy { REGIONAL_LATENCY_TARGETS.indexOf(it) },
            )
        }
    }
    val visibleTargets = if (showAllTargets) orderedTargets else orderedTargets.take(4)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "PRIVATE FAST CONNECTION",
                    color = accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.7.sp,
                )
                Text(
                    "REGIONAL LATENCY DASHBOARD",
                    color = secondaryText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF3B2024))
                    .border(1.dp, Color(0xFFFF6666), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Text("TEST ONLY", color = Color(0xFFFF8585), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(panelColor)
                .border(1.dp, Color(0xFF00A8B8).copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("LATENCY TEST ONLY · NOT A VPN SERVER", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                "This checks TCP connection time to public regional cloud endpoints. Choosing a row only highlights a test target; it does not connect to a VPN server or move your app traffic.",
                color = primaryText,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
            Text(
                "Tests use the phone's underlying Wi-Fi/mobile network and bypass the MONOLABS tunnel. Bars rate TCP latency to each row's TEST IP, not cellular signal; Home speed limits do not change these results or boost radio signal. The MONOLABS DNS shown below is shared across regions and only applies when the VPN is active; these probes do not use it.",
                color = secondaryText,
                fontSize = 10.sp,
                lineHeight = 15.sp,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("REGIONAL TEST TARGETS", color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("3 TCP samples · auto-refresh every 30 seconds", color = secondaryText, fontSize = 10.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (isRefreshing) Color(0xFF343A3C) else accent)
                    .clickable(enabled = !isRefreshing, onClick = onRefresh)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (isRefreshing) "TESTING…" else "REFRESH",
                    color = if (isRefreshing) secondaryText else Color.Black,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (lastUpdatedAtMs != null) {
            Text(
                "Last measured ${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(lastUpdatedAtMs))}",
                color = secondaryText,
                fontSize = 10.sp,
            )
        }

        visibleTargets.forEach { target ->
            val result = results[target.id]
            val latency = result?.latencyMs
            val selected = target.id == selectedTargetId
            val scoreColor = when {
                latency == null || latency >= 250L -> Color(0xFFFF5D5D)
                latency >= 150L -> Color(0xFFFFC857)
                else -> Color(0xFF4BE0A0)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(19.dp))
                    .background(cardColor)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) accent else Color(0xFF39464B),
                        shape = RoundedCornerShape(19.dp),
                    )
                    .clickable { onSelectTarget(target.id) }
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .shadow(5.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFF3B555B), Color(0xFF111A1D))))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(target.flag, fontSize = 25.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(target.country, color = primaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text("${target.city} · AWS ${target.regionCode}", color = secondaryText, fontSize = 10.sp)
                            Text(
                                "MONOLABS DNS · $vpnDnsSummary",
                                color = secondaryText,
                                fontSize = 8.sp,
                                lineHeight = 11.sp,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                latency?.let { "$it ms" } ?: if (isRefreshing) "TESTING" else "NO REPLY",
                                color = scoreColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(3.dp))
                            LatencySignalBars(latencyMs = latency)
                        }
                    }
                    Text(
                        "TEST IP · ${result?.ipAddress ?: if (isRefreshing) "Resolving…" else "Unavailable"}",
                        color = secondaryText,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "TCP TARGET · ${target.hostname}:443",
                        color = secondaryText,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selected) {
                        Text(
                            "SELECTED TEST TARGET · DOES NOT CHANGE VPN",
                            color = accent,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(15.dp))
                .background(cardColor)
                .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(15.dp))
                .clickable(onClick = onToggleShowAll)
                .padding(vertical = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (showAllTargets) "SHOW FEWER REGIONS" else "VIEW ALL REGIONS (${REGIONAL_LATENCY_TARGETS.size})",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LatencySignalBars(latencyMs: Long?) {
    val bars = latencyBarsFor(latencyMs)
    val activeColor = when {
        latencyMs == null || latencyMs >= 250L -> Color(0xFFFF5D5D)
        latencyMs >= 150L -> Color(0xFFFFC857)
        else -> Color(0xFF4BE0A0)
    }
    val heights = listOf(7.dp, 11.dp, 15.dp, 19.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        heights.forEachIndexed { index, height ->
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(height)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (index < bars) activeColor else Color(0xFF566166).copy(alpha = 0.5f)),
            )
        }
    }
}
