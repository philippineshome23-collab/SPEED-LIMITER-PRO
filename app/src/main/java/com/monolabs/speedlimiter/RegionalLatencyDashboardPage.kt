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
import androidx.compose.ui.draw.rotate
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
    newTargetIds: Set<String> = emptySet(),
    isRefreshing: Boolean,
    lastUpdatedAtMs: Long?,
    googlePingMessage: String? = null,
    selectedTargetId: String,
    freeVipTargetId: String? = null,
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
    // Keep everyday nearby locations first. Advanced/global locations remain behind VIEW ALL.
    val preferredIds = listOf("ph", "ph-manila", "ph-manila2")
    val orderedTargets = preferredIds.mapNotNull { id -> targets.find { it.id == id } } +
        targets.filterNot { it.id in preferredIds }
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
                Text(
                    if (showAllTargets) "ALL LOCATIONS · 2s BETWEEN SCANS" else "NEARBY LOCATIONS · ADVANCED HIDDEN",
                    color = secondaryText,
                    fontSize = 9.sp,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (isRefreshing) Color(0xFF343A3C) else accent)
                    .clickable(enabled = !isRefreshing, onClick = onRefresh)
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("REFRESH", color = if (isRefreshing) secondaryText else Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        visibleTargets.forEach { target ->
            val result = results[target.id]
            val latency = result?.latencyMs
            val noResponse = lastUpdatedAtMs != null && result != null && latency == null
            val signalColor = when {
                noResponse -> Color(0xFFFF5D5D)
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
                    Text(
                        location,
                        color = primaryText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "IP · ${result?.ipAddress ?: "—"}",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            when {
                                noResponse -> "— ms"
                                latency != null -> "$latency ms"
                                else -> "— ms"
                            },
                            color = signalColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (noResponse) SmallFailureMark()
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
                if (showAllTargets) "SHOW FEWER LOCATIONS" else "VIEW ALL LOCATIONS (${targets.size})",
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
private fun SmallFailureMark() {
    Box(
        modifier = Modifier
            .size(13.dp)
            .clip(CircleShape)
            .background(Color(0xFFD64B52)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(7.dp).height(1.5.dp).rotate(45f).background(Color.White, RoundedCornerShape(2.dp)))
        Box(Modifier.width(7.dp).height(1.5.dp).rotate(-45f).background(Color.White, RoundedCornerShape(2.dp)))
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
