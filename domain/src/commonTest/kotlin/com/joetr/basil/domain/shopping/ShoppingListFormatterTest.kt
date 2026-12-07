package com.joetr.basil.domain.shopping

import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.ShoppingItem
import com.joetr.basil.domain.model.ShoppingListState
import com.joetr.basil.domain.model.ShoppingMeal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShoppingListFormatterTest {
    private val sampleState = ShoppingListState(
        meals = listOf(
            ShoppingMeal(recipeId = "r1", title = "Tomato Soup"),
            ShoppingMeal(recipeId = "r2", title = "Garlic Pasta"),
        ),
        items = listOf(
            ShoppingItem(
                id = "r1:0",
                recipeId = "r1",
                recipeTitle = "Tomato Soup",
                rawText = "2 lb ripe tomatoes",
                searchQuery = "ripe tomatoes",
                store = GroceryStore.TARGET,
                checked = false,
            ),
            ShoppingItem(
                id = "r1:1",
                recipeId = "r1",
                recipeTitle = "Tomato Soup",
                rawText = "Fresh basil",
                searchQuery = "Fresh basil",
                store = GroceryStore.HY_VEE,
                checked = false,
            ),
            ShoppingItem(
                id = "r2:0",
                recipeId = "r2",
                recipeTitle = "Garlic Pasta",
                rawText = "Olive oil",
                searchQuery = "Olive oil",
                store = GroceryStore.TARGET,
                checked = true,
            ),
        ),
    )

    @Test
    fun formatForShare_splitsByStoreAndPrefersUncheckedItems() {
        val text = ShoppingListFormatter.formatForShare(sampleState)
        assertTrue(text.contains("Weekly Shopping List"))
        assertTrue(text.contains("Meals: Tomato Soup, Garlic Pasta"))
        assertTrue(text.contains("Target (1)"))
        assertTrue(text.contains("- [ ] 2 lb ripe tomatoes"))
        assertTrue(text.contains("Hy-Vee (1)"))
        assertTrue(text.contains("- [ ] Fresh basil"))
        assertFalse(text.contains("Olive oil"))
    }

    @Test
    fun formatForShare_singleStoreFilter() {
        val text = ShoppingListFormatter.formatForShare(sampleState, GroceryStore.HY_VEE)
        assertTrue(text.contains("Hy-Vee Shopping List"))
        assertTrue(text.contains("- [ ] Fresh basil"))
        assertFalse(text.contains("Target"))
        assertFalse(text.contains("tomatoes"))
    }

    @Test
    fun formatForShare_fallsBackToCheckedWhenAllChecked() {
        val allChecked = sampleState.copy(items = sampleState.items.map { it.copy(checked = true) })
        val text = ShoppingListFormatter.formatForShare(allChecked, GroceryStore.TARGET)
        assertTrue(text.contains("Target (2)"))
        assertTrue(text.contains("- [x] 2 lb ripe tomatoes"))
        assertTrue(text.contains("- [x] Olive oil"))
    }

    @Test
    fun shoppingListState_guidedNextUncheckedPerStore() {
        assertEquals("r1:0", sampleState.nextUncheckedFor(GroceryStore.TARGET)?.id)
        assertEquals("r1:1", sampleState.nextUncheckedFor(GroceryStore.HY_VEE)?.id)
        assertEquals(1, sampleState.remainingCountFor(GroceryStore.TARGET))
        assertEquals(1, sampleState.remainingCountFor(GroceryStore.HY_VEE))
        assertEquals(2, sampleState.remainingCount)
        assertEquals(1, sampleState.checkedCount)
    }
}
