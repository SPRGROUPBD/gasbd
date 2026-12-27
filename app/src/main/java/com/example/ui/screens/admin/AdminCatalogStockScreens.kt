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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppLanguage
import com.example.core.formatBdt
import com.example.core.formatDateTime
import com.example.core.toSafeDouble
import com.example.core.toSafeInt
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
    var deleteTarget by remember { mutableStateOf<BrandEntity?>(null) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "ব্র্যান্ড ব্যবস্থাপনা", "Brand Management"), onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = BrandEntity("", ""); showDialog = true },
                modifier = Modifier.testTag("add_brand_fab"),
            ) {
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
                item { EmptyStateView(tr(lang, "কোনো ব্র্যান্ড নেই", "No brands yet"), tr(lang, "+ বাটনে ট্যাপ করে নতুন ব্র্যান্ড যোগ করুন", "Tap + to add a brand")) }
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
                        IconButton(onClick = { deleteTarget = brand }) {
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
        var error by remember(editing) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (editing!!.id.isBlank()) tr(lang, "নতুন ব্র্যান্ড", "New Brand") else tr(lang, "ব্র্যান্ড সম্পাদনা", "Edit Brand")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = { Text(tr(lang, "ব্র্যান্ডের নাম", "Brand Name")) },
                        singleLine = true,
                        isError = error != null,
                    )
                    error?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(tr(lang, "সক্রিয়", "Active"))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val clean = name.trim()
                    if (clean.isBlank()) {
                        error = tr(lang, "ব্র্যান্ডের নাম লিখুন", "Please enter a brand name")
                        return@Button
                    }
                    onSave(editing!!.copy(name = clean, isActive = active))
                    showDialog = false
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deleteTarget?.let { brand ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr(lang, "ব্র্যান্ড মুছবেন?", "Delete Brand?")) },
            text = { Text("${brand.name} — ${tr(lang, "কোনো পণ্য যুক্ত না থাকলে ব্র্যান্ডটি মুছে যাবে।", "This brand will be deleted if no products use it.")}") },
            confirmButton = {
                Button(
                    onClick = { onDelete(brand); deleteTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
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
    onDeleteProduct: (ProductEntity) -> Unit = {},
    onAdjustStock: (productId: String, bucket: String, delta: Int, type: String, note: String) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Products/Stock, 1 = History
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var adjustProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var deleteProductTarget by remember { mutableStateOf<ProductEntity?>(null) }

    val totalValue = remember(products) { products.sumOf { it.filledStock * it.purchasePrice } }

    Scaffold(
        floatingActionButton = {
            if (canEdit && tab == 0) {
                FloatingActionButton(
                    onClick = {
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
                    },
                    modifier = Modifier.testTag("add_product_fab"),
                ) {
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
                    Text(tr(lang, "পণ্য ও স্টক (${products.size})", "Stock (${products.size})"))
                }
                SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) {
                    Text(tr(lang, "হিস্ট্রি (${movements.size})", "History"))
                }
            }
            Spacer(Modifier.height(12.dp))

            if (tab == 0) {
                if (products.isEmpty()) {
                    EmptyStateView(
                        tr(lang, "এখনো কোনো পণ্য নেই", "No products added yet"),
                        tr(lang, "নিচের + বাটনে ট্যাপ করে প্রথম সিলিন্ডার পণ্য ও ব্র্যান্ড যোগ করুন", "Tap + below to add your first brand and LPG cylinder product"),
                        Icons.Outlined.Inventory2,
                    )
                } else {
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
                                                "${tr(lang, "এক্সচেঞ্জ", "Exch")}: ${formatBdt(p.sellingPrice)}  •  ${tr(lang, "নতুন", "New")}: ${formatBdt(p.effectiveNewCylinderPrice)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = BrandTeal,
                                            )
                                            Text(
                                                "${tr(lang, "ক্রয় মূল্য", "Cost")}: ${formatBdt(p.purchasePrice)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                StatusPill("${tr(lang, "ভর্তি", "Filled")}: ${p.filledStock}", if (isLow) StatusError else BrandTeal)
                                                StatusPill("${tr(lang, "খালি", "Empty")}: ${p.emptyStock}", StatusInfo)
                                                if (p.reservedStock > 0) StatusPill("${tr(lang, "রিজার্ভ", "Res")}: ${p.reservedStock}", StatusWarning)
                                                if (p.damagedStock > 0) StatusPill("${tr(lang, "ক্ষতি", "Dmg")}: ${p.damagedStock}", StatusError)
                                                if (!p.isActive) StatusPill(tr(lang, "নিষ্ক্রিয়", "Inactive"), StatusError)
                                            }
                                        }
                                    }
                                    if (canEdit) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = { deleteProductTarget = p }) {
                                                Icon(Icons.Outlined.Delete, null, tint = StatusError)
                                                Spacer(Modifier.width(4.dp))
                                                Text(tr(lang, "মুছুন", "Delete"), color = StatusError)
                                            }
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

    deleteProductTarget?.let { prod ->
        AlertDialog(
            onDismissRequest = { deleteProductTarget = null },
            title = { Text(tr(lang, "পণ্য মুছে ফেলবেন?", "Delete Product?")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${prod.brandName} ${prod.weightKg} KG — ${tr(lang, "পণ্যটি লোকাল ও Firebase ডাটাবেস থেকে মুছে যাবে।", "This product will be removed from local storage and Firebase.")}")
                    if (prod.reservedStock > 0) {
                        Text(
                            tr(lang, "সতর্কতা: এই পণ্যে ${prod.reservedStock} টি রিজার্ভড স্টক রয়েছে।", "Warning: ${prod.reservedStock} reserved stock is currently on this product."),
                            color = StatusError,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onDeleteProduct(prod); deleteProductTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteProductTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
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
    val isNew = initial.id.isBlank()
    var useCustomBrand by remember(initial.id) { mutableStateOf(brands.isEmpty()) }
    var selectedBrand by remember(initial.id) {
        mutableStateOf(brands.firstOrNull { it.id == initial.brandId } ?: brands.firstOrNull())
    }
    var customBrandName by remember(initial.id) { mutableStateOf(if (brands.isEmpty()) initial.brandName else "") }
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var weight by remember(initial.id) { mutableIntStateOf(initial.weightKg) }
    var purchasePrice by remember(initial.id) { mutableStateOf(if (initial.purchasePrice > 0) initial.purchasePrice.toString().removeSuffix(".0") else "") }
    var sellingPrice by remember(initial.id) { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString().removeSuffix(".0") else "") }
    var newCylinderPrice by remember(initial.id) { mutableStateOf(if (initial.newCylinderPrice > 0) initial.newCylinderPrice.toString().removeSuffix(".0") else "") }
    var initialFilled by remember(initial.id) { mutableStateOf(initial.filledStock.toString()) }
    var initialEmpty by remember(initial.id) { mutableStateOf(initial.emptyStock.toString()) }
    var lowAlert by remember(initial.id) { mutableStateOf(initial.lowStockAlert.toString()) }
    var imageUrl by remember(initial.id) { mutableStateOf(initial.imageUrl) }
    var imgKey by remember(initial.id) { mutableStateOf(initial.localImageKey) }
    var online by remember(initial.id) { mutableStateOf(initial.isOnlineAvailable) }
    var active by remember(initial.id) { mutableStateOf(initial.isActive) }
    var errorMsg by remember(initial.id) { mutableStateOf<String?>(null) }
    val weights = listOf(5, 12, 15, 35, 45)

    // Keep selectedBrand synced if brands load asynchronously from Firebase RTDB
    LaunchedEffect(brands) {
        if (selectedBrand == null && brands.isNotEmpty()) {
            selectedBrand = brands.firstOrNull { it.id == initial.brandId } ?: brands.firstOrNull()
            if (isNew && customBrandName.isBlank()) useCustomBrand = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) tr(lang, "নতুন পণ্য", "Add Product") else tr(lang, "পণ্য সম্পাদনা", "Edit Product")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(lang, "ব্র্যান্ড", "Brand"), style = MaterialTheme.typography.labelMedium)
                if (brands.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        brands.forEach { b ->
                            FilterChip(
                                selected = !useCustomBrand && selectedBrand?.id == b.id,
                                onClick = { selectedBrand = b; useCustomBrand = false; errorMsg = null },
                                label = { Text(b.name) },
                            )
                        }
                        FilterChip(
                            selected = useCustomBrand,
                            onClick = { useCustomBrand = true; errorMsg = null },
                            label = { Text(tr(lang, "+ নতুন ব্র্যান্ড", "+ New Brand")) },
                        )
                    }
                }
                if (useCustomBrand || brands.isEmpty()) {
                    OutlinedTextField(
                        value = customBrandName,
                        onValueChange = { customBrandName = it; errorMsg = null },
                        label = { Text(tr(lang, "ব্র্যান্ডের নাম লিখুন (যেমন: Bashundhara)", "Brand Name (e.g. Bashundhara)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_brand_input"),
                    )
                    if (brands.isEmpty()) {
                        Text(
                            tr(lang, "পণ্য সংরক্ষণ করলে এই ব্র্যান্ডটি স্বয়ংক্রিয়ভাবে তৈরি হয়ে যাবে।", "This brand will be created automatically when you save."),
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandTeal,
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr(lang, "পণ্যের নাম (ঐচ্ছিক)", "Product Name (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(tr(lang, "ওজন (কেজি)", "Weight (KG)"), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    weights.forEach { w ->
                        FilterChip(selected = weight == w, onClick = { weight = w }, label = { Text("$w KG") })
                    }
                }
                OutlinedTextField(
                    value = purchasePrice,
                    onValueChange = { purchasePrice = it; errorMsg = null },
                    label = { Text(tr(lang, "ক্রয় মূল্য ৳", "Purchase Cost ৳")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it; errorMsg = null },
                        label = { Text(tr(lang, "এক্সচেঞ্জ বিক্রয় ৳ *", "Exchange ৳ *")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_sell_price_input"),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newCylinderPrice,
                        onValueChange = { newCylinderPrice = it; errorMsg = null },
                        label = { Text(tr(lang, "নতুন সিলিন্ডার ৳", "New Cylinder ৳")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_new_price_input"),
                        singleLine = true,
                    )
                }
                Text(
                    tr(lang, "এক্সচেঞ্জে একই ব্র্যান্ডের খালি সিলিন্ডার ফেরত লাগবে। সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়।", "Exchange requires same-brand empty cylinder. No money is refunded for cylinders."),
                    style = MaterialTheme.typography.labelSmall,
                    color = BrandTeal,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = initialFilled,
                        onValueChange = { initialFilled = it; errorMsg = null },
                        label = { Text(if (isNew) tr(lang, "শুরুর ভর্তি স্টক", "Opening Filled") else tr(lang, "ভর্তি স্টক", "Filled Stock")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = initialEmpty,
                        onValueChange = { initialEmpty = it; errorMsg = null },
                        label = { Text(if (isNew) tr(lang, "শুরুর খালি স্টক", "Opening Empty") else tr(lang, "খালি স্টক", "Empty Stock")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = lowAlert,
                    onValueChange = { lowAlert = it },
                    label = { Text(tr(lang, "লো স্টক লিমিট", "Low Stock Alert")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text(tr(lang, "ছবির URL (ঐচ্ছিক)", "Image URL (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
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
                errorMsg?.let {
                    Text(it, color = StatusError, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val useCustom = useCustomBrand || brands.isEmpty()
                    val brandId = if (useCustom) "" else (selectedBrand?.id ?: "")
                    val brandName = if (useCustom) customBrandName.trim() else (selectedBrand?.name ?: "")
                    if (brandName.isBlank()) {
                        errorMsg = tr(lang, "ব্র্যান্ডের নাম লিখুন বা নির্বাচন করুন", "Please enter or select a brand")
                        return@Button
                    }
                    val cost = if (purchasePrice.isBlank()) 0.0 else (purchasePrice.toSafeDouble() ?: -1.0)
                    if (cost < 0.0) {
                        errorMsg = tr(lang, "সঠিক ক্রয় মূল্য দিন", "Enter a valid purchase price")
                        return@Button
                    }
                    val sell = sellingPrice.toSafeDouble() ?: 0.0
                    if (sell <= 0.0) {
                        errorMsg = tr(lang, "এক্সচেঞ্জ বিক্রয় মূল্য ০ এর বেশি হতে হবে", "Exchange selling price must be greater than 0")
                        return@Button
                    }
                    val newCylPrice = if (newCylinderPrice.isBlank()) 0.0 else (newCylinderPrice.toSafeDouble() ?: -1.0)
                    if (newCylPrice < 0.0) {
                        errorMsg = tr(lang, "সঠিক নতুন সিলিন্ডার মূল্য দিন", "Enter a valid new cylinder price")
                        return@Button
                    }
                    val filledVal = if (initialFilled.isBlank()) 0 else initialFilled.toSafeInt() ?: -1
                    val emptyVal = if (initialEmpty.isBlank()) 0 else initialEmpty.toSafeInt() ?: -1
                    if (filledVal < 0 || emptyVal < 0) {
                        errorMsg = tr(lang, "স্টক সংখ্যা সঠিক নয়", "Stock quantity cannot be negative")
                        return@Button
                    }
                    onSave(
                        initial.copy(
                            brandId = brandId,
                            brandName = brandName,
                            name = name.trim().ifBlank { "$brandName LPG" },
                            weightKg = weight,
                            purchasePrice = cost,
                            sellingPrice = sell,
                            newCylinderPrice = newCylPrice,
                            filledStock = filledVal,
                            emptyStock = emptyVal,
                            lowStockAlert = (lowAlert.toSafeInt() ?: 5).coerceAtLeast(0),
                            imageUrl = imageUrl.trim(),
                            localImageKey = imgKey,
                            isOnlineAvailable = online,
                            isActive = active,
                        )
                    )
                },
                modifier = Modifier.testTag("save_product_button"),
            ) { Text(tr(lang, "সংরক্ষণ", "Save")) }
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
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it; errorMsg = null },
                    label = { Text(tr(lang, "পরিমাণ", "Quantity")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    isError = errorMsg != null,
                )
                OutlinedTextField(note, { note = it }, label = { Text(tr(lang, "কারণ / নোট", "Reason / Note")) }, singleLine = true)
                errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val q = qtyText.toSafeInt() ?: 0
                if (q <= 0) {
                    errorMsg = tr(lang, "১ বা তার বেশি পরিমাণ দিন", "Enter quantity greater than 0")
                    return@Button
                }
                onConfirm(bucket, if (isAdd) q else -q, if (isAdd) "STOCK_IN" else "STOCK_OUT", note)
            }) { Text(tr(lang, "নিশ্চিত", "Apply")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(lang, "বাতিল", "Cancel")) } },
    )
}
