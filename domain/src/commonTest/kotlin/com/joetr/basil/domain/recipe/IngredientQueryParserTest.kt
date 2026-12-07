package com.joetr.basil.domain.recipe

import kotlin.test.Test
import kotlin.test.assertEquals

class IngredientQueryParserTest {
    @Test
    fun splitIngredient_extractsQuantityAndUnit() {
        assertEquals("2 lb" to "ripe tomatoes", IngredientQueryParser.splitIngredient("2 lb ripe tomatoes"))
        assertEquals("1/2 cup" to "olive oil", IngredientQueryParser.splitIngredient("1/2 cup olive oil"))
        assertEquals(null to "Fresh basil", IngredientQueryParser.splitIngredient("Fresh basil"))
    }

    @Test
    fun searchQuery_dropsQuantitiesUnitsParensAndPrepNotes() {
        assertEquals("ripe tomatoes", IngredientQueryParser.searchQuery("2 lb ripe tomatoes"))
        assertEquals("yellow onion", IngredientQueryParser.searchQuery("1 yellow onion, diced"))
        assertEquals("butter", IngredientQueryParser.searchQuery("4 pounds butter (unsalted), softened"))
        assertEquals("garlic", IngredientQueryParser.searchQuery("3 cloves garlic, minced"))
        assertEquals("Fresh basil", IngredientQueryParser.searchQuery("Fresh basil"))
    }
}
