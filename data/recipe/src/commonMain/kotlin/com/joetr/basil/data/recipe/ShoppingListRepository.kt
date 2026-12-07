package com.joetr.basil.data.recipe

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.joetr.basil.db.BasilDatabase
import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.Recipe
import com.joetr.basil.domain.model.ShoppingItem
import com.joetr.basil.domain.model.ShoppingListState
import com.joetr.basil.domain.model.ShoppingMeal
import com.joetr.basil.domain.recipe.IngredientQueryParser
import com.joetr.basil.domain.repository.ShoppingListRepository
import com.joetr.basil.platform.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

public class DefaultShoppingListRepository(
    private val database: BasilDatabase,
    scope: CoroutineScope,
) : ShoppingListRepository {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val mutex = Mutex()
    private val _state = MutableStateFlow(ShoppingListState())
    private var loaded = false

    init {
        scope.launch {
            mutex.withLock {
                ensureLoadedLocked()
            }
        }
    }

    override fun observeShoppingList(): Flow<ShoppingListState> = _state.asStateFlow()

    override suspend fun toggleRecipe(
        recipe: Recipe,
        ingredientsOverride: List<String>?,
        servingsOverride: Int?,
    ): Boolean {
        var added = false
        updateState { current ->
            if (current.containsRecipe(recipe.id)) {
                added = false
                removeRecipeFromState(current, recipe.id)
            } else {
                added = true
                addRecipeToState(current, recipe, ingredientsOverride, servingsOverride)
            }
        }
        return added
    }

    override suspend fun addRecipe(
        recipe: Recipe,
        ingredientsOverride: List<String>?,
        servingsOverride: Int?,
    ) {
        updateState { current ->
            val cleaned = removeRecipeFromState(current, recipe.id)
            addRecipeToState(cleaned, recipe, ingredientsOverride, servingsOverride)
        }
    }

    override suspend fun removeRecipe(recipeId: String) {
        updateState { current ->
            removeRecipeFromState(current, recipeId)
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun addCustomItem(
        text: String,
        store: GroceryStore,
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        updateState { current ->
            val item = ShoppingItem(
                id = "custom:${Uuid.random()}",
                recipeId = ShoppingListState.CUSTOM_RECIPE_ID,
                recipeTitle = ShoppingListState.CUSTOM_RECIPE_TITLE,
                rawText = trimmed,
                searchQuery = IngredientQueryParser.searchQuery(trimmed),
                store = store,
                checked = false,
            )
            current.copy(items = current.items + item)
        }
    }

    override suspend fun removeItem(itemId: String) {
        updateState { current ->
            current.copy(items = current.items.filterNot { it.id == itemId })
        }
    }

    override suspend fun restoreItem(item: ShoppingItem, index: Int?) {
        updateState { current ->
            if (current.items.any { it.id == item.id }) {
                current
            } else {
                val mutable = current.items.toMutableList()
                val insertAt = (index ?: mutable.size).coerceIn(0, mutable.size)
                mutable.add(insertAt, item)
                current.copy(items = mutable)
            }
        }
    }

    override suspend fun setItemStore(itemId: String, store: GroceryStore) {
        updateState { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item.id == itemId) item.copy(store = store) else item
                },
            )
        }
    }

    override suspend fun setItemChecked(itemId: String, checked: Boolean) {
        updateState { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item.id == itemId) item.copy(checked = checked) else item
                },
            )
        }
    }

    override suspend fun toggleItemChecked(itemId: String) {
        updateState { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item.id == itemId) item.copy(checked = !item.checked) else item
                },
            )
        }
    }

    override suspend fun clearChecked() {
        updateState { current ->
            current.copy(items = current.items.filterNot { it.checked })
        }
    }

    override suspend fun clearAll() {
        updateState { ShoppingListState() }
    }

    private fun addRecipeToState(
        current: ShoppingListState,
        recipe: Recipe,
        ingredientsOverride: List<String>?,
        servingsOverride: Int?,
    ): ShoppingListState {
        val ingredients = (ingredientsOverride ?: recipe.ingredients)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val meal = ShoppingMeal(
            recipeId = recipe.id,
            title = recipe.title,
            imageUrl = recipe.imageUrl,
            localImageId = recipe.localImageId,
            servings = servingsOverride ?: recipe.servings,
            addedAt = currentTimeMillis(),
        )
        val newItems = ingredients.mapIndexed { index, raw ->
            ShoppingItem(
                id = "${recipe.id}:$index",
                recipeId = recipe.id,
                recipeTitle = recipe.title,
                rawText = raw,
                searchQuery = IngredientQueryParser.searchQuery(raw),
                store = GroceryStore.TARGET,
                checked = false,
            )
        }
        return current.copy(
            meals = current.meals + meal,
            items = current.items + newItems,
        )
    }

    private fun removeRecipeFromState(
        current: ShoppingListState,
        recipeId: String,
    ): ShoppingListState = current.copy(
        meals = current.meals.filterNot { it.recipeId == recipeId },
        items = current.items.filterNot { it.recipeId == recipeId },
    )

    private suspend fun updateState(transform: (ShoppingListState) -> ShoppingListState) {
        mutex.withLock {
            ensureLoadedLocked()
            val updated = transform(_state.value)
            val encoded = json.encodeToString(ShoppingListState.serializer(), updated)
            withContext(Dispatchers.Default) {
                database.recipesQueries.upsertSetting(SHOPPING_LIST_KEY, encoded)
            }
            _state.value = updated
        }
    }

    private suspend fun ensureLoadedLocked() {
        if (loaded) return
        val stored = withContext(Dispatchers.Default) {
            database.recipesQueries.selectSetting(SHOPPING_LIST_KEY).awaitAsOneOrNull()
        }
        if (!stored.isNullOrBlank()) {
            _state.value = runCatching {
                json.decodeFromString(ShoppingListState.serializer(), stored)
            }.getOrElse { ShoppingListState() }
        }
        loaded = true
    }

    private companion object {
        const val SHOPPING_LIST_KEY = "weekly_shopping_list"
    }
}
