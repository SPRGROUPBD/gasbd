package com.example.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppLanguage
import com.example.core.formatBdt
import com.example.core.formatDateTime
import com.example.core.tr
import com.example.data.BrandEntity
import com.example.data.ProductEntity
import com.example.data.StockMovementEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenHeader
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun AdminBrandsScreen(
    brands: List<BrandEntity>,
    onBack: () -> Unit,
    onSave: (BrandEntity) -> Unit,
    onDelete: (BrandEntity) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var editing by remember { mutableStateOf<BrandEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "ব্র্যান্ড ব্যবস্থাপনা", "Brand Management"), onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = BrandEntity("", ""); showDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Brand")
            }
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (brands.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো ব্র্যান্ড নেই", "No brands yet"), tr(lang, "নতুন ব্র্যান্ড যোগ করুন", "Tap + to add a brand")) }
            }
            items(brands, key = { it.id }) { brand ->
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(brand.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            StatusPill(
                                if (brand.isActive) tr(lang, "সক্রিয়", "Active") else tr(lang, "নিষ্ক্রিয়", "Inactive"),
                                if (brand.isActive) StatusSuccess else StatusError,
                            )
                        }
                        IconButton(onClick = { editing = brand; showDialog = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = "Edit")
                        }
                        IconButton(onClick = { onDelete(brand) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = StatusError)
                        }
                    }
                }
            }
        }
    }

    if (showDialog && editing != null) {
        var name by remember(editing) { mutableStateOf(editing!!.name) }
        var active by remember(editing) { mutableStateOf(editing!!.isActive) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing!!.id.isBlank()) tr(lang, "নতুন ব্র্যান্ড", "New Brand") else tr(lang, "ব্র্যান্ড সম্পাদনা", "Edit Brand")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(tr(lang, "ব্র্যান্ডের নাম", "Brand Name")) }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(tr(lang, "সক্রিয়", "Active"))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSave(editing!!.copy(name = name.trim(), isActive = active))
                    showDialog = false
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminInventoryScreen(
    products: List<ProductEntity>,
    brands: List<BrandEntity>,
    movements: List<StockMovementEntity>,
    canEdit: Boolean,
    onOpenBrands: () -> Unit,
    onSaveProduct: (ProductEntity) -> Unit,
    onAdjustStock: (productId: String, bucket: String, delta: Int, type: String, note: String) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Products/Stock, 1 = History
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var adjustProduct by remember { mutableStateOf<ProductEntity?>(null) }

    val totalValue = remember(products) { products.sumOf { it.filledStock * it.purchasePrice } }

    Scaffold(
        floatingActionButton = {
            if (canEdit && tab == 0) {
                FloatingActionButton(onClick = {
                    val b = brands.firstOrNull()
                    editingProduct = ProductEntity(
                        id = "",
                        brandId = b?.id ?: "",
                        brandName = b?.name ?: "",
                        name = "",
                        weightKg = 12,
                        purchasePrice = 0.0,
                        sellingPrice = 0.0,
                        filledStock = 0,
                        emptyStock = 0,
                    )
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add Product")
                }
            }
        }
    ) { pad ->
        Column(modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(tr(lang, "স্টক ও পণ্য ব্যবস্থাপনা", "Stock & Products"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${tr(lang, "মোট স্টক মূল্য", "Valuation")}: ${formatBdt(totalValue)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                if (canEdit) {
                    OutlinedButton(onClick = onOpenBrands) { Text(tr(lang, "ব্র্যান্ড", "Brands")) }
                }
            }
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) {
                    Text(tr(lang, "পণ্য ও স্টক", "Stock List"))
                }
                SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                    Text(tr(lang, "হিস্ট্রি (${movements.size})", "History"))
                }
            }
            Spacer(Modifier.height(12.dp))

            if (tab == 0) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                    items(products, key = { it.id }) { p ->
                        val isLow = p.availableOnlineStock <= p.lowStockAlert
                        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProductThumbnail(p, size = 66.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("${p.brandName} ${p.weightKg} KG", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${tr(lang, "বিক্রয়", "Sell")}: ${formatBdt(p.sellingPrice)}  •  ${tr(lang, "ক্রয়", "Cost")}: ${formatBdt(p.purchasePrice)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            StatusPill("${tr(lang, "ভর্তি", "Filled")}: ${p.filledStock}", if (isLow) StatusError else BrandTeal)
                                            StatusPill("${tr(lang, "খালি", "Empty")}: ${p.emptyStock}", StatusInfo)
                                            if (p.reservedStock > 0) StatusPill("${tr(lang, "রিজার্ভ", "Res")}: ${p.reservedStock}", StatusWarning)
                                            if (p.damagedStock > 0) StatusPill("${tr(lang, "ক্ষতি", "Dmg")}: ${p.damagedStock}", StatusError)
                                        }
                                    }
                                }
                                if (canEdit) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(onClick = { adjustProduct = p }) {
                                            Icon(Icons.Outlined.Tune, null)
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr(lang, "স্টক সমন্বয়", "Adjust"))
                                        }
                                        TextButton(onClick = { editingProduct = p }) {
                                            Icon(Icons.Outlined.Edit, null)
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr(lang, "সম্পাদনা", "Edit"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (movements.isEmpty()) {
                    EmptyStateView(tr(lang, "কোনো স্টক মুভমেন্ট নেই", "No stock history"), tr(lang, "ক্রয়/বিক্রি হলে স্বয়ংক্রিয়ভাবে লগ হবে", "Every stock change is logged with its source"), Icons.Outlined.History)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(movements, key = { it.id }) { m ->
                            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${m.brandName} ${m.weightKg}KG • ${m.bucket}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${m.movementType} (${m.sourceType}: ${m.sourceId})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("${m.note} • ${formatDateTime(m.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            if (m.delta > 0) "+${m.delta}" else "${m.delta}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (m.delta > 0) StatusSuccess else StatusError,
                                        )
                                        Text("Bal: ${m.balanceAfter}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingProduct?.let { prod ->
        ProductEditDialog(prod, brands, onDismiss = { editingProduct = null }, onSave = {
            onSaveProduct(it)
            editingProduct = null
        })
    }

    adjustProduct?.let { prod ->
        StockAdjustDialog(prod, onDismiss = { adjustProduct = null }, onConfirm = { bucket, delta, type, note ->
            onAdjustStock(prod.id, bucket, delta, type, note)
            adjustProduct = null
        })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductEditDialog(
    initial: ProductEntity,
    brands: List<BrandEntity>,
    onDismiss: () -> Unit,
    onSave: (ProductEntity) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var selectedBrand by remember { mutableStateOf(brands.firstOrNull { it.id == initial.brandId } ?: brands.firstOrNull()) }
    var name by remember { mutableStateOf(initial.name) }
    var weight by remember { mutableIntStateOf(initial.weightKg) }
    var purchasePrice by remember { mutableStateOf(if (initial.purchasePrice > 0) initial.purchasePrice.toString() else "") }
    var sellingPrice by remember { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString() else "") }
    var lowAlert by remember { mutableStateOf(initial.lowStockAlert.toString()) }
    var imageUrl by remember { mutableStateOf(initial.imageUrl) }
    var imgKey by remember { mutableStateOf(initial.localImageKey) }
    var online by remember { mutableStateOf(initial.isOnlineAvailable) }
    var active by remember { mutableStateOf(initial.isActive) }
    val weights = listOf(5, 12, 15, 35, 45)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) tr(lang, "নতুন পণ্য", "Add Product") else tr(lang, "পণ্য সম্পাদনা", "Edit Product")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(lang, "ব্র্যান্ড", "Brand"), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    brands.forEach { b ->
                        FilterChip(selected = selectedBrand?.id == b.id, onClick = { selectedBrand = b }, label = { Text(b.name) })
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text(tr(lang, "পণ্যের নাম", "Product Name")) }, singleLine = true)
                Text(tr(lang, "ওজন (কেজি)", "Weight (KG)"), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    weights.forEach { w ->
                        FilterChip(selected = weight == w, onClick = { weight = w }, label = { Text("$w KG") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(purchasePrice, { purchasePrice = it }, label = { Text(tr(lang, "ক্রয় মূল্য", "Cost ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(sellingPrice, { sellingPrice = it }, label = { Text(tr(lang, "বিক্রয় মূল্য", "Sell ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(lowAlert, { lowAlert = it }, label = { Text(tr(lang, "লো স্টক লিমিট", "Low Stock Alert")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(imageUrl, { imageUrl = it }, label = { Text(tr(lang, "ছবির URL (ঐচ্ছিক)", "Image URL (optional)")) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = imgKey == "teal", onClick = { imgKey = "teal" }, label = { Text("Teal") })
                    FilterChip(selected = imgKey == "amber", onClick = { imgKey = "amber" }, label = { Text("Red/Amber") })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "অনলাইনে বিক্রয়যোগ্য", "Online Available"))
                    Switch(online, { online = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "সক্রিয়", "Active"))
                    Switch(active, { active = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val b = selectedBrand ?: return@Button
                onSave(
                    initial.copy(
                        brandId = b.id,
                        brandName = b.name,
                        name = name.ifBlank { "${b.name} LPG" },
                        weightKg = weight,
                        purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                        sellingPrice = sellingPrice.toDoubleOrNull() ?: 0.0,
                        lowStockAlert = lowAlert.toIntOrNull() ?: 5,
                        imageUrl = imageUrl.trim(),
                        localImageKey = imgKey,
                        isOnlineAvailable = online,
                        isActive = active,
                    )
                )
            }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(lang, "বাতিল", "Cancel")) } },
    )
}

@Composable
private fun StockAdjustDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirm: (bucket: String, delta: Int, type: String, note: String) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var bucket by remember { mutableStateOf("FILLED") }
    var isAdd by remember { mutableStateOf(true) }
    var qtyText by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${product.brandName} ${product.weightKg}KG") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FILLED", "EMPTY", "DAMAGED").forEach { b ->
                        FilterChip(selected = bucket == b, onClick = { bucket = b }, label = { Text(b) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = isAdd, onClick = { isAdd = true }, label = { Text(tr(lang, "+ যোগ", "+ Stock In")) })
                    FilterChip(selected = !isAdd, onClick = { isAdd = false }, label = { Text(tr(lang, "- বিয়োগ", "- Stock Out")) })
                }
                OutlinedTextField(qtyText, { qtyText = it }, label = { Text(tr(lang, "পরিমাণ", "Quantity")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text(tr(lang, "কারণ / নোট", "Reason / Note")) }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val q = qtyText.toIntOrNull() ?: 0
                if (q > 0) {
                    onConfirm(bucket, if (isAdd) q else -q, if (isAdd) "STOCK_IN" else "STOCK_OUT", note)
                }
            }) { Text(tr(lang, "নিশ্চিত", "Apply")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(lang, "বাতিল", "Cancel")) } },
    )
}
