package app.calcounter.ui

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.domain.SharedLink
import app.calcounter.ui.add.AddNavigation
import app.calcounter.ui.add.AddScreen
import app.calcounter.ui.add.AddViewModel
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.diary.DiaryNavigation
import app.calcounter.ui.diary.DiaryScreen
import app.calcounter.ui.diary.DiaryViewModel
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.food.FoodEditorScreen
import app.calcounter.ui.food.FoodEditorViewModel
import app.calcounter.ui.food.PortionNavigation
import app.calcounter.ui.food.PortionScreen
import app.calcounter.ui.food.PortionViewModel
import app.calcounter.ui.link.LinkScreen
import app.calcounter.ui.link.LinkViewModel
import app.calcounter.ui.meals.LibraryNavigation
import app.calcounter.ui.meals.LibraryScreen
import app.calcounter.ui.meals.LibraryViewModel
import app.calcounter.ui.meals.SavedMealScreen
import app.calcounter.ui.meals.SavedMealViewModel
import app.calcounter.ui.photo.PhotoScreen
import app.calcounter.ui.photo.PhotoViewModel
import app.calcounter.ui.photo.rememberPhotoLoader
import app.calcounter.ui.scan.ScanMode
import app.calcounter.ui.scan.ScanNavigation
import app.calcounter.ui.scan.ScanScreen
import app.calcounter.ui.scan.ScanViewModel
import app.calcounter.ui.settings.AboutScreen
import app.calcounter.ui.settings.GoalsScreen
import app.calcounter.ui.settings.SettingsScreen
import app.calcounter.ui.settings.SettingsViewModel
import app.calcounter.ui.trends.TrendsScreen
import app.calcounter.ui.trends.TrendsViewModel
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What opened the app, other than its icon. */
sealed interface LaunchRequest {
    data class Link(val link: SharedLink) : LaunchRequest
    data class Photo(val uri: Uri) : LaunchRequest
    data class Search(val query: String) : LaunchRequest
    data class Scan(val mode: ScanMode) : LaunchRequest
}

@Serializable private data object DiaryRoute
@Serializable private data object LibraryRoute
@Serializable private data object TrendsRoute
@Serializable private data object SettingsRoute
@Serializable private data object GoalsRoute
@Serializable private data object AboutRoute
@Serializable private data class SavedMealRoute(val id: Long)

// Targets are flattened into the routes that need one, because routes only take simple values.
@Serializable private data class AddRoute(val date: Long, val mealId: Long, val savedMealId: Long, val search: Boolean, val query: String)
@Serializable private data class PortionRoute(val key: String, val date: Long, val mealId: Long, val savedMealId: Long, val entryId: Long)
@Serializable private data class ScanRoute(val mode: ScanMode, val draft: String, val date: Long, val mealId: Long, val savedMealId: Long)
@Serializable private data class PhotoRoute(val uri: String, val date: Long, val mealId: Long)
@Serializable private data class LinkRoute(val url: String, val shop: String, val name: String?, val date: Long)

/** @property thenLog opens the portion screen once saved; otherwise the editor just closes. */
@Serializable
private data class EditorRoute(val key: String?, val draft: String, val thenLog: Boolean, val date: Long, val mealId: Long, val savedMealId: Long)

private class Tab(val route: Any, val label: String, val icon: Int, val selectedIcon: Int)

private val tabs = listOf(
    Tab(DiaryRoute, "Diary", R.drawable.ic_menu_book, R.drawable.ic_menu_book_fill),
    Tab(LibraryRoute, "Meals", R.drawable.ic_skillet, R.drawable.ic_skillet_fill),
    Tab(TrendsRoute, "Trends", R.drawable.ic_monitoring, R.drawable.ic_monitoring),
    Tab(SettingsRoute, "Settings", R.drawable.ic_settings, R.drawable.ic_settings_fill),
)

private fun NavController.add(target: Target, search: Boolean = false, query: String = "") =
    navigate(AddRoute(target.date, target.mealId, target.savedMealId, search, query))

private fun NavController.portion(key: String, target: Target, entryId: Long = 0) =
    navigate(PortionRoute(key, target.date, target.mealId, target.savedMealId, entryId))

private fun NavController.scan(mode: ScanMode, target: Target, draft: FoodDraft = FoodDraft()) =
    navigate(ScanRoute(mode, Json.encodeToString(draft), target.date, target.mealId, target.savedMealId))

private fun NavController.editor(target: Target, draft: FoodDraft = FoodDraft(), key: String? = null, thenLog: Boolean = true) =
    navigate(EditorRoute(key, Json.encodeToString(draft), thenLog, target.date, target.mealId, target.savedMealId))

@Composable
fun AppRoot(app: AppContainer, request: LaunchRequest?, onRequestTaken: () -> Unit) {
    val nav = rememberNavController()
    val snackbars = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        app.messages.flow.collect { message ->
            // A newer message replaces the last one, so quick logging never builds up a queue.
            snackbars.currentSnackbarData?.dismiss()
            launch {
                val result = snackbars.showSnackbar(message.text, message.actionLabel, duration = SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) app.scope.launch { message.action() }
            }
        }
    }
    LaunchedEffect(request) {
        if (request == null) return@LaunchedEffect
        onRequestTaken()
        nav.popBackStack(nav.graph.findStartDestination().id, inclusive = false)
        val today = Target.today()
        when (request) {
            is LaunchRequest.Link -> nav.navigate(LinkRoute(request.link.url, request.link.shop, request.link.guessedName, today.date))
            is LaunchRequest.Photo -> nav.navigate(PhotoRoute(request.uri.toString(), today.date, 0))
            is LaunchRequest.Search -> nav.add(today, search = true, query = request.query)
            is LaunchRequest.Scan -> nav.scan(request.mode, today)
        }
    }
    val destination = nav.currentBackStackEntryAsState().value?.destination
    val showTabs = tabs.any { destination?.hasRoute(it.route::class) == true }
    val isCamera = destination?.hasRoute<ScanRoute>() == true
    Scaffold(
        snackbarHost = { SnackbarHost(snackbars) },
        bottomBar = { if (showTabs) TabBar(nav) },
        contentWindowInsets = if (isCamera) androidx.compose.foundation.layout.WindowInsets(0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { Screens(app, nav) }
    }
}

@Composable
private fun TabBar(nav: NavHostController) {
    val destination = nav.currentBackStackEntryAsState().value?.destination
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        tabs.forEach { tab ->
            val selected = destination?.hasRoute(tab.route::class) == true
            NavigationBarItem(
                selected = selected, label = { Text(tab.label) }, icon = { AppIcon(if (selected) tab.selectedIcon else tab.icon, null) },
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
    }
}

@Composable
private fun Screens(app: AppContainer, nav: NavHostController) {
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(
        nav, DiaryRoute, Modifier.fillMaxSize(),
        enterTransition = { fadeIn(tween(140)) }, exitTransition = { fadeOut(tween(90)) },
    ) {
        composable<DiaryRoute> { entry ->
            val model = viewModel { DiaryViewModel(app) }
            val day by entry.savedStateHandle.getStateFlow<Long?>(DAY, null).collectAsStateWithLifecycle()
            LaunchedEffect(day) {
                day?.let { model.show(LocalDate.ofEpochDay(it)) }
                entry.savedStateHandle[DAY] = null
            }
            DiaryScreen(
                model,
                DiaryNavigation(
                    add = { date, mealId, search -> nav.add(Target(date.toEpochDay(), mealId ?: 0), search) },
                    scan = { nav.scan(ScanMode.Barcode, Target(it.toEpochDay())) },
                    photo = { nav.scan(ScanMode.Photo, Target(it.toEpochDay())) },
                    edit = { nav.portion(it.foodKey, Target(it.date, it.mealId), it.id) },
                ),
            )
        }
        composable<LibraryRoute> {
            LibraryScreen(
                viewModel { LibraryViewModel(app) },
                LibraryNavigation(
                    meal = { nav.navigate(SavedMealRoute(it)) }, log = { nav.portion(it, Target.today()) },
                    food = { nav.editor(Target.today(), key = it, thenLog = false) }, newFood = { nav.editor(Target.today(), thenLog = false) },
                ),
            )
        }
        composable<SavedMealRoute> { entry ->
            val id = entry.toRoute<SavedMealRoute>().id
            SavedMealScreen(
                viewModel { SavedMealViewModel(app, id) }, back,
                onAddItem = { nav.add(Target(LocalDate.now().toEpochDay(), savedMealId = id), search = true) },
                onLog = { nav.portion(it, Target.today()) },
            )
        }
        composable<TrendsRoute> { TrendsScreen(viewModel { TrendsViewModel(app) }, onDay = { nav.showDay(it) }) }
        composable<SettingsRoute> {
            SettingsScreen(viewModel { SettingsViewModel(app) }, onGoals = { nav.navigate(GoalsRoute) }, onAbout = { nav.navigate(AboutRoute) })
        }
        composable<GoalsRoute> {
            val settings = app.settings.settings.collectAsStateWithLifecycle(null).value
            if (settings != null) {
                GoalsScreen(settings.goals, isFirstRun = false, onBack = back) { goals ->
                    app.scope.launch { app.settings.update { it.withGoals(goals) } }
                    back()
                }
            }
        }
        composable<AboutRoute> { AboutScreen(back) }

        composable<AddRoute> { entry ->
            val route = entry.toRoute<AddRoute>()
            val model = viewModel { AddViewModel(app, Target(route.date, route.mealId, route.savedMealId), route.query) }
            // The portion screen says when something was logged, so the next search starts clean.
            val logged by entry.savedStateHandle.getStateFlow(LOGGED, false).collectAsStateWithLifecycle()
            LaunchedEffect(logged) {
                if (logged) {
                    entry.savedStateHandle[LOGGED] = false
                    model.onQuery("")
                }
            }
            AddScreen(
                model, focusSearch = route.search,
                AddNavigation(
                    back = back, portion = { target, key -> nav.portion(key, target) }, scan = { nav.scan(ScanMode.Barcode, it) },
                    photo = { nav.scan(ScanMode.Photo, it) }, newFood = { target, name -> nav.editor(target, FoodDraft(name = name.trim().replaceFirstChar(Char::uppercase))) },
                ),
            )
        }
        composable<PortionRoute> { entry ->
            val route = entry.toRoute<PortionRoute>()
            val target = Target(route.date, route.mealId, route.savedMealId)
            PortionScreen(
                viewModel { PortionViewModel(app, route.key, target, route.entryId) },
                PortionNavigation(
                    back = back,
                    saved = {
                        nav.previousBackStackEntry?.savedStateHandle?.set(LOGGED, true)
                        back()
                    },
                    editFood = {
                        nav.popBackStack()
                        nav.editor(target, key = it)
                    },
                ),
            )
        }
        composable<EditorRoute> { entry ->
            val route = entry.toRoute<EditorRoute>()
            val target = Target(route.date, route.mealId, route.savedMealId)
            val model = viewModel { FoodEditorViewModel(app, createSavedStateHandle(), Json.decodeFromString(route.draft), route.key) }
            FoodEditorScreen(
                model, back,
                onScanLabel = {
                    nav.popBackStack()
                    nav.scan(ScanMode.Label, target, model.draft)
                },
                onSaved = {
                    nav.popBackStack()
                    if (route.thenLog) nav.portion(it, target)
                },
                onDeleted = back,
            )
        }
        composable<ScanRoute> { entry ->
            val route = entry.toRoute<ScanRoute>()
            val target = Target(route.date, route.mealId, route.savedMealId)
            ScanScreen(
                viewModel { ScanViewModel(app, route.mode, Json.decodeFromString(route.draft)) },
                ScanNavigation(
                    back = back,
                    found = { nav.popBackStack(); nav.portion(it, target) },
                    label = { nav.popBackStack(); nav.editor(target, it) },
                    photo = { nav.popBackStack(); nav.navigate(PhotoRoute(it.toString(), target.date, target.mealId)) },
                    search = { nav.popBackStack(); nav.add(target, search = true) },
                ),
            )
        }
        composable<PhotoRoute> { entry ->
            val route = entry.toRoute<PhotoRoute>()
            val load = rememberPhotoLoader()
            PhotoScreen(
                viewModel { PhotoViewModel(app, Uri.parse(route.uri), load, Target(route.date, route.mealId)) },
                onBack = back, onSaved = back, onSettings = { nav.navigate(SettingsRoute) },
            )
        }
        composable<LinkRoute> { entry ->
            val route = entry.toRoute<LinkRoute>()
            val target = Target(route.date)
            LinkScreen(
                viewModel { LinkViewModel(app, SharedLink(route.url, route.shop, route.name)) }, back,
                onFood = { nav.popBackStack(); nav.portion(it, target) },
                onCheck = { nav.popBackStack(); nav.editor(target, it) },
                onSearch = { nav.popBackStack(); nav.add(target, search = true, query = it) },
            )
        }
    }
}

private fun NavHostController.showDay(day: LocalDate) {
    getBackStackEntry<DiaryRoute>().savedStateHandle[DAY] = day.toEpochDay()
    popBackStack<DiaryRoute>(inclusive = false)
}

private const val LOGGED = "logged"
private const val DAY = "day"
