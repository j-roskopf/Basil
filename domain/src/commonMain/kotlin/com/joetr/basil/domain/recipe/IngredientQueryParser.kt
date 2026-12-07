package com.joetr.basil.domain.recipe

public object IngredientQueryParser {
    private val splitQuantityRegex = Regex(
        pattern = """^(\d+(?:[./]\d+)?(?:\s*[-–]\s*\d+(?:[./]\d+)?)?\s*(?:g|kg|ml|l|oz|lb|tsp|tbsp|cups?|cans?|cloves?|pcs?|tbsp\.?|tsp\.?)?)\s+(.+)$""",
        option = RegexOption.IGNORE_CASE,
    )

    private val leadingQuantityRegex = Regex(
        pattern = """^(?:\d+(?:[./]\d+)?(?:\s*[-–]\s*\d+(?:[./]\d+)?)?|[¼½¾⅓⅔⅕⅖⅗⅘⅙⅚⅛⅜⅝⅞]+)\s*""",
    )

    private val leadingUnitRegex = Regex(
        pattern = """^(?:pounds?|lbs?|ounces?|oz\.?|grams?|kilograms?|kgs?|milliliters?|liters?|mls?|""" +
            """teaspoons?|tablespoons?|tsps?|tbsps?|tbs\.?|cups?|cans?|cloves?|pieces?|pcs?|""" +
            """pinches?|dashes?|packages?|pkgs?|sticks?|bunches?|slices?|heads?|""" +
            """quarts?|qts?|pints?|pts?|gallons?|gals?|fluid\s+ounces?|fl\.?\s*oz\.?|""" +
            """kg|ml|tsp|tbsp|g|l)\.?\s+""",
        option = RegexOption.IGNORE_CASE,
    )

    /** Splits an ingredient line into an optional leading quantity+unit and the remaining text. */
    public fun splitIngredient(raw: String): Pair<String?, String> {
        val match = splitQuantityRegex.find(raw.trim())
        return if (match != null) {
            match.groupValues[1] to match.groupValues[2]
        } else {
            null to raw
        }
    }

    /** Ingredient name suitable for grocery search (drops quantities, units, and prep notes). */
    public fun searchQuery(raw: String, rest: String = splitIngredient(raw).second): String {
        var query = rest.ifBlank { raw }.trim()
        query = query.replace(Regex("""\([^)]*\)"""), " ")
        query = query.substringBefore(',').trim()
        var previous: String
        do {
            previous = query
            query = leadingQuantityRegex.replace(query, "").trim()
            query = leadingUnitRegex.replace(query, "").trim()
        } while (query != previous)
        query = query.replace(Regex("""\s+"""), " ").trim()
        return query.ifBlank { raw.trim() }
    }
}
