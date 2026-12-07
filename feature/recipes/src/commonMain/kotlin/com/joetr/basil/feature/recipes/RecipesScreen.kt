package com.joetr.basil.feature.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.RecipeQuery
import com.joetr.basil.domain.model.RecipeSort
import com.joetr.basil.domain.model.ShoppingListState
import com.joetr.basil.domain.usecase.ObserveRecipesUseCase
import com.joetr.basil.platform.hapticSuccess
import com.joetr.basil.ui.components.CircularCheck
import com.joetr.basil.ui.components.EmptyState
import com.joetr.basil.ui.components.HairlineDivider
import com.joetr.basil.ui.components.PillButton
import com.joetr.basil.ui.components.RecipeGridCard
import com.joetr.basil.ui.components.RecipeListRow
import com.joetr.basil.ui.components.ScreenTitleRow
import com.joetr.basil.ui.components.SearchField
import com.joetr.basil.ui.components.hostFromUrl
import com.joetr.basil.ui.icons.BasilIcon
import com.joetr.basil.ui.icons.BasilIcons
import com.joetr.basil.ui.theme.BasilRadii
import com.joetr.basil.ui.theme.BasilSpacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

public class RecipesViewModel(
    private val observeRecipes: ObserveRecipesUseCase,
) {
    private val _query = MutableStateFlow(RecipeQuery())
    public val query: StateFlow<RecipeQuery> = _query.asStateFlow()
    public val recipes = _query.flatMapLatest { observeRecipes(it) }

    public fun setSearch(value: String) {
        _query.update { it.copy(search = value) }
    }

    public fun toggleFavouritesOnly() {
        _query.update { it.copy(favouritesOnly = !it.favouritesOnly) }
    }

    public fun setSort(sort: RecipeSort) {
        _query.update { it.copy(sort = sort) }
    }
}

@Composable
public fun RecipesScreen(
    viewModel: RecipesViewModel,
    onRecipeClick: (String) -> Unit,
    onAddRecipe: () -> Unit,
    modifier: Modifier = Modifier,
    detailOpenRecipeId: String? = null,
    shoppingViewModel: ShoppingViewModel? = null,
    onOpenShoppingList: (() -> Unit)? = null,
) {
    val recipes by viewModel.recipes.collectAsState(initial = emptyList())
    val query by viewModel.query.collectAsState()
    val shoppingState = shoppingViewModel
        ?.shoppingList
        ?.collectAsState(initial = ShoppingListState())
        ?.value ?: ShoppingListState()
    val shoppingMode = shoppingViewModel
        ?.shoppingMode
        ?.collectAsState()
        ?.value ?: false
    val scope = rememberCoroutineScope()

    fun sharedRecipeId(recipeId: String): String? =
        if (detailOpenRecipeId == null && !shoppingMode) recipeId else null

    BoxWithConstraints(modifier.fillMaxSize()) {
            val phoneLayout = maxWidth < 600.dp
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.padding(horizontal = BasilSpacing.gutter)) {
                    Spacer(Modifier.height(BasilSpacing.lg))
                    ScreenTitleRow(
                        title = if (phoneLayout) "All" else "Recipes",
                        onAdd = onAddRecipe,
                        trailingActions = if (shoppingViewModel != null) {
                            {
                                ShoppingModeToggleButton(
                                    active = shoppingMode,
                                    mealCount = shoppingState.meals.size,
                                    onClick = shoppingViewModel::toggleShoppingMode,
                                )
                            }
                        } else {
                            null
                        },
                    )
                    if (!phoneLayout) {
                        Spacer(Modifier.height(BasilSpacing.sm))
                        Text(
                            if (recipes.isEmpty()) {
                                "Your personal recipe library"
                            } else {
                                "${recipes.size} recipes"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SearchField(
                        value = query.search,
                        onValueChange = viewModel::setSearch,
                        placeholder = "Search recipes",
                        modifier = Modifier.padding(vertical = BasilSpacing.lg),
                    )
                    if (shoppingMode) {
                        Text(
                            "Tap recipes to add their ingredients to this week's list.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = BasilSpacing.sm),
                        )
                    }
                    if (!phoneLayout) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            com.joetr.basil.ui.components.Chip("Favourites", query.favouritesOnly, onClick = viewModel::toggleFavouritesOnly)
                            com.joetr.basil.ui.components.Chip(
                                "Recent",
                                query.sort == RecipeSort.UPDATED_DESC,
                                onClick = { viewModel.setSort(RecipeSort.UPDATED_DESC) },
                            )
                            com.joetr.basil.ui.components.Chip(
                                "A–Z",
                                query.sort == RecipeSort.TITLE_ASC,
                                onClick = { viewModel.setSort(RecipeSort.TITLE_ASC) },
                            )
                        }
                    }
                    Spacer(Modifier.height(if (phoneLayout) BasilSpacing.md else BasilSpacing.lg))
                }

                if (recipes.isEmpty()) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(
                            title = if (query.search.isBlank()) "No recipes yet" else "No matches",
                            body = if (query.search.isBlank()) {
                                "Import from a URL or create one manually."
                            } else {
                                "Try a different search term."
                            },
                        )
                    }
                } else if (phoneLayout) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = BasilSpacing.gutter,
                            end = BasilSpacing.gutter,
                            bottom = BasilSpacing.xl,
                        ),
                    ) {
                        items(recipes, key = { it.id }) { recipe ->
                            val inList = shoppingState.containsRecipe(recipe.id)
                            val handleClick: () -> Unit = {
                                if (shoppingMode) {
                                    scope.launch {
                                        val added = shoppingViewModel.toggleRecipe(recipe)
                                        if (added) hapticSuccess()
                                    }
                                } else {
                                    onRecipeClick(recipe.id)
                                }
                            }
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (shoppingMode) {
                                        CircularCheck(
                                            checked = inList,
                                            modifier = Modifier
                                                .clickable(onClick = handleClick)
                                                .semantics {
                                                    contentDescription = if (inList) {
                                                        "Remove ${recipe.title} from shopping list"
                                                    } else {
                                                        "Add ${recipe.title} to shopping list"
                                                    }
                                                },
                                        )
                                        Spacer(Modifier.width(BasilSpacing.md))
                                    }
                                    RecipeListRow(
                                        title = recipe.title,
                                        description = recipe.description,
                                        minutes = recipe.cookMinutes ?: recipe.prepMinutes,
                                        category = recipe.tags.firstOrNull(),
                                        sourceHost = hostFromUrl(recipe.sourceUrl),
                                        recipeId = sharedRecipeId(recipe.id),
                                        imageUrl = recipe.imageUrl,
                                        imageModel = recipe.localImageId?.let { "local-image://$it" },
                                        onClick = handleClick,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                HairlineDivider(Modifier.padding(start = if (shoppingMode) 124.dp else 88.dp))
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        columns = GridCells.Adaptive(220.dp),
                        contentPadding = PaddingValues(
                            start = BasilSpacing.gutter,
                            end = BasilSpacing.gutter,
                            bottom = BasilSpacing.xl,
                        ),
                        verticalArrangement = Arrangement.spacedBy(BasilSpacing.xl),
                        horizontalArrangement = Arrangement.spacedBy(BasilSpacing.lg),
                    ) {
                        items(recipes, key = { it.id }) { recipe ->
                            val inList = shoppingState.containsRecipe(recipe.id)
                            val handleClick: () -> Unit = {
                                if (shoppingMode) {
                                    scope.launch {
                                        val added = shoppingViewModel.toggleRecipe(recipe)
                                        if (added) hapticSuccess()
                                    }
                                } else {
                                    onRecipeClick(recipe.id)
                                }
                            }
                            Box {
                                RecipeGridCard(
                                    title = recipe.title,
                                    subtitle = listOfNotNull(
                                        (recipe.cookMinutes ?: recipe.prepMinutes)?.let { "$it min" },
                                        recipe.tags.firstOrNull(),
                                        hostFromUrl(recipe.sourceUrl),
                                    ).joinToString(" · ").ifBlank { null },
                                    recipeId = sharedRecipeId(recipe.id),
                                    imageUrl = recipe.imageUrl,
                                    imageModel = recipe.localImageId?.let { "local-image://$it" },
                                    onClick = handleClick,
                                )
                                if (shoppingMode) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(BasilSpacing.sm)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularCheck(checked = inList)
                                    }
                                }
                            }
                        }
                    }
                }

                if (shoppingViewModel != null && (shoppingMode || !shoppingState.isEmpty)) {
                    ShoppingSummaryBar(
                        state = shoppingState,
                        shoppingMode = shoppingMode,
                        onOpenList = { onOpenShoppingList?.invoke() },
                        onDoneShoppingMode = { shoppingViewModel.setShoppingMode(false) },
                    )
                }
            }
    }
}

@Composable
private fun ShoppingModeToggleButton(
    active: Boolean,
    mealCount: Int,
    onClick: () -> Unit,
) {
    val bg = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val label = when {
        active -> "Shopping"
        mealCount > 0 -> "Shop · $mealCount"
        else -> "Shop"
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(BasilRadii.chip))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = BasilSpacing.md, vertical = 6.dp)
            .semantics {
                contentDescription = if (active) "Disable shopping mode" else "Enable shopping mode"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasilIcon(BasilIcons.Bag, tint = fg, size = 15.dp, strokeWidth = 1.7.dp)
        Text(label, color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ShoppingSummaryBar(
    state: ShoppingListState,
    shoppingMode: Boolean,
    onOpenList: () -> Unit,
    onDoneShoppingMode: () -> Unit,
) {
    val mealCount = state.meals.size
    val itemCount = state.remainingCount
    val targetRemaining = state.remainingCountFor(GroceryStore.TARGET)
    val hyVeeRemaining = state.remainingCountFor(GroceryStore.HY_VEE)
    val mealText = if (mealCount == 1) "1 meal" else "$mealCount meals"
    val itemText = if (itemCount == 1) "1 item" else "$itemCount items"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = BasilSpacing.gutter, vertical = BasilSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BasilSpacing.md),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        state.isEmpty -> "Weekly shopping list"
                        mealCount > 0 -> "$mealText · $itemText"
                        else -> itemText
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    when {
                        state.isEmpty -> "Tap recipes above to plan the week"
                        else -> "$targetRemaining Target · $hyVeeRemaining Hy-Vee"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (shoppingMode) {
                Text(
                    "Done",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(BasilRadii.chip))
                        .clickable(onClick = onDoneShoppingMode)
                        .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.sm),
                )
            }
            PillButton(
                text = "View list",
                onClick = onOpenList,
                tonal = state.isEmpty,
            )
        }
    }
}
