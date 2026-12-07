package com.joetr.basil.data.recipe

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.joetr.basil.database.basilDatabaseFromDriver
import com.joetr.basil.db.BasilDatabase
import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.Recipe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DefaultShoppingListRepositoryTest {
    private val sampleRecipe = Recipe(
        id = "recipe-soup",
        ownerId = "owner",
        title = "Tomato Soup",
        servings = 4,
        ingredients = listOf("2 lb ripe tomatoes", "1 yellow onion, diced", "Fresh basil"),
        createdAt = 1L,
        updatedAt = 1L,
    )

    @Test
    fun defaultsItemsToTarget_allowsPerItemHyVeeOverride_andPersistsAcrossRestarts() = runBlocking {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        BasilDatabase.Schema.create(driver).await()
        val database = basilDatabaseFromDriver(driver)

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val repo1 = DefaultShoppingListRepository(database, scope1)
            val added = repo1.toggleRecipe(sampleRecipe)
            assertTrue(added)

            val afterAdd = repo1.observeShoppingList().first()
            assertEquals(1, afterAdd.meals.size)
            assertEquals(3, afterAdd.items.size)
            assertTrue(afterAdd.items.all { it.store == GroceryStore.TARGET })
            assertEquals("ripe tomatoes", afterAdd.items[0].searchQuery)
            assertEquals("yellow onion", afterAdd.items[1].searchQuery)

            val basilItem = afterAdd.items[2]
            repo1.setItemStore(basilItem.id, GroceryStore.HY_VEE)
            repo1.setItemChecked(afterAdd.items[0].id, true)
            repo1.addCustomItem("Paper towels", GroceryStore.TARGET)
        } finally {
            scope1.cancel()
        }

        // Simulate app restart with a fresh repository instance reading from the same database.
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val repo2 = DefaultShoppingListRepository(database, scope2)
            val reloaded = repo2.observeShoppingList().first { it.meals.isNotEmpty() }
            assertEquals(1, reloaded.meals.size)
            assertEquals(4, reloaded.items.size)
            assertEquals(GroceryStore.HY_VEE, reloaded.items.first { it.rawText == "Fresh basil" }.store)
            assertTrue(reloaded.items.first { it.rawText == "2 lb ripe tomatoes" }.checked)
            assertEquals(1, reloaded.remainingCountFor(GroceryStore.HY_VEE))
            assertEquals(2, reloaded.remainingCountFor(GroceryStore.TARGET))

            // Removing an individual recipe ingredient keeps the meal and other items, and restoreItem puts it back.
            val onion = reloaded.items.first { it.rawText == "1 yellow onion, diced" }
            val onionIndex = reloaded.items.indexOf(onion)
            repo2.removeItem(onion.id)
            val afterItemRemove = repo2.observeShoppingList().first()
            assertEquals(1, afterItemRemove.meals.size)
            assertEquals(3, afterItemRemove.items.size)
            assertTrue(afterItemRemove.items.none { it.id == onion.id })

            repo2.restoreItem(onion, onionIndex)
            val afterRestore = repo2.observeShoppingList().first()
            assertEquals(4, afterRestore.items.size)
            assertEquals(onion.id, afterRestore.items[onionIndex].id)

            // Toggling recipe again removes its meal and recipe items while keeping custom items.
            val toggledAgain = repo2.toggleRecipe(sampleRecipe)
            assertFalse(toggledAgain)
            val afterRemove = repo2.observeShoppingList().first()
            assertTrue(afterRemove.meals.isEmpty())
            assertEquals(1, afterRemove.items.size)
            assertEquals("Paper towels", afterRemove.items.single().rawText)

            repo2.clearAll()
            assertTrue(repo2.observeShoppingList().first().isEmpty)
        } finally {
            scope2.cancel()
        }
    }
}
