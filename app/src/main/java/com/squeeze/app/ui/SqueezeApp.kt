package com.squeeze.app.ui

import com.squeeze.app.ui.components.OrbitOverlay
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
import com.squeeze.app.ui.onboarding.OnboardingScreen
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

private enum class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    /** False for a screen reached from Today rather than from the bar. */
    val inBar: Boolean = true,
) {
    // The body screen is home: progress first, opened from the first tab of the Orbit.
    COMPOSITION("composition", "Body", Icons.AutoMirrored.Filled.ShowChart),
    TODAY("today", "Today", Icons.Default.Home, inBar = false),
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
            onComplete = { heightCm, birthYear, sex, goal, days, time ->
                viewModel.updateProfile(
                    heightCm = heightCm,
                    birthYear = birthYear,
                    sex = sex,
                    goal = goal,
                    trainingDaysPerWeek = days,
                    trainingTime = time?.name,
                )
            },
            themeMode = viewModel.themeMode.collectAsStateWithLifecycle().value,
            onThemeChange = viewModel::setThemeMode,
        )
        return
    }

    // The goal date, for the countdown notification. A date only.
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    androidx.compose.runtime.LaunchedEffect(state.profile?.targetEpochDay) {
        com.squeeze.app.notify.Reminders.noteGoalDay(appContext, state.profile?.targetEpochDay)
    }

    val navController = rememberNavController()
    val entitlement by viewModel.entitlement.collectAsStateWithLifecycle()
    val paywallSeen by viewModel.paywallSeen.collectAsStateWithLifecycle()
    val isPro = entitlement.pro
    val openPro: () -> Unit = { navController.navigate(ROUTE_PRO) }
    val backStackEntry by navController.currentBackStackEntryAsState()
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
    val selectTab: (Destination) -> Unit = { destination ->
        orbitOpen = false
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openScan: () -> Unit = {
        orbitOpen = false
        navController.navigate(ROUTE_SCAN)
    }
    val shownTab = activeTab ?: Destination.COMPOSITION

    // Back on Today leaves the app, so the first press only warns; a second within two
    // seconds leaves. Back on any other tab goes to Today first, as navigation already does.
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
    androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.components.LocalFemaleCoach provides (state.profile?.sex == com.squeeze.core.model.Sex.FEMALE)) {
    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            // The physique check is a camera, edge to edge, with its own close button.
            if (currentRoute == ROUTE_SCAN || currentRoute == Destination.TODAY.route || currentRoute == Destination.COMPOSITION.route || currentRoute == ROUTE_STORY || currentRoute == ROUTE_TIP || currentRoute == ROUTE_CELEBRATION || currentRoute == ROUTE_PLAN_OFFER || currentRoute == ROUTE_PRO || currentRoute == ROUTE_PHYSIQUE || currentRoute == ROUTE_TURN_SCAN || currentRoute == ROUTE_VIDEO_CHECK || currentRoute == ROUTE_VIDEO_RECORDS) return@Scaffold

            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    when {
                        currentRoute == ROUTE_ADD_MEASUREMENT -> Text("New measurement")
                        currentRoute == ROUTE_LOG -> Text("Log workout")
                        currentRoute == ROUTE_MACHINE -> Text("Scan a machine")
                        currentRoute == ROUTE_PROGRESS -> Text("Your progress")
                        currentRoute == ROUTE_PRO -> Text("Squeeze Pro")
                        currentRoute == ROUTE_FORM -> Text("Form coach")
                        currentRoute == ROUTE_MORNING -> Text("Morning activation")
                        currentRoute == ROUTE_ALARM -> Text("Coach alarm")
                        currentRoute == ROUTE_STOPWATCH -> Text("Stopwatch")
                        currentRoute == ROUTE_SHARE -> Text("Share progress")
                        currentRoute == ROUTE_COMPARE -> Text("Compare photos")
                        currentRoute == ROUTE_ACHIEVEMENTS -> Text("Awards")
                        currentRoute == LABEL_ROUTE -> Text("Label photos")
                        currentRoute == Destination.COMPOSITION.route -> Text("Your body")
                        // The wordmark is the title on the home tab; a text label there
                        // would waste the one place the brand is always visible.
                        activeTab == Destination.TODAY ->
                            SqueezeWordmark(markSize = 34.dp, fontSize = 18.sp)

                        activeTab == Destination.INSIGHTS -> Text("Insights")

                        activeTab == Destination.TRAINING -> Text("Training")
                        activeTab == Destination.NUTRITION -> Text("Nutrition")
                        else -> Text("You")
                    }
                },
                navigationIcon = {
                    if (isFullScreenTask) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = com.squeeze.app.i18n.tr("Back"),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (isFullScreenTask) return@Scaffold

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
                StepId.AI_SCAN, StepId.WEEKLY_CHECK_IN -> navController.navigate(ROUTE_SCAN)
                StepId.CHOOSE_SPORTS -> goToTab(Destination.TRAINING)
                StepId.PICK_FOODS -> goToTab(Destination.NUTRITION)
                StepId.TODAYS_SESSION -> viewModel.startTodaysSession { navController.navigate(ROUTE_LOG) }
            }
        }
        val nextStep = state.summary?.journey?.next

        // Anything that changes the plan re-reads the journey, so the next step is always
        // the true one.
        LaunchedEffect(currentRoute) { viewModel.refresh() }

        // Once, right after onboarding: the plan built from their answers and the free week,
        // with the free scan one tap away.
        LaunchedEffect(isPro, paywallSeen) {
            if (!isPro && !paywallSeen) {
                viewModel.markPaywallSeen()
                navController.navigate(ROUTE_PLAN_OFFER)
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
                enterTransition = {
                    fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 18 } +
                        androidx.compose.animation.scaleIn(tween(300), initialScale = 0.98f)
                },
                exitTransition = { fadeOut(tween(120)) },
                popEnterTransition = { fadeIn(tween(220)) },
                popExitTransition = { fadeOut(tween(120)) },
            ) {
                composable(Destination.TODAY.route) {
                    com.squeeze.app.ui.today.TodayScreen(
                        summary = state.summary?.let { if (isPro) it else it.copy(tips = emptyList()) },
                        bodyFatTrend = state.bodyFatTrend,
                        lastPhotoEpochDay = state.measurements.filter { it.source.startsWith("PHOTO") }.maxOfOrNull { it.epochDay },
                        pro = isPro,
                        actions = com.squeeze.app.ui.today.TodayActions(
                            onStep = { goToStep(it.id) },
                            onTrain = { goToTab(Destination.TRAINING) },
                            onFuel = { goToTab(Destination.NUTRITION) },
                            onPhoto = { navController.navigate(ROUTE_SCAN) },
                            onFormCoach = { navController.navigate(ROUTE_FORM) },
                            onPhysique = { navController.navigate(ROUTE_PHYSIQUE) },
                            onMorning = { navController.navigate(ROUTE_MORNING) },
                            onMachine = { navController.navigate(ROUTE_MACHINE) },
                            onCompare = { navController.navigate(ROUTE_COMPARE) },
                            onAwards = { navController.navigate(ROUTE_ACHIEVEMENTS) },
                            onProgress = { navController.navigate(Destination.COMPOSITION.route) },
                        ),
                    )
                }

                composable(Destination.COMPOSITION.route) {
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
                        onEditGoal = { navController.navigate(Destination.SETTINGS.route) },
                        onStartScan = { navController.navigate(ROUTE_SCAN) },
                        onAddMeasurement = { navController.navigate(ROUTE_ADD_MEASUREMENT) },
                        onDelete = viewModel::deleteMeasurement,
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
                            onMorning = { navController.navigate(ROUTE_MORNING) },
                            onTrain = { goToTab(Destination.TRAINING) },
                            onFuel = { goToTab(Destination.NUTRITION) },
                            onScan = { navController.navigate(ROUTE_SCAN) },
                            onStory = { navController.navigate(ROUTE_STORY) },
                            onPro = openPro,
                            onVideoCheck = { navController.navigate(ROUTE_VIDEO_CHECK) },
                            onFormCoach = { navController.navigate(ROUTE_FORM) },
                            onCompare = { navController.navigate(ROUTE_COMPARE) },
                            onAwards = { navController.navigate(ROUTE_ACHIEVEMENTS) },
                        ),
                        lapsedPro = com.squeeze.app.ui.composition.rememberWasPro(
                            androidx.compose.ui.platform.LocalContext.current,
                            entitlement.pro,
                            entitlement.debugUnlocked,
                        ),
                    )
                }

                composable(Destination.INSIGHTS.route) {
                    com.squeeze.app.ui.insights.InsightsScreen(
                        bodyFat = state.bodyFatTrend,
                        lean = state.leanMassTrend,
                        targetBodyFat = state.profile?.targetBodyFatPercent,
                        pro = isPro,
                        onOpenPro = openPro,
                        onOpenBody = { goToTab(Destination.COMPOSITION) },
                        onOpenTraining = { goToTab(Destination.TRAINING) },
                        onScan = { navController.navigate(ROUTE_SCAN) },
                        onSetGoal = { goToTab(Destination.SETTINGS) },
                        onOpenFuel = { goToTab(Destination.NUTRITION) },
                    )
                }

                composable(Destination.TRAINING.route) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Your training week",
                            "A week built across your sports for your goal and weak points, with set by set coaching.",
                            openPro,
                        )
                        return@composable
                    }
                    TrainingScreen(
                        nextStep = nextStep?.takeIf { it.id != StepId.CHOOSE_SPORTS },
                        onNextStep = { nextStep?.let { goToStep(it.id) } },
                        onPlanChanged = viewModel::refresh,
                        onOpenNutrition = { goToTab(Destination.NUTRITION) },
                        onLog = { navController.navigate(ROUTE_LOG) },
                        onScanMachine = { navController.navigate(ROUTE_MACHINE) },
                        onProgress = { navController.navigate(ROUTE_PROGRESS) },
                        onFormCoach = { navController.navigate(ROUTE_FORM) },
                        onPhysiqueCheck = { navController.navigate(ROUTE_PHYSIQUE) },
                        onMorningRoutine = { navController.navigate(ROUTE_MORNING) },
                        onStopwatch = { navController.navigate(ROUTE_STOPWATCH) },
                    )
                }

                composable(ROUTE_LOG) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked("Workout logging", "Log every set and get progressive overload advice for the next one.", openPro)
                        return@composable
                    }
                    WorkoutLogScreen(
                        onScanMachine = { navController.navigate(ROUTE_MACHINE) },
                        // Back to the dashboard, where the next step is waiting.
                        onDone = {
                            viewModel.refresh()
                            navController.popBackStack(Destination.COMPOSITION.route, inclusive = false)
                        },
                        onProgress = { navController.navigate(ROUTE_PROGRESS) },
                    )
                }

                composable(ROUTE_FORM) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Live form coach",
                            "The camera counts your reps and a voice coaches your form, rep by rep.",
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

                composable(ROUTE_STOPWATCH) {
                    com.squeeze.app.ui.stopwatch.StopwatchScreen()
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
                    com.squeeze.app.ui.compare.CompareScreen(onScan = { navController.navigate(ROUTE_SCAN) })
                }

                composable(ROUTE_ACHIEVEMENTS) {
                    com.squeeze.app.ui.achievements.AchievementsScreen()
                }

                composable(ROUTE_PROGRESS) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked("Your progress", "Progressive overload on every lift and a summary of every workout.", openPro)
                        return@composable
                    }
                    com.squeeze.app.ui.progress.ProgressScreen(onLog = { navController.navigate(ROUTE_LOG) })
                }

                composable(ROUTE_MACHINE) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked("Machine scan", "Photograph any gym machine to see how to use it and what to do on it.", openPro)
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

                composable(Destination.NUTRITION.route) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Your nutrition plan",
                            "Calories, macros and 11 micronutrients from your body and goal, with meals built from foods you like.",
                            openPro,
                        )
                        return@composable
                    }
                    NutritionScreen(
                        nextStep = nextStep?.takeIf { it.id != StepId.PICK_FOODS },
                        onNextStep = { nextStep?.let { goToStep(it.id) } },
                        onPlanChanged = viewModel::refresh,
                        onScan = { navController.navigate(ROUTE_SCAN) },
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
                    )
                }

                composable(ROUTE_PRO) {
                    val target = state.profile?.targetBodyFatPercent
                    val by = state.profile?.targetEpochDay
                    com.squeeze.app.ui.pro.PaywallScreen(
                        onOpen = { route -> navController.navigate(route) },
                        onClose = { navController.popBackStack() },
                        goalLine = if (target != null && by != null) {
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

                composable(Destination.SETTINGS.route) {
                    val blockScreenshots by viewModel.blockScreenshots
                        .collectAsStateWithLifecycle()
                    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
                    val soundEnabled by viewModel.soundEnabled
                        .collectAsStateWithLifecycle()
                    val ambientEnabled by viewModel.ambientEnabled
                        .collectAsStateWithLifecycle()

                    SettingsScreen(
                        blockScreenshots = blockScreenshots,
                        onBlockScreenshotsChange = viewModel::setBlockScreenshots,
                        themeMode = themeMode,
                        onThemeModeChange = viewModel::setThemeMode,
                        soundEnabled = soundEnabled,
                        onSoundEnabledChange = viewModel::setSoundEnabled,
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
                        onOpenAlarm = { navController.navigate(ROUTE_ALARM) },
                        onLabelPhotos = { navController.navigate(LABEL_ROUTE) },
                        pro = entitlement,
                        onOpenPro = openPro,
                        onOpenAchievements = { navController.navigate(ROUTE_ACHIEVEMENTS) },
                        onOpenCompare = { navController.navigate(ROUTE_COMPARE) },
                        onOpenShare = { navController.navigate(ROUTE_SHARE) },
                        onOpenVideos = { navController.navigate(ROUTE_VIDEO_RECORDS) },
                        onOpenProgress = { navController.navigate(Destination.COMPOSITION.route) },
                        stats = buildList {
                            state.summary?.let { add("${it.sessionsDone}" to "sessions this week") }
                            add("${state.measurements.size}" to "check-ins")
                            val trend = state.bodyFatTrend
                            if (trend.size >= 2) {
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
                            targetBodyFat = state.profile?.targetBodyFatPercent,
                            currentBodyFat = fat.lastOrNull()?.level,
                        ),
                        onClose = { navController.popBackStack() },
                        onShare = { navController.navigate(ROUTE_SHARE) },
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
                            navController.navigate(ROUTE_TURN_SCAN) { popUpTo(ROUTE_SCAN) { inclusive = true } }
                        },
                        onVideoCheck = { kg ->
                            com.squeeze.app.ui.turn.TurnScanHandoff.weightKg = kg
                            navController.navigate(ROUTE_VIDEO_CHECK) { popUpTo(ROUTE_SCAN) { inclusive = true } }
                        },
                    )
                }

                composable(ROUTE_VIDEO_CHECK) {
                    if (!isPro) {
                        com.squeeze.app.ui.pro.ProLocked(
                            "Video check",
                            "The coach leads six poses while your phone records, then one report with your video and photos.",
                            openPro,
                        )
                        return@composable
                    }
                    com.squeeze.app.ui.videocheck.VideoCheckScreen(
                        onSaved = {
                            navController.navigate(ROUTE_VIDEO_RECORDS) { popUpTo(ROUTE_VIDEO_CHECK) { inclusive = true } }
                        },
                        onClose = { navController.popBackStack() },
                        onRecords = { navController.navigate(ROUTE_VIDEO_RECORDS) },
                        weightKg = com.squeeze.app.ui.turn.TurnScanHandoff.weightKg,
                    )
                }

                composable(ROUTE_VIDEO_RECORDS) {
                    com.squeeze.app.ui.videocheck.VideoRecordsScreen(
                        onClose = { navController.popBackStack() },
                        onNew = { navController.navigate(ROUTE_VIDEO_CHECK) },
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
                        targetBodyFat = state.profile?.targetBodyFatPercent,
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

    if (!isFullScreenTask) {
        // Tap the orb: the tabs fan out. Tap it again: the scan.
        val fan = listOf(Destination.COMPOSITION, Destination.TRAINING, null, Destination.NUTRITION, Destination.INSIGHTS, Destination.SETTINGS).filterNotNull()
        run {
            OrbitOverlay(
                open = orbitOpen,
                items = fan.map { d ->
                    com.squeeze.app.ui.components.OrbitItem(com.squeeze.app.i18n.tr(d.label), d.lineIcon(), selected = d == shownTab, scan = false, onClick = { selectTab(d) })
                },
                currentIcon = shownTab.lineIcon(),
                onToggle = {
                    if (orbitOpen) {
                        orbitOpen = false
                        openScan()
                    } else {
                        orbitOpen = true
                    }
                },
                onDismiss = { orbitOpen = false },
            )
        }
    }
    }
    }
}

/** Each tab's line icon in the Orbit. */
private fun Destination.lineIcon(): androidx.compose.ui.graphics.vector.ImageVector = when (this) {
    Destination.TODAY -> com.squeeze.app.ui.components.LineIcons.Today
    Destination.COMPOSITION -> com.squeeze.app.ui.components.LineIcons.Today
    Destination.TRAINING -> com.squeeze.app.ui.components.LineIcons.Train
    Destination.NUTRITION -> com.squeeze.app.ui.components.LineIcons.Fuel
    Destination.INSIGHTS -> com.squeeze.app.ui.components.LineIcons.Insights
    else -> com.squeeze.app.ui.components.LineIcons.You
}

/**
 * Bottom navigation: an icon over a label, the active item on a tinted pill.
 *
 * The brand sheet draws this as three bare words, because in a static mockup a word is
 * enough to say which screen is which. On a real device it is not: bare text at the bottom
 * edge gives no tap target to aim at, no indication of where the touchable area ends, and
 * nothing to recognise at a glance once the app is familiar. The icon carries recognition,
 * the pill carries the tap target and the selected state, and the label stays because three
 * abstract glyphs would be a guessing game.
 *
 * Everything else follows the sheet — blue for active, the same muted grey for the rest, and
 * the hairline rule above.
 */
@Composable
private fun BrandNavBar(active: Destination?, onScan: () -> Unit, onSelect: (Destination) -> Unit) {
    val dark = LocalIsDarkTheme.current

    // A floating bar: inset from the edges, rounded, on the card surface — the content
    // scrolls under the gap around it rather than stopping at a hairline.
    val barShape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(14.dp, barShape, ambientColor = Brand.Navy.copy(alpha = 0.18f), spotColor = Brand.Navy.copy(alpha = 0.18f))
                .clip(barShape)
                .background(if (dark) Brand.DarkCard else Brand.Card)
                .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, barShape)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Scan sits in the middle, filled: the one action the whole app starts from.
            val tabs = Destination.entries.filter { it.inBar }
            tabs.forEachIndexed { index, destination ->
                if (index == tabs.size / 2) ScanButton(onScan)
                val selected = destination == active

                val tint by androidx.compose.animation.animateColorAsState(
                    when {
                        selected -> MaterialTheme.colorScheme.primary
                        dark -> Brand.DarkMuted
                        else -> Brand.NavIdle
                    },
                    label = "tint",
                )
                val pill by androidx.compose.animation.animateColorAsState(
                    if (selected) {
                        if (dark) Brand.DarkIce else Brand.Ice
                    } else {
                        Color.Transparent
                    },
                    label = "pill",
                )
                // The chosen tab's icon springs up a touch, so the change of tab is felt.
                val lift by androidx.compose.animation.core.animateFloatAsState(
                    if (selected) 1.15f else 1f,
                    androidx.compose.animation.core.spring(dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy),
                    label = "lift",
                )

                // Ripple is suppressed and replaced by the pill, which is a clearer
                // indication of state than a fading circle and, unlike a ripple, persists.
                val interaction = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .pressScale(interaction)
                        .clip(RoundedCornerShape(16.dp))
                        .background(pill)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelect(destination) },
                        )
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = destination.icon,
                        // The label directly beneath already names the destination, so
                        // repeating it here would make a screen reader say it twice.
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp).graphicsLayer { scaleX = lift; scaleY = lift },
                    )
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = tint,
                    )
                }
            }
        }
    }
}

/** The Scan button in the centre of the tab bar: filled and blue, so it reads as the main action. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.ScanButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(52.dp)
                .pressScale(interaction)
                .shadow(14.dp, RoundedCornerShape(20.dp), ambientColor = Brand.Blue, spotColor = Brand.Blue)
                .clip(RoundedCornerShape(20.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Brand.IconBlueLight, Brand.IconBlueDeep)))
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = "Scan", onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                androidx.compose.material.icons.Icons.Default.CenterFocusStrong,
                contentDescription = com.squeeze.app.i18n.tr("Scan"),
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
