package com.squeeze.app.ui

import com.squeeze.app.ui.components.OrbitOverlay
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
private const val ROUTE_ALARM = "coach_alarm"
private const val ROUTE_STOPWATCH = "stopwatch"
private const val ROUTE_STORY = "weekly_story"
private const val ROUTE_TIP = "daily_tip"
private const val ROUTE_ASK = "ask_coach"
private const val ROUTE_ROAD = "goal_road"
private const val ROUTE_YOUR_STORY = "your_story"

private enum class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    /** False for a screen that is not one of the Orbit's tabs. */
    val inBar: Boolean = true,
) {
    // The body screen is home: progress first, opened from the first tab of the Orbit.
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

/** Screens behind Pro: opening one for the first time shows the plan offer once. */
private val PRO_ROUTES = setOf(
    "training", "nutrition", ROUTE_LOG, ROUTE_FORM, ROUTE_PHYSIQUE, ROUTE_MORNING,
    ROUTE_PROGRESS, ROUTE_MACHINE, ROUTE_VIDEO_CHECK, ROUTE_ASK,
)

/** Taps closer together than this open one screen, not two. */
private const val NAV_DEBOUNCE_MS = 600L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SqueezeApp(
    openRequest: String? = null,
    onOpened: () -> Unit = {},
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

    // The three fields the equations and the scale recovery need. Without them the app can
    // produce no number at all, so they are collected before the app rather than left in a
    // settings screen a user might never open — a scan that fails for a missing height
    // fails after they have undressed and framed a photograph.
    if (state.profile == null) {
        com.squeeze.app.ui.onboarding.NewOnboardingScreen(
            onComplete = { heightCm, birthYear, sex, goal, days, time, target, sports ->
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
                )
            },
            themeMode = viewModel.themeMode.collectAsStateWithLifecycle().value,
            onThemeChange = viewModel::setThemeMode,
        )
        return
    }

    // Ages 13 to 17: no body fat or weight targets, and no dates to reach them by, anywhere.
    val teenProfile = com.squeeze.app.ui.settings.TeenUi.isTeen(state.profile?.birthYear)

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
            "alarm" -> ROUTE_ALARM
            "story" -> ROUTE_STORY
            "pro" -> ROUTE_PRO
            "scan" -> ROUTE_SCAN
            "stopwatch" -> ROUTE_STOPWATCH
            "ask" -> ROUTE_ASK
            "road" -> ROUTE_ROAD
            "log" -> ROUTE_LOG
            "train" -> Destination.TRAINING.route
            "fuel" -> Destination.NUTRITION.route
            "insights" -> Destination.INSIGHTS.route
            else -> null
        }
    androidx.compose.runtime.LaunchedEffect(openRequest) {
        val route = routeFor(openRequest) ?: return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { backStackEntry }.first { it != null }
        runCatching { navController.navigate(route) { launchSingleTop = true } }
        onOpened()
    }

    val activeTab = Destination.entries.firstOrNull { destination ->
        backStackEntry?.destination?.hierarchy?.any { it.route == destination.route } == true
    }
    // Anything that is not one of the Orbit's tabs is a screen inside one: it gets a back
    // arrow and the whole height, and the Orbit steps aside.
    val tabRoutes = Destination.entries.filter { it.inBar }.map { it.route }.toSet()
    val isFullScreenTask = currentRoute != null && currentRoute !in tabRoutes

    // The Orbit: tabs fan out of one orb; see OrbitNav.
    var orbitOpen by remember { mutableStateOf(false) }
    val navContext = androidx.compose.ui.platform.LocalContext.current
    val navSound: (com.squeeze.app.audio.GymSound) -> Unit = { com.squeeze.app.audio.GymSounds.play(navContext, it) }
    val selectTab: (Destination) -> Unit = { destination ->
        if (orbitOpen) navSound(com.squeeze.app.audio.GymSound.NAV_SELECT)
        orbitOpen = false
        lastNavAt = android.os.SystemClock.elapsedRealtime()
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openScan: () -> Unit = {
        orbitOpen = false
        go(ROUTE_SCAN)
    }
    val shownTab = activeTab ?: Destination.COMPOSITION

    // Back on Body, the home tab, leaves the app, so the first press only warns; a second within
    // two seconds leaves. Back on any other tab goes to Body first, as navigation already does.
    var lastBack by remember { mutableStateOf(0L) }
    val exitContext = androidx.compose.ui.platform.LocalContext.current
    androidx.activity.compose.BackHandler(enabled = currentRoute == Destination.COMPOSITION.route && !orbitOpen) {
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
    // While the keyboard is up the Orbit steps aside, so it does not ride up over the field.
    val imeInsets = WindowInsets.ime
    val imeDensity = androidx.compose.ui.platform.LocalDensity.current
    val typing by remember(imeInsets, imeDensity) {
        androidx.compose.runtime.derivedStateOf { imeInsets.getBottom(imeDensity) > 0 }
    }
    Scaffold(
        containerColor = if (livingAurora) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            // Screens with their own header (camera screens, the paywalls, the story) draw it.
            if (currentRoute == ROUTE_SCAN || currentRoute == Destination.COMPOSITION.route || currentRoute == ROUTE_STORY || currentRoute == ROUTE_YOUR_STORY || currentRoute == ROUTE_TIP || currentRoute == ROUTE_CELEBRATION || currentRoute == ROUTE_PLAN_OFFER || currentRoute == ROUTE_PRO || currentRoute == ROUTE_PHYSIQUE || currentRoute == ROUTE_TURN_SCAN || currentRoute == ROUTE_VIDEO_CHECK || currentRoute == ROUTE_VIDEO_RECORDS) return@Scaffold

            val title = when {
                currentRoute == ROUTE_ADD_MEASUREMENT -> "New measurement"
                currentRoute == ROUTE_LOG -> "Log workout"
                currentRoute == ROUTE_MACHINE -> "Scan a machine"
                currentRoute == ROUTE_PROGRESS -> "Your progress"
                currentRoute == ROUTE_FORM -> "Form coach"
                currentRoute == ROUTE_MORNING -> "Morning activation"
                currentRoute == ROUTE_ALARM -> "Coach alarm"
                currentRoute == ROUTE_ASK -> "Ask your coach"
                currentRoute == ROUTE_ROAD -> "Your road"
                currentRoute == ROUTE_STOPWATCH -> "Stopwatch"
                currentRoute == ROUTE_SHARE -> "Share progress"
                currentRoute == ROUTE_COMPARE -> "Compare photos"
                currentRoute == ROUTE_ACHIEVEMENTS -> "Awards"
                currentRoute == LABEL_ROUTE -> "Label photos"
                activeTab == Destination.INSIGHTS -> "Insights"
                activeTab == Destination.TRAINING -> "Training"
                activeTab == Destination.NUTRITION -> "Nutrition"
                else -> "You"
            }
            EditorialTopBar(
                title = title,
                onBack = if (isFullScreenTask) ({ navController.popBackStack(); Unit }) else null,
            )
        },
        bottomBar = {
            if (isFullScreenTask || typing) return@Scaffold

            com.squeeze.app.ui.components.OrbitDock(
                currentLabel = com.squeeze.app.i18n.tr(shownTab.label),
                currentIcon = shownTab.lineIcon(),
                scanLabel = com.squeeze.app.i18n.tr("Scan"),
                onScan = openScan,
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
                StepId.TODAYS_SESSION -> {
                    // The log opens after a database call; only if the user is still where they
                    // tapped, so leaving meanwhile does not drag them back.
                    val from = navController.currentBackStackEntry
                    viewModel.startTodaysSession {
                        if (navController.currentBackStackEntry == from) go(ROUTE_LOG)
                    }
                }
            }
        }
        // The short way back after days away. Without Pro the log is a lock, as from anywhere.
        val comeback: () -> Unit = {
            val from = navController.currentBackStackEntry
            viewModel.startComeback { ready ->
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
            if (isPro || paywallSeen) return@LaunchedEffect
            val afterFirstScan = hasScan && currentRoute == Destination.COMPOSITION.route
            val atProFeature = currentRoute != null && currentRoute in PRO_ROUTES
            if (afterFirstScan || atProFeature) {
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
                        onEditGoal = { go(Destination.SETTINGS.route) },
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
                    )
                }

                tab(Destination.TRAINING.route) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Your training week",
                            "A week built around your sports, your goal and your weak points. Every set coached.",
                            openPro,
                        )
                        return@tab
                    }
                    TrainingScreen(
                        nextStep = nextStep?.takeIf { it.id != StepId.CHOOSE_SPORTS },
                        onNextStep = { nextStep?.let { goToStep(it.id) } },
                        onPlanChanged = viewModel::refresh,
                        onOpenNutrition = { goToTab(Destination.NUTRITION) },
                        onLog = { go(ROUTE_LOG) },
                        onScanMachine = { go(ROUTE_MACHINE) },
                        onProgress = { go(ROUTE_PROGRESS) },
                        onFormCoach = { go(ROUTE_FORM) },
                        onPhysiqueCheck = { go(ROUTE_PHYSIQUE) },
                        onMorningRoutine = { go(ROUTE_MORNING) },
                        onStopwatch = { go(ROUTE_STOPWATCH) },
                        onOpenYou = { goToTab(Destination.SETTINGS) },
                    )
                }

                composable(ROUTE_LOG) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked("Workout logging", "Log every set. Get the next weight, ready.", openPro)
                        return@composable
                    }
                    WorkoutLogScreen(
                        onScanMachine = { go(ROUTE_MACHINE) },
                        // Back to the dashboard, where the next step is waiting.
                        onDone = {
                            viewModel.refresh()
                            navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
                        },
                        onProgress = { go(ROUTE_PROGRESS) },
                    )
                }

                composable(ROUTE_FORM) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Live form coach",
                            "Your camera counts every rep. Your coach fixes your form out loud.",
                            openPro,
                        )
                        return@composable
                    }
                    com.squeeze.app.ui.form.FormCoachScreen(onDone = { navController.popBackStack() })
                }

                composable(ROUTE_PHYSIQUE) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Physique check",
                            "A live read of every muscle as you pose: symmetry, posture and your frame, then four photos that take themselves.",
                            openPro,
                        )
                        return@composable
                    }
                    com.squeeze.app.ui.physique.PhysiqueCheckScreen(onDone = { navController.popBackStack() })
                }

                composable(ROUTE_ASK) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Ask your coach",
                            "Ask about your training, food, lifts or goal. The answer comes from your own log.",
                            openPro,
                        )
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
                    )
                }

                composable(ROUTE_ROAD) {
                    com.squeeze.app.ui.road.RoadScreen(
                        road = state.summary?.road,
                        whatIf = state.summary?.whatIf,
                        progress = state.goalProgress,
                        onEditGoal = { goToTab(Destination.SETTINGS) },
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

                composable(ROUTE_STOPWATCH) {
                    com.squeeze.app.ui.stopwatch.StopwatchScreen(
                        onLogWorkout = { minutes, title ->
                            viewModel.logTimed(minutes, title)
                            go(ROUTE_LOG)
                        },
                    )
                }

                composable(ROUTE_MORNING) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Morning activation",
                            "Five moves in five minutes, fully coached by voice.",
                            openPro,
                        )
                        return@composable
                    }
                    com.squeeze.app.ui.morning.MorningRoutineScreen(onDone = { navController.popBackStack() })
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
                        com.squeeze.app.ui.pro.ProLocked("Your progress", "The next weight for every lift, and a recap of every workout.", openPro)
                        return@composable
                    }
                    com.squeeze.app.ui.progress.ProgressScreen(onLog = { go(ROUTE_LOG) })
                }

                composable(ROUTE_MACHINE) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked("Machine scan", "Point at any gym machine. See how to use it and what to do on it.", openPro)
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
                        com.squeeze.app.ui.pro.ProLocked(
                            "Your nutrition plan",
                            "Calories, macros and 11 micronutrients from your body and goal, with meals built from foods you like.",
                            openPro,
                        )
                        return@tab
                    }
                    NutritionScreen(
                        nextStep = nextStep?.takeIf { it.id != StepId.PICK_FOODS },
                        onNextStep = { nextStep?.let { goToStep(it.id) } },
                        onPlanChanged = viewModel::refresh,
                        onScan = { go(ROUTE_SCAN) },
                        onOpenTraining = { goToTab(Destination.TRAINING) },
                        onEditGoal = { goToTab(Destination.SETTINGS) },
                    )
                }

                composable(LABEL_ROUTE) { LabelScreen() }

                composable(ROUTE_PLAN_OFFER) {
                    com.squeeze.app.ui.pro.PlanOfferScreen(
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
                    com.squeeze.app.ui.pro.PaywallScreen(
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
                        com.squeeze.app.ui.pro.ProLocked(
                            "Video check",
                            "The coach leads ten poses while your phone records, then one report with your video and photos.",
                            openPro,
                        )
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

                    CelebrationScreen(
                        targetBodyFat = state.profile?.targetBodyFatPercent?.takeIf { !teenProfile },
                        bodyFatPercent = state.bodyFatTrend.lastOrNull()?.level,
                        entries = measurements.size,
                        daysTracked = if (measurements.isEmpty()) {
                            0L
                        } else {
                            val first = measurements.minOf { it.epochDay }
                            val last = maxOf(measurements.maxOf { it.epochDay },
                                LocalDate.now().toEpochDay())
                            last - first + 1
                        },
                        trend = state.bodyFatTrend.map { it.level },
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

    if (!isFullScreenTask && !typing) {
        // Tap the orb: the tabs fan out. Tap it again: the scan.
        val fan = listOf(Destination.COMPOSITION, Destination.TRAINING, null, Destination.NUTRITION, Destination.INSIGHTS, Destination.SETTINGS).filterNotNull()
        run {
            OrbitOverlay(
                open = orbitOpen,
                items = fan.map { d ->
                    com.squeeze.app.ui.components.OrbitItem(com.squeeze.app.i18n.tr(d.label), d.lineIcon(), selected = d == shownTab, scan = false, onClick = { selectTab(d) })
                },
                currentIcon = shownTab.lineIcon(),
                currentLabel = com.squeeze.app.i18n.tr(shownTab.label),
                onToggle = {
                    if (orbitOpen) {
                        navSound(com.squeeze.app.audio.GymSound.NAV_SELECT)
                        orbitOpen = false
                        openScan()
                    } else {
                        navSound(com.squeeze.app.audio.GymSound.NAV_OPEN)
                        orbitOpen = true
                    }
                },
                onDismiss = {
                    if (orbitOpen) navSound(com.squeeze.app.audio.GymSound.NAV_CLOSE)
                    orbitOpen = false
                },
            )
        }
    }
    // Above the Orbit's dock on a tab, above the log's Finish bar, at the bottom edge elsewhere.
    com.squeeze.app.ui.components.NoticeHost(
        notice,
        Modifier.align(Alignment.BottomCenter).padding(
            bottom = when {
                typing -> 0.dp
                !isFullScreenTask -> 88.dp
                currentRoute == ROUTE_LOG -> 84.dp
                else -> 0.dp
            },
        ),
    )
    if (proWelcome) {
        com.squeeze.app.ui.pro.ProWelcomeScreen(
            onStart = {
                proWelcome = false
                go(ROUTE_FORM)
            },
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

/** Each tab's line icon in the Orbit. */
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
private fun EditorialTopBar(title: String, onBack: (() -> Unit)?) {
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
                        modifier = Modifier.semantics { contentDescription = com.squeeze.app.i18n.tr("Back") },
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
                modifier = Modifier.padding(start = 4.dp, end = 16.dp),
            )
        }
        com.squeeze.app.ui.components.Hairline()
    }
}
