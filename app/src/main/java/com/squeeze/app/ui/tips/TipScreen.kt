package com.squeeze.app.ui.tips

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.BackArrow
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.coach.DailyTips
import java.time.LocalDate

private val Gold = Color(0xFFF5C55E)
private val Soft = Color(0xFFC9D6F0)
private val Muted = Color(0xFF93A0BA)
private val Card = Color(0xFF101A2C)
private val Line = Color(0xFF22304A)

/**
 * The tip of the day, opened from its notification: the question, what it does for you, how
 * to do it, and a button to do it now. Another tip is one tap away.
 *
 * @param onOpen called with the tip's target, the same targets notifications use
 */
@Composable
fun TipScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    var day by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val tip = DailyTips.forDay(day)

    Box(Modifier.fillMaxSize().background(Color(0xFF07101F))) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
                .padding(horizontal = 18.dp).padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.padding(top = 8.dp).size(48.dp).clip(CircleShape).background(Color(0xFF16223A))
                    .clickable(onClick = onBack)
                    .semantics { contentDescription = com.squeeze.app.i18n.tr("Back") },
                contentAlignment = Alignment.Center,
            ) { BackArrow(Color.White) }

            // The question from the notification, then the tip itself.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2F7BFF), Color(0xFF1452E0), Color(0xFF0B2A6B))))
                    .border(1.dp, Gold.copy(alpha = 0.55f), RoundedCornerShape(28.dp))
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PremiumIcon(LineIcons.Bulb, size = 38.dp, gold = true)
                    Text("TIP OF THE DAY", color = Gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 10.dp))
                }
                Text(tip.hook, color = Soft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 14.dp))
                Text(tip.title, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp))
            }

            Text("WHAT IT DOES FOR YOU", color = Color(0xFF8DB3FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                tip.points.forEach { point ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(0xFF34D399).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) { androidx.compose.material3.Text("✓", color = Color(0xFF34D399), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold) }
                        Text(point, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    }
                }
            }

            Text("HOW", color = Color(0xFF8DB3FF), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                tip.how,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Card)
                    .border(1.dp, Gold.copy(alpha = 0.35f), RoundedCornerShape(22.dp)).padding(16.dp),
            )
        }

        // Do it now, or another tip.
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.2f to Color(0xFF07101F), 1f to Color(0xFF07101F)))
                .navigationBarsPadding().padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val target = tip.open
            val label = tip.button
            if (target != null && label != null) {
                Text(
                    label,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA))))
                        .border(1.5.dp, Gold.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                        .clickable { onOpen(target) }
                        .padding(vertical = 16.dp),
                )
            }
            Text(
                "Another tip",
                color = Soft,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { day += 1 }.padding(vertical = 14.dp),
            )
            Spacer(Modifier.height(2.dp))
        }
    }
}
