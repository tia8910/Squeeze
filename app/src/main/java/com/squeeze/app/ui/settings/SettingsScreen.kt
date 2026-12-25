package com.squeeze.app.ui.settings

import com.squeeze.app.ui.components.switchRow
import com.squeeze.app.ui.components.SqueezeShape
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Email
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
    onOpenStory: () -> Unit = {},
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
    val teen = TeenUi.isTeen(birthYear)
    // The same lowest target as the first questions: someone already under it may hold where they are.
    val lowestFat = com.squeeze.core.bodycomp.StartingTarget.floor(sex ?: Sex.MALE).toInt()
        .let { floor -> currentBodyFatPercent?.let { minOf(floor, it.toInt()) } ?: floor }.coerceAtLeast(3)
    val levelLine = if (level.next != null && level.next - sessions == 1) {
        com.squeeze.app.i18n.tr("1 more session to reach {1}").replace("{1}", com.squeeze.app.i18n.tr(level.nextName ?: ""))
    } else if (level.next != null) {
        com.squeeze.app.i18n.tr("{0} more sessions to reach {1}").replace("{0}", "⁦${level.next - sessions}⁩").replace("{1}", com.squeeze.app.i18n.tr(level.nextName ?: ""))
    } else {
        com.squeeze.app.i18n.tr("The top level. Keep the streak alive.")
    }
    // Which sheet is open: a number picker, the full goal, or one tile's settings.
    var sheet by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val soundCtx = androidx.compose.ui.platform.LocalContext.current
    var gymOn by remember { androidx.compose.runtime.mutableStateOf(com.squeeze.app.audio.SoundPrefs.gymSounds(soundCtx)) }
    var soundTalk by remember { androidx.compose.runtime.mutableStateOf(com.squeeze.app.audio.SoundPrefs.talk(soundCtx)) }
    val saved = rememberSavedFlash(Triple(heightCm, birthYear, sex))
    val dark = themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && LocalIsDarkTheme.current)
    val alarmContext = androidx.compose.ui.platform.LocalContext.current
    val alarmLine = remember(sheet) {
        val a = com.squeeze.app.notify.CoachAlarm.load(alarmContext)
        // The next ring, which may be on a day with its own time.
        val at = com.squeeze.app.notify.CoachAlarm.next(a)?.let { it.hour * 60 + it.minute } ?: a.minutes
        if (a.enabled) "%02d:%02d · ".format(at / 60, at % 60) + com.squeeze.app.i18n.tr(a.voice.label) else com.squeeze.app.i18n.tr("Off")
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .padding(bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NicknameRow { sheet = "nick" }
        Box(Modifier.entrance(0)) {
            Passport(
                level = level.number,
                levelName = level.name,
                sessions = sessions,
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
                // The slider sets body fat alone, so an older target weight cannot outvote it,
                // and a target with no date yet gets twelve weeks so it is kept.
                onTarget = {
                    onGoalChange(goal, it, null, targetEpochDay ?: java.time.LocalDate.now().plusWeeks(12).toEpochDay())
                },
                onMore = { sheet = "goal" },
                teen = teen,
                lowest = lowestFat,
            )
        }

        // Four shortcuts in one card: a steel icon and one word each, so nothing is cut short.
        GroupCard {
            Row(Modifier.fillMaxWidth().entrance(2).padding(vertical = 6.dp)) {
                ShortcutCell(com.squeeze.app.ui.components.LineIcons.Compare, "Compare", onOpenCompare, Modifier.weight(1f))
                ShortcutCell(com.squeeze.app.ui.components.LineIcons.Award, "Awards", onOpenAchievements, Modifier.weight(1f))
                ShortcutCell(com.squeeze.app.ui.components.LineIcons.Film, "Videos", onOpenVideos, Modifier.weight(1f))
                ShortcutCell(com.squeeze.app.ui.components.LineIcons.Share, "Share", onOpenShare, Modifier.weight(1f))
            }
        }

        Box(Modifier.entrance(3)) {
            StoryCard(onOpenStory)
        }

        Box(Modifier.entrance(3)) {
            ProCard(
                line = when {
                    pro.pro && !pro.debugUnlocked && pro.trialDaysLeft == null -> com.squeeze.app.i18n.tr("Member")
                    pro.trialDaysLeft != null -> trialLine(pro.trialDaysLeft!!)
                    else -> com.squeeze.app.i18n.tr("See what Pro adds")
                },
                onClick = onOpenPro,
            )
        }

        // A subscriber manages the plan, billing and cancelling here; Google Play does the work.
        val subscriber = pro.pro && !pro.debugUnlocked && pro.plan == com.squeeze.app.billing.Products.PRO_SUBSCRIPTION
        if (subscriber) {
            ProAccountSection(pro)
        }

        // Settings as grouped rows: what it is on the left, how it is set on the right.
        Column(Modifier.entrance(4), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupLabel("COACHING")
            GroupCard {
                Column {
                    SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Clock, size = 36.dp) }, "Coach alarm", alarmLine, onOpenAlarm)
                    RowDivider()
                    // Sound: the gym sounds and how much the coach talks. Buttons stay silent.
                    SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Mic, size = 36.dp) }, "Sound", soundTalk.label, { sheet = "sound" })
                    RowDivider()
                    SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Bell, size = 36.dp) }, "Reminders", "Training, meals, water", { sheet = "remind" })
                }
            }
            GroupLabel("YOUR DATA")
            GroupCard {
                Column {
                    SettingRow(
                        {
                            Box(Modifier.size(36.dp).clip(SqueezeShape.Chip).background(Color.White).border(1.dp, Color(0x14081C45), SqueezeShape.Chip), contentAlignment = Alignment.Center) {
                                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.squeeze.app.R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        },
                        "Google backup",
                        if (pro.pro) "Your own Drive" else "With Pro",
                        { sheet = "google" },
                    )
                    RowDivider()
                    SettingRow(
                        { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Shield, size = 36.dp) },
                        "Privacy",
                        if (blockScreenshots) "Screenshots blocked" else "On this phone",
                        { sheet = "privacy" },
                    )
                }
            }
            GroupLabel("APP")
            GroupCard {
                Column {
                    SettingRow(
                        { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Sun, size = 36.dp) },
                        "Look",
                        null,
                        { onThemeModeChange(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) },
                        trailing = { SunMoonSwitch(dark) { onThemeModeChange(if (dark) ThemeMode.LIGHT else ThemeMode.DARK) } },
                    )
                    if (com.squeeze.app.i18n.Translator.ARABIC_AVAILABLE) {
                        RowDivider()
                        SettingRow(
                            { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Globe, size = 36.dp) },
                            "Language",
                            if (com.squeeze.app.i18n.Translator.arabic) "العربية" else "English",
                            { sheet = "lang" },
                        )
                    }
                }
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
        "nick" -> NicknameSheet(onDismiss = { sheet = null })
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
                teen = teen,
                lowestFat = lowestFat,
                lightestKg = heightCm?.let { com.squeeze.core.nutrition.NutritionPlanner.minSafeWeightKg(it) },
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
                    title = "Allow screenshots",
                    detail = "When off, Squeeze is also hidden in recent apps.",
                    checked = !blockScreenshots,
                    onCheckedChange = { onBlockScreenshotsChange(!it) },
                )
                var stats by remember { androidx.compose.runtime.mutableStateOf(com.squeeze.app.data.settings.UsageStats.enabled(context)) }
                ToggleRow(
                    icon = com.squeeze.app.ui.components.LineIcons.Shield,
                    title = "Share anonymous usage stats",
                    detail = "Which screens you open, to help improve Squeeze. Photos and body data stay on your phone.",
                    checked = stats,
                    onCheckedChange = {
                        stats = it
                        com.squeeze.app.data.settings.UsageStats.setEnabled(context, it)
                    },
                )
            }
            GroupCard {
                LinkRow(com.squeeze.app.ui.components.LineIcons.Award, "Rate Squeeze on Google Play") {
                    com.squeeze.app.play.PlayStore.open(context)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                LinkRow(com.squeeze.app.ui.components.LineIcons.Shield, "Privacy policy") {
                    com.squeeze.app.ui.pro.openWeb(context, com.squeeze.app.ui.pro.PRIVACY_URL)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                LinkRow(com.squeeze.app.ui.components.LineIcons.Notebook, "Terms of use") {
                    com.squeeze.app.ui.pro.openWeb(context, com.squeeze.app.ui.pro.TERMS_URL)
                }
            }
        }
        "sound" -> TileSheet({ sheet = null }) {
            GroupCard {
                ToggleRow(
                    icon = com.squeeze.app.ui.components.LineIcons.Music,
                    title = "Gym sounds",
                    detail = "Plates, the bell and the cheer at your big moments. Buttons stay silent.",
                    checked = gymOn,
                    onCheckedChange = {
                        gymOn = it
                        com.squeeze.app.audio.SoundPrefs.setGymSounds(soundCtx, it)
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Coach voice", style = MaterialTheme.typography.titleSmall)
                    SegmentedControl(
                        options = com.squeeze.app.audio.CoachTalk.entries.map { it.label },
                        selected = soundTalk.ordinal,
                        onSelect = { i ->
                            soundTalk = com.squeeze.app.audio.CoachTalk.entries[i]
                            com.squeeze.app.audio.SoundPrefs.setTalk(soundCtx, soundTalk)
                        },
                    )
                    Text(
                        when (soundTalk) {
                            com.squeeze.app.audio.CoachTalk.QUIET -> "A new best, the end of a rest and the end of the plan."
                            com.squeeze.app.audio.CoachTalk.NORMAL -> "Also the last set of an exercise, every second set, the minutes, laps and a cheer every ten seconds on the stopwatch."
                            com.squeeze.app.audio.CoachTalk.HYPE -> "Also a word on every set and the ten second call."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text(
                    "With earbuds, you hear your coach even on silent. On the speaker, silent means silent.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                ToggleRow(
                    icon = com.squeeze.app.ui.components.LineIcons.Mic,
                    title = "Background music",
                    detail = "Stays quiet when your own music plays.",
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
                com.squeeze.app.ui.components.FoldArrow(open, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        androidx.compose.animation.AnimatedVisibility(open) { content() }
    }
}

/** A level earned by showing up: sessions logged, never body numbers. */
private data class YouLevel(val number: Int, val name: String, val from: Int, val next: Int?, val nextName: String?)

// Named for what was logged here, not for how experienced someone is: a first day in the app says
// nothing about years in the gym.
private val LEVELS = listOf(0 to "First plate", 5 to "Rolling", 15 to "Regular", 30 to "Committed", 60 to "Iron", 100 to "Steel", 160 to "Elite", 250 to "Legend")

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
            .clip(SqueezeShape.Sheet)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99081C45), Color(0xE6081C45))))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                    val w = 5.dp.toPx()
                    drawArc(Color.White.copy(alpha = 0.14f), -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                    drawArc(Brand.BlueLight, -90f, 360f * ring.value, false, style = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                Box(
                    Modifier.size(62.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF2A5DC8), Color(0xFF0B1B3F)))),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text("${level.number}", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text("LEVEL ${level.number}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFFB9D3FF))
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
                        Modifier.weight(1f).clip(SqueezeShape.Tile).background(Color(0x7307101F)).padding(vertical = 10.dp),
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
        modifier = Modifier.clip(SqueezeShape.Pill).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** One shortcut in the shortcuts card: a steel icon over a single word. */
@Composable
private fun ShortcutCell(icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(SqueezeShape.Tile)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 40.dp)
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Your story: the road from day one to today, one tap away. */
@Composable
private fun StoryCard(onClick: () -> Unit) {
    GroupCard {
        SettingRow(
            { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Steps, size = 36.dp) },
            "Your story",
            "From day one to today",
            onClick,
        )
    }
}

/**
 * Squeeze Pro as a deep navy card with a gold hairline: the one place on this screen where
 * gold appears, as it is kept for Pro. White text, so it reads on the dark ground.
 */
@Composable
private fun ProCard(line: String, onClick: () -> Unit) {
    val gold = Color(0xFFF5C55E)
    val shape = SqueezeShape.Panel
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    0f to Color(0xFF0E2A63),
                    0.55f to Color(0xFF081C45),
                    1f to Color(0xFF050B18),
                ),
            )
            .border(1.dp, Brush.linearGradient(listOf(gold.copy(alpha = 0.85f), gold.copy(alpha = 0.2f), gold.copy(alpha = 0.6f))), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 46.dp, gold = true)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("SQUEEZE PRO", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, color = gold)
            Text(line, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
        }
        com.squeeze.app.ui.components.Chevron(Color.White.copy(alpha = 0.7f))
    }
}

/** A settings row: icon, name, the current setting on the right, then a chevron or a control. */
@Composable
private fun SettingRow(
    icon: @Composable () -> Unit,
    title: String,
    value: String?,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(start = 14.dp).weight(1f),
        )
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 150.dp),
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Box(Modifier.padding(start = 6.dp)) { com.squeeze.app.ui.components.Chevron(MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** A hairline between rows, starting after the icon column. */
@Composable
private fun RowDivider() {
    HorizontalDivider(
        Modifier.padding(start = 64.dp),
        thickness = 0.5.dp,
        color = if (LocalIsDarkTheme.current) Brand.DarkLine else Brand.Line,
    )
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
    Row(Modifier.fillMaxWidth().switchRow(checked, onCheckedChange).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 34.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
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
    var time by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reminders.trainingAt(context)) }
    var smart by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reminders.smartTime(context)) }
    var quiet by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reminders.quietHours(context)) }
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
                on -> "The ones you keep ignoring come less often."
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
            KindRow(
                title = "Follow when I train",
                detail = "The training reminder comes a little before your usual time.",
                checked = smart,
                onCheckedChange = {
                    smart = it
                    reminders.setSmartTime(context, it)
                    time = reminders.trainingAt(context)
                },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().padding(start = 50.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                fun pick(minute: Int, then: (Int) -> Unit) = android.app.TimePickerDialog(
                    context, { _, h, m -> then(h * 60 + m) }, minute / 60, minute % 60, android.text.format.DateFormat.is24HourFormat(context),
                ).show()
                fun save(from: Int, until: Int) {
                    quiet = from to until
                    reminders.setQuietHours(context, from, until)
                }
                Column(Modifier.weight(1f)) {
                    Text("Quiet hours", style = MaterialTheme.typography.titleSmall)
                    Text("Nothing but your alarm in these hours.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.TextButton(onClick = { pick(quiet.first) { save(it, quiet.second) } }) { Text("%d:%02d".format(quiet.first / 60, quiet.first % 60)) }
                Text("to", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.TextButton(onClick = { pick(quiet.second) { save(quiet.first, it) } }) { Text("%d:%02d".format(quiet.second / 60, quiet.second % 60)) }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().clickable { reminders.sendTest(context) }.padding(start = 50.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            ) { Text("Send me one now", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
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
                                smart = false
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
        Modifier.fillMaxWidth().switchRow(checked, onCheckedChange).padding(start = 50.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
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
    // Support, in the same rows as the settings above. The version stays out of sight.
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupLabel("SUPPORT")
        GroupCard {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$CONTACT_EMAIL")),
                                )
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    com.squeeze.app.ui.components.PremiumIcon(Icons.Rounded.Email, size = 36.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text("Contact us", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        // The address shows as text too, in case no mail app opens.
                        androidx.compose.material3.Text(CONTACT_EMAIL, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    com.squeeze.app.ui.components.Chevron(MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RowDivider()
                SettingRow(
                    { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Lock, size = 36.dp) },
                    "Privacy policy",
                    null,
                    { com.squeeze.app.ui.pro.openWeb(context, com.squeeze.app.ui.pro.PRIVACY_URL) },
                )
                RowDivider()
                SettingRow(
                    { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Notebook, size = 36.dp) },
                    "Terms",
                    null,
                    { com.squeeze.app.ui.pro.openWeb(context, com.squeeze.app.ui.pro.TERMS_URL) },
                )
                // Only after something went wrong. The person reads it and picks where it goes.
                val problem = androidx.compose.runtime.remember { com.squeeze.app.data.CrashNote.read(context) }
                if (problem != null) {
                    RowDivider()
                    SettingRow(
                        { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Notebook, size = 36.dp) },
                        "Send the last problem",
                        "What the app noted when it stopped",
                        {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent.createChooser(
                                        android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                                            .putExtra(android.content.Intent.EXTRA_SUBJECT, "Squeeze problem")
                                            .putExtra(android.content.Intent.EXTRA_TEXT, problem),
                                        null,
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Where users write for help, shown in About. */
private const val CONTACT_EMAIL = "contact@squeeze.fit"

/** One row that opens a page: icon, title and the arrow. */
@Composable
private fun LinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(icon, size = 36.dp)
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        com.squeeze.app.ui.components.Chevron(MaterialTheme.colorScheme.onSurfaceVariant, 20.dp)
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

/** "Hi, Sam" with a way to change what the coach calls you. */
@Composable
private fun NicknameRow(onEdit: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val nick by com.squeeze.app.data.settings.Nickname.flow(context).collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            nick?.let { com.squeeze.app.i18n.tr("Hi") + ", " + it } ?: com.squeeze.app.i18n.tr("What should I call you?"),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(if (nick == null) "Add" else "Edit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NicknameSheet(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var nick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.squeeze.app.data.settings.Nickname.flow(context).value.orEmpty()) }
    TileSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("What should I call you?", style = MaterialTheme.typography.titleLarge)
            androidx.compose.material3.OutlinedTextField(
                value = nick,
                onValueChange = { nick = it.take(com.squeeze.app.data.settings.Nickname.MAX_LENGTH) },
                singleLine = true,
                placeholder = { Text("Your nickname (optional)") },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            com.squeeze.app.ui.components.PrimaryButton(
                text = "Save",
                onClick = {
                    com.squeeze.app.data.settings.Nickname.set(context, nick)
                    onDismiss()
                },
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}


/**
 * Pro account and billing, for a subscriber: the plan, whether it renews, payment through Google
 * Play, and cancelling. Cancelling asks first, then opens Google Play, which handles it; Pro
 * stays on until the end of the period already paid for.
 */
@Composable
private fun ProAccountSection(pro: com.squeeze.app.billing.EntitlementState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var confirm by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val plan = when (pro.basePlan) {
        com.squeeze.app.billing.Products.YEARLY -> com.squeeze.app.i18n.tr("Yearly")
        com.squeeze.app.billing.Products.MONTHLY -> com.squeeze.app.i18n.tr("Monthly")
        else -> com.squeeze.app.i18n.tr("Squeeze Pro")
    }
    val planLine = pro.trialDaysLeft?.let { plan + " · " + trialLine(it) } ?: plan
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupLabel("PRO ACCOUNT AND BILLING")
        GroupCard {
            Column {
                SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Crown, size = 36.dp, gold = true) }, "Plan", planLine, { com.squeeze.app.ui.pro.openSubscriptions(context) })
                RowDivider()
                SettingRow(
                    { com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Calendar, size = 36.dp) },
                    "Renewal",
                    com.squeeze.app.i18n.tr(if (pro.autoRenewing) "Renews automatically" else "Ends, not renewing"),
                    { com.squeeze.app.ui.pro.openSubscriptions(context) },
                )
                RowDivider()
                SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Shield, size = 36.dp) }, "Payment and billing", "Google Play", { com.squeeze.app.ui.pro.openSubscriptions(context) })
                RowDivider()
                if (pro.autoRenewing) {
                    SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Lock, size = 36.dp) }, "Unsubscribe", null, { confirm = true })
                } else {
                    SettingRow({ com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Check, size = 36.dp) }, "Resubscribe", "Google Play", { com.squeeze.app.ui.pro.openSubscriptions(context) })
                }
            }
        }
    }
    if (confirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Unsubscribe from Pro?") },
            text = { Text("Google Play handles the cancellation. Pro stays on until the end of the period you paid for, and your data stays on your phone.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirm = false
                    com.squeeze.app.ui.pro.openSubscriptions(context)
                }) { Text("Continue to Google Play") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text("Keep Pro") }
            },
        )
    }
}
