package com.squeeze.app.ui.composition

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.FeatureStore
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.brain.BrainFacts
import com.squeeze.core.brain.Feature
import com.squeeze.core.brain.FeatureGuide

private fun Feature.icon(): ImageVector = when (this) {
    Feature.TYPE_FOOD -> LineIcons.Fuel
    Feature.FORM -> LineIcons.Mic
    Feature.MACHINE -> LineIcons.Machine
    Feature.PROGRESS -> LineIcons.Steps
    Feature.ASK -> LineIcons.Bulb
    Feature.PHYSIQUE -> LineIcons.Person
    Feature.MORNING -> LineIcons.Sun
    Feature.ROAD -> LineIcons.Target
    Feature.COMPARE -> LineIcons.Compare
    Feature.INSIGHTS -> LineIcons.Insights
    Feature.ALARM -> LineIcons.Bell
    Feature.STOPWATCH -> LineIcons.Clock
    Feature.STORY -> LineIcons.Film
    Feature.AWARDS -> LineIcons.Award
    Feature.GAMES -> com.squeeze.app.ui.training.SportIcons.Ball
}

/**
 * Up to two parts of the app this user would get something out of and is not using, each with a
 * reason from their own log. See [FeatureGuide].
 */
@Composable
internal fun RecommendedCard(facts: BrainFacts, pro: Boolean, scans: Int, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now = facts.now(context)
    val uses = FeatureStore.uses(context)
    val picks = remember(now, uses, pro, scans) {
        // The games have their own row just above.
        FeatureGuide.recommend(now, uses, pro, scans).filter { it.feature != Feature.GAMES }
    }
    LaunchedEffect(picks) { FeatureStore.noteShown(context, picks.map { it.feature }) }
    if (picks.isEmpty()) return
    val dark = LocalIsDarkTheme.current
    Column(
        modifier.fillMaxWidth().clip(SqueezeShape.Card).background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, SqueezeShape.Card).padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp),
    ) {
        Text("Try this next", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        picks.forEachIndexed { i, r ->
            if (i > 0) Hairline()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clickable(role = Role.Button) { onOpen(r.feature.open) }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PremiumIcon(r.feature.icon(), size = 48.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(r.feature.title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(r.why, color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button) { FeatureStore.putAway(context, r.feature) }
                        .semantics { contentDescription = com.squeeze.app.i18n.tr("Don't suggest ${r.feature.title}") },
                    contentAlignment = Alignment.Center,
                ) { com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Close, Ink.mute, 18.dp) }
            }
        }
    }
}
