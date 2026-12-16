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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
internal fun ServerUpdatePage(
    darkMode: Boolean,
    onApply: () -> Unit,
    onClose: () -> Unit,
) {
    val card = if (darkMode) Color(0xFF20282C) else Color.White
    val primary = if (darkMode) Color.White else Color(0xFF172126)
    val secondary = if (darkMode) Color(0xFFABB8BC) else Color(0xFF52636A)
    val accent = Color(0xFF00C4D8)
    var updating by remember { mutableStateOf(false) }
    var success by remember { mutableStateOf(false) }

    LaunchedEffect(updating) {
        if (!updating) return@LaunchedEffect
        delay(1_100L)
        success = true
        updating = false
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("NEW SERVER UPDATE", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Text("A new public location is ready.", color = secondary, fontSize = 12.sp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(card, RoundedCornerShape(20.dp))
                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("🇵🇭", fontSize = 37.sp)
            Column(modifier = Modifier.weight(1f)) {
                Text("Philippines Manila 3", color = primary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Enjoy fast internet", color = secondary, fontSize = 12.sp)
            }
        }
        if (success) {
            Text("SERVER UPDATE SUCCESSFUL", color = Color(0xFF59D6AA), fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent, RoundedCornerShape(16.dp))
                    .clickable(onClick = { onApply(); onClose() })
                    .padding(15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("CLOSE", color = Color.Black, fontWeight = FontWeight.Black)
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (updating) card else accent, RoundedCornerShape(16.dp))
                    .clickable(enabled = !updating, onClick = { onApply(); updating = true })
                    .padding(15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (updating) "UPDATING ..." else "UPDATE NOW",
                    color = if (updating) secondary else Color.Black,
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}
