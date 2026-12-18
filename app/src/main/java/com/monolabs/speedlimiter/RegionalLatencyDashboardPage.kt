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
    freeVipTargetId: String?,
    darkMode: Boolean,
    onRefresh: () -> Unit,
    onSelectTarget: (String) -> Unit,
) {
    val cardColor = if (darkMode) Color(0xFF20282C) else Color.White
    val primaryText = if (darkMode) Color.White else Color(0xFF172126)
    val secondaryText = if (darkMode) Color(0xFFABB8BC) else Color(0xFF52636A)
    val accent = Color(0xFF00C4D8)
    // Keep every verified location visible. A location without a successful scan still remains
    // listed with a dash so the catalog is not silently reduced after a refresh.
    val orderedTargets = targets.filter { it.hostname != null }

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
        googlePingMessage?.let { message ->
            Text(message, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        orderedTargets.forEach { target ->
            val result = results[target.id]
            val latency = result?.latencyMs
            val signalColor = latencySignalColor(target.id, latency, secondaryText)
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
                if (target.id == "cloudflare-ultra") {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF58F1FF), Color(0xFF1768D8), Color(0xFF10263F))))
                            .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("☁", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Black, lineHeight = 21.sp)
                            Text("1.1", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black)
                        }
                    }
                } else {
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
                    if (target.id == freeVipTargetId) {
                        Text("VIP ACCESS", color = Color(0xFFFFD166), fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                    if (target.id == "cloudflare-ultra") {
                        Text("ULTRA SPEED · CLOUDFLARE ANYCAST", color = Color(0xFF77E9F0), fontSize = 8.sp, fontWeight = FontWeight.Black)
                    }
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

    }
}

@Composable
private fun LatencySignalBars(targetId: String, latencyMs: Long?) {
    val bars = latencyBarsForTarget(targetId, latencyMs)
    val activeColor = latencySignalColor(targetId, latencyMs, Color(0xFF566166))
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

private fun latencySignalColor(targetId: String, latencyMs: Long?, unavailable: Color): Color = when {
    latencyMs == null -> unavailable
    latencyBarsForTarget(targetId, latencyMs) >= 4 -> Color(0xFF4285FF)
    latencyBarsForTarget(targetId, latencyMs) == 3 -> Color(0xFF4BE0A0)
    latencyBarsForTarget(targetId, latencyMs) == 2 -> Color(0xFFFFA64D)
    else -> Color(0xFFFF5D5D)
}
