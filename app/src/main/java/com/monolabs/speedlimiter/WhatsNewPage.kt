package com.monolabs.speedlimiter

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alphynia.pakomo.R

private const val MONOLABS_FACEBOOK_URL = "https://www.facebook.com/profile.php?id=61594131315720"

@Composable
internal fun WhatsNewPage(
    darkMode: Boolean,
    onExit: () -> Unit,
    onContinue: () -> Unit,
    onFollowFacebook: () -> Unit,
) {
    val background = if (darkMode) Color(0xFF08111D) else Color(0xFFF3F6F7)
    val primary = if (darkMode) Color.White else Color(0xFF172126)
    val secondary = if (darkMode) Color(0xFFB6C6CC) else Color(0xFF52636A)
    val accent = Color(0xFF00D4E8)

    Column(
        modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().shadow(16.dp, RoundedCornerShape(30.dp)).clip(RoundedCornerShape(30.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF1A355A), Color(0xFF0D1829))))
                .border(1.5.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(30.dp))
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(11.dp)) {
                Text("✦  NEW UPDATE  ✦", color = Color(0xFF7CFFFF), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
                Image(
                    painter = painterResource(R.drawable.monolabs_update_anime_girls),
                    contentDescription = "MONOLABS update logo",
                    modifier = Modifier.size(width = 190.dp, height = 210.dp),
                    contentScale = ContentScale.Fit,
                )
                Text("MONOLABS WHAT'S NEW", color = accent, fontSize = 21.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                Text("SPEED LIMITER PRO", color = Color.White.copy(alpha = 0.78f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                Text("New latency profiles and refreshed Cloudflare server locations are ready.", color = Color(0xFFD6E7F5), fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.18f)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    UpdateLine("⚡", "Ultra Speed Latency", "one.one.one.one")
                    UpdateLine("◌", "Slow Latency", "server response issue shown separately")
                    UpdateLine("☁", "Cloudflare Edge", "updated IP location checks")
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF263642))
                    .border(1.dp, Color(0xFF617581), RoundedCornerShape(16.dp)).clickable(onClick = onExit).padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) { Text("EXIT", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp) }
            Box(
                modifier = Modifier.weight(1.35f).clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFF7CFFFF), accent))).clickable(onClick = onContinue).padding(vertical = 15.dp),
                contentAlignment = Alignment.Center,
            ) { Text("CONTINUE", color = Color.Black, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp) }
        }
        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (darkMode) Color(0xFF142331) else Color.White)
                .border(1.dp, Color(0xFF3D5660), RoundedCornerShape(18.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("MONOLABS SERVER UPDATE", color = primary, fontSize = 14.sp, fontWeight = FontWeight.Black)
            Text("Tap CONTINUE to view the refreshed server locations and latency profiles.", color = secondary, fontSize = 11.sp, lineHeight = 16.sp)
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0xFF1877F2)).clickable(onClick = onFollowFacebook).padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("FOLLOW FB PAGE MONOLABS ADMIN", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black) }
            Text(MONOLABS_FACEBOOK_URL, color = Color(0xFF8FCBFF), fontSize = 8.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun UpdateLine(icon: String, title: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(icon, color = Color(0xFF7CFFFF), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Color(0xFFB7C5D6), fontSize = 9.sp)
        }
        Text("ADDED", color = Color(0xFF59D6AA), fontSize = 8.sp, fontWeight = FontWeight.Black)
    }
}
