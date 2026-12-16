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

@Composable
internal fun RegionalLatencyDashboardPage(
    results: Map<String, RegionalLatencyResult>,
    targets: List<RegionalLatencyTarget>,
    newTargetIds: Set<String>,
    isRefreshing: Boolean,
    lastUpdatedAtMs: Long?,
    googlePingMessage: String?,
    selectedTargetId: String,
    showAllTargets: Boolean,
    darkMode: Boolean,
    onRefresh: () -> Unit,
    onToggleShowAll: () -> Unit,
    onSelectTarget: (String) -> Unit,
) {
    val cardColor = if (darkMode) Color(0xFF20282C) else Color.White
    val primaryText = if (darkMode) Color.White else Color(0xFF172126)
    val secondaryText = if (darkMode) Color(0xFFABB8BC) else Color(0xFF52636A)
    val accent = Color(0xFF00C4D8)
    val measuredLatencies = results.values.mapNotNull { it.latencyMs }
    val fastestLatency = measuredLatencies.minOrNull()
    val slowestLatency = measuredLatencies.maxOrNull()
    val cloudflareResult = results["cloudflare-ultra"]
    val cloudflareLocation = listOfNotNull(
        cloudflareResult?.city,
        cloudflareResult?.region,
        cloudflareResult?.country,
    ).distinct().joinToString(", ").ifBlank { "Cloudflare network location" }
    val cloudflareDetails = listOfNotNull(
        cloudflareResult?.ipAddress?.let { "IP · $it" },
        cloudflareLocation,
    ).joinToString(" · ").ifBlank { "Scan to get Cloudflare IP details" }
    // Show every verified probe target, including US regions, with its resolved IP and live TCP ping.
    val orderedTargets = targets.filterNot { it.id == "cloudflare-ultra" }
    val visibleTargets = if (showAllTargets) orderedTargets else orderedTargets.take(3)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${orderedTargets.size} LOCATIONS", color = primaryText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("TAP SCAN TO UPDATE SERVERS", color = secondaryText, fontSize = 9.sp)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF163D48), Color(0xFF10252E))))
                        .border(1.4.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(13.dp))
                        .clickable(onClick = onRefresh)
                        .padding(horizontal = 13.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            listOf(5.dp, 8.dp, 11.dp).forEach { barHeight ->
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(barHeight)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(accent),
                                )
                            }
                        }
                        Text("PING", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 0.8.sp)
                    }
                    Text(fastestLatency?.let { "$it ms" } ?: "— ms", color = primaryText, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isRefreshing) cardColor else Color(0xFF00C4D8))
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isRefreshing, onClick = onRefresh)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text("↻", color = if (isRefreshing) secondaryText else Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(if (isRefreshing) "SCANNING" else "REFRESH", color = if (isRefreshing) secondaryText else Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        googlePingMessage?.let { message ->
            Text(message, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        LatencyProfileCard(
            title = "Cloudflare Server",
            subtitle = cloudflareDetails,
            latencyMs = cloudflareResult?.latencyMs,
            accent = Color(0xFF7CFFFF),
            onClick = { onSelectTarget("cloudflare-ultra") },
        )
        visibleTargets.forEach { target ->
            val result = results[target.id]
            val latency = result?.latencyMs
            val signalColor = when {
                latency == null -> secondaryText
                target.id == "sg" || target.id == "sg-leaseweb" -> when {
                    latency < 120L -> Color(0xFF4285FF)
                    latency < 400L -> Color(0xFF4BE0A0)
                    else -> Color(0xFFFF5D5D)
                }
                latency < 80L -> Color(0xFF4285FF)
                latency < 250L -> Color(0xFF4BE0A0)
                else -> Color(0xFFFF5D5D)
            }
            val location = if (target.city.equals(target.country, ignoreCase = true)) {
                target.country
            } else {
                "${target.city}, ${target.country}"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(19.dp))
                    .background(cardColor)
                    .border(
                        width = if (target.id == selectedTargetId) 1.5.dp else 1.dp,
                        color = if (target.id == selectedTargetId) accent else Color(0xFF39464B),
                        shape = RoundedCornerShape(19.dp),
                    )
                    .clickable(enabled = target.hostname != null) {
                        onSelectTarget(target.id)
                    }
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
                    Text(
                        location,
                        color = primaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (target.id in newTargetIds) {
                        Text("NEW SERVER", color = Color(0xFF59D6AA), fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                    if (target.hostname == null) {
                        Text(
                            "NO VERIFIED PING SERVER",
                            color = secondaryText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            "IP · ${result?.ipAddress ?: "—"}",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (result?.isStale == true) {
                        Text("LAST SUCCESSFUL PING", color = secondaryText, fontSize = 8.sp)
                    }
                }
                Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                when {
                                target.hostname == null -> "— ms"
                                latency != null -> "$latency ms"
                                else -> "— ms"
                            },
                            color = signalColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                        LatencySignalBars(targetId = target.id, latencyMs = latency)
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
                if (showAllTargets) "SHOW FEWER SERVERS" else "VIEW ALL SERVERS (${orderedTargets.size})",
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
private fun LatencyProfileCard(
    title: String,
    subtitle: String,
    latencyMs: Long?,
    accent: Color,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(5.dp, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF17263D))
            .border(1.dp, accent.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF293A55), Color(0xFF101A2A))))
                .border(2.dp, accent.copy(alpha = 0.75f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("⚡", color = accent, fontSize = 21.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFFB7C5D6), fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(
            latencyMs?.let { "$it ms" } ?: "—",
            color = accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun LatencySignalBars(targetId: String, latencyMs: Long?) {
    val bars = latencyBarsForTarget(targetId, latencyMs)
    val activeColor = when {
        latencyMs == null -> Color(0xFF566166)
        targetId == "sg" || targetId == "sg-leaseweb" -> when {
            latencyMs < 120L -> Color(0xFF4285FF)
            latencyMs < 400L -> Color(0xFF4BE0A0)
            else -> Color(0xFFFF5D5D)
        }
        latencyMs < 80L -> Color(0xFF4285FF)
        latencyMs < 250L -> Color(0xFF4BE0A0)
        else -> Color(0xFFFF5D5D)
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
