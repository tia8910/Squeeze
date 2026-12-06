package com.squeeze.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import com.squeeze.app.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.BuildConfig
import com.squeeze.app.ui.brand.SqueezeMark
import com.squeeze.app.ui.components.BrandCard
import com.squeeze.app.ui.components.SegmentedControl
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.ThemeMode
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex

/**
 * You: who the plan is for, the backup, and a privacy centre that says in plain facts what
 * happens to the data — then appearance and sound.
 */
@Composable
fun SettingsScreen(
    blockScreenshots: Boolean,
    onBlockScreenshotsChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    soundEnabled: Boolean,
    onSoundEnabledChange: (Boolean) -> Unit,
    ambientEnabled: Boolean,
    onAmbientEnabledChange: (Boolean) -> Unit,
    heightCm: Double?,
    birthYear: Int?,
    sex: Sex?,
    onProfileChange: (Double?, Int?, Sex?) -> Unit,
    goal: Goal,
    targetBodyFatPercent: Double?,
    targetWeightKg: Double?,
    targetEpochDay: Long?,
    onGoalChange: (Goal, Double?, Double?, Long?) -> Unit,
    @Suppress("UNUSED_PARAMETER") onLabelPhotos: () -> Unit = {},
    modifier: Modifier = Modifier,
    pro: com.squeeze.app.billing.EntitlementState = com.squeeze.app.billing.EntitlementState(),
    onOpenPro: () -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    onOpenCompare: () -> Unit = {},
    onOpenShare: () -> Unit = {},
    onOpenProgress: () -> Unit = {},
    onOpenVideos: () -> Unit = {},
    /** Three numbers for the profile card, value to label. */
    stats: List<Pair<String, String>> = emptyList(),
    currentBodyFatPercent: Double? = null,
    onOpenAlarm: () -> Unit = {},
    insights: com.squeeze.app.ui.insights.InsightsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val muted = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted
    androidx.compose.runtime.LaunchedEffect(Unit) { insights.refresh() }
    val log by insights.log.collectAsStateWithLifecycle()
    val sessions = log?.trainedDays?.size ?: 0
    val streak = log?.let {
        com.squeeze.core.insights.Insights.streakWeeks(
            com.squeeze.core.insights.InsightInput(
                today = java.time.LocalDate.now().toEpochDay(), trainedDays = it.trainedDays, plannedPerWeek = it.plannedPerWeek,
                proteinByDay = emptyMap(), proteinTarget = null, bodyFat = emptyList(), bodyFatPerWeek = null,
                lean = emptyList(), targetBodyFat = null, lifts = emptyMap(),
            ),
        )
    } ?: 0
    val level = levelFor(sessions)
    val fraction = level.next?.let { (sessions - level.from).toFloat() / (it - level.from) } ?: 1f
    val levelLine = if (level.next != null) {
        com.squeeze.app.i18n.tr("{0} more sessions to reach {1}").replace("{0}", "⁦${level.next - sessions}⁩").replace("{1}", com.squeeze.app.i18n.tr(level.nextName ?: ""))
    } else {
        com.squeeze.app.i18n.tr("The top level. Keep the streak alive.")
    }
    // Which sheet is open: a number picker, the full goal, or one tile's settings.
    var sheet by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val saved = rememberSavedFlash(Triple(heightCm, birthYear, sex))
    val dark = themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && LocalIsDarkTheme.current)
    val alarmContext = androidx.compose.ui.platform.LocalContext.current
    val alarmLine = remember(sheet) {
        val a = com.squeeze.app.notify.CoachAlarm.load(alarmContext)
        if (a.enabled) "%02d:%02d · ".format(a.minutes / 60, a.minutes % 60) + com.squeeze.app.i18n.tr(a.voice.label) else com.squeeze.app.i18n.tr("Off")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.entrance(0)) {
            Passport(
                level = level.number,
                levelName = level.name,
                levelLine = levelLine,
                fraction = fraction,
                streakWeeks = streak,
                heightCm = heightCm,
                birthYear = birthYear,
                sex = sex,
                onHeight = { sheet = "height" },
                onBirthYear = { sheet = "year" },
                onSex = { sheet = "sex" },
                saved = saved,
            )
        }

        Box(Modifier.entrance(1)) {
            GoalTrack(
                goal = goal,
                target = targetBodyFatPercent,
                current = currentBodyFatPercent,
                targetEpochDay = targetEpochDay,
                onGoal = { onGoalChange(it, targetBodyFatPercent, targetWeightKg, targetEpochDay) },
                onTarget = { onGoalChange(goal, it, targetWeightKg, targetEpochDay) },
                onMore = { sheet = "goal" },
            )
        }

        Row(Modifier.fillMaxWidth().entrance(2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickTile(com.squeeze.app.ui.components.LineIcons.Compare, "Compare", "Then and now", onOpenCompare, Modifier.weight(1f))
            QuickTile(com.squeeze.app.ui.components.LineIcons.Award, "Awards", "Private to you", onOpenAchievements, Modifier.weight(1f))
            QuickTile(com.squeeze.app.ui.components.LineIcons.Film, "Videos", "Video checks", onOpenVideos, Modifier.weight(1f))
            QuickTile(com.squeeze.app.ui.components.LineIcons.Share, "Share", "Your card", onOpenShare, Modifier.weight(1f))
        }

        // Everything else as tiles, two by two; each opens its own sheet.
        Column(Modifier.entrance(3), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YouTile(
                    com.squeeze.app.ui.components.LineIcons.Crown,
                    "Squeeze Pro",
                    when {
                        pro.pro && !pro.debugUnlocked && pro.trialDaysLeft == null -> com.squeeze.app.i18n.tr("Member")
                        pro.trialDaysLeft != null -> trialLine(pro.trialDaysLeft!!)
                        else -> com.squeeze.app.i18n.tr("See what Pro adds")
                    },
                    onOpenPro,
                    Modifier.weight(1f),
                    gold = true,
                    detailColor = com.squeeze.app.ui.theme.Golden.Gold,
                )
                YouTile(com.squeeze.app.ui.components.LineIcons.Clock, "Coach alarm", alarmLine, onOpenAlarm, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YouTile(
                    null,
                    "Google",
                    if (pro.pro) "Backup to your own Drive" else "Backup comes with Pro",
                    { sheet = "google" },
                    Modifier.weight(1f),
                    top = {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.squeeze.app.R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    },
                )
                YouTile(
                    com.squeeze.app.ui.components.LineIcons.Shield,
                    "Privacy",
                    if (blockScreenshots) "Screenshots blocked" else "Photos stay on this phone",
                    { sheet = "privacy" },
                    Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YouTile(
                    com.squeeze.app.ui.components.LineIcons.Music,
                    "Sound",
                    when {
                        soundEnabled && ambientEnabled -> "Effects and music on"
                        soundEnabled -> "Effects on"
                        ambientEnabled -> "Music on"
                        else -> "Off"
                    },
                    { sheet = "sound" },
                    Modifier.weight(1f),
                )
                YouTile(com.squeeze.app.ui.components.LineIcons.Globe, "Language", if (com.squeeze.app.i18n.Translator.arabic) "العربي" else "English", { sheet = "lang" }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                YouTile(
                    null,
                    "Look",
                    if (dark) "Dark" else "Light",
                    { onThemeModeChange(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) },
                    Modifier.weight(1f),
                    top = { SunMoonSwitch(dark) { onThemeModeChange(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) } },
                )
                YouTile(com.squeeze.app.ui.components.LineIcons.Bell, "Reminders", "Training, meals, water", { sheet = "remind" }, Modifier.weight(1f))
            }
        }

        AboutCard()
        Text(
            "Your photos and videos stay on this phone",
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }

    when (sheet) {
        "height" -> NumberSheet("Your height", heightCm?.toInt() ?: 175, 120..230, " cm", onDone = {
            onProfileChange(it.toDouble(), birthYear, sex)
            sheet = null
        }, onDismiss = { sheet = null })
        "year" -> NumberSheet("Year of birth", birthYear ?: 1995, 1930..(java.time.LocalDate.now().year - 13), "", onDone = {
            onProfileChange(heightCm, it, sex)
            sheet = null
        }, onDismiss = { sheet = null })
        "sex" -> SexSheet(sex, onPick = {
            if (it != sex) onProfileChange(heightCm, birthYear, it)
            sheet = null
        }, onDismiss = { sheet = null })
        "goal" -> TileSheet({ sheet = null }) {
            GoalSection(
                goal = goal,
                targetBodyFatPercent = targetBodyFatPercent,
                targetWeightKg = targetWeightKg,
                targetEpochDay = targetEpochDay,
                onGoalChange = onGoalChange,
            )
        }
        "remind" -> TileSheet({ sheet = null }) { ReminderCard() }
        "google" -> TileSheet({ sheet = null }) {
            BrandCard(Modifier.fillMaxWidth()) {
                if (pro.pro) {
                    com.squeeze.app.ui.backup.GoogleBackupCard(compact = false)
                } else {
                    Text("Automatic Google Drive backup comes with Pro.", style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.TextButton(onClick = { sheet = null; onOpenPro() }) { Text("See Squeeze Pro") }
                }
            }
        }
        "privacy" -> TileSheet({ sheet = null }) {
            val context = androidx.compose.ui.platform.LocalContext.current
            var lock by remember { androidx.compose.runtime.mutableStateOf(com.squeeze.app.data.settings.SecuritySettings.lockEnabled(context)) }
            GroupCard {
                if (com.squeeze.app.data.settings.SecuritySettings.canLock(context)) {
                    ToggleRow(
                        icon = com.squeeze.app.ui.components.LineIcons.Lock,
                        title = "Lock with your fingerprint",
                        detail = "Asked each time you open the app.",
                        checked = lock,
                        onCheckedChange = {
                            lock = it
                            com.squeeze.app.data.settings.SecuritySettings.setLockEnabled(context, it)
                        },
                    )
                }
                ToggleRow(
                    icon = com.squeeze.app.ui.components.LineIcons.Shield,
                    title = "Block screenshots",
                    detail = "Also hides the app in recent apps.",
                    checked = blockScreenshots,
                    onCheckedChange = onBlockScreenshotsChange,
                )
            }
        }
        "sound" -> TileSheet({ sheet = null }) {
            GroupCard {
                ToggleRow(
                    icon = com.squeeze.app.ui.components.LineIcons.Music,
                    title = "Sound effects",
                    detail = "Subtle cues on save and capture. Silent on vibrate.",
                    checked = soundEnabled,
                    onCheckedChange = onSoundEnabledChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                ToggleRow(
                    icon = com.squeeze.app.ui.components.LineIcons.Mic,
                    title = "Background music",
                    detail = "Never plays over your own music.",
                    checked = ambientEnabled,
                    onCheckedChange = onAmbientEnabledChange,
                )
            }
        }
        "lang" -> TileSheet({ sheet = null }) { BrandCard(Modifier.fillMaxWidth()) { LanguageChoice() } }
    }
}

/** One line that opens to the full form under it. */
@Composable
private fun ExpandRow(icon: ImageVector, title: String, summary: String, content: @Composable () -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable(title) { androidx.compose.runtime.mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupCard {
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.squeeze.app.ui.components.PremiumIcon(icon, size = 36.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (open) "⌃" else "⌄", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        androidx.compose.animation.AnimatedVisibility(open) { content() }
    }
}

/** A level earned by showing up: sessions logged, never body numbers. */
private data class YouLevel(val number: Int, val name: String, val from: Int, val next: Int?, val nextName: String?)

private val LEVELS = listOf(0 to "Starter", 5 to "Moving", 15 to "Regular", 30 to "Committed", 60 to "Iron", 100 to "Steel", 160 to "Elite", 250 to "Legend")

private fun levelFor(sessions: Int): YouLevel {
    val i = LEVELS.indexOfLast { sessions >= it.first }.coerceAtLeast(0)
    return YouLevel(i + 1, LEVELS[i].second, LEVELS[i].first, LEVELS.getOrNull(i + 1)?.first, LEVELS.getOrNull(i + 1)?.second)
}

/** The level ring, the goal, and three numbers of the user's own progress. */
@Composable
private fun ProfileHero(
    goal: Goal,
    sessions: Int,
    stats: List<Pair<String, String>>,
    targetBodyFatPercent: Double?,
    targetEpochDay: Long?,
    modifier: Modifier,
) {
    val level = levelFor(sessions)
    val fraction = level.next?.let { (sessions - level.from).toFloat() / (it - level.from) } ?: 1f
    val ring = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(fraction) { ring.animateTo(fraction, androidx.compose.animation.core.tween(1000)) }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99081C45), Color(0xE6081C45))))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val w = 5.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.14f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                    drawArc(com.squeeze.app.ui.theme.Golden.Gold, -90f, 360f * ring.value, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                Box(
                    Modifier.size(62.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF2A5DC8), Color(0xFF0B1B3F)))),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text("${level.number}", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text("LEVEL ${level.number}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = com.squeeze.app.ui.theme.Golden.Gold)
                Text(level.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(
                    if (level.next != null) "${level.next - sessions} more sessions to reach ${level.nextName}" else "The top level. Keep the streak alive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB9D3FF),
                )
            }
        }
        if (stats.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.forEach { (value, label) ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0x7307101F)).padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        androidx.compose.material3.Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = if (value.startsWith("−")) Color(0xFF34D399) else Color.White)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFB9D3FF), maxLines = 1)
                    }
                }
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(goalTitle(goal))
            if (targetBodyFatPercent != null && targetEpochDay != null) {
                Chip(
                    "%.0f%% by %s".format(
                        targetBodyFatPercent,
                        java.time.LocalDate.ofEpochDay(targetEpochDay).format(
                            java.time.format.DateTimeFormatter.ofPattern("MMMM", if (com.squeeze.app.i18n.Translator.arabic) java.util.Locale.forLanguageTag("ar-EG-u-nu-latn") else java.util.Locale.ENGLISH),
                        ),
                    ),
                )
            }
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun QuickTile(icon: ImageVector, title: String, detail: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 34.dp)
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
        Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** A row that opens a screen, with its premium icon tile. */
@Composable
private fun NavRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 36.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        com.squeeze.app.ui.components.Chevron(MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Pro as a membership card: its state, the trial's days, and the way in. */
@Composable
private fun ProCard(pro: com.squeeze.app.billing.EntitlementState, onOpenPro: () -> Unit) {
    val paid = pro.pro && !pro.debugUnlocked
    val shine = androidx.compose.animation.core.rememberInfiniteTransition(label = "shine")
    val x by shine.animateFloat(
        -0.4f, 1.4f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(3600)),
        label = "x",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF101A2C), Color(0xFF13213D))))
            .border(1.dp, Color(0x73F5C55E), RoundedCornerShape(22.dp))
            .clickable(onClick = onOpenPro)
            .drawWithContent {
                drawContent()
                val cx = size.width * x
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.07f), Color.Transparent), cx - 120f, cx + 120f))
            }
            .padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 40.dp, gold = true)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        when {
                            paid && pro.trialDaysLeft != null -> "Squeeze Pro · trial"
                            paid -> "Squeeze Pro member"
                            pro.debugUnlocked -> "Unlocked in this test build"
                            else -> "Squeeze Pro"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Text(
                        when {
                            pro.plan == com.squeeze.app.billing.Products.REVIEW_ACCESS -> "Unlocked with an access code"
                            paid && pro.trialDaysLeft != null -> trialLine(pro.trialDaysLeft)
                            paid -> "Manage your plan"
                            else -> "Try 7 days free. Your coach, fully unlocked."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF93A0BA),
                    )
                }
                com.squeeze.app.ui.components.Chevron(Color.White)
            }
            val left = pro.trialDaysLeft
            if (paid && left != null) {
                Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF22304A))) {
                    Box(
                        Modifier.fillMaxWidth(((7 - left).coerceIn(1, 7) / 7f)).height(6.dp).clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF36A0FF), com.squeeze.app.ui.theme.Golden.Gold))),
                    )
                }
            }
        }
    }
}

private fun goalTitle(goal: Goal) = when (goal) {
    Goal.HYPERTROPHY -> "Building muscle"
    Goal.STRENGTH -> "Getting stronger"
    Goal.CUT -> "Losing fat"
    Goal.RECOMP -> "Recomposition"
    Goal.MAKE_WEIGHT -> "Making weight"
}

@Composable
private fun GroupLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = if (LocalIsDarkTheme.current) Brand.DarkMuted else Brand.Muted,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    )
}

/** Rows sharing one card, separated by hairlines. */
@Composable
private fun GroupCard(content: @Composable () -> Unit) {
    BrandCard(Modifier.fillMaxWidth(), contentPadding = 0.dp) { content() }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 34.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Training reminders and the weekly check-in. Reads and writes [com.squeeze.app.notify.Reminders]
 * directly, since the alarms live outside the app's view models anyway.
 */
@Composable
private fun ReminderCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reminders = com.squeeze.app.notify.Reminders
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reminders.enabled(context)) }
    var time by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reminders.time(context)) }
    var allowed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reminders.canPost(context)) }

    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        allowed = granted && reminders.canPost(context)
        if (!allowed) openNotificationSettings(context)
    }

    GroupCard {
        ToggleRow(
            icon = com.squeeze.app.ui.components.LineIcons.Bell,
            title = "Notifications",
            detail = when {
                on && !allowed -> "Notifications are off. Tap to turn them on."
                on -> "Choose what reaches you."
                else -> "Training, meals, progress and gentle nudges."
            },
            checked = on && allowed,
            onCheckedChange = { want ->
                on = want
                reminders.setEnabled(context, want)
                if (want && !reminders.canPost(context)) {
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        reminders.markPermissionAsked(context)
                        ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openNotificationSettings(context)
                    }
                }
            },
        )
        if (on && allowed) {
            com.squeeze.app.notify.ReminderKind.entries.forEach { kind ->
                var kindOn by androidx.compose.runtime.remember(kind) {
                    androidx.compose.runtime.mutableStateOf(reminders.enabled(context, kind))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                KindRow(
                    title = kind.title,
                    detail = kind.detail,
                    checked = kindOn,
                    onCheckedChange = {
                        kindOn = it
                        reminders.setEnabled(context, kind, it)
                    },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        android.app.TimePickerDialog(
                            context,
                            { _, hour, minute ->
                                time = java.time.LocalTime.of(hour, minute)
                                reminders.setTime(context, time)
                            },
                            time.hour,
                            time.minute,
                            android.text.format.DateFormat.is24HourFormat(context),
                        ).show()
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                Text("Training reminder time", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                Text("%d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** One kind of notification, indented under the main switch. */
@Composable
private fun KindRow(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 50.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** The system page for this app's notifications, for when the permission was refused before. */
private fun openNotificationSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Composable
private fun AboutCard() {
    BrandCard(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SqueezeMark(size = 28.dp)
            Text(
                text = "Squeeze.fit ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Text(
            text = "Build ${BuildConfig.VERSION_CODE} · the network is used only for Google " +
                "Drive backup, and only after you sign in.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** "Free trial, 3 days left", or the last-day wording. */
internal fun trialLine(daysLeft: Int): String = when (daysLeft) {
    0 -> "Free trial ends today"
    1 -> "Free trial, 1 day left"
    else -> "Free trial, $daysLeft days left"
}


/**
 * Phone, English or Arabic. A change redraws the whole app in the new language and direction at
 * once, and the notifications follow from the next one.
 */
@Composable
private fun LanguageChoice() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val current = remember { com.squeeze.app.i18n.Translator.language(context) }
    val options = com.squeeze.app.i18n.AppLanguage.entries
    Text("Language", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SegmentedControl(
        // Each language names itself, so it can be found whichever language is showing.
        options = listOf("Phone", "English", "العربية"),
        selected = options.indexOf(current),
        onSelect = { i ->
            val chosen = options[i]
            if (chosen != current) {
                com.squeeze.app.i18n.Translator.setLanguage(context, chosen)
                com.squeeze.app.notify.Reminders.schedule(context)
                var c = context
                while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
                (c as? android.app.Activity)?.recreate()
            }
        },
    )
}
