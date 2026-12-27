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
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.core.tr
import com.example.data.CustomerEntity
import com.example.data.CylinderLedgerEntity
import com.example.data.ProductEntity
import com.example.data.PurchaseEntity
import com.example.data.SaleEntity
import com.example.data.ShopSettingsEntity
import com.example.data.SupplierEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenHeader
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
        depositAmount: Double, discount: Double, deliveryCharge: Double, paidAmount: Double
    ) -> Unit,
    onViewInvoice: (InvoiceData) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var showCreate by remember { mutableStateOf(false) }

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
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill("${tr(lang, "পরিশোধ", "Paid")}: ${formatBdt(s.paidAmount)}", StatusSuccess)
                                        if (s.dueAmount > 0) StatusPill("${tr(lang, "বাকি", "Due")}: ${formatBdt(s.dueAmount)}", StatusError)
                                    }
                                    TextButton(onClick = { onViewInvoice(InvoiceHelper.fromSale(s)) }) {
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

    if (showCreate && products.isNotEmpty()) {
        var saleType by remember { mutableStateOf("EXCHANGE") }
        var paymentMode by remember { mutableStateOf("CASH") }
        var selectedProduct by remember { mutableStateOf(products.first()) }
        var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
        var custName by remember { mutableStateOf("Walk-in Customer") }
        var custPhone by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("1") }
        var unitPrice by remember { mutableStateOf(selectedProduct.sellingPrice.toString()) }
        var emptyRcv by remember { mutableStateOf("1") }
        var deposit by remember { mutableStateOf(settings.defaultDepositAmount.toString()) }
        var discount by remember { mutableStateOf("0") }
        var delivery by remember { mutableStateOf("0") }
        var paid by remember { mutableStateOf("") }

        val q = qty.toIntOrNull() ?: 1
        val up = unitPrice.toDoubleOrNull() ?: selectedProduct.sellingPrice
        val dep = if (saleType == "NEW_CYLINDER") (deposit.toDoubleOrNull() ?: 0.0) * q else 0.0
        val disc = discount.toDoubleOrNull() ?: 0.0
        val del = delivery.toDoubleOrNull() ?: 0.0
        val computedTotal = ((q * up) + dep + del - disc).coerceAtLeast(0.0)

        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text(tr(lang, "নতুন বিক্রয়", "New Counter Sale")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WALK_IN", "EXCHANGE", "NEW_CYLINDER", "CUSTOMER").forEach { t ->
                            FilterChip(selected = saleType == t, onClick = {
                                saleType = t
                                if (t == "NEW_CYLINDER") emptyRcv = "0" else emptyRcv = qty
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
                                onClick = { selectedProduct = p; unitPrice = p.sellingPrice.toString() },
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
                                    onClick = { selectedCustomer = c; custName = c.name; custPhone = c.phone },
                                    label = { Text(c.name) },
                                )
                            }
                        }
                    }
                    OutlinedTextField(custName, { custName = it }, label = { Text(tr(lang, "গ্রাহকের নাম", "Customer Name")) }, singleLine = true)
                    OutlinedTextField(custPhone, { custPhone = it }, label = { Text(tr(lang, "মোবাইল", "Phone")) }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(qty, { qty = it; if (saleType != "NEW_CYLINDER") emptyRcv = it }, label = { Text(tr(lang, "পরিমাণ", "Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(unitPrice, { unitPrice = it }, label = { Text(tr(lang, "দর ৳", "Rate ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    if (saleType == "NEW_CYLINDER") {
                        OutlinedTextField(deposit, { deposit = it }, label = { Text(tr(lang, "প্রতি সিলিন্ডার ডিপোজিট ৳", "Deposit / Unit ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    } else {
                        OutlinedTextField(emptyRcv, { emptyRcv = it }, label = { Text(tr(lang, "খালি সিলিন্ডার প্রাপ্ত", "Empty Received")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(discount, { discount = it }, label = { Text(tr(lang, "ছাড় ৳", "Discount")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(delivery, { delivery = it }, label = { Text(tr(lang, "ডেলিভারি", "Delivery")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("${tr(lang, "সর্বমোট", "Total")}: ${formatBdt(computedTotal)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = BrandTeal)
                    OutlinedTextField(paid, { paid = it }, label = { Text(tr(lang, "প্রাপ্ত টাকা (খালি রাখলে পূর্ণ)", "Paid ৳ (blank = full)")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paidAmt = paid.toDoubleOrNull() ?: if (paymentMode == "CREDIT") 0.0 else computedTotal
                    onCreateSale(
                        saleType, paymentMode, selectedCustomer?.id, custName, custPhone,
                        selectedProduct.id, q, up, emptyRcv.toIntOrNull() ?: 0, dep, disc, del, paidAmt
                    )
                    showCreate = false
                }) { Text(tr(lang, "বিক্রি সংরক্ষণ", "Complete Sale")) }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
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
) {
    val lang = LocalAppLanguage.current
    var showAdd by remember { mutableStateOf(false) }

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
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("#${p.invoiceNumber}", fontWeight = FontWeight.Bold)
                            Text(formatBdt(p.totalAmount), fontWeight = FontWeight.Bold, color = BrandTeal)
                        }
                        Text("${p.supplierName} • ${p.brandName} ${p.weightKg}KG", style = MaterialTheme.typography.bodyMedium)
                        Text("${tr(lang, "ভর্তি", "Filled")}: ${p.filledQty} • ${tr(lang, "খালি", "Empty")}: ${p.emptyQty} • ${tr(lang, "বাকি", "Due")}: ${formatBdt(p.dueAmount)}", style = MaterialTheme.typography.bodySmall, color = if (p.dueAmount > 0) StatusError else StatusSuccess)
                    }
                }
            }
        }
    }

    if (showAdd && suppliers.isNotEmpty() && products.isNotEmpty()) {
        var sup by remember { mutableStateOf(suppliers.first()) }
        var prod by remember { mutableStateOf(products.first()) }
        var filled by remember { mutableStateOf("10") }
        var empty by remember { mutableStateOf("0") }
        var rate by remember { mutableStateOf(prod.purchasePrice.toString()) }
        var transport by remember { mutableStateOf("0") }
        var other by remember { mutableStateOf("0") }
        var paid by remember { mutableStateOf("") }
        var inv by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "নতুন ক্রয় এন্ট্রি", "New Purchase")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suppliers.forEach { s -> FilterChip(selected = sup.id == s.id, onClick = { sup = s }, label = { Text(s.name) }) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.forEach { p -> FilterChip(selected = prod.id == p.id, onClick = { prod = p; rate = p.purchasePrice.toString() }, label = { Text("${p.brandName} ${p.weightKg}KG") }) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(filled, { filled = it }, label = { Text(tr(lang, "ভর্তি সংখ্যা", "Filled Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(empty, { empty = it }, label = { Text(tr(lang, "খালি সংখ্যা", "Empty Qty")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(rate, { rate = it }, label = { Text(tr(lang, "ক্রয় দর ৳", "Purchase Rate ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(transport, { transport = it }, label = { Text(tr(lang, "পরিবহন", "Transport")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(other, { other = it }, label = { Text(tr(lang, "অন্যান্য", "Other")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(paid, { paid = it }, label = { Text(tr(lang, "পরিশোধিত ৳", "Paid Amount ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(inv, { inv = it }, label = { Text(tr(lang, "ইনভয়েস নং (ঐচ্ছিক)", "Invoice #")) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreatePurchase(
                        sup.id, prod.id, filled.toIntOrNull() ?: 0, empty.toIntOrNull() ?: 0,
                        rate.toDoubleOrNull() ?: 0.0, transport.toDoubleOrNull() ?: 0.0,
                        other.toDoubleOrNull() ?: 0.0, paid.toDoubleOrNull() ?: 0.0, inv
                    )
                    showAdd = false
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminCustomersScreen(
    customers: List<CustomerEntity>,
    ledger: List<CylinderLedgerEntity>,
    onBack: () -> Unit,
    onSaveCustomer: (CustomerEntity) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "গ্রাহক ও লেজার", "Customers & Ledger"), onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, "Add Customer") } },
    ) { pad ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(customers, key = { it.id }) { c ->
                val cLedger = ledger.filter { it.customerId == c.id }.take(3)
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Person, null, tint = BrandTeal)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold)
                                Text("${c.phone} • ${c.address}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        var due by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "নতুন গ্রাহক", "Add Customer")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(tr(lang, "নাম", "Name")) }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text(tr(lang, "মোবাইল", "Phone")) }, singleLine = true)
                    OutlinedTextField(addr, { addr = it }, label = { Text(tr(lang, "ঠিকানা", "Address")) })
                    OutlinedTextField(due, { due = it }, label = { Text(tr(lang, "প্রারম্ভিক বাকি ৳", "Opening Due ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveCustomer(CustomerEntity("", name, phone, addr, openingDue = due.toDoubleOrNull() ?: 0.0))
                    showAdd = false
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminSuppliersScreen(
    suppliers: List<SupplierEntity>,
    onBack: () -> Unit,
    onSaveSupplier: (SupplierEntity) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var showAdd by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "সাপ্লায়ার ব্যবস্থাপনা", "Suppliers"), onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, "Add Supplier") } },
    ) { pad ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(suppliers, key = { it.id }) { s ->
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Storefront, null, tint = BrandTeal)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(s.name, fontWeight = FontWeight.Bold)
                                Text("${s.company} • ${s.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var company by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var addr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "নতুন সাপ্লায়ার", "Add Supplier")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(tr(lang, "নাম", "Name")) }, singleLine = true)
                    OutlinedTextField(company, { company = it }, label = { Text(tr(lang, "কোম্পানি", "Company")) }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text(tr(lang, "মোবাইল", "Phone")) }, singleLine = true)
                    OutlinedTextField(addr, { addr = it }, label = { Text(tr(lang, "ঠিকানা", "Address")) })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveSupplier(SupplierEntity("", name, company, phone, addr))
                    showAdd = false
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}
