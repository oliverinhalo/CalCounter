package app.calcounter.ui.meals

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.R
import app.calcounter.data.photo.scaledDownTo
import app.calcounter.domain.PrintedRecipe
import app.calcounter.domain.Recipe
import app.calcounter.domain.TextBox
import app.calcounter.ui.components.EmptyState
import app.calcounter.ui.components.PrimaryButton
import app.calcounter.ui.components.Screen
import app.calcounter.ui.photo.PhotoLoader
import app.calcounter.ui.photo.Picture
import app.calcounter.ui.photo.SIDE_FOR_SMALL_PRINT
import app.calcounter.ui.photo.SIDE_ON_SCREEN
import app.calcounter.ui.photo.Working
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecipePhotoState(val photo: Bitmap? = null, val recipe: Recipe? = null, val hasNoRecipe: Boolean = false)

class RecipePhotoViewModel(app: AppContainer, uri: Uri, load: PhotoLoader, textOn: suspend (Bitmap) -> List<TextBox> = app.labelReader::textOn) : ViewModel(app.screenScope()) {
    private val _state = MutableStateFlow(RecipePhotoState())
    val state: StateFlow<RecipePhotoState> = _state

    init {
        viewModelScope.launch {
            val photo = load(uri, SIDE_FOR_SMALL_PRINT)
            _state.update { it.copy(photo = photo?.scaledDownTo(SIDE_ON_SCREEN)) }
            val recipe = photo?.let { withContext(Dispatchers.Default) { PrintedRecipe.read(textOn(it)) } }
            _state.update { it.copy(recipe = recipe, hasNoRecipe = recipe == null) }
        }
    }
}

@Composable
fun RecipePhotoScreen(viewModel: RecipePhotoViewModel, onBack: () -> Unit, onRecipe: (Recipe) -> Unit, onRetake: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.recipe) { state.recipe?.let(onRecipe) }
    RecipePhotoContent(state, onBack, onRetake)
}

@Composable
fun RecipePhotoContent(state: RecipePhotoState, onBack: () -> Unit, onRetake: () -> Unit) = Screen("Meal from a recipe", onBack) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        if (state.photo != null) Picture(state.photo, Modifier.padding(vertical = 12.dp).heightIn(max = 260.dp), Alignment.TopCenter)
        if (!state.hasNoRecipe) Working("Reading the ingredients")
        else EmptyState("No list of ingredients found", "Get the whole list in view, with the amounts, from straight above the page.") {
            PrimaryButton("Take another photo", onRetake, Modifier.fillMaxWidth(), icon = R.drawable.ic_photo_camera)
        }
    }
}
