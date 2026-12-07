package com.joetr.basil.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.Recipe
import com.joetr.basil.domain.model.RecipeQuery
import com.joetr.basil.domain.model.ShoppingItem
import com.joetr.basil.domain.model.ShoppingListState
import com.joetr.basil.domain.model.ShoppingMeal
import com.joetr.basil.domain.recipe.IngredientQueryParser
import com.joetr.basil.domain.repository.RecipeRepository
import com.joetr.basil.domain.repository.ShoppingListRepository
import com.joetr.basil.domain.usecase.ObserveRecipesUseCase
import com.joetr.basil.feature.recipes.RecipesScreen
import com.joetr.basil.feature.recipes.RecipesViewModel
import com.joetr.basil.feature.recipes.ShoppingListScreen
import com.joetr.basil.feature.recipes.ShoppingViewModel
import com.joetr.basil.ui.theme.BasilTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Test

private class InMemoryShoppingListRepository : ShoppingListRepository {
    private val _state = MutableStateFlow(ShoppingListState())
    private var customCounter = 0

    override fun observeShoppingList(): Flow<ShoppingListState> = _state.asStateFlow()

    override suspend fun toggleRecipe(
        recipe: Recipe,
        ingredientsOverride: List<String>?,
        servingsOverride: Int?,
    ): Boolean {
        val current = _state.value
        return if (current.containsRecipe(recipe.id)) {
            removeRecipe(recipe.id)
            false
        } else {
            addRecipe(recipe, ingredientsOverride, servingsOverride)
            true
        }
    }

    override suspend fun addRecipe(
        recipe: Recipe,
        ingredientsOverride: List<String>?,
        servingsOverride: Int?,
    ) {
        val ingredients = (ingredientsOverride ?: recipe.ingredients).map { it.trim() }.filter { it.isNotEmpty() }
        val meal = ShoppingMeal(
            recipeId = recipe.id,
            title = recipe.title,
            servings = servingsOverride ?: recipe.servings,
        )
        val items = ingredients.mapIndexed { index, raw ->
            ShoppingItem(
                id = "${recipe.id}:$index",
                recipeId = recipe.id,
                recipeTitle = recipe.title,
                rawText = raw,
                searchQuery = IngredientQueryParser.searchQuery(raw),
                store = GroceryStore.TARGET,
            )
        }
        _state.update { state ->
            state.copy(
                meals = state.meals.filterNot { it.recipeId == recipe.id } + meal,
                items = state.items.filterNot { it.recipeId == recipe.id } + items,
            )
        }
    }

    override suspend fun removeRecipe(recipeId: String) {
        _state.update { state ->
            state.copy(
                meals = state.meals.filterNot { it.recipeId == recipeId },
                items = state.items.filterNot { it.recipeId == recipeId },
            )
        }
    }

    override suspend fun addCustomItem(text: String, store: GroceryStore) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val id = "custom:${++customCounter}"
        _state.update { state ->
            state.copy(
                items = state.items + ShoppingItem(
                    id = id,
                    recipeId = ShoppingListState.CUSTOM_RECIPE_ID,
                    recipeTitle = ShoppingListState.CUSTOM_RECIPE_TITLE,
                    rawText = trimmed,
                    searchQuery = IngredientQueryParser.searchQuery(trimmed),
                    store = store,
                ),
            )
        }
    }

    override suspend fun removeItem(itemId: String) {
        _state.update { state -> state.copy(items = state.items.filterNot { it.id == itemId }) }
    }

    override suspend fun restoreItem(item: ShoppingItem, index: Int?) {
        _state.update { state ->
            if (state.items.any { it.id == item.id }) {
                state
            } else {
                val mutable = state.items.toMutableList()
                val insertAt = (index ?: mutable.size).coerceIn(0, mutable.size)
                mutable.add(insertAt, item)
                state.copy(items = mutable)
            }
        }
    }

    override suspend fun setItemStore(itemId: String, store: GroceryStore) {
        _state.update { state ->
            state.copy(
                items = state.items.map { if (it.id == itemId) it.copy(store = store) else it },
            )
        }
    }

    override suspend fun setItemChecked(itemId: String, checked: Boolean) {
        _state.update { state ->
            state.copy(
                items = state.items.map { if (it.id == itemId) it.copy(checked = checked) else it },
            )
        }
    }

    override suspend fun toggleItemChecked(itemId: String) {
        _state.update { state ->
            state.copy(
                items = state.items.map { if (it.id == itemId) it.copy(checked = !it.checked) else it },
            )
        }
    }

    override suspend fun clearChecked() {
        _state.update { state -> state.copy(items = state.items.filterNot { it.checked }) }
    }

    override suspend fun clearAll() {
        _state.value = ShoppingListState()
    }
}

class ShoppingModeDesktopTest {
    private val testRecipes = listOf(
        Recipe(
            id = "r1",
            ownerId = "owner",
            title = "Tomato Soup",
            ingredients = listOf("2 lb ripe tomatoes", "Fresh basil"),
            createdAt = 1L,
            updatedAt = 1L,
        ),
        Recipe(
            id = "r2",
            ownerId = "owner",
            title = "Garlic Pasta",
            ingredients = listOf("12 oz spaghetti"),
            createdAt = 2L,
            updatedAt = 2L,
        ),
    )

    private val testRecipeRepository = object : RecipeRepository {
        override fun observeRecipes(query: RecipeQuery) = flowOf(testRecipes)
        override fun observeRecipe(id: String) = flowOf(testRecipes.find { it.id == id })
        override suspend fun save(recipe: Recipe, syncImmediately: Boolean) = Unit
        override suspend fun delete(id: String) = Unit
        override suspend fun toggleFavourite(id: String) = Unit
        override suspend fun countByOwner(ownerId: String) = testRecipes.size
        override suspend fun getAllByOwner(ownerId: String) = testRecipes
        override suspend fun mergeLocalIntoAccount(localOwnerId: String, accountOwnerId: String) = 0
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun shoppingMode_togglesRecipesIntoWeeklyList() = runDesktopComposeUiTest(width = 390, height = 844) {
        val shoppingRepo = InMemoryShoppingListRepository()
        val shoppingVm = ShoppingViewModel(shoppingRepo)
        val recipesVm = RecipesViewModel(ObserveRecipesUseCase(testRecipeRepository))
        var openedList = false

        setContent {
            BasilTheme(darkTheme = false) {
                RecipesScreen(
                    viewModel = recipesVm,
                    onRecipeClick = {},
                    onAddRecipe = {},
                    shoppingViewModel = shoppingVm,
                    onOpenShoppingList = { openedList = true },
                )
            }
        }
        waitForIdle()

        onNodeWithContentDescription("Enable shopping mode").performClick()
        waitForIdle()

        onNodeWithText("Tomato Soup").performClick()
        waitForIdle()

        onNodeWithText("1 meal · 2 items").assertIsDisplayed()
        onNodeWithText("2 Target · 0 Hy-Vee").assertIsDisplayed()

        onNodeWithText("View list").performClick()
        waitForIdle()
        assertEquals(true, openedList)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun shoppingListScreen_defaultsToTargetAndAllowsHyVeeSelection() = runDesktopComposeUiTest(width = 390, height = 844) {
        val shoppingRepo = InMemoryShoppingListRepository()
        val shoppingVm = ShoppingViewModel(shoppingRepo)

        setContent {
            BasilTheme(darkTheme = false) {
                ShoppingListScreen(
                    viewModel = shoppingVm,
                    onBack = {},
                    onPickRecipes = {},
                )
            }
        }

        // Add recipe via coroutine-safe helper before verifying UI.
        kotlinx.coroutines.runBlocking {
            shoppingVm.addRecipe(testRecipes.first())
        }
        waitForIdle()

        onNodeWithText("Target (2)").assertIsDisplayed()
        onNodeWithText("Hy-Vee (0)").assertIsDisplayed()
        onNodeWithText("Shop next on Target").assertIsDisplayed()

        // Switch the first item to Hy-Vee using its Hy-Vee toggle button.
        onAllNodesWithContentDescription("Assign to Hy-Vee")[1].performClick()
        waitForIdle()

        onNodeWithText("Target (1)").assertIsDisplayed()
        onNodeWithText("Hy-Vee (1)").assertIsDisplayed()
        onNodeWithText("Shop next on Hy-Vee").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun shoppingListScreen_removesRecipeItemAndSupportsUndo() = runDesktopComposeUiTest(width = 390, height = 844) {
        val shoppingRepo = InMemoryShoppingListRepository()
        val shoppingVm = ShoppingViewModel(shoppingRepo)

        setContent {
            BasilTheme(darkTheme = false) {
                ShoppingListScreen(
                    viewModel = shoppingVm,
                    onBack = {},
                    onPickRecipes = {},
                )
            }
        }

        kotlinx.coroutines.runBlocking {
            shoppingVm.addRecipe(testRecipes.first())
        }
        waitForIdle()

        onNodeWithText("Target (2)").assertIsDisplayed()

        // Remove an already-owned ingredient from the recipe while keeping the meal.
        onNodeWithContentDescription("Remove Fresh basil").performClick()
        waitForIdle()

        onNodeWithText("Target (1)").assertIsDisplayed()
        onNodeWithText("MEALS THIS WEEK (1)").assertIsDisplayed()
        onNodeWithText("Removed Fresh basil").assertIsDisplayed()

        // Undo restores the removed ingredient.
        onNodeWithText("Undo").performClick()
        waitForIdle()

        onNodeWithText("Target (2)").assertIsDisplayed()
    }
}
