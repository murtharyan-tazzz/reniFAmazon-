package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.HandoffDraft
import com.example.data.ProductSource
import com.example.data.SavedProduct
import com.example.data.SavedSearch
import com.example.data.UiState
import com.example.ui.components.BulletSection
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingCard
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusPill
import com.example.util.openExternalUrl

private enum class VaultFilter(val label: String) {
    ALL("All"),
    PRODUCTS("Products"),
    SEARCHES("Searches"),
    SHARED("Sent to Muse")
}

@Composable
fun VaultScreen(
    productsState: UiState<List<SavedProduct>>,
    searchesState: UiState<List<SavedSearch>>,
    onSendToMuse: (HandoffDraft) -> Unit,
    onCompareProducts: (List<SavedProduct>) -> Unit,
    onUpdateProductNotes: (productId: String, note: String, targetPrice: String) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onDeleteSearch: (String) -> Unit,
    onOpenInAppBrowser: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(VaultFilter.ALL) }
    var compareMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var inspectedProduct by remember { mutableStateOf<SavedProduct?>(null) }

    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val searches = (searchesState as? UiState.Success)?.data.orEmpty()

    val filteredProducts = remember(products, activeFilter) {
        when (activeFilter) {
            VaultFilter.ALL, VaultFilter.PRODUCTS -> products
            VaultFilter.SEARCHES -> emptyList()
            VaultFilter.SHARED -> products.filter { it.sharedWithMuse }
        }
    }
    val filteredSearches = remember(searches, activeFilter) {
        when (activeFilter) {
            VaultFilter.ALL, VaultFilter.SEARCHES -> searches
            VaultFilter.PRODUCTS -> emptyList()
            VaultFilter.SHARED -> searches.filter { it.sharedWithMuse }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Research Vault",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "${products.size} products • ${searches.size} strategies",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (products.size >= 2) {
                        TextButton(
                            onClick = {
                                compareMode = !compareMode
                                if (!compareMode) selectedIds.clear()
                            },
                            modifier = Modifier.testTag("toggle_compare_mode_button")
                        ) {
                            Icon(
                                imageVector = if (compareMode) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (compareMode) "Done" else "Compare")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VaultFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("vault_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (compareMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Select 2 to 4 saved products to generate an AI side-by-side verdict and Muse decision memo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (productsState is UiState.Loading || searchesState is UiState.Loading) {
                item {
                    LoadingCard(
                        title = "Syncing your Vault...",
                        subtitle = "Fetching saved products and search briefs."
                    )
                }
            }

            if (productsState is UiState.Error) {
                item { ErrorBanner(message = productsState.message) }
            }
            if (searchesState is UiState.Error) {
                item { ErrorBanner(message = searchesState.message) }
            }

            val isEmpty = productsState is UiState.Success &&
                searchesState is UiState.Success &&
                filteredProducts.isEmpty() &&
                filteredSearches.isEmpty()

            if (isEmpty) {
                item {
                    EmptyVaultCard()
                }
            }

            if (filteredProducts.isNotEmpty()) {
                item {
                    Text(
                        text = "Captured Products",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(filteredProducts, key = { "p_${it.id}" }) { product ->
                    val isSelected = selectedIds.contains(product.id)
                    VaultProductCard(
                        product = product,
                        compareMode = compareMode,
                        selected = isSelected,
                        onClick = {
                            if (compareMode) {
                                if (isSelected) {
                                    selectedIds.remove(product.id)
                                } else if (selectedIds.size < 4) {
                                    selectedIds.add(product.id)
                                }
                            } else {
                                inspectedProduct = product
                            }
                        },
                        onSendToMuse = {
                            onSendToMuse(
                                HandoffDraft(
                                    title = product.title.take(48),
                                    summary = product.verdict.take(240),
                                    itemCount = 1,
                                    products = listOf(product),
                                    linkedProductId = product.id
                                )
                            )
                        }
                    )
                }
            }

            if (filteredSearches.isNotEmpty() && !compareMode) {
                item {
                    Text(
                        text = "Saved Search Strategies",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                items(filteredSearches, key = { "s_${it.id}" }) { search ->
                    VaultSearchCard(
                        search = search,
                        onOpen = {
                            onOpenInAppBrowser(search.recommendedQueries.firstOrNull() ?: search.query)
                        },
                        onSendToMuse = {
                            onSendToMuse(
                                HandoffDraft(
                                    title = "Search: ${search.query.take(48)}",
                                    summary = search.summary.take(240),
                                    itemCount = search.recommendedQueries.size.coerceAtLeast(1),
                                    searches = listOf(search),
                                    linkedSearchId = search.id
                                )
                            )
                        },
                        onDelete = { onDeleteSearch(search.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(76.dp)) }
        }

        if (compareMode && selectedIds.size >= 2) {
            ExtendedFloatingActionButton(
                onClick = {
                    val chosen = products.filter { selectedIds.contains(it.id) }
                    compareMode = false
                    selectedIds.clear()
                    onCompareProducts(chosen)
                },
                icon = { Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null) },
                text = { Text("Compare ${selectedIds.size} with AI") },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .testTag("run_ai_compare_fab")
            )
        }
    }

    inspectedProduct?.let { product ->
        ProductDetailSheet(
            product = product,
            onDismiss = { inspectedProduct = null },
            onSaveNotes = { note, target ->
                onUpdateProductNotes(product.id, note, target)
                inspectedProduct = null
            },
            onSendToMuse = {
                inspectedProduct = null
                onSendToMuse(
                    HandoffDraft(
                        title = product.title.take(48),
                        summary = product.verdict.take(240),
                        itemCount = 1,
                        products = listOf(product),
                        linkedProductId = product.id
                    )
                )
            },
            onOpenUrl = { url -> openExternalUrl(context, url) },
            onDelete = {
                onDeleteProduct(product.id)
                inspectedProduct = null
            }
        )
    }
}

@Composable
private fun EmptyVaultCard() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_vault),
                contentDescription = "Empty vault illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Your Vault is clear",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Run an AI product search, capture a page from the Amazon tab, or share a product straight from the Amazon app to start building your shortlist.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun VaultProductCard(
    product: SavedProduct,
    compareMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onSendToMuse: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("vault_product_card_${product.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                if (compareMode) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (selected) "Selected for comparison" else "Not selected",
                        tint = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(end = 10.dp, top = 2.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(
                            text = ProductSource.fromRaw(product.source).label,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (product.sharedWithMuse) {
                            StatusPill(
                                text = "In Muse",
                                icon = Icons.Rounded.CheckCircle
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = product.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (product.priceText.isNotBlank()) {
                            Text(
                                text = product.priceText,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (product.ratingText.isNotBlank()) {
                            Text(
                                text = product.ratingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (!compareMode) {
                    IconButton(onClick = onSendToMuse) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Send product to Muse",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            if (product.verdict.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = product.verdict,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (product.targetPrice.isNotBlank() || product.userNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (product.targetPrice.isNotBlank()) {
                        StatusPill(
                            text = "Target: ${product.targetPrice}",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    if (product.userNote.isNotBlank()) {
                        Text(
                            text = product.userNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSearchCard(
    search: SavedSearch,
    onOpen: () -> Unit,
    onSendToMuse: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = search.query,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${search.priceGuidance} • ${search.recommendedQueries.size} queries",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onSendToMuse) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Send search to Muse",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete saved search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductDetailSheet(
    product: SavedProduct,
    onDismiss: () -> Unit,
    onSaveNotes: (note: String, targetPrice: String) -> Unit,
    onSendToMuse: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var noteText by remember(product.id) { mutableStateOf(product.userNote) }
    var targetPriceText by remember(product.id) { mutableStateOf(product.targetPrice) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = ProductSource.fromRaw(product.source).label,
                    icon = Icons.Rounded.Bookmark
                )
                Row {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete saved product",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close details")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(text = product.title, style = MaterialTheme.typography.titleLarge)
            if (product.brand.isNotBlank()) {
                Text(
                    text = "by ${product.brand}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "PRICE",
                    value = product.priceText.ifBlank { "Check listing" },
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "RATING",
                    value = product.ratingText.ifBlank { "Not visible" },
                    modifier = Modifier.weight(1f)
                )
            }

            if (product.verdict.isNotBlank()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = product.verdict,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (product.pros.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                BulletSection("Strengths", product.pros, Icons.Rounded.ThumbUp, Color(0xFF059669))
            }
            if (product.cons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                BulletSection("Watch-outs", product.cons, Icons.Rounded.ThumbDown, MaterialTheme.colorScheme.tertiary)
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Personal Watch Notes", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = targetPriceText,
                onValueChange = { targetPriceText = it },
                label = { Text("Target Price (optional)") },
                placeholder = { Text("e.g. $89") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Note for Muse") },
                placeholder = { Text("e.g. Prefer matte black, check Prime shipping") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onSaveNotes(noteText, targetPriceText) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Save Note")
                }
                Button(
                    onClick = onSendToMuse,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send to Muse")
                }
            }

            if (product.url.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onOpenUrl(product.url) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open on Amazon")
                }
            }
        }
    }
}
