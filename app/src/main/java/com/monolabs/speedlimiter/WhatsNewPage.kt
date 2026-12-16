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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

private data class WhatsNewServer(val flag: String, val name: String, val detail: String)

private val WHATS_NEW_SERVERS = listOf(
    WhatsNewServer("🇵🇭", "Manila 3", "New server location added"),
    WhatsNewServer("🇸🇬", "Singapore", "Faster signal profile refreshed"),
    WhatsNewServer("🇺🇸", "New York", "Server connection fixed"),
    WhatsNewServer("🇯🇵", "Tokyo", "Server connection fixed"),
    WhatsNewServer("🇦🇺", "Sydney", "Server connection fixed"),
)

private const val MONOLABS_FACEBOOK_URL = "https://www.facebook.com/profile.php?id=61594131315720"

@Composable
internal fun WhatsNewPage(
    darkMode: Boolean,
    onExit: () -> Unit,
    onFollowFacebook: () -> Unit,
) {
    val background = if (darkMode) Color(0xFF0C141A) else Color(0xFFF3F6F7)
    val card = if (darkMode) Color(0xFF1E2B33) else Color.White
    val primary = if (darkMode) Color.White else Color(0xFF172126)
    val secondary = if (darkMode) Color(0xFFB6C6CC) else Color(0xFF52636A)
    val accent = Color(0xFF00D4E8)

    LazyColumn(
        modifier = Modifier.fillMaxWidth().background(background),
        verticalArrangement = Arrangement.spacedBy(13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF15394A), Color(0xFF101820))))
                    .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(28.dp))
                    .padding(top = 14.dp, start = 16.dp, end = 16.dp, bottom = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.monolabs_update_anime_girls),
                        contentDescription = "MONOLABS anime girls holding headphones",
                        modifier = Modifier.size(width = 190.dp, height = 235.dp),
                        contentScale = ContentScale.Fit,
                    )
                    Text("MONOLABS SERVER WHAT'S NEW", color = accent, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    Text("SPEED LIMITER PRO", color = Color.White.copy(alpha = 0.8f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                }
            }
        }
        item {
            Text("MONOLABS ADDED SERVER LOCATION", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Black)
        }
        items(WHATS_NEW_SERVERS.size) { index ->
            val server = WHATS_NEW_SERVERS[index]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(8.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(card)
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 15.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(server.flag, fontSize = 30.sp)
                Spacer(Modifier.size(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(server.name, color = primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(server.detail, color = secondary, fontSize = 11.sp)
                }
                Text("NEW", color = Color(0xFF59D6AA), fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(card)
                    .border(1.dp, Color(0xFF3D5660), RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("SERVER UPDATE", color = primary, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Text("Fixed server connections and refreshed the server dashboard.", color = secondary, fontSize = 12.sp)
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF1877F2)).clickable(onClick = onFollowFacebook).padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("FOLLOW FB PAGE MONOLABS ADMIN", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                Text(MONOLABS_FACEBOOK_URL, color = Color(0xFF8FCBFF), fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(accent).clickable(onClick = onExit).padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("EXIT", color = Color.Black, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
