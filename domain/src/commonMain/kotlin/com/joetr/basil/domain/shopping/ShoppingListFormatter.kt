package com.joetr.basil.domain.shopping

import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.ShoppingListState

public object ShoppingListFormatter {
    /**
     * Formats the weekly shopping list for copying or sharing, grouped by store.
     * Prefers remaining (unchecked) items; falls back to all items if every item in scope is checked.
     */
    public fun formatForShare(
        state: ShoppingListState,
        storeFilter: GroceryStore? = null,
    ): String {
        val scoped = state.itemsFor(storeFilter)
        if (scoped.isEmpty()) return ""

        val unchecked = scoped.filterNot { it.checked }
        val itemsToExport = if (unchecked.isNotEmpty()) unchecked else scoped
        val stores = if (storeFilter != null) listOf(storeFilter) else GroceryStore.entries

        return buildString {
            val heading = when (storeFilter) {
                null -> "Weekly Shopping List"
                GroceryStore.TARGET -> "Target Shopping List"
                GroceryStore.HY_VEE -> "Hy-Vee Shopping List"
            }
            appendLine(heading)

            val mealTitles = state.meals.map { it.title }.filter { it.isNotBlank() }
            if (mealTitles.isNotEmpty()) {
                appendLine("Meals: ${mealTitles.joinToString(", ")}")
            }

            stores.forEach { store ->
                val storeItems = itemsToExport.filter { it.store == store }
                if (storeItems.isEmpty()) return@forEach
                appendLine()
                appendLine("${store.displayName} (${storeItems.size})")
                storeItems.forEach { item ->
                    val prefix = if (item.checked) "[x]" else "[ ]"
                    appendLine("- $prefix ${item.rawText}")
                }
            }
        }.trimEnd()
    }
}
