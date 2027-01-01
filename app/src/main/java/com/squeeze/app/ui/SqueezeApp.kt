package com.squeeze.app.ui

import com.squeeze.app.ui.motion.TabReveal
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import com.squeeze.app.ui.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.first
import com.squeeze.app.ui.brand.SqueezeWordmark
import com.squeeze.app.ui.celebration.CelebrationScreen
import com.squeeze.app.ui.composition.CompositionScreen
import com.squeeze.app.ui.label.LabelScreen
import com.squeeze.app.ui.landing.LandingScreen
import com.squeeze.app.ui.measurement.AddMeasurementScreen
import com.squeeze.app.ui.scan.ScanScreen
import com.squeeze.app.ui.settings.SettingsScreen
import com.squeeze.app.ui.theme.Brand
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import com.squeeze.app.ui.components.pressScale
import androidx.compose.ui.graphics.graphicsLayer
import com.squeeze.core.model.Goal
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.ThemeMode
import com.squeeze.app.ui.training.TrainingScreen
import com.squeeze.app.ui.nutrition.NutritionScreen
import com.squeeze.app.ui.log.WorkoutLogScreen
import com.squeeze.core.coach.StepId
import com.squeeze.app.ui.machine.MachineScanScreen
import java.time.LocalDate

/**
 * Full-screen destinations outside the tab bar: tasks with a beginning and an end, rather
 * than places the user lives.
 */
private const val ROUTE_SCAN = "scan"
private const val ROUTE_ADD_MEASUREMENT = "add_measurement"
private const val ROUTE_CELEBRATION = "celebration"
private const val ROUTE_LOG = "log"
private const val ROUTE_MACHINE = "machine"
private const val ROUTE_PROGRESS = "progress"
private const val ROUTE_PRO = "pro"
private const val ROUTE_PLAN_OFFER = "plan_offer"
private const val ROUTE_ACHIEVEMENTS = "achievements"
private const val ROUTE_COMPARE = "compare"
private const val ROUTE_SHARE = "share"
private const val ROUTE_FORM = "form_coach"
private const val ROUTE_PHYSIQUE = "physique_check"
private const val ROUTE_TURN_SCAN = "turn_scan"
private const val ROUTE_VIDEO_CHECK = "video_check"
private const val ROUTE_VIDEO_RECORDS = "video_records"
private const val ROUTE_MORNING = "morning_routine"
private const val ROUTE_FLEX = "flexibility"
private const val ROUTE_MEAL = "meal_scan"
private const val ROUTE_ALARM = "coach_alarm"
private const val ROUTE_STOPWATCH = "stopwatch"
private const val ROUTE_GAMES = "games"
private const val ROUTE_STORY = "weekly_story"
private const val ROUTE_TIP = "daily_tip"
private const val ROUTE_ASK = "ask_coach"
private const val ROUTE_ROAD = "goal_road"
private const val ROUTE_YOUR_STORY = "your_story"

private enum class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    /** False for a screen that is not one of the app's main tabs. */
    val inBar: Boolean = true,
) {
    // The body screen is home: progress first, opened from the first tab of the bar.
    COMPOSITION("composition", "Body", Icons.AutoMirrored.Filled.ShowChart),
    TRAINING("training", "Train", Icons.Default.FitnessCenter),
    NUTRITION("nutrition", "Fuel", Icons.Default.Restaurant),
    INSIGHTS("insights", "Insights", Icons.AutoMirrored.Filled.ShowChart),
    SETTINGS("settings", "You", Icons.Default.Person),
}

/**
 * The labelling screen, deliberately not a tab.
 *
 * It is a tool for building the training set, not part of using the app to track a body, and
 * a fourth tab would put it in front of every user for the sake of the few who will ever open
 * it. Reached from Settings instead.
 */
private const val LABEL_ROUTE = "label"

/**
 * Screens inside a tab that keep the main bar. The others need the whole height: the camera, a
 * guided session, a game, a story, a form half filled in, or an offer.
 */
private val BAR_ROUTES = setOf(
    ROUTE_LOG, ROUTE_STOPWATCH, ROUTE_PROGRESS, ROUTE_ASK, ROUTE_ROAD, ROUTE_SHARE,
    ROUTE_COMPARE, ROUTE_ACHIEVEMENTS, ROUTE_ALARM, ROUTE_VIDEO_RECORDS,
)

/** Screens behind Pro: opening one for the first time shows the plan offer once. */
private val PRO_ROUTES = setOf(
    "training", "nutrition", ROUTE_FORM, ROUTE_PHYSIQUE, ROUTE_MORNING, ROUTE_FLEX, ROUTE_MEAL,
    ROUTE_PROGRESS, ROUTE_MACHINE, ROUTE_VIDEO_CHECK, ROUTE_ASK,
)

/** Taps closer together than this open one screen, not two. */
private const val NAV_DEBOUNCE_MS = 600L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SqueezeApp(
    openRequest: String? = null,
    onOpened: () -> Unit = {},
    /** The user is past the first questions and inside the app. */
    onHome: () -> Unit = {},
    viewModel: SqueezeViewModel = hiltViewModel(),
) {
    val landingSeen by viewModel.landingSeen.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Onboarding and the landing page offer the theme before the app is set up; the choice is
    // the same setting as Profile › Appearance.
    val renderingDark = LocalIsDarkTheme.current
    val toggleTheme = { viewModel.setThemeMode(if (renderingDark) ThemeMode.LIGHT else ThemeMode.DARK) }

    if (!landingSeen) {
        val introSound by viewModel.introSound.collectAsStateWithLifecycle()
        LandingScreen(
            onGetStarted = viewModel::markLandingSeen,
            onToggleTheme = toggleTheme,
            soundOn = introSound,
            onSoundChange = viewModel::setIntroSound,
        )
        return
    }

    // Nothing is drawn until the stored profile has actually been read. Deciding on a null
    // profile while the query is still in flight would flash onboarding at every returning
    // user for as long as the database takes to open.
    if (state.loading) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }

    // The first questions were answered in this run, for the usage stats question after them.
    var justSetUp by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    // The three fields the equations and the scale recovery need. Without them the app can
    // produce no number at all, so they are collected before the app rather than left in a
    // settings screen a user might never open — a scan that fails for a missing height
    // fails after they have undressed and framed a photograph.
    if (state.profile == null) {
        com.squeeze.app.ui.onboarding.NewOnboardingScreen(
            onComplete = { heightCm, birthYear, sex, goal, days, time, target, sports, program ->
                justSetUp = true
                viewModel.updateProfile(
                    heightCm = heightCm,
                    birthYear = birthYear,
                    sex = sex,
                    goal = goal,
                    trainingDaysPerWeek = days,
                    trainingTime = time?.name,
                    targetBodyFatPercent = target?.bodyFatPercent,
                    targetWeightKg = target?.weightKg,
                    targetEpochDay = target?.epochDay,
                    disciplines = sports.joinToString(",") { it.name }.ifEmpty { null },
                    program = program,
                )
            },
            themeMode = viewModel.themeMode.collectAsStateWithLifecycle().value,
            onThemeChange = viewModel::setThemeMode,
        )
        return
    }

    // Ages 13 to 17: no body fat or weight targets, and no dates to reach them by, anywhere.
    val teenProfile = com.squeeze.app.ui.settings.TeenUi.isTeen(state.profile?.birthYear)

    // Usage stats are asked about once, before Home, and stay off without a yes. Teens are not
    // asked; for them stats stay off unless turned on in Settings.
    val askContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var askStats by remember { mutableStateOf(com.squeeze.app.data.settings.UsageStats.toAsk(askContext)) }
    if (askStats && !teenProfile) {
        com.squeeze.app.ui.privacy.UsageStatsAsk { yes ->
            com.squeeze.app.data.settings.UsageStats.setEnabled(askContext, yes)
            // The setup was finished just before the question, so it is counted once there is a yes.
            if (justSetUp) com.squeeze.app.data.settings.UsageStats.event(askContext, com.squeeze.app.data.settings.UsageStats.Event.SETUP_COMPLETED)
            justSetUp = false
            askStats = false
        }
        return
    }

    LaunchedEffect(Unit) { onHome() }

    // The goal date, for the countdown notification. A date only, and none for a teen.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    androidx.compose.runtime.LaunchedEffect(state.profile?.targetEpochDay, teenProfile) {
        com.squeeze.app.notify.Reminders.noteGoalDay(appContext, state.profile?.targetEpochDay?.takeIf { !teenProfile })
    }

    val navController = rememberNavController()
    val entitlement by viewModel.entitlement.collectAsStateWithLifecycle()
    val paywallSeen by viewModel.paywallSeen.collectAsStateWithLifecycle()
    val isPro = entitlement.pro
    // One tap, one screen: a second tap while the first is still opening is ignored, so a double
    // tap never stacks two copies (two camera screens would each bind the camera).
    var lastNavAt by remember { mutableStateOf(0L) }
    fun go(route: String) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastNavAt < NAV_DEBOUNCE_MS) return
        lastNavAt = now
        runCatching { navController.navigate(route) { launchSingleTop = true } }
    }
    val openPro: () -> Unit = { go(ROUTE_PRO) }

    // A purchase just made: the new member lands on their home page, now in the Pro look, and
    // the welcome opens over it.
    var proWelcome by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val onSubscribed: () -> Unit = {
        runCatching {
            navController.navigate(Destination.COMPOSITION.route) {
                popUpTo(Destination.COMPOSITION.route) { inclusive = false }
                launchSingleTop = true
            }
        }
        proWelcome = true
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    // Optional usage stats: the screen's route name only, and only when the user turned them on.
    val statsContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(backStackEntry?.destination?.route) {
        com.squeeze.app.data.settings.UsageStats.screen(statsContext, backStackEntry?.destination?.route)
        com.squeeze.app.shortcuts.ShortcutHabits.noteRoute(statsContext, backStackEntry?.destination?.route)
        com.squeeze.app.data.FeatureStore.noteRoute(statsContext, backStackEntry?.destination?.route, isPro)
    }
    // Back in front: a glass added from the app icon, or a new day, shows at once.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // The app icon's shortcuts follow today's call and what this user opens most.
    LaunchedEffect(state.summary, isPro) {
        state.summary?.let { com.squeeze.app.shortcuts.AppShortcuts.update(statsContext, it.facts, it.road != null, isPro) }
    }
    val currentRoute = backStackEntry?.destination?.route

    // A tapped notification can open a coach feature directly, once the screens exist.
    // Where a notification target leads: shared by tapped notifications and the tip screen.
    fun routeFor(target: String?): String? = when (target) {
        "tip" -> ROUTE_TIP
            "form" -> ROUTE_FORM
            "physique" -> ROUTE_PHYSIQUE
            "morning" -> ROUTE_MORNING
            "flex" -> ROUTE_FLEX
            "meal" -> ROUTE_MEAL
            "alarm" -> ROUTE_ALARM
            "story" -> ROUTE_STORY
            "pro" -> ROUTE_PRO
            "scan" -> ROUTE_SCAN
            "stopwatch" -> ROUTE_STOPWATCH
            "games" -> ROUTE_GAMES
            "ask" -> ROUTE_ASK
            "road" -> ROUTE_ROAD
            "log" -> ROUTE_LOG
            "train" -> Destination.TRAINING.route
            "fuel" -> Destination.NUTRITION.route
            "insights" -> Destination.INSIGHTS.route
            "body" -> Destination.COMPOSITION.route
            "you" -> Destination.SETTINGS.route
            "journey" -> ROUTE_YOUR_STORY
            "progress" -> ROUTE_PROGRESS
            "machine" -> ROUTE_MACHINE
            "compare" -> ROUTE_COMPARE
            "awards" -> ROUTE_ACHIEVEMENTS
            "share" -> ROUTE_SHARE
            "video" -> ROUTE_VIDEO_CHECK
            "guide" -> Destination.TRAINING.route
            else -> null
        }

    // The sport and the moment Train opened flexibility for; null opens it on today.
    var flexFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    // The move a link asked to see, shown over Train.
    var linkedGuide by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    /** Goes to a link and has what it carries ready there. Nothing is saved or started. */
    fun openLink(text: String?): Boolean {
        val link = com.squeeze.core.link.AppLinks.parse(text) ?: return false
        val route = routeFor(link.screen) ?: return false
        // A guide still open would cover the screen this link leads to.
        linkedGuide = null
        when (link.screen) {
            "stopwatch" -> {
                val timer = com.squeeze.app.timer.WorkoutTimer
                link.countdown()?.let {
                    timer.setMode(appContext, com.squeeze.app.timer.TimerMode.COUNTDOWN)
                    timer.setLength(appContext, it)
                } ?: link.intervals()?.let {
                    timer.setMode(appContext, com.squeeze.app.timer.TimerMode.INTERVALS)
                    timer.setPlan(appContext, it)
                }
            }
            "fuel" -> link.food()?.let { com.squeeze.app.data.LinkInbox.food = it }
            "ask" -> link.question()?.let { com.squeeze.app.data.LinkInbox.question = it }
            "guide" -> linkedGuide = link.exercise()
        }
        val tab = Destination.entries.any { it.route == route }
        runCatching {
            navController.navigate(route) {
                if (tab) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    restoreState = true
                }
                launchSingleTop = true
            }
        }
        return true
    }

    /** Opens one of the app's screens by its route, tabs as tabs. */
    fun openRoute(route: String) {
        if (Destination.entries.any { it.route == route }) {
            runCatching {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        } else {
            go(route)
        }
    }

    // The Pro offer in this user's own terms, from what is on the phone.
    val teenForOffer = com.squeeze.app.ui.settings.TeenUi.isTeen(state.profile?.birthYear)
    val offerFacts = state.summary?.facts.let { f ->
        com.squeeze.core.pro.ProFacts(
            goal = f?.goal ?: state.profile?.goal ?: Goal.HYPERTROPHY,
            teen = teenForOffer,
            opened = com.squeeze.app.data.FeatureStore.tried(appContext),
            last = com.squeeze.app.data.FeatureStore.wanted(appContext),
            bodyFat = f?.bodyFat,
            target = f?.targetBodyFat,
            weeksLeft = state.profile?.targetEpochDay?.let { ((it - LocalDate.now().toEpochDay()) / 7).toInt() }?.takeIf { it > 0 && !teenForOffer },
            scans = state.measurements.size,
            // Only a change the trend can tell from noise.
            bodyFatChange = state.bodyFatTrend.takeIf { it.size >= 3 && it.last().isChangeSignificant && !teenForOffer }?.let { it.last().level - it.first().level },
            weakPoints = f?.weakPoints.orEmpty(),
            planned = f?.plannedPerWeek?.takeIf { f.hasWeek },
            proteinTarget = f?.proteinTarget,
        )
    }
    val proPreview by viewModel.proPreview.collectAsStateWithLifecycle()
    val proValue by viewModel.proValue.collectAsStateWithLifecycle()
    val locked: @Composable (com.squeeze.core.pro.ProFeature) -> Unit = { feature ->
        LaunchedEffect(Unit) {
            viewModel.loadProPreview()
            com.squeeze.app.data.settings.UsageStats.event(appContext, com.squeeze.app.data.settings.UsageStats.Event.PRO_FEATURE_LOCKED, "feature" to feature.route)
        }
        com.squeeze.app.ui.pro.ProLocked(feature, offerFacts, proPreview, openPro) {
            navController.navigate(ROUTE_LOG) { launchSingleTop = true }
        }
    }
    androidx.compose.runtime.LaunchedEffect(openRequest) {
        if (openRequest == null) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { backStackEntry }.first { it != null }
        openLink(openRequest)
        onOpened()
    }

    val activeTab = Destination.entries.firstOrNull { destination ->
        backStackEntry?.destination?.hierarchy?.any { it.route == destination.route } == true
    }
    // Anything that is not one of the main tabs is a screen inside one: it gets a back arrow.
    val tabRoutes = Destination.entries.filter { it.inBar }.map { it.route }.toSet()
    val isFullScreenTask = currentRoute != null && currentRoute !in tabRoutes
    // The bar stays in sight on the tabs and on most screens inside them.
    val showBar = !isFullScreenTask || currentRoute in BAR_ROUTES

    // The tab the user is in, kept while a screen inside it is open.
    var ownerRoute by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Destination.COMPOSITION.route) }
    LaunchedEffect(activeTab) { activeTab?.let { ownerRoute = it.route } }
    val shownTab = activeTab ?: Destination.entries.first { it.route == ownerRoute }

    val navContext = androidx.compose.ui.platform.LocalContext.current
    val selectTab: (Destination) -> Unit = { destination ->
        com.squeeze.app.audio.GymSounds.play(navContext, com.squeeze.app.audio.GymSound.NAV_SELECT)
        lastNavAt = android.os.SystemClock.elapsedRealtime()
        // From a screen inside a tab, that screen closes first, as Back would close it, so a tab
        // always opens on its own page. The log saves its sets and the stopwatch runs on.
        val inside = navController.currentDestination?.route.let { it != null && it !in tabRoutes }
        if (inside && !navController.popBackStack(ownerRoute, inclusive = false)) {
            navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
        }
        if (navController.currentDestination?.route != destination.route) {
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
        ownerRoute = destination.route
    }
    val openScan: () -> Unit = { go(ROUTE_SCAN) }

    // Back on Body, the home tab, leaves the app, so the first press only warns; a second within
    // two seconds leaves. Back on any other tab goes to Body first, as navigation already does.
    var lastBack by remember { mutableStateOf(0L) }
    val exitContext = androidx.compose.ui.platform.LocalContext.current
    androidx.activity.compose.BackHandler(enabled = currentRoute == Destination.COMPOSITION.route) {
        val now = System.currentTimeMillis()
        if (now - lastBack < 2000) {
            (exitContext as? android.app.Activity)?.finish()
        } else {
            lastBack = now
            android.widget.Toast.makeText(exitContext, com.squeeze.app.i18n.tr("Press back again to leave"), android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // Kept for screens outside the app's tree, like the alarm's wake screen.
    val coachContext = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(state.profile?.sex) {
        state.profile?.sex?.let { sex ->
            coachContext.getSharedPreferences("squeeze_ui", android.content.Context.MODE_PRIVATE).edit()
                .putBoolean("female_coach", sex == com.squeeze.core.model.Sex.FEMALE).apply()
        }
    }
    // The one confirmation surface for every screen: saves, deletes and their Undo.
    val notice = remember { com.squeeze.app.ui.components.NoticeState() }
    // Light, water and gold over the whole screen, for the few moments that earn them.
    val screenFx = com.squeeze.app.ui.motion.rememberScreenFx()
    androidx.compose.runtime.CompositionLocalProvider(
        com.squeeze.app.ui.components.LocalFemaleCoach provides (state.profile?.sex == com.squeeze.core.model.Sex.FEMALE),
        com.squeeze.app.ui.components.LocalNotice provides notice,
        com.squeeze.app.ui.motion.LocalScreenFx provides screenFx,
    ) {
    Box(Modifier.fillMaxSize()) {
    // The living background: a slow aurora behind the main tabs (faint by day). Screens there
    // paint no ground of their own, so the Scaffold goes clear to let it through.
    val livingAurora = !isFullScreenTask
    if (livingAurora) {
        com.squeeze.app.ui.components.AuroraBackground(Modifier.fillMaxSize(), living = true)
    }
    val reducedMotion = com.squeeze.app.ui.motion.rememberReducedMotion()
    // While the keyboard is up the bar steps aside, so it does not ride up over the field.
    val imeInsets = WindowInsets.ime
    val imeDensity = androidx.compose.ui.platform.LocalDensity.current
    val typing by remember(imeInsets, imeDensity) {
        androidx.compose.runtime.derivedStateOf { imeInsets.getBottom(imeDensity) > 0 }
    }
    Scaffold(
        containerColor = if (currentRoute == ROUTE_PRO || currentRoute == ROUTE_PLAN_OFFER) {
            // Always dark pages: their ground runs under the status bar too, in either look.
            Color(0xFF07101F)
        } else if (currentRoute == ROUTE_CELEBRATION) {
            com.squeeze.app.ui.celebration.SavedGround
        } else if (currentRoute == ROUTE_GAMES) {
            Color(0xFF081C45)
        } else if (livingAurora) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            // Screens with their own header (camera screens, the paywalls, the story) draw it.
            if (currentRoute == ROUTE_SCAN || currentRoute == Destination.COMPOSITION.route || currentRoute == Destination.SETTINGS.route || currentRoute == ROUTE_STORY || currentRoute == ROUTE_YOUR_STORY || currentRoute == ROUTE_TIP || currentRoute == ROUTE_GAMES || currentRoute == ROUTE_CELEBRATION || currentRoute == ROUTE_PLAN_OFFER || currentRoute == ROUTE_PRO || currentRoute == ROUTE_PHYSIQUE || currentRoute == ROUTE_TURN_SCAN || currentRoute == ROUTE_VIDEO_CHECK || currentRoute == ROUTE_VIDEO_RECORDS) return@Scaffold

            val title = when {
                currentRoute == ROUTE_ADD_MEASUREMENT -> "New measurement"
                currentRoute == ROUTE_LOG -> "Log workout"
                currentRoute == ROUTE_MACHINE -> "Scan a machine"
                currentRoute == ROUTE_PROGRESS -> "Your progress"
                currentRoute == ROUTE_FORM -> "Form coach"
                currentRoute == ROUTE_MORNING -> "Morning activation"
                currentRoute == ROUTE_FLEX -> "Flexibility"
                currentRoute == ROUTE_MEAL -> "Scan your meal"
                currentRoute == ROUTE_ALARM -> "Coach alarm"
                currentRoute == ROUTE_ASK -> "Ask your coach"
                currentRoute == ROUTE_ROAD -> "Your road"
                currentRoute == ROUTE_STOPWATCH -> "Stopwatch"
                currentRoute == ROUTE_GAMES -> "Games"
                currentRoute == ROUTE_SHARE -> "Share progress"
                currentRoute == ROUTE_COMPARE -> "Compare photos"
                currentRoute == ROUTE_ACHIEVEMENTS -> "Awards"
                currentRoute == LABEL_ROUTE -> "Label photos"
                activeTab == Destination.INSIGHTS -> "Insights"
                activeTab == Destination.TRAINING -> "Training"
                activeTab == Destination.NUTRITION -> "Nutrition"
                else -> "You"
            }
            // The arrow is the Back button: a screen that asks before losing something asks here too.
            val back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EditorialTopBar(
                title = title,
                onBack = if (isFullScreenTask) ({ back?.onBackPressed() ?: run { navController.popBackStack() }; Unit }) else null,
                onYou = if (isFullScreenTask) null else ({ selectTab(Destination.SETTINGS) }),
            )
        },
        bottomBar = {
            if (!showBar || typing) return@Scaffold

            // You opens from the top of every tab, so the bar holds the four places used daily.
            com.squeeze.app.ui.components.NotchBar(
                tabs = listOf(Destination.COMPOSITION, Destination.TRAINING, Destination.NUTRITION, Destination.INSIGHTS).map { d ->
                    com.squeeze.app.ui.components.NavTab(com.squeeze.app.i18n.tr(d.label), d.lineIcon(), selected = d == shownTab, onClick = { selectTab(d) })
                },
                scanLabel = com.squeeze.app.i18n.tr("Scan"),
                onScan = {
                    com.squeeze.app.audio.GymSounds.play(navContext, com.squeeze.app.audio.GymSound.NAV_SELECT)
                    openScan()
                },
            )
        },
    ) { padding ->
        // Navigating to the celebration screen and popping back to the dashboard, used after
        // both save paths so the two entry points behave identically.
        // Tabs link to each other — the dashboard to the plan, the plan to the programme —
        // and a link should land exactly as tapping the tab would.
        val goToTab: (Destination) -> Unit = { destination ->
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        // Every step of the journey has one place it is done. The dashboard, the celebration
        // and the end of each flow all send the user through here, so "next" always means
        // the same screen.
        val goToStep: (StepId) -> Unit = { step ->
            when (step) {
                StepId.AI_SCAN, StepId.WEEKLY_CHECK_IN -> go(ROUTE_SCAN)
                StepId.CHOOSE_SPORTS -> goToTab(Destination.TRAINING)
                StepId.PICK_FOODS -> goToTab(Destination.NUTRITION)
                // The planned session is Pro: without it, Train shows what is ready and the free log.
                StepId.TODAYS_SESSION -> if (!isPro) goToTab(Destination.TRAINING) else {
                    // The log opens after a database call; only if the user is still where they
                    // tapped, so leaving meanwhile does not drag them back.
                    val from = navController.currentBackStackEntry
                    viewModel.startTodaysSession {
                        if (navController.currentBackStackEntry == from) go(ROUTE_LOG)
                    }
                }
            }
        }
        // The short way back after days away. It is a planned session, so without Pro it is Train.
        val comeback: () -> Unit = {
            val from = navController.currentBackStackEntry
            if (!isPro) goToTab(Destination.TRAINING) else viewModel.startComeback { ready ->
                if (navController.currentBackStackEntry == from) {
                    if (ready) go(ROUTE_LOG) else goToTab(Destination.TRAINING)
                }
            }
        }
        val nextStep = state.summary?.journey?.next

        // Anything that changes the plan re-reads the journey, so the next step is always
        // the true one.
        LaunchedEffect(currentRoute) { viewModel.refresh() }

        // A workout left with Back is saved quietly by its log: said here, wherever Back lands.
        LaunchedEffect(Unit) {
            com.squeeze.app.ui.log.WorkoutLogEvents.quietlySaved.collect { saved ->
                if (saved) {
                    com.squeeze.app.ui.log.WorkoutLogEvents.quietlySaved.value = false
                    notice.show("Workout saved")
                }
            }
        }

        // After onboarding the user lands on Home; the first scan is theirs to start. The plan
        // offer, once and never to Pro: back on Body after the first scan is saved (the
        // celebration returns there), or the first time they open a Pro feature.
        val hasScan = state.measurements.isNotEmpty()
        LaunchedEffect(isPro, paywallSeen, currentRoute, hasScan) {
            if (isPro) return@LaunchedEffect
            val home = currentRoute == Destination.COMPOSITION.route
            val moment = when {
                currentRoute != null && currentRoute in PRO_ROUTES -> com.squeeze.core.pro.SellMoment.LOCKED_DOOR
                // Good news from the last two days' scan: the trend is really moving.
                home && state.measurements.maxOfOrNull { it.epochDay }?.let { LocalDate.now().toEpochDay() - it <= 1 } == true &&
                    (offerFacts.bodyFatChange ?: 0.0) <= -0.5 && offerFacts.goal != Goal.STRENGTH -> com.squeeze.core.pro.SellMoment.PROGRESS
                home && hasScan -> com.squeeze.core.pro.SellMoment.FIRST_SCAN
                else -> return@LaunchedEffect
            }
            if (com.squeeze.app.data.FeatureStore.mayOffer(appContext, moment, teenForOffer, paywallSeen)) {
                com.squeeze.app.data.FeatureStore.noteOffer(appContext)
                viewModel.markPaywallSeen()
                runCatching { navController.navigate(ROUTE_PLAN_OFFER) { launchSingleTop = true } }
            }
        }

        val celebrate: () -> Unit = {
            viewModel.refresh()
            navController.navigate(ROUTE_CELEBRATION) {
                popUpTo(Destination.COMPOSITION.route)
            }
        }

        Box(Modifier.padding(padding)) {
            NavHost(
                navController = navController,
                startDestination = Destination.COMPOSITION.route,
                // Short fade with a slight rise: enough that a screen change registers,
                // short enough that navigation never feels slower for it.
                // With animations off on the phone, screens simply swap.
                enterTransition = {
                    val tabs = betweenTabs()
                    // Asked before the arriving tab is composed, which reads it.
                    TabOpening.on = tabs && !reducedMotion
                    if (reducedMotion || tabs) {
                        androidx.compose.animation.EnterTransition.None
                    } else {
                        fadeIn(tween(260)) + slideInVertically(tween(300, easing = com.squeeze.app.ui.motion.MotionSpec.EaseOut)) { it / 18 } +
                            androidx.compose.animation.scaleIn(tween(300), initialScale = 0.98f)
                    }
                },
                exitTransition = {
                    when {
                        reducedMotion -> androidx.compose.animation.ExitTransition.None
                        // The tab being left stays put under the circle that opens over it.
                        betweenTabs() -> androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished
                        else -> fadeOut(tween(120))
                    }
                },
                popEnterTransition = {
                    TabOpening.on = false
                    if (reducedMotion) {
                        androidx.compose.animation.EnterTransition.None
                    } else {
                        fadeIn(tween(220)) + slideInVertically(tween(260, easing = com.squeeze.app.ui.motion.MotionSpec.EaseOut)) { it / 28 }
                    }
                },
                popExitTransition = { if (reducedMotion) androidx.compose.animation.ExitTransition.None else fadeOut(tween(120)) },
            ) {
                tab(Destination.COMPOSITION.route) {
                    CompositionScreen(
                        trend = state.bodyFatTrend,
                        weightTrend = state.weightTrend,
                        leanMassTrend = state.leanMassTrend,
                        repeatability = state.repeatability,
                        calibration = state.calibration,
                        measurements = state.measurements,
                        profile = state.profile,
                        loadPhoto = viewModel::loadPhoto,
                        analysisFor = viewModel::analysisFor,
                        goalProgress = state.goalProgress,
                        onEditGoal = { goToTab(Destination.SETTINGS) },
                        onStartScan = { go(ROUTE_SCAN) },
                        onAddMeasurement = { go(ROUTE_ADD_MEASUREMENT) },
                        onDelete = { measurement ->
                            val marks = viewModel.deleteMeasurement(measurement)
                            notice.show(
                                "Check-in deleted",
                                "Undo",
                                onAction = { viewModel.undoDeleteMeasurement(measurement, marks) },
                                onExpire = { viewModel.finishDelete(marks) },
                            )
                        },
                        // Coach tips are Pro; the journey and the body numbers are for everyone.
                        summary = state.summary?.let { if (isPro) it else it.copy(tips = emptyList()) },
                        physiqueFor = viewModel::physiqueFor,
                        onStep = goToStep,
                        onOpenTraining = { goToTab(Destination.TRAINING) },
                        onOpenNutrition = { goToTab(Destination.NUTRITION) },
                        pro = isPro,
                        onOpenPro = openPro,
                        trialDaysLeft = entitlement.trialDaysLeft,
                        actions = com.squeeze.app.ui.composition.HomeActions(
                            onMorning = { go(ROUTE_MORNING) },
                            onTrain = { goToTab(Destination.TRAINING) },
                            onFuel = { goToTab(Destination.NUTRITION) },
                            onScan = { go(ROUTE_SCAN) },
                            onStory = { go(ROUTE_STORY) },
                            onPro = openPro,
                            onVideoCheck = { go(ROUTE_VIDEO_CHECK) },
                            onFormCoach = { go(ROUTE_FORM) },
                            onCompare = { go(ROUTE_COMPARE) },
                            onAwards = { go(ROUTE_ACHIEVEMENTS) },
                            onAccount = { goToTab(Destination.SETTINGS) },
                            onPhysiqueCheck = { go(ROUTE_PHYSIQUE) },
                            onMachineScan = { go(ROUTE_MACHINE) },
                            onStopwatch = { go(ROUTE_STOPWATCH) },
                            onGames = { go(ROUTE_GAMES) },
                            onInsights = { goToTab(Destination.INSIGHTS) },
                            onProgress = { go(ROUTE_PROGRESS) },
                            onAskCoach = { go(ROUTE_ASK) },
                            onRoad = { go(ROUTE_ROAD) },
                            onComeback = comeback,
                            onShortcut = { s ->
                                when (s) {
                                    com.squeeze.core.brain.Shortcut.WATER -> {
                                        val before = com.squeeze.app.data.WaterStore.today(appContext)
                                        val ml = com.squeeze.app.data.WaterStore.addGlass(appContext)
                                        com.squeeze.app.shortcuts.ShortcutHabits.note(appContext, s)
                                        viewModel.refresh()
                                        notice.show(
                                            "Glass added. %.2f litres today".format(java.util.Locale.ENGLISH, ml / 1000.0),
                                            "Undo",
                                            onAction = {
                                                com.squeeze.app.data.WaterStore.set(appContext, before)
                                                viewModel.refresh()
                                            },
                                        )
                                    }
                                    com.squeeze.core.brain.Shortcut.FUEL -> goToTab(Destination.NUTRITION)
                                    com.squeeze.core.brain.Shortcut.INSIGHTS -> goToTab(Destination.INSIGHTS)
                                    else -> routeFor(s.open)?.let { go(it) }
                                }
                            },
                            // Your story opens its own screen once it is in the app; until
                            // then, the weekly story.
                            onYourStory = {
                                val ready = runCatching { navController.graph.findNode("your_story") != null }.getOrDefault(false)
                                go(if (ready) "your_story" else ROUTE_STORY)
                            },
                        ),
                        offerFacts = offerFacts,
                        onOpenLink = { openLink(it) },
                        onOpenRoute = { openRoute(it) },
                        lapsedPro = com.squeeze.app.ui.composition.rememberWasPro(
                            androidx.compose.ui.platform.LocalContext.current,
                            entitlement.pro,
                            entitlement.debugUnlocked,
                        ),
                    )
                }

                tab(Destination.INSIGHTS.route) {
                    com.squeeze.app.ui.insights.InsightsScreen(
                        bodyFat = state.bodyFatTrend,
                        lean = state.leanMassTrend,
                        targetBodyFat = state.profile?.targetBodyFatPercent?.takeIf { !teenProfile },
                        pro = isPro,
                        onOpenPro = openPro,
                        onOpenBody = { goToTab(Destination.COMPOSITION) },
                        onOpenTraining = { goToTab(Destination.TRAINING) },
                        onScan = { go(ROUTE_SCAN) },
                        onSetGoal = { goToTab(Destination.SETTINGS) },
                        onOpenFuel = { goToTab(Destination.NUTRITION) },
                        onOpenStory = { go(ROUTE_YOUR_STORY) },
                        onOpen = { openLink(it) },
                    )
                }

                tab(Destination.TRAINING.route) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.TRAIN)
                        return@tab
                    }
                    TrainingScreen(
                        onPlanChanged = viewModel::refresh,
                        onOpenNutrition = { goToTab(Destination.NUTRITION) },
                        onLog = { go(ROUTE_LOG) },
                        onScanMachine = { go(ROUTE_MACHINE) },
                        onProgress = { go(ROUTE_PROGRESS) },
                        onFormCoach = { go(ROUTE_FORM) },
                        onPhysiqueCheck = { go(ROUTE_PHYSIQUE) },
                        onMorningRoutine = { go(ROUTE_MORNING) },
                        onStopwatch = { go(ROUTE_STOPWATCH) },
                        onGames = { go(ROUTE_GAMES) },
                        onFlex = { sport, kind -> flexFor = "${sport.name},${kind.name}"; go(ROUTE_FLEX) },
                        onOpenYou = { goToTab(Destination.SETTINGS) },
                    )
                }

                composable(ROUTE_LOG) {
                    // Free for everyone. The planned week inside it is Pro (WorkoutLogViewModel.loadPlan).
                    WorkoutLogScreen(
                        onScanMachine = { go(ROUTE_MACHINE) },
                        // Back to the dashboard, where the next step is waiting.
                        onDone = {
                            viewModel.refresh()
                            navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
                        },
                        onProgress = if (isPro) { { go(ROUTE_PROGRESS) } } else null,
                    )
                }

                composable(ROUTE_FORM) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.FORM)
                        return@composable
                    }
                    com.squeeze.app.ui.form.FormCoachScreen(onDone = { navController.popBackStack() })
                }

                composable(ROUTE_PHYSIQUE) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.PHYSIQUE)
                        return@composable
                    }
                    com.squeeze.app.ui.physique.PhysiqueCheckScreen(onDone = { navController.popBackStack() })
                }

                composable(ROUTE_ASK) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.ASK)
                        return@composable
                    }
                    com.squeeze.app.ui.ask.AskCoachScreen(
                        onAction = { action ->
                            when (action) {
                                com.squeeze.core.brain.BrainAction.SCAN -> go(ROUTE_SCAN)
                                com.squeeze.core.brain.BrainAction.TRAIN -> goToTab(Destination.TRAINING)
                                com.squeeze.core.brain.BrainAction.FUEL -> goToTab(Destination.NUTRITION)
                                com.squeeze.core.brain.BrainAction.MORNING -> go(ROUTE_MORNING)
                                com.squeeze.core.brain.BrainAction.INSIGHTS -> goToTab(Destination.INSIGHTS)
                                com.squeeze.core.brain.BrainAction.COMEBACK -> comeback()
                            }
                        },
                        onLink = { openLink(it) },
                    )
                }

                composable(ROUTE_ROAD) {
                    com.squeeze.app.ui.road.RoadScreen(
                        road = state.summary?.road,
                        whatIf = state.summary?.whatIf,
                        progress = state.goalProgress,
                        onEditGoal = { goToTab(Destination.SETTINGS) },
                        hasTarget = state.profile?.let { it.targetEpochDay != null && (it.targetBodyFatPercent != null || it.targetWeightKg != null) } == true,
                        onScan = openScan,
                        onReroute = { r ->
                            val p = state.profile
                            val unit = state.summary?.road?.unit
                            if (p != null && unit != null) {
                                val byFat = unit == com.squeeze.core.brain.RoadUnit.BODY_FAT
                                viewModel.setGoal(
                                    p.goal,
                                    if (byFat) r.target else p.targetBodyFatPercent,
                                    if (byFat) p.targetWeightKg else r.target,
                                    r.deadline,
                                )
                                val old = p
                                notice.show("New road set", "Undo", onAction = {
                                    viewModel.setGoal(old.goal, old.targetBodyFatPercent, old.targetWeightKg, old.targetEpochDay)
                                })
                            }
                        },
                        onMission = { kind ->
                            when (kind) {
                                com.squeeze.core.brain.MissionKind.SESSIONS -> goToTab(Destination.TRAINING)
                                com.squeeze.core.brain.MissionKind.PROTEIN -> goToTab(Destination.NUTRITION)
                                com.squeeze.core.brain.MissionKind.SCAN -> go(ROUTE_SCAN)
                            }
                        },
                    )
                }

                composable(ROUTE_GAMES) {
                    com.squeeze.app.ui.games.GamesScreen(teen = teenProfile, onBack = { navController.popBackStack() })
                }

                composable(ROUTE_STOPWATCH) {
                    val saveTimed: (Int, String) -> Unit = { minutes, title ->
                        viewModel.logTimed(minutes, title)
                        go(ROUTE_LOG)
                    }
                    com.squeeze.app.ui.stopwatch.StopwatchScreen(onLogWorkout = saveTimed)
                }

                composable(ROUTE_MORNING) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.MORNING)
                        return@composable
                    }
                    com.squeeze.app.ui.morning.MorningRoutineScreen(onDone = { navController.popBackStack() })
                }

                composable(ROUTE_MEAL) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.FUEL)
                        return@composable
                    }
                    com.squeeze.app.ui.meal.MealScanScreen(onDone = { navController.popBackStack() })
                }

                composable(ROUTE_FLEX) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.TRAIN)
                        return@composable
                    }
                    val asked = remember { flexFor?.split(',').also { flexFor = null } }
                    com.squeeze.app.ui.flex.FlexScreen(
                        sport = asked?.getOrNull(0)?.let { s -> com.squeeze.core.workout.Discipline.entries.firstOrNull { it.name == s } },
                        kind = asked?.getOrNull(1)?.let { s -> com.squeeze.core.workout.FlexKind.entries.firstOrNull { it.name == s } },
                        onDone = { navController.popBackStack() },
                    )
                }

                composable(ROUTE_SHARE) {
                    com.squeeze.app.ui.share.ShareScreen()
                }

                composable(ROUTE_COMPARE) {
                    com.squeeze.app.ui.compare.CompareScreen(onScan = { go(ROUTE_SCAN) })
                }

                composable(ROUTE_ACHIEVEMENTS) {
                    com.squeeze.app.ui.achievements.AchievementsScreen(
                        onOpen = { route ->
                            when (route) {
                                "scan" -> go(ROUTE_SCAN)
                                "train" -> goToTab(Destination.TRAINING)
                                "fuel" -> goToTab(Destination.NUTRITION)
                            }
                        },
                        onShare = { go(ROUTE_SHARE) },
                    )
                }

                composable(ROUTE_PROGRESS) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.PROGRESS)
                        return@composable
                    }
                    com.squeeze.app.ui.progress.ProgressScreen(onLog = { go(ROUTE_LOG) })
                }

                composable(ROUTE_MACHINE) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.MACHINE)
                        return@composable
                    }
                    MachineScanScreen(
                        onLog = {
                            // A log already open underneath takes the machine's exercise into
                            // its session (WorkoutLogViewModel.onResume); otherwise a new log
                            // opens with it.
                            val logOpen = runCatching { navController.getBackStackEntry(ROUTE_LOG) }.isSuccess
                            if (logOpen) {
                                navController.popBackStack(ROUTE_LOG, inclusive = false)
                            } else {
                                navController.popBackStack(ROUTE_MACHINE, inclusive = true)
                                navController.navigate(ROUTE_LOG)
                            }
                        },
                    )
                }

                tab(Destination.NUTRITION.route) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.FUEL)
                        return@tab
                    }
                    NutritionScreen(
                        nextStep = nextStep?.takeIf { it.id != StepId.PICK_FOODS },
                        onNextStep = { nextStep?.let { goToStep(it.id) } },
                        onPlanChanged = viewModel::refresh,
                        onScan = { go(ROUTE_SCAN) },
                        onOpenTraining = { goToTab(Destination.TRAINING) },
                        onEditGoal = { goToTab(Destination.SETTINGS) },
                        onScanMeal = { go(ROUTE_MEAL) },
                    )
                }

                composable(LABEL_ROUTE) { LabelScreen() }

                composable(ROUTE_PLAN_OFFER) {
                    com.squeeze.app.ui.pro.PlanOfferScreen(
                        offer = com.squeeze.core.pro.ProPitch.offer(offerFacts),
                        goal = state.profile?.goal ?: Goal.HYPERTROPHY,
                        targetBodyFatPercent = state.profile?.targetBodyFatPercent,
                        targetEpochDay = state.profile?.targetEpochDay,
                        onClose = { navController.popBackStack() },
                        // Before any scan the free path is the scan; after one, it is back to the app.
                        onFreeScan = {
                            navController.popBackStack()
                            if (state.measurements.isEmpty()) go(ROUTE_SCAN)
                        },
                        onOpen = { route ->
                            navController.popBackStack()
                            go(route)
                        },
                        teen = com.squeeze.app.ui.settings.TeenUi.isTeen(state.profile?.birthYear),
                        onSubscribed = onSubscribed,
                    )
                }

                composable(ROUTE_PRO) {
                    val target = state.profile?.targetBodyFatPercent
                    val by = state.profile?.targetEpochDay
                    LaunchedEffect(isPro) { if (isPro) viewModel.loadProValue() }
                    com.squeeze.app.ui.pro.PaywallScreen(
                        offer = com.squeeze.core.pro.ProPitch.offer(offerFacts),
                        value = proValue,
                        onSubscribed = onSubscribed,
                        onOpen = { route -> go(route) },
                        onClose = { navController.popBackStack() },
                        goalLine = if (target != null && by != null && !teenProfile) {
                            "Your road to %.0f%% body fat by %s".format(
                                target,
                                LocalDate.ofEpochDay(by).format(
                                    java.time.format.DateTimeFormatter.ofPattern("d MMMM", if (com.squeeze.app.i18n.Translator.arabic) java.util.Locale.forLanguageTag("ar-EG-u-nu-latn") else java.util.Locale.ENGLISH),
                                ),
                            )
                        } else {
                            null
                        },
                    )
                }

                tab(Destination.SETTINGS.route) {
                    val blockScreenshots by viewModel.blockScreenshots
                        .collectAsStateWithLifecycle()
                    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                    val ambientEnabled by viewModel.ambientEnabled
                        .collectAsStateWithLifecycle()

                    SettingsScreen(
                        blockScreenshots = blockScreenshots,
                        onBlockScreenshotsChange = viewModel::setBlockScreenshots,
                        themeMode = themeMode,
                        onThemeModeChange = viewModel::setThemeMode,
                        ambientEnabled = ambientEnabled,
                        onAmbientEnabledChange = viewModel::setAmbientEnabled,
                        heightCm = state.profile?.heightCm,
                        birthYear = state.profile?.birthYear,
                        sex = state.profile?.sex,
                        onProfileChange = viewModel::updateProfile,
                        goal = state.profile?.goal ?: Goal.HYPERTROPHY,
                        targetBodyFatPercent = state.profile?.targetBodyFatPercent,
                        targetWeightKg = state.profile?.targetWeightKg,
                        targetEpochDay = state.profile?.targetEpochDay,
                        onGoalChange = viewModel::setGoal,
                        currentBodyFatPercent = state.bodyFatTrend.lastOrNull()?.level,
                        onOpenAlarm = { go(ROUTE_ALARM) },
                        onLabelPhotos = { go(LABEL_ROUTE) },
                        pro = entitlement,
                        onOpenPro = openPro,
                        onOpenAchievements = { go(ROUTE_ACHIEVEMENTS) },
                        onOpenCompare = { go(ROUTE_COMPARE) },
                        onOpenShare = { go(ROUTE_SHARE) },
                        onOpenStory = { go(ROUTE_YOUR_STORY) },
                        onOpenVideos = { go(ROUTE_VIDEO_RECORDS) },
                        onOpenProgress = { goToTab(Destination.COMPOSITION) },
                        stats = buildList {
                            state.summary?.let { add("${it.sessionsDone}" to "sessions this week") }
                            add("${state.measurements.size}" to "check-ins")
                            val trend = state.bodyFatTrend
                            if (trend.size >= 2 && !teenProfile) {
                                add("%+.1f%%".format(trend.last().level - trend.first().level).replace("-", "−") to "body fat since start")
                            }
                        },
                    )
                }

                composable(ROUTE_TIP) {
                    com.squeeze.app.ui.tips.TipScreen(
                        onBack = { if (!navController.popBackStack()) navController.navigate(Destination.COMPOSITION.route) },
                        onOpen = { target ->
                            routeFor(target)?.let { route -> runCatching { navController.navigate(route) { launchSingleTop = true } } }
                        },
                    )
                }
                composable(ROUTE_STORY) {
                    val fat = state.bodyFatTrend
                    val lean = state.leanMassTrend
                    // The previous Monday to Sunday (this week's on a Sunday): on a Monday the
                    // story is about the week just finished.
                    val storyWeek = com.squeeze.app.ui.story.storyWeek(LocalDate.now())
                    com.squeeze.app.ui.story.WeeklyStoryScreen(
                        story = com.squeeze.app.ui.story.WeekStory(
                            bodyFatChange = com.squeeze.app.ui.story.weekChange(fat, storyWeek),
                            leanChange = com.squeeze.app.ui.story.weekChange(lean, storyWeek),
                            // Counted by the story itself over its own week.
                            sessionsDone = null,
                            sessionsPlanned = state.summary?.sessionsPlanned,
                            checkIns = state.measurements.size,
                            week = storyWeek,
                            targetBodyFat = state.profile?.targetBodyFatPercent?.takeIf { !teenProfile },
                            currentBodyFat = fat.lastOrNull()?.level,
                        ),
                        onClose = { navController.popBackStack() },
                        onShare = { go(ROUTE_SHARE) },
                    )
                }

                // Free, like the weekly story, awards and compare: it retells the user's own record.
                composable(ROUTE_YOUR_STORY) {
                    com.squeeze.app.ui.story.YourStoryScreen(
                        bodyFat = state.bodyFatTrend,
                        weight = state.weightTrend,
                        lean = state.leanMassTrend,
                        targetBodyFat = state.profile?.targetBodyFatPercent?.takeIf { !teenProfile },
                        targetEpochDay = state.profile?.targetEpochDay?.takeIf { !teenProfile },
                        onClose = { navController.popBackStack() },
                        onScan = { go(ROUTE_SCAN) },
                    )
                }

                composable(ROUTE_ALARM) {
                    com.squeeze.app.ui.alarm.AlarmScreen()
                }

                composable(ROUTE_SCAN) {
                    ScanScreen(
                        onFinished = celebrate,
                        onClose = { navController.popBackStack() },
                        onTurnScan = { kg ->
                            com.squeeze.app.ui.turn.TurnScanHandoff.weightKg = kg
                            com.squeeze.app.data.settings.WeightMemory.remember(appContext, kg)
                            navController.navigate(ROUTE_TURN_SCAN) { popUpTo(ROUTE_SCAN) { inclusive = true } }
                        },
                        onVideoCheck = { kg ->
                            com.squeeze.app.ui.turn.TurnScanHandoff.weightKg = kg
                            com.squeeze.app.data.settings.WeightMemory.remember(appContext, kg)
                            navController.navigate(ROUTE_VIDEO_CHECK) { popUpTo(ROUTE_SCAN) { inclusive = true } }
                        },
                        onManual = { kg ->
                            com.squeeze.app.ui.turn.TurnScanHandoff.weightKg = kg
                            com.squeeze.app.data.settings.WeightMemory.remember(appContext, kg)
                            navController.navigate(ROUTE_ADD_MEASUREMENT) { popUpTo(ROUTE_SCAN) { inclusive = true } }
                        },
                    )
                }

                composable(ROUTE_VIDEO_CHECK) {
                    if (!isPro) {
                        locked(com.squeeze.core.pro.ProFeature.VIDEO)
                        return@composable
                    }
                    com.squeeze.app.ui.videocheck.VideoCheckScreen(
                        onSaved = {
                            navController.navigate(ROUTE_VIDEO_RECORDS) { popUpTo(ROUTE_VIDEO_CHECK) { inclusive = true } }
                        },
                        onClose = { navController.popBackStack() },
                        onRecords = { go(ROUTE_VIDEO_RECORDS) },
                        weightKg = com.squeeze.app.ui.turn.TurnScanHandoff.weightKg,
                    )
                }

                composable(ROUTE_VIDEO_RECORDS) {
                    com.squeeze.app.ui.videocheck.VideoRecordsScreen(
                        onClose = { navController.popBackStack() },
                        onNew = { go(ROUTE_VIDEO_CHECK) },
                    )
                }

                composable(ROUTE_TURN_SCAN) {
                    com.squeeze.app.ui.turn.TurnScanScreen(
                        onFinished = celebrate,
                        onClose = { navController.popBackStack() },
                        weightKg = com.squeeze.app.ui.turn.TurnScanHandoff.weightKg,
                    )
                }

                composable(ROUTE_ADD_MEASUREMENT) {
                    AddMeasurementScreen(onSaved = celebrate)
                }

                composable(ROUTE_CELEBRATION) {
                    val measurements = state.measurements
                    // The week as it is after this entry.
                    LaunchedEffect(measurements.size) { viewModel.loadProPreview() }

                    CelebrationScreen(
                        words = com.squeeze.core.brain.SavedFacts(
                            now = state.bodyFatTrend.lastOrNull()?.level,
                            first = state.bodyFatTrend.firstOrNull()?.level,
                            entries = measurements.size,
                            today = LocalDate.now().toEpochDay(),
                            firstDay = measurements.minOfOrNull { it.epochDay } ?: LocalDate.now().toEpochDay(),
                            target = state.profile?.targetBodyFatPercent?.takeIf { !teenProfile },
                            deadline = state.profile?.targetEpochDay?.takeIf { !teenProfile },
                            teen = teenProfile,
                            pro = isPro,
                        ),
                        preview = proPreview,
                        onTrain = {
                            navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
                            goToTab(Destination.TRAINING)
                        },
                        bodyFatPercent = state.bodyFatTrend.lastOrNull()?.level?.takeIf { !teenProfile },
                        entries = measurements.size,
                        daysTracked = if (measurements.isEmpty()) {
                            0L
                        } else {
                            val first = measurements.minOf { it.epochDay }
                            val last = maxOf(measurements.maxOf { it.epochDay },
                                LocalDate.now().toEpochDay())
                            last - first + 1
                        },
                        nextStep = nextStep,
                        onOpenPro = if (isPro) null else {
                            {
                                navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
                                openPro()
                            }
                        },
                        onNextStep = {
                            nextStep?.let { step ->
                                navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
                                goToStep(step.id)
                            }
                        },
                        onViewProgress = {
                            navController.popBackStack(
                                route = Destination.COMPOSITION.route,
                                inclusive = false,
                            )
                        },
                    )
                }
            }
        }
    }

    // Above the main bar where it shows, above the log's Finish bar too, at the bottom edge elsewhere.
    com.squeeze.app.ui.components.NoticeHost(
        notice,
        Modifier.align(Alignment.BottomCenter).padding(
            bottom = when {
                typing -> 0.dp
                currentRoute == ROUTE_LOG -> 174.dp
                showBar -> 90.dp
                else -> 0.dp
            },
        ),
    )
    linkedGuide?.let { name ->
        if (isPro) com.squeeze.app.ui.training.ExerciseGuide(name) { linkedGuide = null } else LaunchedEffect(name) { linkedGuide = null }
    }
    if (proWelcome) {
        // Straight to what they came for, when a locked screen brought them here.
        val welcomeTo = remember { com.squeeze.app.data.FeatureStore.wanted(appContext) ?: com.squeeze.core.pro.ProFeature.FORM }
        com.squeeze.app.ui.pro.ProWelcomeScreen(
            onStart = {
                proWelcome = false
                openRoute(welcomeTo.route)
            },
            startLabel = welcomeTo.start,
            onDone = { proWelcome = false },
        )
    }
    com.squeeze.app.ui.motion.ScreenFxHost(screenFx)
    }
    }
}

private val TAB_ROUTES = setOf(
    Destination.COMPOSITION.route, Destination.INSIGHTS.route, Destination.TRAINING.route,
    Destination.NUTRITION.route, Destination.SETTINGS.route,
)

/** From one tab straight to another. */
private fun androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.betweenTabs(): Boolean =
    initialState.destination.route in TAB_ROUTES && targetState.destination.route in TAB_ROUTES && initialState.id != targetState.id

/**
 * A tab's destination. Coming from another tab it opens out of the steel plate as a growing
 * circle (see [com.squeeze.app.ui.motion.TabReveal]); from anywhere else it keeps the short fade.
 */
private fun androidx.navigation.NavGraphBuilder.tab(route: String, content: @Composable () -> Unit) =
    composable(route) { TabReveal(on = TabOpening.on, content = content) }

/** Whether the screen now arriving is a tab opened from another tab. */
private object TabOpening {
    var on = false
}

/** Each tab's line icon in the bar. */
private fun Destination.lineIcon(): androidx.compose.ui.graphics.vector.ImageVector = when (this) {
    Destination.COMPOSITION -> com.squeeze.app.ui.components.LineIcons.Person
    Destination.TRAINING -> com.squeeze.app.ui.components.LineIcons.Train
    Destination.NUTRITION -> com.squeeze.app.ui.components.LineIcons.Fuel
    Destination.INSIGHTS -> com.squeeze.app.ui.components.LineIcons.Insights
    else -> com.squeeze.app.ui.components.LineIcons.You
}


/**
 * The header on screens inside a tab: the app's back arrow, the title in the display face, and a
 * hairline under it, so moving between these and the editorial screens keeps one look.
 */
@Composable
private fun EditorialTopBar(title: String, onBack: (() -> Unit)?, onYou: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    com.squeeze.app.ui.components.BackArrow(
                        tint = com.squeeze.app.ui.components.Ink.text,
                        modifier = Modifier.semantics { contentDescription = com.squeeze.app.i18n.tr("Go back") },
                    )
                }
            } else {
                Spacer(Modifier.width(12.dp))
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = com.squeeze.app.ui.components.Ink.text,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp, end = 16.dp),
            )
            onYou?.let { com.squeeze.app.ui.components.YouButton(it, Modifier.padding(end = 8.dp)) }
        }
        com.squeeze.app.ui.components.Hairline()
    }
}
