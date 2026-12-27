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
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.InvoiceData
import com.example.core.InvoiceHelper
import com.example.core.LocalAppLanguage
import com.example.core.formatBdt
import com.example.core.formatDateTime
import com.example.core.toSafeDouble
import com.example.core.toSafeInt
import com.example.core.tr
import com.example.data.CustomerEntity
import com.example.data.CylinderLedgerEntity
import com.example.data.ProductEntity
import com.example.data.PurchaseEntity
import com.example.data.SaleEntity
import com.example.data.ShopSettingsEntity
import com.example.data.SupplierEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FloorFlatFields
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.formatFlatFloorSummary
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminSalesScreen(
    sales: List<SaleEntity>,
    products: List<ProductEntity>,
    customers: List<CustomerEntity>,
    settings: ShopSettingsEntity,
    onCreateSale: (
        saleType: String, paymentMode: String, customerId: String?, customerName: String,
        customerPhone: String, productId: String, qty: Int, unitPrice: Double, emptyReceived: Int,
        depositAmount: Double, discount: Double, deliveryCharge: Double, paidAmount: Double,
        customerFloor: String, customerFlat: String
    ) -> Unit,
    onViewInvoice: (InvoiceData) -> Unit,
    onOpenProducts: () -> Unit = {},
    onUpdateSale: (
        saleId: String, customerName: String, customerPhone: String, customerFloor: String,
        customerFlat: String, qty: Int, unitPrice: Double, emptyReceived: Int,
        discount: Double, deliveryCharge: Double, paidAmount: Double
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onDeleteSale: (SaleEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    var showCreate by remember { mutableStateOf(false) }
    var editingSale by remember { mutableStateOf<SaleEntity?>(null) }
    var deleteSaleTarget by remember { mutableStateOf<SaleEntity?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "New Sale")
            }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(tr(lang, "কাউন্টার বিক্রয়", "Counter Sales"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            if (sales.isEmpty()) {
                EmptyStateView(
                    tr(lang, "এখনো কোনো বিক্রয় নেই", "No counter sales yet"),
                    tr(lang, "+ বাটনে ট্যাপ করে ওয়াক-ইন, এক্সচেঞ্জ বা নতুন সিলিন্ডার বিক্রি করুন", "Tap + to record walk-in, exchange, or new cylinder sales"),
                    Icons.Outlined.PointOfSale,
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 80.dp)) {
                    items(sales, key = { it.id }) { s ->
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("#${s.invoiceNumber}", fontWeight = FontWeight.Bold)
                                    StatusPill(s.saleType, BrandTeal)
                                }
                                Text("${s.customerName} • ${s.brandName} ${s.weightKg}KG x${s.qty}", style = MaterialTheme.typography.bodyMedium)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${tr(lang, "খালি প্রাপ্ত", "Empty Rcv")}: ${s.emptyReceived} • ${formatDateTime(s.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(formatBdt(s.totalAmount), fontWeight = FontWeight.Bold, color = BrandTeal)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                        StatusPill("${tr(lang, "পরিশোধ", "Paid")}: ${formatBdt(s.paidAmount)}", StatusSuccess)
                                        if (s.dueAmount > 0) StatusPill("${tr(lang, "বাকি", "Due")}: ${formatBdt(s.dueAmount)}", StatusError)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { editingSale = s }) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit Sale")
                                        }
                                        IconButton(onClick = { deleteSaleTarget = s }) {
                                            Icon(Icons.Outlined.Delete, contentDescription = "Delete Sale", tint = StatusError)
                                        }
                                        TextButton(onClick = {
                                            val cust = s.customerId?.let { cid -> customers.firstOrNull { it.id == cid } }
                                            val prevDue = if (cust != null) (cust.currentDue - s.dueAmount).coerceAtLeast(0.0) else 0.0
                                            onViewInvoice(InvoiceHelper.fromSale(s, previousDue = prevDue, customerAddress = cust?.address.orEmpty()))
                                        }) {
                                            Icon(Icons.Outlined.ReceiptLong, null)
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr(lang, "ইনভয়েস", "Invoice"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate && products.isEmpty()) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(tr(lang, "আগে পণ্য যোগ করুন", "Add a Product First")) },
            text = { Text(tr(lang, "বিক্রি রেকর্ড করার আগে স্টক ও পণ্য মেনু থেকে অন্তত একটি সিলিন্ডার পণ্য যোগ করুন।", "Please add at least one LPG cylinder product with stock before recording a sale.")) },
            confirmButton = {
                Button(onClick = { showCreate = false; onOpenProducts() }) {
                    Text(tr(lang, "পণ্য যোগ করুন", "Go to Products"))
                }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(tr(lang, "বন্ধ", "Close")) } },
        )
    } else if (showCreate) {
        var saleType by remember { mutableStateOf("EXCHANGE") }
        var paymentMode by remember { mutableStateOf("CASH") }
        var selectedProduct by remember(products) { mutableStateOf(products.first()) }
        var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
        var custName by remember { mutableStateOf("Walk-in Customer") }
        var custPhone by remember { mutableStateOf("") }
        var custFloor by remember { mutableStateOf("") }
        var custFlat by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("1") }
        var unitPrice by remember { mutableStateOf(selectedProduct.sellingPrice.toString().removeSuffix(".0")) }
        var emptyRcv by remember { mutableStateOf("1") }
        var discount by remember { mutableStateOf("0") }
        var delivery by remember { mutableStateOf("0") }
        var paid by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        val q = qty.toSafeInt() ?: 0
        val up = unitPrice.toSafeDouble() ?: 0.0
        val disc = discount.toSafeDouble() ?: 0.0
        val del = delivery.toSafeDouble() ?: 0.0
        val computedTotal = ((q.coerceAtLeast(0) * up.coerceAtLeast(0.0)) + del - disc).coerceAtLeast(0.0)

        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(tr(lang, "নতুন বিক্রয়", "New Counter Sale")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WALK_IN", "EXCHANGE", "NEW_CYLINDER", "CUSTOMER").forEach { t ->
                            FilterChip(selected = saleType == t, onClick = {
                                saleType = t
                                emptyRcv = if (t == "NEW_CYLINDER") "0" else qty
                                unitPrice = (if (t == "NEW_CYLINDER") selectedProduct.effectiveNewCylinderPrice else selectedProduct.sellingPrice).toString().removeSuffix(".0")
                            }, label = { Text(t.replace("_", " ")) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "CREDIT").forEach { m ->
                            FilterChip(selected = paymentMode == m, onClick = { paymentMode = m }, label = { Text(m) })
                        }
                    }
                    Text(tr(lang, "পণ্য", "Product"), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.forEach { p ->
                            FilterChip(
                                selected = selectedProduct.id == p.id,
                                onClick = {
                                    selectedProduct = p
                                    unitPrice = (if (saleType == "NEW_CYLINDER") p.effectiveNewCylinderPrice else p.sellingPrice).toString().removeSuffix(".0")
                                    errorMsg = null
                                },
                                label = { Text("${p.brandName} ${p.weightKg}KG (${p.availableOnlineStock})") },
                            )
                        }
                    }
                    if (customers.isNotEmpty()) {
                        Text(tr(lang, "গ্রাহক (ঐচ্ছিক)", "Saved Customer"), style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            customers.take(6).forEach { c ->
                                FilterChip(
                                    selected = selectedCustomer?.id == c.id,
                                    onClick = {
                                        selectedCustomer = c
                                        custName = c.name
                                        custPhone = c.phone
                                        custFloor = c.floor
                                        custFlat = c.flatSide
                                    },
                                    label = { Text(c.name) },
                                )
                            }
                        }
                    }
                    OutlinedTextField(custName, { custName = it }, label = { Text(tr(lang, "গ্রাহকের নাম", "Customer Name")) }, singleLine = true)
                    OutlinedTextField(custPhone, { custPhone = it }, label = { Text(tr(lang, "মোবাইল", "Phone")) }, singleLine = true)
                    FloorFlatFields(
                        flatSide = custFlat,
                        floor = custFloor,
                        onFlatSideChange = { custFlat = it },
                        onFloorChange = { custFloor = it },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(qty, { qty = it; errorMsg = null; if (saleType != "NEW_CYLINDER") emptyRcv = it }, label = { Text(tr(lang, "পরিমাণ", "Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(unitPrice, { unitPrice = it; errorMsg = null }, label = { Text(if (saleType == "NEW_CYLINDER") tr(lang, "নতুন দর ৳", "New Rate ৳") else tr(lang, "এক্সচেঞ্জ দর ৳", "Exch Rate ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    if (saleType == "NEW_CYLINDER") {
                        Text(
                            tr(lang, "নতুন সিলিন্ডার বিক্রয় — খালি ফেরত নেই এবং সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়।", "New cylinder outright sale — no empty return and non-refundable."),
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandTeal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    } else {
                        OutlinedTextField(emptyRcv, { emptyRcv = it }, label = { Text(tr(lang, "খালি সিলিন্ডার প্রাপ্ত (টাকা ফেরত নেই)", "Empty Received (No Refund)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(discount, { discount = it }, label = { Text(tr(lang, "ছাড় ৳", "Discount")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(delivery, { delivery = it }, label = { Text(tr(lang, "ডেলিভারি", "Delivery")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("${tr(lang, "সর্বমোট", "Total")}: ${formatBdt(computedTotal)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = BrandTeal)
                    OutlinedTextField(paid, { paid = it }, label = { Text(tr(lang, "প্রাপ্ত টাকা (খালি রাখলে পূর্ণ)", "Paid ৳ (blank = full)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (q <= 0) {
                        errorMsg = tr(lang, "পরিমাণ ০ এর বেশি দিন", "Quantity must be greater than 0")
                        return@Button
                    }
                    if (up <= 0.0) {
                        errorMsg = tr(lang, "সঠিক বিক্রয় দর দিন", "Unit price must be greater than 0")
                        return@Button
                    }
                    if (q > selectedProduct.availableOnlineStock) {
                        errorMsg = tr(lang, "পর্যাপ্ত স্টক নেই (উপলব্ধ: ${selectedProduct.availableOnlineStock})", "Insufficient stock (Available: ${selectedProduct.availableOnlineStock})")
                        return@Button
                    }
                    val paidAmt = paid.toSafeDouble() ?: if (paymentMode == "CREDIT") 0.0 else computedTotal
                    onCreateSale(
                        saleType, paymentMode, selectedCustomer?.id, custName, custPhone,
                        selectedProduct.id, q, up, if (saleType == "NEW_CYLINDER") 0 else (emptyRcv.toSafeInt() ?: 0), 0.0, disc, del, paidAmt,
                        custFloor.trim(), custFlat.trim()
                    )
                    showCreate = false
                }) { Text(tr(lang, "বিক্রি সংরক্ষণ", "Complete Sale")) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    editingSale?.let { s ->
        var custName by remember(s.id) { mutableStateOf(s.customerName) }
        var custPhone by remember(s.id) { mutableStateOf(s.customerPhone) }
        var custFloor by remember(s.id) { mutableStateOf(s.customerFloor) }
        var custFlat by remember(s.id) { mutableStateOf(s.customerFlat) }
        var qty by remember(s.id) { mutableStateOf(s.qty.toString()) }
        var unitPrice by remember(s.id) { mutableStateOf(s.unitPrice.toString().removeSuffix(".0")) }
        var emptyRcv by remember(s.id) { mutableStateOf(s.emptyReceived.toString()) }
        var discount by remember(s.id) { mutableStateOf(s.discount.toString().removeSuffix(".0")) }
        var delivery by remember(s.id) { mutableStateOf(s.deliveryCharge.toString().removeSuffix(".0")) }
        var paid by remember(s.id) { mutableStateOf(s.paidAmount.toString().removeSuffix(".0")) }
        var errorMsg by remember(s.id) { mutableStateOf<String?>(null) }
        val q = qty.toSafeInt() ?: 0
        val up = unitPrice.toSafeDouble() ?: 0.0
        val disc = discount.toSafeDouble() ?: 0.0
        val del = delivery.toSafeDouble() ?: 0.0
        val total = ((q.coerceAtLeast(0) * up.coerceAtLeast(0.0)) + del - disc).coerceAtLeast(0.0)

        AlertDialog(
            onDismissRequest = { editingSale = null },
            title = { Text("${tr(lang, "বিক্রয় সম্পাদনা", "Edit Sale")} #${s.invoiceNumber}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${s.brandName} ${s.weightKg}KG (${s.saleType})", fontWeight = FontWeight.SemiBold, color = BrandTeal)
                    OutlinedTextField(custName, { custName = it }, label = { Text(tr(lang, "গ্রাহকের নাম", "Customer Name")) }, singleLine = true)
                    OutlinedTextField(custPhone, { custPhone = it }, label = { Text(tr(lang, "মোবাইল", "Phone")) }, singleLine = true)
                    FloorFlatFields(flatSide = custFlat, floor = custFloor, onFlatSideChange = { custFlat = it }, onFloorChange = { custFloor = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(qty, { qty = it; errorMsg = null }, label = { Text(tr(lang, "পরিমাণ", "Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(unitPrice, { unitPrice = it; errorMsg = null }, label = { Text(tr(lang, "দর ৳", "Rate ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    if (s.saleType != "NEW_CYLINDER") {
                        OutlinedTextField(emptyRcv, { emptyRcv = it }, label = { Text(tr(lang, "খালি প্রাপ্ত", "Empty Received")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(discount, { discount = it }, label = { Text(tr(lang, "ছাড় ৳", "Discount")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(delivery, { delivery = it }, label = { Text(tr(lang, "ডেলিভারি", "Delivery")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("${tr(lang, "সর্বমোট", "Total")}: ${formatBdt(total)}", fontWeight = FontWeight.Bold, color = BrandTeal)
                    OutlinedTextField(paid, { paid = it }, label = { Text(tr(lang, "পরিশোধিত ৳", "Paid ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (q <= 0 || up <= 0.0) {
                        errorMsg = tr(lang, "পরিমাণ ও দর ০ এর বেশি দিন", "Quantity and rate must be greater than 0")
                        return@Button
                    }
                    val paidVal = (paid.toSafeDouble() ?: total).coerceIn(0.0, total)
                    onUpdateSale(
                        s.id, custName, custPhone, custFloor, custFlat,
                        q, up, if (s.saleType == "NEW_CYLINDER") 0 else (emptyRcv.toSafeInt() ?: 0),
                        disc, del, paidVal,
                    )
                    editingSale = null
                }) { Text(tr(lang, "আপডেট", "Update")) }
            },
            dismissButton = { TextButton(onClick = { editingSale = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deleteSaleTarget?.let { s ->
        AlertDialog(
            onDismissRequest = { deleteSaleTarget = null },
            title = { Text(tr(lang, "বিক্রয় মুছে ফেলবেন?", "Delete Sale?")) },
            text = { Text("#${s.invoiceNumber} (${s.customerName} • ${formatBdt(s.totalAmount)}) — ${tr(lang, "স্টক, গ্রাহকের বাকি এবং ক্যাশবুক সমন্বয় করে মুছে ফেলা হবে।", "Stock, customer balance & cash book will be reversed and deleted.")}") },
            confirmButton = {
                Button(
                    onClick = { onDeleteSale(s); deleteSaleTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteSaleTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPurchasesScreen(
    purchases: List<PurchaseEntity>,
    suppliers: List<SupplierEntity>,
    products: List<ProductEntity>,
    onBack: () -> Unit,
    onCreatePurchase: (supplierId: String, productId: String, filled: Int, empty: Int, rate: Double, transport: Double, other: Double, paid: Double, inv: String) -> Unit,
    onOpenSuppliers: () -> Unit = {},
    onOpenProducts: () -> Unit = {},
    onUpdatePurchase: (purchaseId: String, filled: Int, empty: Int, rate: Double, transport: Double, other: Double, paid: Double, inv: String) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onDeletePurchase: (PurchaseEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    var showAdd by remember { mutableStateOf(false) }
    var editingPurchase by remember { mutableStateOf<PurchaseEntity?>(null) }
    var deletePurchaseTarget by remember { mutableStateOf<PurchaseEntity?>(null) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "ক্রয় ব্যবস্থাপনা", "Purchases"), onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, "Add Purchase") }
        },
    ) { pad ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (purchases.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো ক্রয় রেকর্ড নেই", "No purchases yet"), tr(lang, "ক্রয় যোগ করলে স্টক ও সাপ্লায়ার লেজার আপডেট হবে", "Purchases automatically update stock & supplier dues")) }
            }
            items(purchases, key = { it.id }) { p ->
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("#${p.invoiceNumber}", fontWeight = FontWeight.Bold)
                            Text(formatBdt(p.totalAmount), fontWeight = FontWeight.Bold, color = BrandTeal)
                        }
                        Text("${p.supplierName} • ${p.brandName} ${p.weightKg}KG", style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${tr(lang, "ভর্তি", "Filled")}: ${p.filledQty} • ${tr(lang, "খালি", "Empty")}: ${p.emptyQty} • ${tr(lang, "বাকি", "Due")}: ${formatBdt(p.dueAmount)}", style = MaterialTheme.typography.bodySmall, color = if (p.dueAmount > 0) StatusError else StatusSuccess, modifier = Modifier.weight(1f))
                            Row {
                                IconButton(onClick = { editingPurchase = p }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit Purchase")
                                }
                                IconButton(onClick = { deletePurchaseTarget = p }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete Purchase", tint = StatusError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd && (suppliers.isEmpty() || products.isEmpty())) {
        val missingSuppliers = suppliers.isEmpty()
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "ক্রয়ের আগে তথ্য প্রয়োজন", "Setup Required")) },
            text = {
                Text(
                    when {
                        suppliers.isEmpty() && products.isEmpty() ->
                            tr(lang, "ক্রয় এন্ট্রি করার আগে অন্তত একটি সাপ্লায়ার এবং একটি পণ্য যোগ করুন।", "Add at least one Supplier and one Product before recording a purchase.")
                        suppliers.isEmpty() ->
                            tr(lang, "ক্রয় এন্ট্রি করার আগে অন্তত একটি সাপ্লায়ার যোগ করুন।", "Add at least one Supplier before recording a purchase.")
                        else ->
                            tr(lang, "ক্রয় এন্ট্রি করার আগে অন্তত একটি পণ্য যোগ করুন।", "Add at least one Product before recording a purchase.")
                    }
                )
            },
            confirmButton = {
                Button(onClick = {
                    showAdd = false
                    if (missingSuppliers) onOpenSuppliers() else onOpenProducts()
                }) {
                    Text(if (missingSuppliers) tr(lang, "সাপ্লায়ার যোগ", "Add Supplier") else tr(lang, "পণ্য যোগ", "Add Product"))
                }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "বন্ধ", "Close")) } },
        )
    } else if (showAdd) {
        var sup by remember(suppliers) { mutableStateOf(suppliers.first()) }
        var prod by remember(products) { mutableStateOf(products.first()) }
        var filled by remember { mutableStateOf("10") }
        var empty by remember { mutableStateOf("0") }
        var rate by remember { mutableStateOf(prod.purchasePrice.toString().removeSuffix(".0")) }
        var transport by remember { mutableStateOf("0") }
        var other by remember { mutableStateOf("0") }
        var paid by remember { mutableStateOf("") }
        var inv by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        val fQty = filled.toSafeInt() ?: 0
        val eQty = empty.toSafeInt() ?: 0
        val rVal = rate.toSafeDouble() ?: 0.0
        val trVal = transport.toSafeDouble() ?: 0.0
        val otVal = other.toSafeDouble() ?: 0.0
        val total = (fQty.coerceAtLeast(0) * rVal.coerceAtLeast(0.0)) + trVal.coerceAtLeast(0.0) + otVal.coerceAtLeast(0.0)
        val paidVal = paid.toSafeDouble() ?: 0.0
        val due = (total - paidVal).coerceAtLeast(0.0)

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "নতুন ক্রয় এন্ট্রি", "New Purchase")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(lang, "সাপ্লায়ার", "Supplier"), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suppliers.forEach { s -> FilterChip(selected = sup.id == s.id, onClick = { sup = s }, label = { Text(s.name) }) }
                    }
                    Text(tr(lang, "পণ্য", "Product"), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.forEach { p -> FilterChip(selected = prod.id == p.id, onClick = { prod = p; rate = p.purchasePrice.toString().removeSuffix(".0") }, label = { Text("${p.brandName} ${p.weightKg}KG") }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(filled, { filled = it; errorMsg = null }, label = { Text(tr(lang, "ভর্তি সংখ্যা", "Filled Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(empty, { empty = it; errorMsg = null }, label = { Text(tr(lang, "খালি সংখ্যা", "Empty Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(rate, { rate = it; errorMsg = null }, label = { Text(tr(lang, "ক্রয় দর ৳", "Purchase Rate ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(transport, { transport = it }, label = { Text(tr(lang, "পরিবহন", "Transport")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(other, { other = it }, label = { Text(tr(lang, "অন্যান্য", "Other")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text(
                        "${tr(lang, "মোট", "Total")}: ${formatBdt(total)}  •  ${tr(lang, "বাকি", "Due")}: ${formatBdt(due)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = BrandTeal,
                    )
                    OutlinedTextField(paid, { paid = it }, label = { Text(tr(lang, "পরিশোধিত ৳", "Paid Amount ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(inv, { inv = it }, label = { Text(tr(lang, "ইনভয়েস নং (ঐচ্ছিক)", "Invoice #")) }, singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (fQty <= 0 && eQty <= 0) {
                        errorMsg = tr(lang, "ভর্তি বা খালি সিলিন্ডার সংখ্যা দিন", "Enter filled or empty quantity")
                        return@Button
                    }
                    onCreatePurchase(sup.id, prod.id, fQty.coerceAtLeast(0), eQty.coerceAtLeast(0), rVal.coerceAtLeast(0.0), trVal.coerceAtLeast(0.0), otVal.coerceAtLeast(0.0), paidVal.coerceAtLeast(0.0), inv)
                    showAdd = false
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    editingPurchase?.let { p ->
        var filled by remember(p.id) { mutableStateOf(p.filledQty.toString()) }
        var empty by remember(p.id) { mutableStateOf(p.emptyQty.toString()) }
        var rate by remember(p.id) { mutableStateOf(p.purchaseRate.toString().removeSuffix(".0")) }
        var transport by remember(p.id) { mutableStateOf(p.transportCost.toString().removeSuffix(".0")) }
        var other by remember(p.id) { mutableStateOf(p.otherCharges.toString().removeSuffix(".0")) }
        var paid by remember(p.id) { mutableStateOf(p.paidAmount.toString().removeSuffix(".0")) }
        var inv by remember(p.id) { mutableStateOf(p.invoiceNumber) }
        var errorMsg by remember(p.id) { mutableStateOf<String?>(null) }
        val fQty = filled.toSafeInt() ?: 0
        val eQty = empty.toSafeInt() ?: 0
        val rVal = rate.toSafeDouble() ?: 0.0
        val trVal = transport.toSafeDouble() ?: 0.0
        val otVal = other.toSafeDouble() ?: 0.0
        val total = (fQty.coerceAtLeast(0) * rVal.coerceAtLeast(0.0)) + trVal.coerceAtLeast(0.0) + otVal.coerceAtLeast(0.0)
        val paidVal = paid.toSafeDouble() ?: 0.0

        AlertDialog(
            onDismissRequest = { editingPurchase = null },
            title = { Text("${tr(lang, "ক্রয় সম্পাদনা", "Edit Purchase")} #${p.invoiceNumber}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${p.supplierName} • ${p.brandName} ${p.weightKg}KG", fontWeight = FontWeight.SemiBold, color = BrandTeal)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(filled, { filled = it; errorMsg = null }, label = { Text(tr(lang, "ভর্তি সংখ্যা", "Filled Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(empty, { empty = it; errorMsg = null }, label = { Text(tr(lang, "খালি সংখ্যা", "Empty Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(rate, { rate = it; errorMsg = null }, label = { Text(tr(lang, "ক্রয় দর ৳", "Purchase Rate ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(transport, { transport = it }, label = { Text(tr(lang, "পরিবহন", "Transport")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(other, { other = it }, label = { Text(tr(lang, "অন্যান্য", "Other")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("${tr(lang, "মোট", "Total")}: ${formatBdt(total)}", fontWeight = FontWeight.Bold, color = BrandTeal)
                    OutlinedTextField(paid, { paid = it }, label = { Text(tr(lang, "পরিশোধিত ৳", "Paid ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(inv, { inv = it }, label = { Text(tr(lang, "ইনভয়েস নং", "Invoice #")) }, singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (fQty <= 0 && eQty <= 0) {
                        errorMsg = tr(lang, "ভর্তি বা খালি সিলিন্ডার সংখ্যা দিন", "Enter filled or empty quantity")
                        return@Button
                    }
                    onUpdatePurchase(p.id, fQty.coerceAtLeast(0), eQty.coerceAtLeast(0), rVal.coerceAtLeast(0.0), trVal.coerceAtLeast(0.0), otVal.coerceAtLeast(0.0), paidVal.coerceAtLeast(0.0), inv)
                    editingPurchase = null
                }) { Text(tr(lang, "আপডেট", "Update")) }
            },
            dismissButton = { TextButton(onClick = { editingPurchase = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deletePurchaseTarget?.let { p ->
        AlertDialog(
            onDismissRequest = { deletePurchaseTarget = null },
            title = { Text(tr(lang, "ক্রয় মুছে ফেলবেন?", "Delete Purchase?")) },
            text = { Text("#${p.invoiceNumber} (${p.supplierName} • ${formatBdt(p.totalAmount)}) — ${tr(lang, "স্টক, সাপ্লায়ার লেজার ও ক্যাশবুক সমন্বয় করে মুছে ফেলা হবে।", "Stock, supplier ledger & cash book will be reversed and deleted.")}") },
            confirmButton = {
                Button(
                    onClick = { onDeletePurchase(p); deletePurchaseTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deletePurchaseTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminCustomersScreen(
    customers: List<CustomerEntity>,
    ledger: List<CylinderLedgerEntity>,
    onBack: () -> Unit,
    onSaveCustomer: (CustomerEntity) -> Unit,
    onDeleteCustomer: (CustomerEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    var editing by remember { mutableStateOf<CustomerEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<CustomerEntity?>(null) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "গ্রাহক ও লেজার", "Customers & Ledger"), onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { editing = CustomerEntity("", "", "", "") }) { Icon(Icons.Outlined.Add, "Add Customer") } },
    ) { pad ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (customers.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো গ্রাহক নেই", "No customers yet"), tr(lang, "+ বাটনে ট্যাপ করে গ্রাহক যোগ করুন", "Tap + to add a customer")) }
            }
            items(customers, key = { it.id }) { c ->
                val cLedger = ledger.filter { it.customerId == c.id }.take(3)
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Person, null, tint = BrandTeal)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold)
                                val flatFloor = formatFlatFloorSummary(c.flatSide, c.floor)
                                Text(
                                    listOf(c.phone, c.address, flatFloor).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { editing = c }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit Customer")
                            }
                            IconButton(onClick = { deleteTarget = c }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete Customer", tint = StatusError)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill("${tr(lang, "বাকি", "Due")}: ${formatBdt(c.currentDue)}", if (c.currentDue > 0) StatusError else StatusSuccess)
                            StatusPill("${tr(lang, "ডিপোজিট", "Dep")}: ${formatBdt(c.depositBalance)}", BrandTeal)
                            StatusPill("${tr(lang, "হোল্ড", "Held")}: ${c.cylindersHeld}", StatusWarning)
                        }
                        if (cLedger.isNotEmpty()) {
                            HorizontalDivider()
                            cLedger.forEach { l ->
                                Text("• ${l.movementType} (${if (l.qtyChange > 0) "+" else ""}${l.qtyChange}) — ${l.note}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }

    editing?.let { current ->
        var name by remember(current) { mutableStateOf(current.name) }
        var phone by remember(current) { mutableStateOf(current.phone) }
        var addr by remember(current) { mutableStateOf(current.address) }
        var floor by remember(current) { mutableStateOf(current.floor) }
        var flatSide by remember(current) { mutableStateOf(current.flatSide) }
        var due by remember(current) { mutableStateOf(if (current.openingDue > 0) current.openingDue.toString().removeSuffix(".0") else "0") }
        var errorMsg by remember(current) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (current.id.isBlank()) tr(lang, "নতুন গ্রাহক", "Add Customer") else tr(lang, "গ্রাহক সম্পাদনা", "Edit Customer")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it; errorMsg = null }, label = { Text(tr(lang, "নাম *", "Name *")) }, singleLine = true)
                    OutlinedTextField(phone, { phone = it; errorMsg = null }, label = { Text(tr(lang, "মোবাইল *", "Phone *")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(addr, { addr = it }, label = { Text(tr(lang, "ঠিকানা", "Address")) })
                    FloorFlatFields(
                        flatSide = flatSide,
                        floor = floor,
                        onFlatSideChange = { flatSide = it },
                        onFloorChange = { floor = it },
                    )
                    if (current.id.isBlank()) {
                        OutlinedTextField(due, { due = it }, label = { Text(tr(lang, "প্রারম্ভিক বাকি ৳", "Opening Due ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    }
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank() || phone.isBlank()) {
                        errorMsg = tr(lang, "নাম ও মোবাইল নম্বর দিন", "Name and phone are required")
                        return@Button
                    }
                    onSaveCustomer(
                        current.copy(
                            name = name.trim(),
                            phone = phone.trim(),
                            address = addr.trim(),
                            floor = floor.trim(),
                            flatSide = flatSide.trim(),
                            openingDue = if (current.id.isBlank()) (due.toSafeDouble() ?: 0.0) else current.openingDue,
                        )
                    )
                    editing = null
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deleteTarget?.let { c ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr(lang, "গ্রাহক মুছে ফেলবেন?", "Delete Customer?")) },
            text = { Text("${c.name} (${c.phone}) — ${tr(lang, "লোকাল ও Firebase থেকে গ্রাহকের তথ্য মুছে যাবে।", "Customer record will be removed from local storage & Firebase.")}") },
            confirmButton = {
                Button(
                    onClick = { onDeleteCustomer(c); deleteTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminSuppliersScreen(
    suppliers: List<SupplierEntity>,
    onBack: () -> Unit,
    onSaveSupplier: (SupplierEntity) -> Unit,
    onDeleteSupplier: (SupplierEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    var editing by remember { mutableStateOf<SupplierEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<SupplierEntity?>(null) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "সাপ্লায়ার ব্যবস্থাপনা", "Suppliers"), onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { editing = SupplierEntity("", "", "", "", "") }) { Icon(Icons.Outlined.Add, "Add Supplier") } },
    ) { pad ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (suppliers.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো সাপ্লায়ার নেই", "No suppliers yet"), tr(lang, "+ বাটনে ট্যাপ করে সাপ্লায়ার যোগ করুন", "Tap + to add a supplier")) }
            }
            items(suppliers, key = { it.id }) { s ->
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Storefront, null, tint = BrandTeal)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.name, fontWeight = FontWeight.Bold)
                                Text("${s.company} • ${s.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { editing = s }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit Supplier")
                            }
                            IconButton(onClick = { deleteTarget = s }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete Supplier", tint = StatusError)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill("${tr(lang, "মোট ক্রয়", "Bought")}: ${formatBdt(s.totalPurchase)}", BrandTeal)
                            StatusPill("${tr(lang, "বাকি", "Due")}: ${formatBdt(s.currentDue)}", if (s.currentDue > 0) StatusError else StatusSuccess)
                        }
                    }
                }
            }
        }
    }

    editing?.let { current ->
        var name by remember(current) { mutableStateOf(current.name) }
        var company by remember(current) { mutableStateOf(current.company) }
        var phone by remember(current) { mutableStateOf(current.phone) }
        var addr by remember(current) { mutableStateOf(current.address) }
        var errorMsg by remember(current) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (current.id.isBlank()) tr(lang, "নতুন সাপ্লায়ার", "Add Supplier") else tr(lang, "সাপ্লায়ার সম্পাদনা", "Edit Supplier")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it; errorMsg = null }, label = { Text(tr(lang, "নাম *", "Name *")) }, singleLine = true)
                    OutlinedTextField(company, { company = it }, label = { Text(tr(lang, "কোম্পানি", "Company")) }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text(tr(lang, "মোবাইল", "Phone")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(addr, { addr = it }, label = { Text(tr(lang, "ঠিকানা", "Address")) })
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank()) {
                        errorMsg = tr(lang, "সাপ্লায়ারের নাম লিখুন", "Supplier name is required")
                        return@Button
                    }
                    onSaveSupplier(current.copy(name = name.trim(), company = company.trim(), phone = phone.trim(), address = addr.trim()))
                    editing = null
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deleteTarget?.let { s ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr(lang, "সাপ্লায়ার মুছে ফেলবেন?", "Delete Supplier?")) },
            text = { Text("${s.name} — ${tr(lang, "লোকাল ও Firebase থেকে সাপ্লায়ার মুছে যাবে।", "Supplier will be removed from local storage & Firebase.")}") },
            confirmButton = {
                Button(
                    onClick = { onDeleteSupplier(s); deleteTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}
