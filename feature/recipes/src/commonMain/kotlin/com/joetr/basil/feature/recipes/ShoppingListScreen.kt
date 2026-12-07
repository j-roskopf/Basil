package com.joetr.basil.feature.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.joetr.basil.domain.model.GroceryStore
import com.joetr.basil.domain.model.ShoppingItem
import com.joetr.basil.domain.model.ShoppingListState
import com.joetr.basil.domain.model.ShoppingMeal
import com.joetr.basil.domain.recipe.IngredientQueryParser
import com.joetr.basil.domain.shopping.ShoppingListFormatter
import com.joetr.basil.platform.copyText
import com.joetr.basil.platform.hapticSuccess
import com.joetr.basil.platform.hyVeeSearchUrl
import com.joetr.basil.platform.openUrl
import com.joetr.basil.platform.shareText
import com.joetr.basil.platform.targetSearchUrl
import com.joetr.basil.ui.components.BasilAlertDialog
import com.joetr.basil.ui.components.BasilConfirmDialog
import com.joetr.basil.ui.components.CircleIconButton
import com.joetr.basil.ui.components.CircularCheck
import com.joetr.basil.ui.components.DialogActionButton
import com.joetr.basil.ui.components.DialogActionItem
import com.joetr.basil.ui.components.EmptyState
import com.joetr.basil.ui.components.HairlineDivider
import com.joetr.basil.ui.components.PillButton
import com.joetr.basil.ui.components.RecipeImage
import com.joetr.basil.ui.icons.BasilIcon
import com.joetr.basil.ui.icons.BasilIcons
import com.joetr.basil.ui.icons.HyVeeMark
import com.joetr.basil.ui.icons.TargetMark
import com.joetr.basil.ui.layout.BasilContentWidth
import com.joetr.basil.ui.layout.basilSafeArea
import com.joetr.basil.ui.theme.BasilRadii
import com.joetr.basil.ui.theme.BasilSpacing
import kotlinx.coroutines.launch

@Composable
public fun ShoppingListScreen(
    viewModel: ShoppingViewModel,
    onBack: () -> Unit,
    onPickRecipes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.shoppingList.collectAsState(initial = ShoppingListState())
    val scope = rememberCoroutineScope()
    var storeFilter by remember { mutableStateOf<GroceryStore?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var customItemInput by remember { mutableStateOf("") }
    var customItemStore by remember { mutableStateOf(GroceryStore.TARGET) }
    var lastRemovedItem by remember { mutableStateOf<Pair<ShoppingItem, Int>?>(null) }
    val lastShoppedByStore = remember { mutableStateMapOf<GroceryStore, ShoppingItem>() }

    val removeItemWithUndo: (ShoppingItem) -> Unit = { item ->
        val index = state.items.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: state.items.size
        lastRemovedItem = item to index
        scope.launch { viewModel.removeItem(item.id) }
    }

    val filteredItems = remember(state, storeFilter) { state.itemsFor(storeFilter) }
    val uncheckedItems = remember(filteredItems) { filteredItems.filterNot { it.checked } }
    val checkedItems = remember(filteredItems) { filteredItems.filter { it.checked } }

    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .basilSafeArea(),
    ) {
        BasilContentWidth(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                ShoppingTopBar(
                    hasContent = !state.isEmpty,
                    hasItems = state.items.isNotEmpty(),
                    hasChecked = state.checkedCount > 0,
                    showMenu = showMenu,
                    onShowMenuChange = { showMenu = it },
                    onBack = onBack,
                    onShare = { showShareDialog = true },
                    onClearChecked = { scope.launch { viewModel.clearChecked() } },
                    onClearAll = { showClearConfirm = true },
                )

                if (state.isEmpty) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = BasilSpacing.gutter),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        EmptyState(
                            title = "No meals planned yet",
                            body = "Turn on shopping mode in Recipes to pick meals and pull all their ingredients here.",
                        )
                        Spacer(Modifier.height(BasilSpacing.md))
                        PillButton(
                            text = "Pick recipes",
                            onClick = onPickRecipes,
                        )
                        Spacer(Modifier.height(BasilSpacing.xxl))
                        AddCustomItemRow(
                            value = customItemInput,
                            onValueChange = { customItemInput = it },
                            store = customItemStore,
                            onStoreChange = { customItemStore = it },
                            onAdd = {
                                val text = customItemInput.trim()
                                if (text.isNotEmpty()) {
                                    customItemInput = ""
                                    scope.launch {
                                        viewModel.addCustomItem(text, customItemStore)
                                    }
                                }
                            },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = BasilSpacing.gutter,
                            end = BasilSpacing.gutter,
                            top = BasilSpacing.sm,
                            bottom = BasilSpacing.xxxl,
                        ),
                    ) {
                        if (state.meals.isNotEmpty()) {
                            item(key = "meals_section") {
                                WeeklyMealsSection(
                                    meals = state.meals,
                                    onAddMeals = onPickRecipes,
                                    onRemoveMeal = { recipeId ->
                                        scope.launch { viewModel.removeRecipe(recipeId) }
                                    },
                                )
                                Spacer(Modifier.height(BasilSpacing.lg))
                            }
                        }

                        item(key = "store_filters") {
                            StoreFilterRow(
                                state = state,
                                selected = storeFilter,
                                onSelect = { filter ->
                                    storeFilter = filter
                                    if (filter != null) {
                                        customItemStore = filter
                                    }
                                },
                            )
                            Spacer(Modifier.height(BasilSpacing.lg))
                        }

                        val queueStores = if (storeFilter != null) {
                            listOf(storeFilter!!)
                        } else {
                            GroceryStore.entries.filter { state.totalCountFor(it) > 0 }
                        }
                        if (queueStores.isNotEmpty()) {
                            item(key = "guided_queue") {
                                Column(verticalArrangement = Arrangement.spacedBy(BasilSpacing.sm)) {
                                    queueStores.forEach { store ->
                                        val nextItem = state.nextUncheckedFor(store)
                                        val lastShopped = lastShoppedByStore[store]?.takeIf { remembered ->
                                            state.items.any { it.id == remembered.id && it.checked }
                                        }
                                        GuidedShopStoreCard(
                                            store = store,
                                            remainingCount = state.remainingCountFor(store),
                                            totalCount = state.totalCountFor(store),
                                            nextItem = nextItem,
                                            lastShopped = lastShopped,
                                            onShopNext = { item ->
                                                openUrl(storeSearchUrl(store, item.searchQuery))
                                                lastShoppedByStore[store] = item
                                                scope.launch {
                                                    viewModel.setItemChecked(item.id, true)
                                                }
                                                hapticSuccess()
                                            },
                                            onRemoveNext = removeItemWithUndo,
                                            onUndoLast = { item ->
                                                lastShoppedByStore.remove(store)
                                                scope.launch {
                                                    viewModel.setItemChecked(item.id, false)
                                                }
                                            },
                                            onReopenLast = { item ->
                                                openUrl(storeSearchUrl(store, item.searchQuery))
                                            },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(BasilSpacing.lg))
                            }
                        }

                        item(key = "add_custom") {
                            AddCustomItemRow(
                                value = customItemInput,
                                onValueChange = { customItemInput = it },
                                store = customItemStore,
                                onStoreChange = { customItemStore = it },
                                onAdd = {
                                    val text = customItemInput.trim()
                                    if (text.isNotEmpty()) {
                                        customItemInput = ""
                                        scope.launch {
                                            viewModel.addCustomItem(text, customItemStore)
                                        }
                                    }
                                },
                            )
                            Spacer(Modifier.height(BasilSpacing.lg))
                        }

                        if (uncheckedItems.isEmpty() && checkedItems.isEmpty()) {
                            item(key = "empty_filter") {
                                val storeName = storeFilter?.displayName
                                EmptyState(
                                    title = if (storeName != null) "No $storeName items" else "No ingredients yet",
                                    body = if (storeName != null) {
                                        "Switch any item to $storeName or add one above."
                                    } else {
                                        "Your selected recipes don't list any ingredients yet. Add items above."
                                    },
                                )
                            }
                        } else if (storeFilter == null) {
                            GroceryStore.entries.forEach { store ->
                                val storeUnchecked = uncheckedItems.filter { it.store == store }
                                if (storeUnchecked.isNotEmpty()) {
                                    item(key = "header_${store.name}") {
                                        StoreGroupHeader(store = store, count = storeUnchecked.size)
                                    }
                                    items(storeUnchecked, key = { it.id }) { item ->
                                        ShoppingItemRow(
                                            item = item,
                                            onToggleChecked = {
                                                scope.launch { viewModel.toggleItemChecked(item.id) }
                                            },
                                            onSelectStore = { targetStore ->
                                                scope.launch { viewModel.setItemStore(item.id, targetStore) }
                                            },
                                            onOpenInStore = {
                                                openUrl(storeSearchUrl(item.store, item.searchQuery))
                                            },
                                            onRemove = { removeItemWithUndo(item) },
                                        )
                                        HairlineDivider(Modifier.padding(start = 36.dp))
                                    }
                                    item(key = "spacer_${store.name}") {
                                        Spacer(Modifier.height(BasilSpacing.md))
                                    }
                                }
                            }
                        } else {
                            items(uncheckedItems, key = { it.id }) { item ->
                                ShoppingItemRow(
                                    item = item,
                                    onToggleChecked = {
                                        scope.launch { viewModel.toggleItemChecked(item.id) }
                                    },
                                    onSelectStore = { targetStore ->
                                        scope.launch { viewModel.setItemStore(item.id, targetStore) }
                                    },
                                    onOpenInStore = {
                                        openUrl(storeSearchUrl(item.store, item.searchQuery))
                                    },
                                    onRemove = { removeItemWithUndo(item) },
                                )
                                HairlineDivider(Modifier.padding(start = 36.dp))
                            }
                        }

                        if (checkedItems.isNotEmpty()) {
                            item(key = "checked_header") {
                                Spacer(Modifier.height(BasilSpacing.md))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = BasilSpacing.sm),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "IN CART / HAVE (${checkedItems.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        "Clear checked",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(BasilRadii.chip))
                                            .clickable { scope.launch { viewModel.clearChecked() } }
                                            .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.xs),
                                    )
                                }
                            }
                            items(checkedItems, key = { it.id }) { item ->
                                ShoppingItemRow(
                                    item = item,
                                    onToggleChecked = {
                                        scope.launch { viewModel.toggleItemChecked(item.id) }
                                    },
                                    onSelectStore = { targetStore ->
                                        scope.launch { viewModel.setItemStore(item.id, targetStore) }
                                    },
                                    onOpenInStore = {
                                        openUrl(storeSearchUrl(item.store, item.searchQuery))
                                    },
                                    onRemove = { removeItemWithUndo(item) },
                                )
                                HairlineDivider(Modifier.padding(start = 36.dp))
                            }
                        }
                    }
                }

                lastRemovedItem?.let { (removedItem, removedIndex) ->
                    RemovedItemUndoBar(
                        item = removedItem,
                        onUndo = {
                            lastRemovedItem = null
                            scope.launch { viewModel.restoreItem(removedItem, removedIndex) }
                        },
                        onDismiss = { lastRemovedItem = null },
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        BasilConfirmDialog(
            onDismissRequest = { showClearConfirm = false },
            title = "Clear weekly list?",
            message = "This removes all planned meals and grocery items for this week.",
            confirmText = "Clear",
            destructive = true,
            onConfirm = {
                showClearConfirm = false
                lastRemovedItem = null
                lastShoppedByStore.clear()
                scope.launch { viewModel.clearAll() }
            },
        )
    }

    if (showShareDialog) {
        ShoppingShareDialog(
            state = state,
            onDismiss = { showShareDialog = false },
        )
    }
}

@Composable
private fun ShoppingTopBar(
    hasContent: Boolean,
    hasItems: Boolean,
    hasChecked: Boolean,
    showMenu: Boolean,
    onShowMenuChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onClearChecked: () -> Unit,
    onClearAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = BasilSpacing.gutter, vertical = BasilSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BasilSpacing.md),
    ) {
        CircleIconButton(
            icon = BasilIcons.Back,
            contentDescription = "Back",
            onClick = onBack,
        )
        Text(
            "Shopping list",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hasItems) {
            CircleIconButton(
                icon = BasilIcons.Share,
                contentDescription = "Copy or share list",
                onClick = onShare,
            )
        }
        if (hasContent) {
            Box {
                CircleIconButton(
                    icon = BasilIcons.More,
                    contentDescription = "More options",
                    onClick = { onShowMenuChange(true) },
                )
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { onShowMenuChange(false) },
                ) {
                    if (hasChecked) {
                        DropdownMenuItem(
                            text = { Text("Clear checked items") },
                            onClick = {
                                onShowMenuChange(false)
                                onClearChecked()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Clear weekly list", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            onShowMenuChange(false)
                            onClearAll()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WeeklyMealsSection(
    meals: List<ShoppingMeal>,
    onAddMeals: () -> Unit,
    onRemoveMeal: (String) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "MEALS THIS WEEK (${meals.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "+ Add meals",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(BasilRadii.chip))
                    .clickable(onClick = onAddMeals)
                    .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.xs),
            )
        }
        Spacer(Modifier.height(BasilSpacing.sm))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
        ) {
            items(meals, key = { it.recipeId }) { meal ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(BasilRadii.card))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(start = BasilSpacing.sm, end = BasilSpacing.xs, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
                ) {
                    val imageModel = meal.localImageId?.let { "local-image://$it" }
                    if (imageModel != null || !meal.imageUrl.isNullOrBlank()) {
                        RecipeImage(
                            title = meal.title,
                            imageUrl = meal.imageUrl,
                            imageModel = imageModel,
                            modifier = Modifier.size(28.dp),
                            shape = RoundedCornerShape(BasilRadii.thumb),
                        )
                    }
                    Text(
                        meal.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 170.dp),
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(BasilRadii.chip))
                            .clickable { onRemoveMeal(meal.recipeId) }
                            .semantics { contentDescription = "Remove ${meal.title}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasilIcon(
                            BasilIcons.Close,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 14.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreFilterRow(
    state: ShoppingListState,
    selected: GroceryStore?,
    onSelect: (GroceryStore?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StoreFilterChip(
            label = "All (${state.remainingCount})",
            selected = selected == null,
            onClick = { onSelect(null) },
        )
        StoreFilterChip(
            label = "Target (${state.remainingCountFor(GroceryStore.TARGET)})",
            selected = selected == GroceryStore.TARGET,
            onClick = { onSelect(GroceryStore.TARGET) },
            leading = { TargetMark(size = 14.dp) },
        )
        StoreFilterChip(
            label = "Hy-Vee (${state.remainingCountFor(GroceryStore.HY_VEE)})",
            selected = selected == GroceryStore.HY_VEE,
            onClick = { onSelect(GroceryStore.HY_VEE) },
            leading = { HyVeeMark(size = 14.dp) },
        )
    }
}

@Composable
private fun StoreFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(BasilRadii.chip))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = BasilSpacing.md, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        leading?.invoke()
        Text(label, color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun GuidedShopStoreCard(
    store: GroceryStore,
    remainingCount: Int,
    totalCount: Int,
    nextItem: ShoppingItem?,
    lastShopped: ShoppingItem?,
    onShopNext: (ShoppingItem) -> Unit,
    onRemoveNext: (ShoppingItem) -> Unit,
    onUndoLast: (ShoppingItem) -> Unit,
    onReopenLast: (ShoppingItem) -> Unit,
) {
    val completedCount = (totalCount - remainingCount).coerceAtLeast(0)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(BasilRadii.card))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(BasilSpacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
            ) {
                StoreMark(store = store, size = 18.dp)
                Text(
                    store.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                if (remainingCount == 0) {
                    "All done ($totalCount)"
                } else {
                    "$completedCount / $totalCount in cart"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (remainingCount == 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        Spacer(Modifier.height(BasilSpacing.sm))

        if (nextItem != null) {
            Text(
                nextItem.searchQuery,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${nextItem.rawText} · ${nextItem.recipeTitle}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(BasilSpacing.md))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
            ) {
                PillButton(
                    text = "Shop next on ${store.displayName}",
                    onClick = { onShopNext(nextItem) },
                )
                Text(
                    "Remove",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(BasilRadii.chip))
                        .clickable { onRemoveNext(nextItem) }
                        .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.sm),
                )
                if (lastShopped != null) {
                    Text(
                        "Undo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(BasilRadii.chip))
                            .clickable { onUndoLast(lastShopped) }
                            .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.sm),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Everything for ${store.displayName} is checked off.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (lastShopped != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(BasilSpacing.xs)) {
                        Text(
                            "Reopen",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(BasilRadii.chip))
                                .clickable { onReopenLast(lastShopped) }
                                .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.xs),
                        )
                        Text(
                            "Undo",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(BasilRadii.chip))
                                .clickable { onUndoLast(lastShopped) }
                                .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.xs),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCustomItemRow(
    value: String,
    onValueChange: (String) -> Unit,
    store: GroceryStore,
    onStoreChange: (GroceryStore) -> Unit,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .clip(RoundedCornerShape(BasilRadii.field))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = BasilSpacing.md),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isBlank()) {
                        Text(
                            "Add extra item...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    innerTextField()
                }
            },
        )
        StoreTogglePill(
            selected = store,
            onSelect = onStoreChange,
        )
        PillButton(
            text = "Add",
            onClick = onAdd,
            tonal = value.isBlank(),
        )
    }
}

@Composable
private fun StoreGroupHeader(store: GroceryStore, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = BasilSpacing.xs, bottom = BasilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
    ) {
        StoreMark(store = store, size = 15.dp)
        Text(
            "${store.displayName.uppercase()} ($count)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ShoppingItemRow(
    item: ShoppingItem,
    onToggleChecked: () -> Unit,
    onSelectStore: (GroceryStore) -> Unit,
    onOpenInStore: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    val (quantity, rest) = remember(item.rawText) { IngredientQueryParser.splitIngredient(item.rawText) }
    val textColor = if (item.checked) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = BasilSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleChecked,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.padding(top = 2.dp)) {
                CircularCheck(checked = item.checked)
            }
            Spacer(Modifier.width(BasilSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        if (quantity != null) {
                            withStyle(
                                SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    color = if (item.checked) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                            ) {
                                append(quantity)
                            }
                            append(" ")
                            withStyle(
                                SpanStyle(
                                    color = textColor,
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                            ) {
                                append(rest)
                            }
                        } else {
                            withStyle(
                                SpanStyle(
                                    color = textColor,
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                            ) {
                                append(item.rawText)
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    item.recipeTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(BasilSpacing.sm))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BasilSpacing.xs),
        ) {
            StoreTogglePill(
                selected = item.store,
                onSelect = onSelectStore,
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(BasilRadii.thumb))
                    .clickable(onClick = onOpenInStore)
                    .semantics {
                        contentDescription = "Search ${item.store.displayName} for ${item.searchQuery}"
                    },
                contentAlignment = Alignment.Center,
            ) {
                BasilIcon(
                    BasilIcons.ExternalLink,
                    tint = if (item.checked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    size = 16.dp,
                )
            }
            if (onRemove != null) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(BasilRadii.thumb))
                        .clickable(onClick = onRemove)
                        .semantics { contentDescription = "Remove ${item.rawText}" },
                    contentAlignment = Alignment.Center,
                ) {
                    BasilIcon(
                        BasilIcons.Close,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 14.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun StoreTogglePill(
    selected: GroceryStore,
    onSelect: (GroceryStore) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(BasilRadii.chip))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroceryStore.entries.forEach { store ->
            val isSelected = store == selected
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(BasilRadii.chip))
                    .then(
                        if (isSelected) {
                            Modifier
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(BasilRadii.chip))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelect(store) }
                    .semantics { contentDescription = "Assign to ${store.displayName}" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.alpha(if (isSelected) 1f else 0.30f)) {
                    StoreMark(store = store, size = 15.dp)
                }
            }
        }
    }
}

@Composable
private fun StoreMark(store: GroceryStore, size: androidx.compose.ui.unit.Dp) {
    when (store) {
        GroceryStore.TARGET -> TargetMark(size = size)
        GroceryStore.HY_VEE -> HyVeeMark(size = size)
    }
}

@Composable
private fun ShoppingShareDialog(
    state: ShoppingListState,
    onDismiss: () -> Unit,
) {
    var statusMessage by remember { mutableStateOf<String?>(null) }
    val targetTotal = state.totalCountFor(GroceryStore.TARGET)
    val hyVeeTotal = state.totalCountFor(GroceryStore.HY_VEE)

    BasilAlertDialog(
        onDismissRequest = onDismiss,
        title = "Share shopping list",
        confirmButton = {
            DialogActionButton(text = "Done", onClick = onDismiss)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(BasilSpacing.xs)) {
            DialogActionItem(
                text = "Copy full list (Target & Hy-Vee)",
                onClick = {
                    val formatted = ShoppingListFormatter.formatForShare(state, null)
                    if (formatted.isNotBlank()) {
                        copyText(formatted)
                        statusMessage = "Copied full list to clipboard."
                    }
                },
            )
            if (targetTotal > 0) {
                DialogActionItem(
                    text = "Copy Target list ($targetTotal)",
                    onClick = {
                        val formatted = ShoppingListFormatter.formatForShare(state, GroceryStore.TARGET)
                        if (formatted.isNotBlank()) {
                            copyText(formatted)
                            statusMessage = "Copied Target list to clipboard."
                        }
                    },
                )
            }
            if (hyVeeTotal > 0) {
                DialogActionItem(
                    text = "Copy Hy-Vee list ($hyVeeTotal)",
                    onClick = {
                        val formatted = ShoppingListFormatter.formatForShare(state, GroceryStore.HY_VEE)
                        if (formatted.isNotBlank()) {
                            copyText(formatted)
                            statusMessage = "Copied Hy-Vee list to clipboard."
                        }
                    },
                )
            }
            DialogActionItem(
                text = "Share list…",
                color = MaterialTheme.colorScheme.primary,
                onClick = {
                    val formatted = ShoppingListFormatter.formatForShare(state, null)
                    if (formatted.isNotBlank()) {
                        shareText(formatted)
                    }
                },
            )
            statusMessage?.let { message ->
                Spacer(Modifier.height(BasilSpacing.xs))
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun storeSearchUrl(store: GroceryStore, query: String): String =
    when (store) {
        GroceryStore.TARGET -> targetSearchUrl(query)
        GroceryStore.HY_VEE -> hyVeeSearchUrl(query)
    }

@Composable
private fun RemovedItemUndoBar(
    item: ShoppingItem,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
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
            horizontalArrangement = Arrangement.spacedBy(BasilSpacing.sm),
        ) {
            Text(
                "Removed ${item.searchQuery}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Undo",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(BasilRadii.chip))
                    .clickable(onClick = onUndo)
                    .padding(horizontal = BasilSpacing.sm, vertical = BasilSpacing.xs),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(BasilRadii.chip))
                    .clickable(onClick = onDismiss)
                    .semantics { contentDescription = "Dismiss undo" },
                contentAlignment = Alignment.Center,
            ) {
                BasilIcon(
                    BasilIcons.Close,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 14.dp,
                )
            }
        }
    }
}
