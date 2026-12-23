package io.github.darkpandawarrior.threatwatch

import io.github.darkpandawarrior.threatwatch.core.designsystem.navigation.navigateOnce
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.navigationBarsPadding
import io.github.darkpandawarrior.threatwatch.ask.AskHost
import io.github.darkpandawarrior.threatwatch.ask.AskPlace
import io.github.darkpandawarrior.threatwatch.ask.AskViewModel
import io.github.darkpandawarrior.threatwatch.ask.valueFilters
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AskRegistry
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.LocalAskRegistry
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.darkpandawarrior.threatwatch.core.designsystem.DesignTokens
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.NavSection
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionsBar
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.SectionsRail
import io.github.darkpandawarrior.threatwatch.core.designsystem.onboarding.OnboardingDestination
import io.github.darkpandawarrior.threatwatch.core.designsystem.settings.StartScreen
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalFullSceneBusy
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.LocalSessionRefreshing
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShieldDeflect
import io.github.darkpandawarrior.threatwatch.core.designsystem.sketch.ShieldDrawOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.AdaptiveListDetail
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.EmptyState
import io.github.darkpandawarrior.threatwatch.core.designsystem.component.rememberIsExpandedWidth
import io.github.darkpandawarrior.threatwatch.feature.story.StoryDetailPane
import io.github.darkpandawarrior.threatwatch.core.data.push.ThreatWatchChannels
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.LocalReducedMotion
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.SharedScopes
import io.github.darkpandawarrior.threatwatch.core.designsystem.motion.motionSpatialSpring
import io.github.darkpandawarrior.threatwatch.core.designsystem.permission.NotificationPermissionBanner
import io.github.darkpandawarrior.threatwatch.feature.alerts.AlertsRoute
import io.github.darkpandawarrior.threatwatch.feature.alerts.alertsGraph
import io.github.darkpandawarrior.threatwatch.feature.debug.DebugDestination
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedDestination
import io.github.darkpandawarrior.threatwatch.feature.feed.FeedRoute
import io.github.darkpandawarrior.threatwatch.launch.LaunchTarget
import io.github.darkpandawarrior.threatwatch.feature.insights.RadarDestination
import io.github.darkpandawarrior.threatwatch.feature.insights.RadarRoute
import io.github.darkpandawarrior.threatwatch.feature.story.StoryDetailDestination
import io.github.darkpandawarrior.threatwatch.feature.story.StoryRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.SubscriptionsRoute
import io.github.darkpandawarrior.threatwatch.feature.subscriptions.subscriptionsGraph
import kotlin.reflect.KClass

internal data class TopLevel(
    val route: Any,
    val routeClass: KClass<*>,
    val labelRes: Int,
    val icon: ImageVector,
)

/** Bottom navigation. Debug is compiled into every build and listed where BuildConfig.DEBUG_MENU is on. */
private val topLevelDestinations: List<TopLevel> = sectionsFor(BuildConfig.DEBUG_MENU)

internal fun sectionsFor(debugMenu: Boolean): List<TopLevel> =
    buildList {
        add(TopLevel(FeedRoute, FeedRoute::class, R.string.nav_feed, Icons.Filled.Home))
        add(TopLevel(RadarRoute, RadarRoute::class, R.string.nav_radar, Icons.Filled.Place))
        add(TopLevel(SubscriptionsRoute, SubscriptionsRoute::class, R.string.nav_subscriptions, Icons.Filled.Notifications))
        if (debugMenu) add(TopLevel(DebugRoute, DebugRoute::class, R.string.nav_debug, Icons.Filled.Build))
    }

/**
 * The app shell: navigation along the bottom, or down the side of a phone held sideways, around a type-safe NavHost, all wrapped in one `SharedTransitionLayout`
 * so a story card's title and section chip fly into the detail screen. Destination transitions use the
 * expressive spatial spring (and are cut under reduced motion); predictive back is enabled in the manifest.
 * The shared-bounds wiring is adapted from the author's earlier code.
 */
@Composable
fun AppRoot(
    shell: ShellViewModel = hiltViewModel(),
    showSplash: Boolean = false,
    startScreen: StartScreen = StartScreen.Feed,
    onLockChange: (Boolean) -> Unit = {},
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val alertToOpen by shell.alertToOpen.collectAsStateWithLifecycle()
    // Started by a tapped alert: until the alert is up, nothing of the start screen is drawn or read out, and the
    // system splash stays.
    var openingAlert by remember { mutableStateOf(alertToOpen != null) }
    SideEffect { shell.openingAlert = openingAlert }
    LaunchedEffect(backStack) {
        val entry = backStack ?: return@LaunchedEffect
        if (openingAlert && entry.destination.hasRoute<AlertsRoute>()) {
            // Resumed means the screen it replaced has left.
            entry.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            openingAlert = false
        }
    }
    val showSections =
        !openingAlert && destination?.hierarchy?.any { d -> topLevelDestinations.any { d.hasRoute(it.routeClass) } } == true
    // Sideways there is no height to spare for a bar, so the sections go down the side.
    val rail = rememberUsesRail()
    val sections = topLevelDestinations.map { NavSection(stringResource(it.labelRes), it.icon) }
    fun isSelectedAt(i: Int) = destination?.hierarchy?.any { it.hasRoute(topLevelDestinations[i].routeClass) } == true
    fun open(i: Int) = navController.navigateTopLevel(topLevelDestinations[i].route)
    val reduced = LocalReducedMotion.current
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val spatial = motionSpatialSpring<Float>(reduced)

    val enter: EnterTransition = if (reduced) EnterTransition.None else fadeIn(effects) + scaleIn(spatial, initialScale = 0.96f)
    val exit: ExitTransition = if (reduced) ExitTransition.None else fadeOut(effects)
    val popEnter: EnterTransition = if (reduced) EnterTransition.None else fadeIn(effects) + scaleIn(spatial, initialScale = 1.04f)
    val popExit: ExitTransition = if (reduced) ExitTransition.None else fadeOut(effects) + scaleOut(spatial, targetScale = 0.96f)

    val permissionRequested by shell.notificationPermissionRequested.collectAsStateWithLifecycle()
    val showPermissionBanner =
        destination?.hasRoute(SubscriptionsRoute::class) == true || destination?.hasRoute(AlertsRoute::class) == true
    val launchToOpen by shell.launchToOpen.collectAsStateWithLifecycle()
    // Whether the Ask sheet is up. The Search shortcut lands here too.
    var asking by rememberSaveable { mutableStateOf(false) }
    val ask: AskViewModel = hiltViewModel()
    val askRegistry = remember { AskRegistry() }
    val askMessages = remember { SnackbarHostState() }
    val question by ask.pending.collectAsStateWithLifecycle()
    val showAsk =
        showSections &&
            listOf(FeedRoute::class, RadarRoute::class, SubscriptionsRoute::class).any { destination?.hasRoute(it) == true }

    // Leaving the screens that have the bar closes the sheet, or it would open again on the way back.
    LaunchedEffect(destination) { if (destination != null && !showAsk) asking = false }

    // Crash context: which screen (and subscription) the user is on, kept current so a fatal crash carries it.
    DisposableEffect(navController, shell) {
        val listener =
            NavController.OnDestinationChangedListener { _, dest, args ->
                shell.onDestination(dest.route) { key -> runCatching { args?.getString(key) }.getOrNull() }
            }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }

    val showIntro by shell.showIntro.collectAsStateWithLifecycle()
    val refreshing by shell.sessionRefreshing.collectAsStateWithLifecycle()
    // Read once: the setting applies to the next launch, and a new start destination would rebuild the graph.
    val start = rememberSaveable { startScreen }
    val openSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } }

    // The splash sketch: only on a cold start into the feed, never over the intro or a tapped alert or shortcut,
    // and gone as soon as the first feed page is in, or after 1.5 s.
    var splashDone by rememberSaveable {
        mutableStateOf(!showSplash || start != StartScreen.Feed || alertToOpen != null || launchToOpen != null)
    }
    LaunchedEffect(alertToOpen, launchToOpen) {
        if (alertToOpen != null || launchToOpen != null) splashDone = true
    }
    LaunchedEffect(Unit) {
        if (splashDone) return@LaunchedEffect
        withTimeoutOrNull(SPLASH_MAX_MS) { shell.feedReady.first { it } }
        splashDone = true
    }
    val splashVisible = !splashDone && !showIntro
    // One full scene per screen: the splash and the intro each own it while they are up.
    CompositionLocalProvider(
        LocalFullSceneBusy provides (splashVisible || showIntro),
        LocalSessionRefreshing provides refreshing,
        LocalAskRegistry provides askRegistry,
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(Modifier.fillMaxSize()) {
                // The session shield: the one mini while the token is being refreshed (it outranks the patrol strip). It
                // takes a row of its own, so it never lies over a screen's title. It comes and goes without animation:
                // an animated height reached the insets below it a frame late, and the screen jumped under the status bar.
                if (refreshing) {
                    Box(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = DesignTokens.Spacing.xs),
                        contentAlignment = Alignment.TopCenter,
                    ) { RefreshingShield() }
                }
                // Under the notice the status bar is already cleared, so the screen must not pad for it a second time.
                Row(Modifier.weight(1f).then(if (refreshing) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
                    AnimatedVisibility(
                        visible = showSections && rail,
                        enter = if (reduced) EnterTransition.None else expandHorizontally(motionSpatialSpring(false)),
                        exit = if (reduced) ExitTransition.None else shrinkHorizontally(motionSpatialSpring(false)),
                    ) {
                        SectionsRail(sections, ::isSelectedAt, ::open, Modifier.testTag("nav-rail"))
                    }
                    Scaffold(
                        // The rail has already kept clear of the system bars on its side.
                        modifier =
                            Modifier.weight(1f).then(
                                if (rail && showSections) Modifier.consumeWindowInsets(WindowInsets.systemBars.only(WindowInsetsSides.Start)) else Modifier,
                            ),
                        snackbarHost = { SnackbarHost(askMessages) },
                        bottomBar = {
                            Column {
                                // Over Subscriptions and Alerts, where a missing notification permission matters most.
                                if (showPermissionBanner) {
                                    permissionRequested?.let { requested ->
                                        NotificationPermissionBanner(
                                            wasRequested = requested,
                                            onRequested = shell::onNotificationPermissionRequested,
                                            channelId = ThreatWatchChannels.ALERTS,
                                        )
                                    }
                                }
                                if (showAsk) {
                                    AskBar(
                                        onOpen = { asking = true },
                                        // Without a bar of sections under it, the line itself keeps off the system bar.
                                        modifier = if (rail) Modifier.navigationBarsPadding() else Modifier,
                                    )
                                }
                                AnimatedVisibility(
                                    visible = showSections && !rail,
                                    enter = if (reduced) EnterTransition.None else slideInVertically(motionSpatialSpring(false)) { it },
                                    exit = if (reduced) ExitTransition.None else slideOutVertically(motionSpatialSpring(false)) { it },
                                ) {
                                    SectionsBar(sections, ::isSelectedAt, ::open, Modifier.testTag("nav-bar"))
                                }
                            }
                        },
                    ) { inner ->
                        // Only the bottom inset is applied: each screen handles the status bar itself (the feed's hero
                        // draws behind it), so applying the top here would leave an empty band above the header.
                        SharedTransitionLayout(Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                            val sharedTransition = this
                            NavHost(
                                navController = navController,
                                startDestination = if (start == StartScreen.Subscriptions) SubscriptionsRoute else FeedRoute,
                                modifier = Modifier.fillMaxSize().then(if (openingAlert) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier),
                                enterTransition = { if (openingAlert) EnterTransition.None else enter },
                                exitTransition = { if (openingAlert) ExitTransition.None else exit },
                                popEnterTransition = { popEnter },
                                popExitTransition = { popExit },
                            ) {
                                composable<FeedRoute> {
                                    if (rememberIsExpandedWidth()) {
                                        // Tablet, unfolded foldable, desktop window: the feed and the story it opened side by side.
                                        // The story is a pane here, not a route, so there is no shared-element flight between them.
                                        AdaptiveListDetail(
                                            list = { select ->
                                                FeedDestination(
                                                    onOpenSettings = openSettings,
                                                    question = question,
                                                    onQuestionTaken = ask::onPendingTaken,
                                                    briefViewModel = hiltViewModel(),
                                                    onOpenBriefStory = { story -> select(story.activityKey) },
                                                    onOpenStory = { card -> select(card.activityKey) },
                                                    onWatch = navController::openWatch,
                                                )
                                            },
                                            detail = { key, back ->
                                                StoryDetailPane(key, back, onOpenFiltered = navController::openFiltered, onWatch = navController::openWatch)
                                            },
                                            placeholder = {
                                                EmptyState(
                                                    title = stringResource(R.string.pane_pick_title),
                                                    body = stringResource(R.string.pane_pick_body),
                                                    icon = Icons.Filled.Home,
                                                )
                                            },
                                        )
                                    } else {
                                        FeedDestination(
                                            onOpenSettings = openSettings,
                                            question = question,
                                            onQuestionTaken = ask::onPendingTaken,
                                            briefViewModel = hiltViewModel(),
                                            onOpenBriefStory = { story ->
                                                navController.navigateOnce(
                                                    StoryRoute(story.activityKey, title = story.title, section = story.sectionLabel),
                                                )
                                            },
                                            onOpenStory = { card ->
                                                navController.openStory(card)
                                            },
                                            // Remembered: a new holder each time would recompose every card that takes it.
                                            scopes = remember(sharedTransition, this) { SharedScopes(sharedTransition, this) },
                                            onWatch = navController::openWatch,
                                        )
                                    }
                                }
                                composable<StoryRoute> {
                                    StoryDetailDestination(
                                        onBack = navController::navigateUp,
                                        scopes = SharedScopes(sharedTransition, this),
                                        onOpenFiltered = navController::openFiltered,
                                        onOpenSubscription = navController::openSubscription,
                                        onWatch = navController::openWatch,
                                    )
                                }
                                filteredFeedGraph(navController, shell::onUnreadableFilters)
                                composable<RadarRoute> {
                                    RadarDestination(
                                        onOpenStory = { card -> navController.openStory(card) },
                                        onOpenValue = navController::openFiltered,
                                        onWatch = navController::openWatch,
                                        onOpenSubscription = navController::openSubscription,
                                        onOpenSubscriptions = { navController.navigateTopLevel(SubscriptionsRoute) },
                                    )
                                }
                                subscriptionsGraph(
                                    navController = navController,
                                    sharedTransition = sharedTransition,
                                    onOpenStory = { subscriptionId, card ->
                                        navController.openStory(card, subscriptionId)
                                    },
                                    onOpenFiltered = navController::openFiltered,
                                    onOpenSubscriptions = navController::openSubscriptions,
                                )
                                alertsGraph(
                                    sharedTransition = sharedTransition,
                                    onBack = navController::navigateUp,
                                    onOpenStory = { subscriptionId, card ->
                                        navController.openStory(card, subscriptionId)
                                    },
                                    onOpenSubscription = navController::openSubscription,
                                    onOpenSubscriptions = navController::openSubscriptions,
                                )
                                settingsGraph(navController = navController, shell = shell, onLockChange = onLockChange)
                                if (BuildConfig.DEBUG_MENU) {
                                    composable<DebugRoute> { DebugDestination(notificationPermissionRequested = permissionRequested == true) }
                                }
                            }
                            // The only route from a notification tap to the alerts screen (no navDeepLink on the NavHost, or
                            // Navigation would handle intent.data too and navigate twice). After the NavHost so the graph exists.
                            LaunchedEffect(alertToOpen) {
                                alertToOpen?.let { target ->
                                    navController.openAlert(target)
                                    shell.onAlertOpened(target)
                                }
                            }
                            // Shortcuts and the widget land through the same navigation host, on existing routes only.
                            LaunchedEffect(launchToOpen) {
                                launchToOpen?.let { target ->
                                    navController.openLaunch(target) { asking = true }
                                    shell.onLaunchHandled(target)
                                }
                            }
                        }
                    }
                }
            }

            AskHost(
                viewModel = ask,
                registry = askRegistry,
                // The Search shortcut on a first start waits for the intro to finish.
                open = asking && showAsk && !showIntro,
                onClose = { asking = false },
                messages = askMessages,
                places = AskPlace.entries.filter { it != AskPlace.Lab || BuildConfig.DEBUG_MENU },
                goTo = { place ->
                    when (place) {
                        AskPlace.Now -> navController.navigateTopLevel(FeedRoute)
                        AskPlace.Map -> navController.navigateTopLevel(RadarRoute)
                        AskPlace.Watches -> navController.navigateTopLevel(SubscriptionsRoute)
                        AskPlace.Lab -> navController.navigateTopLevel(DebugRoute)
                        AskPlace.NewSubscription -> navController.openLaunch(LaunchTarget.NewSubscription) {}
                        AskPlace.Settings -> openSettings()
                    }
                },
                openWatch = navController::openSubscription,
                openName = { field, name -> navController.openFiltered(valueFilters(field, name)) },
                openStory = { navController.openStory(it) },
                onAsked = { navController.navigateTopLevel(FeedRoute) },
            )

            if (showIntro) {
                OnboardingDestination(
                    wasRequested = permissionRequested == true,
                    onRequested = shell::onNotificationPermissionRequested,
                    channelId = ThreatWatchChannels.ALERTS,
                    onFinish = shell::onIntroFinished,
                )
            }

            AnimatedVisibility(visible = splashVisible, enter = EnterTransition.None, exit = if (reduced) ExitTransition.None else fadeOut()) {
                SplashOverlay(onTap = { splashDone = true })
            }
        }
    }
}

private const val SPLASH_MAX_MS = 1_500L

/** A window this short and this wide is a phone on its side. */
private val RAIL_BELOW_HEIGHT = 480.dp
private val RAIL_FROM_WIDTH = 600.dp

@Composable
private fun rememberUsesRail(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { size.height.toDp() < RAIL_BELOW_HEIGHT && size.width.toDp() >= RAIL_FROM_WIDTH }
}

/** The shield drawing itself, full screen over the loading feed. A tap dismisses it. */
@Composable
private fun SplashOverlay(onTap: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        ShieldDrawOn(Modifier.widthIn(max = 280.dp))
    }
}

/** The deflecting-shield mini in a small card: "refreshing your session". */
@Composable
private fun RefreshingShield() {
    val description = stringResource(R.string.session_refreshing)
    Surface(
        shape = MaterialTheme.shapes.large,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            Modifier.padding(horizontal = DesignTokens.Spacing.m, vertical = DesignTokens.Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.Spacing.s),
        ) {
            ShieldDeflect(compact = true, description = null)
            Text(description, style = MaterialTheme.typography.labelLarge)
        }
    }
}
