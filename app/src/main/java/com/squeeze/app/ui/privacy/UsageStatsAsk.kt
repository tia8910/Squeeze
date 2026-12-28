package com.squeeze.app.ui.privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SecondaryButton
import com.squeeze.app.ui.i18n.Text

/**
 * Asks once whether to share anonymous usage stats, after the first questions and before Home.
 *
 * Nothing is sent before a yes, "No thanks" is as easy to tap as yes, and closing the app
 * without an answer leaves stats off and asks again next time. Settings › Privacy changes it.
 */
@Composable
fun UsageStatsAsk(onAnswer: (Boolean) -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            PremiumIcon(LineIcons.Shield, size = 64.dp)
            Text(
                "Help improve Squeeze?",
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "Share anonymous usage stats, so we can see what works and what to fix. The app works the same either way.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            Point(
                LineIcons.Bolt,
                "What is shared",
                "Screens you open, features you use, whether you start Pro, your phone model, language and country.",
            )
            Point(
                LineIcons.Lock,
                "What is never shared",
                "Your photos, videos, measurements, meals, workout details and anything you type.",
            )
            Text(
                "You can change this any time in Settings, under Privacy.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Share stats", onClick = { onAnswer(true) }, modifier = Modifier.fillMaxWidth())
            SecondaryButton("No thanks", onClick = { onAnswer(false) })
            TextButton(
                onClick = { com.squeeze.app.ui.pro.openWeb(context, com.squeeze.app.ui.pro.PRIVACY_URL) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Privacy policy", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        PremiumIcon(icon, size = 42.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
