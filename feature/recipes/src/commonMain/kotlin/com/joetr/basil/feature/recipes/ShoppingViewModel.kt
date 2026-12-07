package com.joetr.basil.feature.recipes

import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.Recipe
import com.joetr.basil.domain.model.ShoppingItem
import com.joetr.basil.domain.model.ShoppingListState
import com.joetr.basil.domain.repository.ShoppingListRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

public class ShoppingViewModel(
    private val repository: ShoppingListRepository,
) {
    public val shoppingList: Flow<ShoppingListState> = repository.observeShoppingList()

    private val _shoppingMode = MutableStateFlow(false)
    public val shoppingMode: StateFlow<Boolean> = _shoppingMode.asStateFlow()

    public fun setShoppingMode(enabled: Boolean) {
        _shoppingMode.value = enabled
    }

    public fun toggleShoppingMode() {
        _shoppingMode.update { !it }
    }

    public suspend fun toggleRecipe(
        recipe: Recipe,
        ingredientsOverride: List<String>? = null,
        servingsOverride: Int? = null,
    ): Boolean = repository.toggleRecipe(
        recipe = recipe,
        ingredientsOverride = ingredientsOverride,
        servingsOverride = servingsOverride,
    )

    public suspend fun addRecipe(
        recipe: Recipe,
        ingredientsOverride: List<String>? = null,
        servingsOverride: Int? = null,
    ) = repository.addRecipe(
        recipe = recipe,
        ingredientsOverride = ingredientsOverride,
        servingsOverride = servingsOverride,
    )

    public suspend fun removeRecipe(recipeId: String) = repository.removeRecipe(recipeId)

    public suspend fun addCustomItem(
        text: String,
        store: GroceryStore = GroceryStore.TARGET,
    ) = repository.addCustomItem(text = text, store = store)

    public suspend fun removeItem(itemId: String) = repository.removeItem(itemId)

    public suspend fun restoreItem(item: ShoppingItem, index: Int? = null) =
        repository.restoreItem(item = item, index = index)

    public suspend fun setItemStore(itemId: String, store: GroceryStore) =
        repository.setItemStore(itemId = itemId, store = store)

    public suspend fun setItemChecked(itemId: String, checked: Boolean) =
        repository.setItemChecked(itemId = itemId, checked = checked)

    public suspend fun toggleItemChecked(itemId: String) = repository.toggleItemChecked(itemId)

    public suspend fun clearChecked() = repository.clearChecked()

    public suspend fun clearAll() = repository.clearAll()
}
