package app.calcounter.ui.link

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.calcounter.AppContainer
import app.calcounter.domain.Amounts
import app.calcounter.domain.Food
import app.calcounter.domain.LinkedProduct
import app.calcounter.domain.ProductPageParser
import app.calcounter.domain.Recipe
import app.calcounter.domain.RecipePageParser
import app.calcounter.domain.SharedLink
import app.calcounter.domain.WebPage
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.CardMargin
import app.calcounter.ui.components.PageGutter
import app.calcounter.ui.components.Screen
import app.calcounter.ui.components.SecondaryButton
import app.calcounter.ui.food.FoodDraft
import app.calcounter.ui.food.FoodRow
import java.security.MessageDigest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

data class LinkState(
    val link: SharedLink,
    /** Foods already on the phone with the same name; usually the answer before the page has even loaded. */
    val matches: List<Food> = emptyList(),
    val product: LinkedProduct? = null,
    val gaveUp: Boolean = false,
)

sealed interface LinkResult {
    data class Ready(val foodKey: String) : LinkResult
    data class Check(val draft: FoodDraft) : LinkResult
    data class Dish(val recipe: Recipe) : LinkResult
}

class LinkViewModel(private val app: AppContainer, link: SharedLink) : ViewModel() {
    private val _state = MutableStateFlow(LinkState(link))
    val state: StateFlow<LinkState> = _state
    private val _result = MutableStateFlow<LinkResult?>(null)
    val result: StateFlow<LinkResult?> = _result

    /** The same page always gives the same food, so sharing it again opens it at once. */
    private val key = "own:link-" + MessageDigest.getInstance("SHA-256").digest(link.identity.toByteArray())
        .take(10).joinToString("") { "%02x".format(it) }

    init {
        viewModelScope.launch {
            if (app.foods.get(key) != null) _result.value = LinkResult.Ready(key)
            else link.guessedName?.let { suggest(it) }
        }
    }

    private suspend fun suggest(name: String) {
        val found = app.foods.search(name).foods.take(3)
        _state.update { it.copy(matches = found) }
    }

    /** @return true when nothing more is needed from the page. */
    fun onPage(page: WebPage): Boolean {
        if (_result.value != null) return true
        val product = ProductPageParser.parse(page)
        _state.update { it.copy(product = product) }
        // A recipe's own table is for a serving of the finished dish, which says nothing about 100 g of anything.
        val recipe = if (product.reading.per100 == null || !page.isOf("Product")) RecipePageParser.parse(page) else null
        if (recipe != null) _result.value = LinkResult.Dish(recipe) else if (product.reading.per100 != null) finish(product) else return false
        return true
    }

    private fun finish(product: LinkedProduct) {
        val draft = draftOf(product)
        val food = draft.toFood()
        // Values that add up are saved straight away; anything doubtful goes past the user first.
        if (food == null || !product.reading.isTrustworthy) {
            _result.value = LinkResult.Check(draft)
            return
        }
        viewModelScope.launch {
            app.foods.save(food)
            _result.value = LinkResult.Ready(food.key)
        }
    }

    private fun draftOf(product: LinkedProduct?): FoodDraft {
        val base = FoodDraft(
            key = key, name = product?.name ?: _state.value.link.guessedName.orEmpty(), brand = product?.brand.orEmpty(),
            barcode = product?.barcode.orEmpty(), packGrams = product?.packGrams?.let(Amounts::format).orEmpty(),
        )
        return if (product == null) base else base.with(product.reading)
    }

    fun giveUp() {
        _state.update { it.copy(gaveUp = true) }
        val name = _state.value.product?.name
        if (_state.value.matches.isEmpty() && name != null) viewModelScope.launch { suggest(name) }
    }

    fun enterByHand() {
        _result.value = LinkResult.Check(draftOf(_state.value.product))
    }

    fun open(food: Food, then: (String) -> Unit) {
        viewModelScope.launch {
            app.foods.keep(food)
            then(food.key)
        }
    }

    fun resultTaken() {
        _result.value = null
    }
}

@Composable
fun LinkScreen(viewModel: LinkViewModel, onBack: () -> Unit, onFood: (String) -> Unit, onCheck: (FoodDraft) -> Unit, onRecipe: (Recipe) -> Unit, onSearch: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    LaunchedEffect(result) {
        when (val current = result) {
            null -> Unit
            is LinkResult.Ready -> onFood(current.foodKey)
            is LinkResult.Check -> {
                viewModel.resultTaken()
                onCheck(current.draft)
            }
            is LinkResult.Dish -> onRecipe(current.recipe)
        }
    }
    LinkContent(state, onBack, { food -> viewModel.open(food, onFood) }, viewModel::enterByHand, onSearch) {
        ProductBrowser(state.link.url, viewModel::onPage, viewModel::giveUp, Modifier.fillMaxSize())
    }
}

@Composable
fun LinkContent(
    state: LinkState, onBack: () -> Unit, onMatch: (Food) -> Unit, onByHand: () -> Unit, onSearch: (String) -> Unit, browser: @Composable () -> Unit,
) {
    Screen("From ${state.link.shop}", onBack) {
        Column(Modifier.padding(top = 14.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            if (state.gaveUp) {
                Text("No nutrition table or recipe found on this page yet", Modifier.padding(horizontal = PageGutter), style = MaterialTheme.typography.titleMedium)
                Text(
                    "If the site is asking you something, answer it below. Opening the nutrition section on the page also helps.",
                    Modifier.padding(horizontal = PageGutter), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(Modifier.padding(horizontal = PageGutter, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
                    Text("Reading the page", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (state.matches.isNotEmpty()) {
                Text("Already on your phone", Modifier.padding(start = PageGutter, top = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Card { state.matches.forEach { food -> FoodRow(food, { onMatch(food) }) } }
            }
            if (state.gaveUp) {
                Row(Modifier.padding(horizontal = CardMargin), Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("Type it in", onByHand, Modifier.weight(1f))
                    SecondaryButton("Search", { onSearch(state.product?.name ?: state.link.guessedName.orEmpty()) }, Modifier.weight(1f))
                }
            }
        }
        val shape = MaterialTheme.shapes.large
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = CardMargin).padding(bottom = 12.dp).clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) { browser() }
    }
}

@Serializable
private data class PageText(val title: String?, val text: String, val jsonLd: List<String>)

/**
 * Reads the page. Table cells are joined with tabs first, because shops hide nutrition tables in closed sections that
 * don't appear in the page's visible text.
 */
private const val READ_PAGE = """
(function() {
  var rows = [];
  document.querySelectorAll('table tr').forEach(function(row) {
    var cells = [];
    row.querySelectorAll('th,td').forEach(function(cell) { cells.push(cell.textContent.replace(/\s+/g, ' ').trim()); });
    rows.push(cells.join('\t'));
  });
  var data = [];
  document.querySelectorAll('script[type="application/ld+json"]').forEach(function(s) { data.push(s.textContent); });
  var heading = document.querySelector('h1');
  return {
    title: (heading && heading.textContent.trim()) || document.title,
    text: rows.join('\n') + '\n' + (document.body ? document.body.innerText : ''),
    jsonLd: data
  };
})()
"""

private const val FIRST_LOOK_MS = 400L
private const val LOOK_EVERY_MS = 700L
private const val LOOKS_BEFORE_ASKING = 12

/** The shop's page, shown as it is. Shops check visitors, and a real, visible browser lets the user answer. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ProductBrowser(url: String, onPage: (WebPage) -> Boolean, onSlow: () -> Unit, modifier: Modifier) {
    var view by remember { mutableStateOf<WebView?>(null) }
    LaunchedEffect(view) {
        val web = view ?: return@LaunchedEffect
        delay(FIRST_LOOK_MS)
        var looks = 0
        var done = false
        while (!done) {
            web.evaluateJavascript(READ_PAGE) { result ->
                val page = runCatching { Json.decodeFromString<PageText>(result) }.getOrNull()
                if (page != null && !done) done = onPage(WebPage(page.title, page.text, page.jsonLd))
            }
            if (++looks == LOOKS_BEFORE_ASKING) onSlow()
            delay(LOOK_EVERY_MS)
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(web: WebView, url: String?, favicon: Bitmap?) {
                        view = web
                    }

                    // Keeps product links inside this view instead of jumping to the shop's own app.
                    override fun shouldOverrideUrlLoading(web: WebView, request: WebResourceRequest): Boolean =
                        request.url.scheme != "https" && request.url.scheme != "http"
                }
                loadUrl(url)
            }
        },
        onRelease = { it.destroy() },
    )
}
