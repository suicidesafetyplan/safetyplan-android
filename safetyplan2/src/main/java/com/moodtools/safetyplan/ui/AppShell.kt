package com.moodtools.safetyplan.ui

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.moodtools.safetyplan.Launch
import com.moodtools.safetyplan.Place
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.settings.SetupStatus
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.LocalNotices
import com.moodtools.safetyplan.ui.components.focusMark
import com.moodtools.safetyplan.ui.components.rememberNotices
import com.moodtools.safetyplan.ui.crisis.CountryScreen
import com.moodtools.safetyplan.ui.crisis.CrisisLinks
import com.moodtools.safetyplan.ui.crisis.CrisisPage
import com.moodtools.safetyplan.ui.crisis.CrisisScreen
import com.moodtools.safetyplan.ui.guide.ArticleScreen
import com.moodtools.safetyplan.ui.guide.GuideScreen
import com.moodtools.safetyplan.ui.plan.EditorScreen
import com.moodtools.safetyplan.ui.plan.InstructionsScreen
import com.moodtools.safetyplan.ui.plan.PlanLinks
import com.moodtools.safetyplan.ui.plan.PlanScreen
import com.moodtools.safetyplan.ui.plan.SectionInfo
import com.moodtools.safetyplan.ui.setup.SetupLinks
import com.moodtools.safetyplan.ui.setup.SetupScreen
import com.moodtools.safetyplan.ui.share.ImportQuestions
import com.moodtools.safetyplan.ui.share.ShareScreen
import com.moodtools.safetyplan.ui.share.importViewModel
import com.moodtools.safetyplan.ui.share.readPlan
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable

/** The three tabs together. */
@Serializable data object Home

/** Screens that open over the tabs. */
@Serializable data class EditSection(val id: String, val startsTyping: Boolean = false)
@Serializable data object SharePlan
@Serializable data object Instructions
@Serializable data object ChooseCountry
@Serializable data object Setup

/** Crisis over another screen, which stays as it is underneath: from setup, or a shortcut while editing. */
@Serializable data object HelpNow

/** The tabs' routes, inside [Home]. */
@Serializable data object PlanTab
@Serializable data object GuideTab
@Serializable data object CrisisTab

/** Inside [GuideTab], so the tabs stay beside a page being read. */
@Serializable data object GuideList
@Serializable data class GuideArticle(val id: String)

private enum class Tab(val route: Any, @StringRes val title: Int, @DrawableRes val icon: Int) {
    PLAN(PlanTab, R.string.plan_title, R.drawable.ic_plan),
    GUIDE(GuideTab, R.string.guide_title, R.drawable.ic_guide),
    CRISIS(CrisisTab, R.string.crisis_title, R.drawable.ic_crisis),
}

/**
 * The whole app. [launch] is null for the moment before the plan has been read; Guide and Crisis work without it.
 * [file] is a plan opened from another app, to be imported; [onFileTaken] says it won't be needed again.
 * [place] is where a shortcut leads, taken the same way.
 */
@Composable
fun AppShell(launch: Launch?, file: Uri? = null, onFileTaken: () -> Unit = {}, place: Place? = null, onPlaceTaken: () -> Unit = {}) {
    val graph = LocalContext.current.graph
    // Reading the plan takes a moment. Waiting for it, though never for long, means a new person doesn't see an
    // empty Plan before setup.
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(500)
        waited = true
    }
    if (launch == null && !waited) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val isNew = { launch?.showsSetup == true && graph.settings.settings.value.setup == SetupStatus.NOT_STARTED }
    val startsInSetup = rememberSaveable { isNew() }
    val navigation = rememberNavController()
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    var wantedTab by remember { mutableStateOf<Tab?>(null) }
    CompositionLocalProvider(LocalNotices provides rememberNotices()) {
        val import = importViewModel()
        val resolver = LocalContext.current.contentResolver
        LaunchedEffect(file) {
            if (file != null) {
                import.open { resolver.readPlan(file) }
                onFileTaken()
            }
        }
        NavHost(
            navigation, startDestination = if (startsInSetup) Setup else Home, Modifier.focusMark { back?.takeIf { it.hasEnabledCallbacks() }?.onBackPressed() != null },
            enterTransition = { FadeIn }, exitTransition = { FadeOut }, popEnterTransition = { FadeIn }, popExitTransition = { FadeOut },
        ) {
            composable<Home> { HomeTabs(launch, navigation, wantedTab, { wantedTab = null }) }
            composable<Setup> { entry ->
                if (launch != null) SetupScreen(SetupLinks(
                    getHelp = { navigation.show(HelpNow) },
                    chooseCountry = { navigation.show(ChooseCountry) },
                    close = {
                        // Over the Plan tab, or before it the first time.
                        if (navigation.currentBackStackEntry == entry && !navigation.popBackStack(Home, inclusive = false)) {
                            navigation.navigate(Home) { popUpTo(Setup) { inclusive = true } }
                        }
                    },
                ))
            }
            composable<HelpNow> { entry ->
                val isFromSetup = remember(entry) { navigation.previousBackStackEntry?.destination?.hasRoute<Setup>() == true }
                CrisisPage(
                    CrisisLinks(chooseCountry = { navigation.show(ChooseCountry) }),
                    stringResource(if (isFromSetup) R.string.setup_backToSetup else R.string.common_back), { entry.close(navigation) },
                )
            }
            composable<EditSection> { entry ->
                val route = entry.toRoute<EditSection>()
                EditorScreen(SectionInfo.of(route.id) ?: SectionInfo.OTHER, route.startsTyping, { entry.close(navigation) })
            }
            composable<SharePlan> { entry -> ShareScreen { entry.close(navigation) } }
            composable<ChooseCountry> { entry -> CountryScreen { entry.close(navigation) } }
            composable<Instructions> { entry -> InstructionsScreen { entry.close(navigation) } }
        }
        LaunchedEffect(launch) {
            // Only when reading the plan took longer than the wait above.
            if (!startsInSetup && isNew()) navigation.navigate(Setup) { popUpTo(Home) { inclusive = true } }
        }
        LaunchedEffect(place) {
            when (place) {
                null -> return@LaunchedEffect
                Place.CRISIS ->
                    if (navigation.currentDestination?.hasRoute<Home>() == true) {
                        wantedTab = Tab.CRISIS
                    } else if (!navigation.popBackStack(HelpNow, inclusive = false)) {
                        navigation.navigate(HelpNow) // Over an editor or setup, so nothing there is closed.
                    }
                // Someone in setup is already writing their plan. An open editor's words are kept as a draft.
                Place.PLAN -> if (!navigation.popBackStack(Setup, inclusive = false)) {
                    navigation.popBackStack(Home, inclusive = false)
                    wantedTab = Tab.PLAN
                }
            }
            onPlaceTaken()
        }
        ImportQuestions(import)
    }
}

private val FadeIn = fadeIn(tween(180))
private val FadeOut = fadeOut(tween(120))

/** Opens a screen over the tabs, once however often its button is tapped. */
private fun NavController.show(route: Any) {
    if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) navigate(route)
}

/** Closes this screen, and only this one, even when asked twice. */
private fun NavBackStackEntry.close(navigation: NavController) {
    if (navigation.currentBackStackEntry == this) navigation.popBackStack()
}

@Composable
private fun HomeTabs(launch: Launch?, screens: NavController, wanted: Tab?, onWantedOpened: () -> Unit) {
    val tabs = rememberNavController()
    val entry by tabs.currentBackStackEntryAsState()
    val isSelected = { tab: Tab -> entry?.destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true }
    val open = { tab: Tab ->
        if (isSelected(tab)) {
            if (tab == Tab.GUIDE) tabs.popBackStack(GuideList, inclusive = false) // From a page back to the list.
        } else {
            tabs.navigate(tab.route) {
                popUpTo(tabs.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    LaunchedEffect(wanted) {
        if (wanted != null) {
            open(wanted)
            onWantedOpened()
        }
    }
    // Beside the content where there is width for it (a tablet, a phone on its side), else below.
    val isWide = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp
    Row {
        if (isWide) SideTabs(isSelected, open)
        Scaffold(
            Modifier.weight(1f),
            bottomBar = { if (!isWide) BottomTabs(isSelected, open) },
            snackbarHost = { SnackbarHost(LocalNotices.current.host) },
        ) { padding ->
            NavHost(
                tabs, startDestination = PlanTab, modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                enterTransition = { FadeIn }, exitTransition = { FadeOut }, popEnterTransition = { FadeIn }, popExitTransition = { FadeOut },
            ) {
                composable<PlanTab> {
                    PlanScreen(launch, PlanLinks(
                        edit = { section, startsTyping -> screens.show(EditSection(section.id, startsTyping)) },
                        share = { screens.show(SharePlan) },
                        instructions = { screens.show(Instructions) },
                        setup = { screens.show(Setup) },
                    ))
                }
                navigation<GuideTab>(startDestination = GuideList) {
                    composable<GuideList> { GuideScreen { tabs.show(GuideArticle(it)) } }
                    composable<GuideArticle> { entry ->
                        ArticleScreen(entry.toRoute<GuideArticle>().id, onOpenCrisis = { open(Tab.CRISIS) }, onBack = { entry.close(tabs) })
                    }
                }
                composable<CrisisTab> {
                    CrisisScreen(CrisisLinks(
                        chooseCountry = { screens.show(ChooseCountry) },
                        typeContact = { screens.show(EditSection(SectionInfo.CONTACTS.id, startsTyping = true)) },
                    ))
                }
            }
        }
    }
}

@Composable
private fun BottomTabs(isSelected: (Tab) -> Boolean, open: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surfaceContainer) {
        for (tab in Tab.entries) {
            NavigationBarItem(
                isSelected(tab), { open(tab) },
                icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                label = { Text(stringResource(tab.title)) },
                colors = NavigationBarItemDefaults.colors(selectedTextColor = colors.onSurface),
            )
        }
    }
}

@Composable
private fun SideTabs(isSelected: (Tab) -> Boolean, open: (Tab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    NavigationRail(Modifier.widthIn(min = 80.dp), containerColor = colors.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (tab in Tab.entries) {
                NavigationRailItem(
                    isSelected(tab), { open(tab) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = { Text(stringResource(tab.title)) },
                    colors = NavigationRailItemDefaults.colors(selectedTextColor = colors.onSurface),
                )
            }
        }
    }
}
