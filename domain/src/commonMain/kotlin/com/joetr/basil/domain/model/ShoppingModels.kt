package com.joetr.basil.domain.model

import kotlinx.serialization.Serializable

@Serializable
public enum class GroceryStore(public val displayName: String) {
    TARGET("Target"),
    HY_VEE("Hy-Vee"),
}

@Serializable
public data class ShoppingMeal(
    val recipeId: String,
    val title: String,
    val imageUrl: String? = null,
    val localImageId: String? = null,
    val servings: Int? = null,
    val addedAt: Long = 0L,
)

@Serializable
public data class ShoppingItem(
    val id: String,
    val recipeId: String,
    val recipeTitle: String,
    val rawText: String,
    val searchQuery: String,
    val store: GroceryStore = GroceryStore.TARGET,
    val checked: Boolean = false,
)

@Serializable
public data class ShoppingListState(
    val meals: List<ShoppingMeal> = emptyList(),
    val items: List<ShoppingItem> = emptyList(),
) {
    public val mealRecipeIds: Set<String>
        get() = meals.mapTo(mutableSetOf()) { it.recipeId }

    public val isEmpty: Boolean
        get() = meals.isEmpty() && items.isEmpty()

    public val remainingCount: Int
        get() = items.count { !it.checked }

    public val checkedCount: Int
        get() = items.count { it.checked }

    public fun containsRecipe(recipeId: String): Boolean =
        meals.any { it.recipeId == recipeId }

    public fun remainingCountFor(store: GroceryStore): Int =
        items.count { !it.checked && it.store == store }

    public fun totalCountFor(store: GroceryStore): Int =
        items.count { it.store == store }

    public fun nextUncheckedFor(store: GroceryStore): ShoppingItem? =
        items.firstOrNull { !it.checked && it.store == store }

    public fun itemsFor(store: GroceryStore?): List<ShoppingItem> =
        if (store == null) items else items.filter { it.store == store }

    public companion object {
        public const val CUSTOM_RECIPE_ID: String = "__custom__"
        public const val CUSTOM_RECIPE_TITLE: String = "Extras"
    }
}
