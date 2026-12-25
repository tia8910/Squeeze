package com.squeeze.app.ui.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.InkChip
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.animatedBar
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.insights.Change
import com.squeeze.core.insights.Discovery
import com.squeeze.core.insights.DiscoveryKind
import com.squeeze.core.insights.Sure
import com.squeeze.core.insights.WeekOdds

/** What [com.squeeze.core.insights.Analyst] made of the log. */
internal class Analysis(val discoveries: List<Discovery>, val odds: WeekOdds?, val changes: List<Change>)

@Composable
internal fun Panel(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalIsDarkTheme.current
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, SqueezeShape.Card)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

/** The chance of finishing this week, from the user's own habit, and what today does to it. */
@Composable
internal fun WeekOddsCard(odds: WeekOdds, onOpen: (String) -> Unit) {
    Panel(onClick = { onOpen("train") }) {
        if (odds.done >= odds.planned) {
            Text("This week is done", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text("${odds.done} of ${odds.planned} sessions. Anything more is a bonus.", color = Ink.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 3.dp))
            return@Panel
        }
        Text("Your odds of finishing this week", color = Ink.sub, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${odds.percent}%", color = Ink.text, fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
            odds.ifToday?.takeIf { it > odds.percent }?.let {
                Text("$it% if you train today", color = Ink.good, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp, bottom = 7.dp))
            }
        }
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).clip(SqueezeShape.Pill).background(Ink.chip)) {
            Box(Modifier.fillMaxWidth().height(8.dp).animatedBar(odds.percent / 100f, Brand.BlueLight))
        }
        Text("${odds.done} of ${odds.planned} done. Worked out from the days you usually train.", color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Patterns that hold up, what each rests on, and a tap to act on it. */
@Composable
internal fun DiscoveriesCard(found: List<Discovery>, onOpen: (String) -> Unit) {
    Panel {
        Text("What your numbers say", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        found.take(5).forEachIndexed { i, d ->
            if (i > 0) Hairline()
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onOpen(d.open) }.padding(vertical = 13.dp), verticalAlignment = Alignment.Top) {
                PremiumIcon(
                    when (d.kind) {
                        DiscoveryKind.BEST_DAY -> LineIcons.Calendar
                        DiscoveryKind.BEST_REST -> LineIcons.Moon
                        DiscoveryKind.PROTEIN_LIFTS -> LineIcons.Fuel
                        DiscoveryKind.MILESTONE -> LineIcons.Target
                        DiscoveryKind.LOAD_JUMP -> LineIcons.Shield
                        DiscoveryKind.LEVER -> LineIcons.Bolt
                    },
                    size = 38.dp,
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(d.title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                    Text(d.detail, color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
                    Row(Modifier.padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        d.sure?.let { InkChip(it.label, color = if (it == Sure.STRONG) Ink.good else Ink.accent, modifier = Modifier.padding(end = 8.dp)) }
                        Text(d.basis, color = Ink.mute, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** The last four weeks beside the four before. */
@Composable
internal fun ChangesCard(changes: List<Change>) {
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text("This month against last", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("Before", color = Ink.mute, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(60.dp))
            Text("Now", color = Ink.mute, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(70.dp))
        }
        changes.forEachIndexed { i, c ->
            if (i > 0) Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(c.label, color = Ink.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(c.before, color = Ink.sub, fontSize = 15.sp, textAlign = TextAlign.End, modifier = Modifier.width(60.dp))
                Text(
                    c.now,
                    color = if (c.better == true) Ink.good else Ink.text,
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.width(70.dp),
                )
            }
        }
    }
}
