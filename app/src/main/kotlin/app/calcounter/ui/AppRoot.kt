package app.calcounter.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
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
import app.calcounter.MainActivity
import app.calcounter.R
import app.calcounter.domain.Recipe
import app.calcounter.domain.SharedLink
import app.calcounter.domain.Tare
import app.calcounter.ui.add.AddNavigation
import app.calcounter.ui.add.AddScreen
import app.calcounter.ui.add.AddViewModel
import app.calcounter.ui.components.AppIcon
import app.calcounter.ui.components.LocalPlateFlight
import app.calcounter.ui.components.LocalTares
import app.calcounter.ui.components.Notice
import app.calcounter.ui.components.PlateFlight
import app.calcounter.ui.components.PlateInTheAir
import app.calcounter.ui.components.Tares
import app.calcounter.ui.diary.DiaryNavigation
import app.calcounter.ui.diary.DiaryScreen
import app.calcounter.ui.diary.DiaryViewModel
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.food.FoodEditorScreen
import app.calcounter.ui.food.FoodEditorViewModel
import app.calcounter.ui.food.PortionNavigation
import app.calcounter.ui.food.PortionScreen
import app.calcounter.ui.food.PortionViewModel
import app.calcounter.ui.food.StartingAmount
import app.calcounter.ui.link.LinkScreen
import app.calcounter.ui.link.LinkViewModel
import app.calcounter.ui.meals.LibraryNavigation
import app.calcounter.ui.meals.LibraryScreen
import app.calcounter.ui.meals.LibraryViewModel
import app.calcounter.ui.meals.RecipePhotoScreen
import app.calcounter.ui.meals.RecipePhotoViewModel
import app.calcounter.ui.meals.RecipeScreen
import app.calcounter.ui.meals.RecipeViewModel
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
import app.calcounter.ui.settings.GoalsViewModel
import app.calcounter.ui.settings.ProblemsScreen
import app.calcounter.ui.settings.SettingsNavigation
import app.calcounter.ui.settings.SettingsPage
import app.calcounter.ui.settings.SettingsScreen
import app.calcounter.ui.settings.SettingsViewModel
import app.calcounter.ui.settings.UpdateSheet
import app.calcounter.ui.settings.VoiceHelpScreen
import app.calcounter.ui.theme.LocalLook
import app.calcounter.ui.trends.TrendsScreen
import app.calcounter.ui.trends.TrendsViewModel
import app.calcounter.voice.PlacedFoods
import app.calcounter.voice.VoiceActivity
import com.google.mlkit.vision.barcode.common.Barcode
import java.time.LocalDate
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

sealed interface LaunchRequest {
    data class Link(val link: SharedLink) : LaunchRequest
    data class Cook(val recipe: Recipe) : LaunchRequest
    data class Photo(val uri: Uri) : LaunchRequest
    data class Search(val query: String) : LaunchRequest
    data class Spoken(val words: String) : LaunchRequest
    data class Scan(val mode: ScanMode, val target: Target? = null) : LaunchRequest
    data class Meal(val target: Target) : LaunchRequest
}

// Not private: the serializer reads them by reflection, which fails on private classes.
@Serializable internal data object DiaryRoute
@Serializable internal data object LibraryRoute
@Serializable internal data object TrendsRoute
@Serializable internal data object SettingsRoute
@Serializable internal data class SettingsPageRoute(val page: SettingsPage)
/** @property workOut opens on working the goal out. */
@Serializable internal data class GoalsRoute(val workOut: Boolean = false)
@Serializable internal data object AboutRoute
@Serializable internal data object ProblemsRoute
@Serializable internal data object VoiceHelpRoute
@Serializable internal data class SavedMealRoute(val id: Long)

// Targets are flattened into the routes that need one, because routes only take simple values.
@Serializable internal data class AddRoute(val date: Long, val mealId: Long, val savedMealId: Long, val search: Boolean, val query: String)

/** @property entryId what is changed, instead of adding the food a second time: a diary entry, or an ingredient if there is a [savedMealId]. */
@Serializable internal data class PortionRoute(val key: String, val date: Long, val mealId: Long, val savedMealId: Long, val entryId: Long, val amount: String?)

@Serializable internal data class ScanRoute(val mode: ScanMode, val draft: String, val date: Long, val mealId: Long, val savedMealId: Long)
@Serializable internal data class PhotoRoute(val uri: String, val date: Long, val mealId: Long, val words: String = "")
@Serializable internal data class RecipeRoute(val recipe: String)
@Serializable internal data class RecipePhotoRoute(val uri: String)
@Serializable internal data class LinkRoute(val url: String, val shop: String, val name: String?, val date: Long)

@Serializable
internal data class EditorRoute(val key: String?, val draft: String, val thenLog: Boolean, val date: Long, val mealId: Long, val savedMealId: Long, val entryId: Long)

private class Tab(val route: Any, val label: String, val icon: Int, val selectedIcon: Int)

private val tabs = listOf(
    Tab(DiaryRoute, "Diary", R.drawable.ic_menu_book, R.drawable.ic_menu_book_fill),
    Tab(LibraryRoute, "Meals", R.drawable.ic_skillet, R.drawable.ic_skillet_fill),
    Tab(TrendsRoute, "Trends", R.drawable.ic_monitoring, R.drawable.ic_monitoring),
    Tab(SettingsRoute, "Settings", R.drawable.ic_settings, R.drawable.ic_settings_fill),
)

private fun NavController.recipe(recipe: Recipe) = openOnce(RecipeRoute(Json.encodeToString(recipe)))

private fun NavController.link(link: SharedLink) = openOnce(LinkRoute(link.url, link.shop, link.guessedName, Target.today().date))

private fun NavController.openOnce(route: Any) = navigate(route) { launchSingleTop = true }

private fun NavController.add(target: Target, search: Boolean = false, query: String = "") =
    openOnce(AddRoute(target.date, target.mealId, target.savedMealId, search, query))

private fun NavController.portion(key: String, target: Target, entryId: Long = 0, amount: StartingAmount? = null) =
    openOnce(PortionRoute(key, target.date, target.mealId, target.savedMealId, entryId, amount?.let(Json::encodeToString)))

private fun NavController.scan(mode: ScanMode, target: Target, draft: FoodDraft = FoodDraft()) =
    openOnce(ScanRoute(mode, Json.encodeToString(draft), target.date, target.mealId, target.savedMealId))

private fun NavController.editor(target: Target, draft: FoodDraft = FoodDraft(), key: String? = null, thenLog: Boolean = true, entryId: Long = 0) =
    openOnce(EditorRoute(key, Json.encodeToString(draft), thenLog, target.date, target.mealId, target.savedMealId, entryId))

@Composable
private fun taresOf(app: AppContainer): Tares {
    val known by remember { app.settings.settings.map { it.tares }.distinctUntilChanged() }.collectAsStateWithLifecycle(emptyList())
    return remember(known) { Tares(known) { typed -> app.scope.launch { app.settings.update { it.copy(tares = Tare.learn(it.tares, typed)) } } } }
}

@Composable
fun AppRoot(app: AppContainer, request: LaunchRequest?, onRequestTaken: () -> Unit) {
    val nav = rememberNavController()
    val navigator = viewModel { Navigator() }
    val snackbars = remember { SnackbarHostState() }
    val flight = remember { PlateFlight() }
    LaunchedEffect(Unit) {
        app.messages.flow.collectLatest { snackbars.showSnackbar(it) }
    }
    val entry = nav.currentBackStackEntryAsState().value
    val destination = entry?.destination
    val showTabs = tabs.any { destination?.hasRoute(it.route::class) == true }
    val isCamera = destination?.hasRoute<ScanRoute>() == true
    val bottomInset = if (isCamera) WindowInsets(0) else WindowInsets.navigationBars
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).consumeWindowInsets(bottomInset)) {
            CompositionLocalProvider(LocalPlateFlight provides flight, LocalTares provides taresOf(app)) { Screens(app, nav, navigator::go) }
            PlateInTheAir(flight)
            navigator.Use(nav)
            // After Screens, because the navigation graph only exists once that has been composed.
            LaunchedEffect(request) {
                if (request == null) return@LaunchedEffect
                val place = (request as? LaunchRequest.Spoken)?.let { app.voiceLog.place(it.words) }
                // Last of all, because this ends the effect at its next pause.
                onRequestTaken()
                nav.follow(request, place)
            }
            LaunchedEffect(entry) { entry?.let { app.problems.noteScreen(it.screenName(), it.arguments?.getString("key").orEmpty()) } }
            val showProblems by app.problems.isShown.collectAsStateWithLifecycle()
            LaunchedEffect(showProblems) {
                if (!showProblems) return@LaunchedEffect
                app.problems.isShown.value = false
                nav.openOnce(ProblemsRoute)
            }
            val heightOfBottomBar = when {
                destination?.hasRoute<DiaryRoute>() == true -> 80.dp
                showTabs || isCamera || destination?.hasRoute<AddRoute>() == true -> 0.dp
                else -> 74.dp
            }
            SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = heightOfBottomBar)) { shown ->
                Notice(shown.visuals) {
                    // Not left to showSnackbar's answer, which gets lost when the next message comes at the moment of the tap.
                    app.scope.launch { (shown.visuals as Messages.Message).act() }
                    shown.dismiss()
                }
            }
        }
        UpdateSheet(app)
        if (showTabs) TabBar(selected = tabs.indexOfFirst { destination?.hasRoute(it.route::class) == true }) { nav.switchTo(tabs[it]) } else Spacer(Modifier.windowInsetsBottomHeight(bottomInset))
    }
}

/** "Portion" for a route such as "app.calcounter.ui.PortionRoute/{key}/{date}". */
private fun NavBackStackEntry.screenName(): String = destination.route.orEmpty().substringBefore('/').substringBefore('?').substringAfterLast('.').removeSuffix("Route")

private fun NavHostController.follow(request: LaunchRequest, spoken: PlacedFoods?) {
    popBackStack(graph.findStartDestination().id, inclusive = false)
    val today = Target.today()
    when (request) {
        is LaunchRequest.Link -> link(request.link)
        is LaunchRequest.Cook -> recipe(request.recipe)
        is LaunchRequest.Photo -> openOnce(PhotoRoute(request.uri.toString(), today.date, 0))
        is LaunchRequest.Search -> add(today, search = true, query = request.query)
        is LaunchRequest.Spoken -> add(spoken?.let { Target(it.day.toEpochDay(), it.meal.id) } ?: today, search = true, query = spoken?.foods ?: request.words)
        is LaunchRequest.Scan -> scan(request.mode, request.target ?: today)
        is LaunchRequest.Meal -> add(request.target, search = false)
    }
}

private fun NavHostController.switchTo(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val colours = MaterialTheme.colorScheme
    val minimal = LocalLook.current.isMinimal
    val at by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.8f, stiffness = 420f), label = "tab")
    Row(
        Modifier.fillMaxWidth().background(if (minimal) colours.background else colours.surface).navigationBarsPadding().height(if (minimal) 52.dp else 66.dp)
            .drawBehind {
                if (minimal) return@drawBehind
                val slot = size.width / tabs.size
                val pill = Size(60.dp.toPx(), 32.dp.toPx())
                drawRoundRect(colours.primaryContainer, Offset((at + 0.5f) * slot - pill.width / 2, 8.dp.toPx()), pill, CornerRadius(pill.height / 2))
            }.selectableGroup(),
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = index == selected
            val ink by animateColorAsState(if (!isSelected) colours.onSurfaceVariant else if (minimal) colours.onSurface else colours.onPrimaryContainer, label = "ink")
            Column(
                Modifier.weight(1f).fillMaxHeight().selectable(isSelected, interactionSource = null, indication = null, role = Role.Tab) { onSelect(index) }.padding(top = if (minimal) 0.dp else 12.dp),
                if (minimal) Arrangement.Center else Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
            ) {
                if (!minimal) AppIcon(if (isSelected) tab.selectedIcon else tab.icon, null, tint = ink)
                Text(tab.label, style = if (minimal && isSelected) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium, color = ink)
            }
        }
    }
}

private fun isTab(entry: NavBackStackEntry) = tabs.any { entry.destination.hasRoute(it.route::class) }

@Composable
private fun Screens(app: AppContainer, nav: NavHostController, go: (NavHostController.() -> Unit) -> Unit) {
    // A screen that is already closing ignores further taps; otherwise a double tap would close the one below as well.
    val back: () -> Unit = {
        go { if (currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) popBackStack() }
    }
    NavHost(
        nav, DiaryRoute, Modifier.fillMaxSize(),
        enterTransition = { if (isTab(targetState)) fadeIn(tween(160)) else slideInHorizontally(tween(240)) { it / 10 } + fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(90)) },
        popEnterTransition = { fadeIn(tween(160)) },
        popExitTransition = { if (isTab(initialState)) fadeOut(tween(90)) else slideOutHorizontally(tween(200)) { it / 10 } + fadeOut(tween(140)) },
    ) {
        composable<DiaryRoute> { entry ->
            val context = LocalContext.current
            val model = viewModel { DiaryViewModel(app) }
            val day by entry.savedStateHandle.getStateFlow<Long?>(DAY, null).collectAsStateWithLifecycle()
            LaunchedEffect(day) {
                day?.let { model.show(LocalDate.ofEpochDay(it)) }
                entry.savedStateHandle[DAY] = null
            }
            DiaryScreen(
                model,
                DiaryNavigation(
                    add = { date, mealId, search -> go { add(Target(date.toEpochDay(), mealId ?: 0), search) } },
                    scan = { go { scan(ScanMode.Barcode, Target(it.toEpochDay())) } },
                    photo = { go { scan(ScanMode.Photo, Target(it.toEpochDay())) } },
                    edit = { go { portion(it.foodKey, Target(it.date, it.mealId), it.id) } },
                    speak = { context.startActivity(Intent(context, VoiceActivity::class.java).putExtra(MainActivity.EXTRA_DAY, it.toEpochDay())) },
                    goals = { go { openOnce(GoalsRoute(workOut = true)) } },
                ),
            )
        }
        composable<LibraryRoute> {
            LibraryScreen(
                viewModel { LibraryViewModel(app) },
                LibraryNavigation(
                    meal = { go { openOnce(SavedMealRoute(it)) } },
                    food = { go { editor(Target.today(), key = it, thenLog = false) } }, newFood = { go { editor(Target.today(), thenLog = false) } },
                    link = { go { link(it) } }, recipe = { go { recipe(it) } }, recipePhoto = { go { scan(ScanMode.Recipe, Target.today()) } },
                ),
            )
        }
        composable<SavedMealRoute> { entry ->
            val id = entry.toRoute<SavedMealRoute>().id
            SavedMealScreen(
                viewModel { SavedMealViewModel(app, id) }, back,
                onAddItem = { go { add(Target(LocalDate.now().toEpochDay(), savedMealId = id), search = true) } },
                onChangeItem = { go { portion(it.foodKey, Target(LocalDate.now().toEpochDay(), savedMealId = id), it.id) } },
                onLog = { go { portion(it, Target.today()) } },
            )
        }
        composable<RecipeRoute> { entry ->
            RecipeScreen(
                viewModel { RecipeViewModel(app, Json.decodeFromString(entry.toRoute<RecipeRoute>().recipe)) }, back,
                onSaved = { go { leave(entry) { openOnce(SavedMealRoute(it)) } } }, onLog = { go { leave(entry) { portion(it, Target.today()) } } },
            )
        }
        composable<TrendsRoute> { TrendsScreen(viewModel { TrendsViewModel(app) }, onDay = { go { showDay(it) } }, onGoals = { go { openOnce(GoalsRoute(workOut = true)) } }) }
        val settings = SettingsNavigation(
            back = back, page = { go { openOnce(SettingsPageRoute(it)) } }, goals = { go { openOnce(GoalsRoute()) } }, voice = { go { openOnce(VoiceHelpRoute) } },
            problems = { go { openOnce(ProblemsRoute) } }, about = { go { openOnce(AboutRoute) } },
        )
        composable<SettingsRoute> { SettingsScreen(viewModel { SettingsViewModel(app) }, page = null, settings) }
        composable<SettingsPageRoute> { entry -> SettingsScreen(viewModel { SettingsViewModel(app) }, entry.toRoute<SettingsPageRoute>().page, settings) }
        composable<GoalsRoute> { entry ->
            GoalsScreen(viewModel { GoalsViewModel(app) }, back, workOut = entry.toRoute<GoalsRoute>().workOut)
        }
        composable<AboutRoute> { AboutScreen(back) }
        composable<ProblemsRoute> { ProblemsScreen(app, back) }
        composable<VoiceHelpRoute> {
            val context = LocalContext.current
            VoiceHelpScreen(back, onTry = { context.startActivity(Intent(context, VoiceActivity::class.java)) })
        }

        composable<AddRoute> { entry ->
            val route = entry.toRoute<AddRoute>()
            val model = viewModel { AddViewModel(app, Target(route.date, route.mealId, route.savedMealId), route.query) }
            val hasJustLogged by entry.savedStateHandle.getStateFlow(LOGGED, false).collectAsStateWithLifecycle()
            LaunchedEffect(hasJustLogged) {
                if (hasJustLogged) {
                    entry.savedStateHandle[LOGGED] = false
                    model.onQuery("")
                }
            }
            AddScreen(
                model, focusSearch = route.search,
                AddNavigation(
                    back = back, portion = { target, key, amount -> go { portion(key, target, amount = amount) } }, scan = { go { scan(ScanMode.Barcode, it) } },
                    photo = { go { scan(ScanMode.Photo, it) } }, newFood = { target, name -> go { editor(target, FoodDraft(name = name.trim().replaceFirstChar(Char::uppercase))) } },
                ),
            )
        }
        composable<PortionRoute> { entry ->
            val route = entry.toRoute<PortionRoute>()
            val target = Target(route.date, route.mealId, route.savedMealId)
            PortionScreen(
                viewModel { PortionViewModel(app, route.key, target, route.entryId, route.amount?.let(Json::decodeFromString)) },
                PortionNavigation(
                    back = back,
                    saved = { go { leave(entry) { currentBackStackEntry?.savedStateHandle?.set(LOGGED, true) } } },
                    toDiary = { go { showDay(it) } },
                    editFood = { go { leave(entry) { editor(target, FoodDraft.of(it), entryId = route.entryId) } } },
                ),
            )
        }
        composable<EditorRoute> { entry ->
            val route = entry.toRoute<EditorRoute>()
            val target = Target(route.date, route.mealId, route.savedMealId)
            val model = viewModel { FoodEditorViewModel(app, createSavedStateHandle(), Json.decodeFromString(route.draft), route.key) }
            val scanned by entry.savedStateHandle.getStateFlow<String?>(SCANNED, null).collectAsStateWithLifecycle()
            LaunchedEffect(scanned) {
                scanned?.let { model.update(Json.decodeFromString(it)) }
                entry.savedStateHandle[SCANNED] = null
            }
            FoodEditorScreen(
                model, back,
                onScanLabel = { go { scan(ScanMode.Label, target, model.draft) } },
                onSaved = { go { leave(entry) { if (route.thenLog) portion(it, target, route.entryId) } } },
                onDeleted = { go { leave(entry) } },
            )
        }
        composable<ScanRoute> { entry ->
            val route = entry.toRoute<ScanRoute>()
            val target = Target(route.date, route.mealId, route.savedMealId)
            val isForLabel = nav.previousBackStackEntry?.destination?.hasRoute<EditorRoute>() == true
            val modes = when {
                route.mode == ScanMode.Recipe -> listOf(ScanMode.Recipe)
                target.isDiary && !isForLabel -> listOf(ScanMode.Barcode, ScanMode.Label, ScanMode.Photo)
                else -> listOf(ScanMode.Barcode, ScanMode.Label)
            }
            ScanScreen(
                viewModel { ScanViewModel(app, route.mode, Json.decodeFromString(route.draft), target) },
                modes, canGather = !isForLabel,
                ScanNavigation(
                    back = back,
                    found = { go { leave(entry) { portion(it, target) } } },
                    label = { draft ->
                        go {
                            leave(entry) {
                                val editor = currentBackStackEntry?.takeIf { it.destination.hasRoute<EditorRoute>() }
                                if (editor != null) editor.savedStateHandle[SCANNED] = Json.encodeToString(draft) else editor(target, draft)
                            }
                        }
                    },
                    photo = { uri, words ->
                        val next = if (route.mode == ScanMode.Recipe) RecipePhotoRoute(uri.toString()) else PhotoRoute(uri.toString(), target.date, target.mealId, words)
                        go { leave(entry) { openOnce(next) } }
                    },
                    search = { go { leave(entry) { add(target, search = true) } } },
                ),
            )
        }
        composable<PhotoRoute> { entry ->
            val route = entry.toRoute<PhotoRoute>()
            val load = rememberPhotoLoader()
            PhotoScreen(
                viewModel { PhotoViewModel(app, route.uri.toUri(), load, route.words, Target(route.date, route.mealId)) },
                onBack = back, onLogged = { go { leave(entry) } }, onSettings = { go { openOnce(SettingsPageRoute(SettingsPage.Adding)) } }, onRecipe = { go { leave(entry) { recipe(it) } } },
            )
        }
        composable<RecipePhotoRoute> { entry ->
            val load = rememberPhotoLoader()
            RecipePhotoScreen(
                viewModel { RecipePhotoViewModel(app, entry.toRoute<RecipePhotoRoute>().uri.toUri(), load) },
                back, onRecipe = { go { leave(entry) { recipe(it) } } }, onRetake = { go { leave(entry) { scan(ScanMode.Recipe, Target.today()) } } },
            )
        }
        composable<LinkRoute> { entry ->
            val route = entry.toRoute<LinkRoute>()
            val target = Target(route.date)
            LinkScreen(
                viewModel { LinkViewModel(app, SharedLink(route.url, route.shop, route.name)) }, back,
                onFood = { go { leave(entry) { portion(it, target) } } },
                onCheck = { go { leave(entry) { editor(target, it) } } },
                onRecipe = { go { leave(entry) { recipe(it) } } },
                onSearch = { go { leave(entry) { add(target, search = true, query = it) } } },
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
private const val SCANNED = "scanned"
