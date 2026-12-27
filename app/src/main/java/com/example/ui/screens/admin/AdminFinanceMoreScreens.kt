package com.example.ui.screens.admin

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Tag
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AppPermissionHelper
import com.example.core.LocalAppLanguage
import com.example.core.LocationHelper
import com.example.core.PairedPrinter
import com.example.core.ThermalPrinterHelper
import com.example.core.formatBdt
import com.example.core.formatDateTime
import com.example.core.roleLabel
import com.example.core.toSafeDouble
import com.example.core.toSafeInt
import com.example.core.tr
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.example.ui.components.AppPermissionsCard
import kotlinx.coroutines.launch
import com.example.data.AppNotificationEntity
import com.example.data.AppUserEntity
import com.example.data.AuditLogEntity
import com.example.data.CashTransactionEntity
import com.example.data.CustomerEntity
import com.example.data.DepositEntity
import com.example.data.DueCollectionEntity
import com.example.data.ExpenseEntity
import com.example.data.OnlineOrderEntity
import com.example.data.OrderStatuses
import com.example.data.ProductEntity
import com.example.data.PurchaseEntity
import com.example.data.SaleEntity
import com.example.data.ShopSettingsEntity
import com.example.data.SupplierEntity
import com.example.data.SyncQueueEntity
import com.example.data.UserRoles
import com.example.ui.DashboardMetrics
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenHeader
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun AdminMoreScreen(
    user: AppUserEntity,
    onNavigate: (AdminRoute) -> Unit,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onLogout: () -> Unit,
    darkTheme: Boolean,
) {
    val lang = LocalAppLanguage.current
    val isOwner = user.role == UserRoles.OWNER
    val canFinance = user.role == UserRoles.OWNER || user.role == UserRoles.MANAGER

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(tr(lang, "আরো মেনু", "More Modules"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
        }
        item { MoreRow(Icons.Outlined.Tag, tr(lang, "ব্র্যান্ড ব্যবস্থাপনা", "Brand Management")) { onNavigate(AdminRoute.BRANDS) } }
        if (canFinance) {
            item { MoreRow(Icons.Outlined.AddShoppingCart, tr(lang, "ক্রয় ব্যবস্থাপনা", "Purchases")) { onNavigate(AdminRoute.PURCHASES) } }
        }
        item { MoreRow(Icons.Outlined.People, tr(lang, "গ্রাহক ও লেজার", "Customers & Ledger")) { onNavigate(AdminRoute.CUSTOMERS) } }
        if (canFinance) {
            item { MoreRow(Icons.Outlined.Storefront, tr(lang, "সাপ্লায়ার ব্যবস্থাপনা", "Suppliers")) { onNavigate(AdminRoute.SUPPLIERS) } }
            item { MoreRow(Icons.Outlined.Savings, tr(lang, "সিলিন্ডার ডিপোজিট", "Cylinder Deposits")) { onNavigate(AdminRoute.DEPOSITS) } }
            item { MoreRow(Icons.Outlined.ReceiptLong, tr(lang, "খরচ ব্যবস্থাপনা", "Expenses")) { onNavigate(AdminRoute.EXPENSES) } }
            item { MoreRow(Icons.Outlined.Payments, tr(lang, "বাকি আদায় ও পরিশোধ", "Due Collections")) { onNavigate(AdminRoute.DUES) } }
            item { MoreRow(Icons.Outlined.Assessment, tr(lang, "হিসাব ও রিপোর্ট (১৭)", "Accounting & Reports (17)")) { onNavigate(AdminRoute.REPORTS) } }
        }
        item { MoreRow(Icons.Outlined.LocalShipping, tr(lang, "ডেলিভারি কনসোল", "Delivery Console")) { onNavigate(AdminRoute.DELIVERY_CONSOLE) } }
        if (isOwner) {
            item { MoreRow(Icons.Outlined.Badge, tr(lang, "কর্মচারী ও অনুমতি", "Staff & Permissions")) { onNavigate(AdminRoute.STAFF) } }
            item { MoreRow(Icons.Outlined.History, tr(lang, "অডিট লগ", "Audit Logs")) { onNavigate(AdminRoute.AUDIT) } }
        }
        item { MoreRow(Icons.Outlined.Sync, tr(lang, "অফলাইন সিঙ্ক কিউ", "Offline Sync Queue")) { onNavigate(AdminRoute.SYNC) } }
        item { MoreRow(Icons.Outlined.Notifications, tr(lang, "নোটিফিকেশন", "Notifications")) { onNavigate(AdminRoute.NOTIFICATIONS) } }
        if (isOwner) {
            item { MoreRow(Icons.Outlined.Settings, tr(lang, "সেটিংস ও প্রিন্টার", "Settings & Printer")) { onNavigate(AdminRoute.SETTINGS) } }
        }
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "ডার্ক থিম", "Dark Theme"))
                        Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "ভাষা: বাংলা / English", "Language: বাংলা / English"))
                        OutlinedButton(onClick = onToggleLanguage) { Text(if (lang.code == "bn") "English" else "বাংলা") }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = StatusError)
                Spacer(Modifier.width(8.dp))
                Text(tr(lang, "লগআউট", "Sign Out"), color = StatusError)
            }
        }
    }
}

@Composable
private fun MoreRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = BrandTeal)
            Spacer(Modifier.width(12.dp))
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminExpensesScreen(
    expenses: List<ExpenseEntity>,
    onBack: () -> Unit,
    onAddExpense: (category: String, amount: Double, desc: String, method: String) -> Unit,
    onUpdateExpense: (ExpenseEntity) -> Unit = {},
    onDeleteExpense: (ExpenseEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    val categories = listOf(
        "Shop Rent", "Employee Salary", "Transport", "Vehicle Rent",
        "Loading", "Unloading", "Electricity", "Maintenance", "Other Expenses"
    )
    var showAdd by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var deleteExpenseTarget by remember { mutableStateOf<ExpenseEntity?>(null) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "খরচ ব্যবস্থাপনা", "Expenses"), onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, "Add") } },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (expenses.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো খরচ রেকর্ড নেই", "No expenses recorded"), tr(lang, "প্রতিদিনের খরচ যোগ করুন", "Expenses are deducted from True COGS Profit")) }
            }
            items(expenses, key = { it.id }) { e ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.category, fontWeight = FontWeight.Bold)
                            Text(e.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${e.paymentMethod} • ${formatDateTime(e.expenseDate)}", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatBdt(e.amount), fontWeight = FontWeight.Bold, color = StatusError)
                            IconButton(onClick = { editingExpense = e }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit Expense")
                            }
                            IconButton(onClick = { deleteExpenseTarget = e }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete Expense", tint = StatusError)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd || editingExpense != null) {
        val current = editingExpense
        var cat by remember(current?.id) { mutableStateOf(current?.category ?: categories.first()) }
        var amount by remember(current?.id) { mutableStateOf(current?.amount?.toString()?.removeSuffix(".0") ?: "") }
        var desc by remember(current?.id) { mutableStateOf(current?.description ?: "") }
        var errorMsg by remember(current?.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAdd = false; editingExpense = null },
            title = { Text(if (current == null) tr(lang, "খরচ যোগ করুন", "Record Expense") else tr(lang, "খরচ সম্পাদনা", "Edit Expense")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { c -> FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) }) }
                    }
                    OutlinedTextField(amount, { amount = it; errorMsg = null }, label = { Text(tr(lang, "পরিমাণ ৳", "Amount ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, isError = errorMsg != null)
                    OutlinedTextField(desc, { desc = it }, label = { Text(tr(lang, "বিবরণ", "Description")) })
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amount.toSafeDouble() ?: 0.0
                    if (amt <= 0.0) {
                        errorMsg = tr(lang, "০ এর বেশি পরিমাণ লিখুন", "Enter an amount greater than 0")
                        return@Button
                    }
                    if (current == null) {
                        onAddExpense(cat, amt, desc, "CASH")
                        showAdd = false
                    } else {
                        onUpdateExpense(current.copy(category = cat, amount = amt, description = desc.trim()))
                        editingExpense = null
                    }
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false; editingExpense = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deleteExpenseTarget?.let { e ->
        AlertDialog(
            onDismissRequest = { deleteExpenseTarget = null },
            title = { Text(tr(lang, "খরচ মুছে ফেলবেন?", "Delete Expense?")) },
            text = { Text("${e.category} (${formatBdt(e.amount)}) — ${tr(lang, "খরচ ও ক্যাশবুক এন্ট্রি মুছে যাবে।", "Expense & cash transaction will be deleted.")}") },
            confirmButton = {
                Button(
                    onClick = { onDeleteExpense(e); deleteExpenseTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteExpenseTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminDuesScreen(
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    dueHistory: List<DueCollectionEntity>,
    onBack: () -> Unit,
    onCollect: (partyType: String, partyId: String, amount: Double, note: String) -> Unit,
) {
    val lang = LocalAppLanguage.current
    var target by remember { mutableStateOf<Triple<String, String, String>?>(null) } // type, id, name

    Scaffold(topBar = { SubScreenHeader(tr(lang, "বাকি ব্যবস্থাপনা", "Due Management"), onBack) }) { pad ->
        val custDues = customers.filter { it.currentDue > 0 }
        val supDues = suppliers.filter { it.currentDue > 0 }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (custDues.isEmpty() && supDues.isEmpty() && dueHistory.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো বাকি নেই", "No pending dues"), tr(lang, "বাকি বিক্রি বা ক্রয় হলে এখানে দেখাবে", "Credit sales and purchase dues appear here")) }
            }
            if (custDues.isNotEmpty()) {
                item { Text(tr(lang, "গ্রাহকের বাকি", "Customer Dues"), fontWeight = FontWeight.Bold) }
                items(custDues, key = { "c_${it.id}" }) { c ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.name, fontWeight = FontWeight.Bold)
                                Text("${tr(lang, "বাকি", "Due")}: ${formatBdt(c.currentDue)}", color = StatusError, fontWeight = FontWeight.SemiBold)
                            }
                            Button(onClick = { target = Triple("CUSTOMER", c.id, c.name) }) { Text(tr(lang, "আদায়", "Collect")) }
                        }
                    }
                }
            }
            if (supDues.isNotEmpty()) {
                item { Text(tr(lang, "সাপ্লায়ারের বাকি", "Supplier Dues"), fontWeight = FontWeight.Bold) }
                items(supDues, key = { "s_${it.id}" }) { s ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, fontWeight = FontWeight.Bold)
                                Text("${tr(lang, "বাকি", "Due")}: ${formatBdt(s.currentDue)}", color = StatusWarning, fontWeight = FontWeight.SemiBold)
                            }
                            Button(onClick = { target = Triple("SUPPLIER", s.id, s.name) }) { Text(tr(lang, "পরিশোধ", "Pay")) }
                        }
                    }
                }
            }
            if (dueHistory.isNotEmpty()) {
                item { Text(tr(lang, "আদায় হিস্ট্রি", "Payment History"), fontWeight = FontWeight.Bold) }
                items(dueHistory, key = { it.id }) { d ->
                    Text("• ${d.partyType}: ${d.partyName} — ${formatBdt(d.amount)} (${formatDateTime(d.createdAt)})", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    target?.let { (type, id, name) ->
        var amt by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text("$name (${type})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(amt, { amt = it; errorMsg = null }, label = { Text(tr(lang, "পরিমাণ ৳", "Amount ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, isError = errorMsg != null)
                    OutlinedTextField(note, { note = it }, label = { Text(tr(lang, "নোট", "Note")) }, singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = amt.toSafeDouble() ?: 0.0
                    if (v <= 0.0) {
                        errorMsg = tr(lang, "০ এর বেশি পরিমাণ লিখুন", "Enter an amount greater than 0")
                        return@Button
                    }
                    onCollect(type, id, v, note)
                    target = null
                }) { Text(tr(lang, "নিশ্চিত", "Save")) }
            },
            dismissButton = { TextButton(onClick = { target = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminDepositsScreen(
    customers: List<CustomerEntity>,
    deposits: List<DepositEntity>,
    onBack: () -> Unit,
    onAdjust: (customerId: String, type: String, amount: Double, qty: Int, note: String) -> Unit,
) {
    val lang = LocalAppLanguage.current
    val totalLiability = remember(customers) { customers.sumOf { it.depositBalance } }
    var target by remember { mutableStateOf<CustomerEntity?>(null) }

    Scaffold(topBar = { SubScreenHeader(tr(lang, "সিলিন্ডার ডিপোজিট", "Cylinder Deposits"), onBack) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(tr(lang, "মোট ডিপোজিট দায় (পুরনো রেকর্ড)", "Total Deposit Records (Legacy)"), style = MaterialTheme.typography.labelMedium)
                        Text(formatBdt(totalLiability), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            tr(lang, "নতুন নীতিমালা: সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়। নতুন ও এক্সচেঞ্জ বিক্রয় সরাসরি নির্ধারিত মূল্যে হয়।", "Policy: No money is refunded for cylinders. New & Exchange orders use direct selling prices."),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
            if (customers.isEmpty()) {
                item { EmptyStateView(tr(lang, "কোনো গ্রাহক নেই", "No customers yet"), tr(lang, "গ্রাহক যোগ করলে ডিপোজিট সমন্বয় করা যাবে", "Add customers to track cylinder deposit liabilities")) }
            }
            items(customers, key = { it.id }) { c ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Bold)
                            Text("${tr(lang, "ডিপোজিট", "Balance")}: ${formatBdt(c.depositBalance)} • ${tr(lang, "সিলিন্ডার হোল্ড", "Held")}: ${c.cylindersHeld}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { target = c }) { Text(tr(lang, "সমন্বয়", "Adjust")) }
                    }
                }
            }
            items(deposits, key = { it.id }) { d ->
                Text("• ${d.type} | ${d.customerName}: ${formatBdt(d.amount)} (${d.cylinderQty} cyl) — ${d.note}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    target?.let { c ->
        var type by remember { mutableStateOf("RECEIVED") }
        var amt by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("1") }
        var note by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { target = null },
            title = { Text(c.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("RECEIVED", "ADJUSTMENT").forEach { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) }) }
                    }
                    OutlinedTextField(amt, { amt = it; errorMsg = null }, label = { Text(tr(lang, "পরিমাণ ৳", "Amount ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, isError = errorMsg != null)
                    OutlinedTextField(qty, { qty = it }, label = { Text(tr(lang, "সিলিন্ডার সংখ্যা", "Cylinders")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(note, { note = it }, label = { Text(tr(lang, "নোট", "Note")) }, singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val v = amt.toSafeDouble() ?: 0.0
                    if (v <= 0.0) {
                        errorMsg = tr(lang, "০ এর বেশি পরিমাণ লিখুন", "Enter an amount greater than 0")
                        return@Button
                    }
                    onAdjust(c.id, type, v, qty.toSafeInt() ?: 0, note)
                    target = null
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { target = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminReportsScreen(
    metrics: DashboardMetrics,
    sales: List<SaleEntity>,
    purchases: List<PurchaseEntity>,
    orders: List<OnlineOrderEntity>,
    products: List<ProductEntity>,
    cashTx: List<CashTransactionEntity>,
    onBack: () -> Unit,
) {
    val lang = LocalAppLanguage.current
    val riderSummary = remember(orders) {
        orders.filter { it.deliveryPersonName.isNotBlank() && it.orderStatus == OrderStatuses.DELIVERED }
            .groupBy { it.deliveryPersonName }
            .mapValues { (_, list) -> list.sumOf { it.codCollected } }
    }
    val cashIn = remember(cashTx) { cashTx.filter { it.direction == "IN" }.sumOf { it.amount } }
    val cashOut = remember(cashTx) { cashTx.filter { it.direction == "OUT" }.sumOf { it.amount } }

    val reports = listOf(
        "1. Daily / Selected Sales Report" to formatBdt(metrics.salesTotal),
        "2. Total Counter Invoices" to "${sales.size}",
        "3. Purchase Report" to "${purchases.size} (${formatBdt(metrics.purchaseTotal)})",
        "4. True Profit (COGS Basis)" to formatBdt(metrics.trueProfit),
        "5. Deposit Liability (Excluded from Revenue)" to formatBdt(metrics.totalDepositLiability),
        "6. Customer Due Report" to formatBdt(metrics.totalCustomerDue),
        "7. Supplier Due Report" to formatBdt(metrics.totalSupplierDue),
        "8. Cash Book In / Out" to "In ${formatBdt(cashIn)} | Out ${formatBdt(cashOut)}",
        "9. Expense Report" to formatBdt(metrics.expensesTotal),
        "10. Filled Cylinder Stock Report" to "${metrics.filledStock} (${formatBdt(metrics.stockValuation)})",
        "11. Empty Cylinder Stock Report" to "${metrics.emptyStock}",
        "12. Customer Held Cylinders" to "${metrics.customerHeldCylinders}",
        "13. COD Collection Report" to formatBdt(metrics.codCollection),
        "14. Delivery Completed Count" to "${metrics.deliveredOrders}",
        "15. Order Cancellation Report" to "${metrics.cancelledOrders}",
        "16. Empty Return Exceptions" to "${orders.count { it.missingEmptyQuantity > 0 }}",
        "17. Damaged Cylinders" to "${metrics.damagedStock}",
    )

    Scaffold(topBar = { SubScreenHeader(tr(lang, "হিসাব ও রিপোর্ট", "Accounting & Reports"), onBack) }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(reports) { (title, value) ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(value, fontWeight = FontWeight.Bold, color = BrandTeal)
                    }
                }
            }
            if (riderSummary.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    Text(tr(lang, "ডেলিভারি ম্যান কালেকশন", "Delivery Person COD Collection"), fontWeight = FontWeight.Bold)
                }
                items(riderSummary.entries.toList()) { (rider, amt) ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rider)
                            Text(formatBdt(amt), fontWeight = FontWeight.Bold, color = StatusSuccess)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminStaffScreen(
    users: List<AppUserEntity>,
    onBack: () -> Unit,
    onAddEmployee: (name: String, phone: String, email: String, pass: String, role: String) -> Unit,
    onToggleActive: (AppUserEntity) -> Unit,
    onUpdateEmployee: (target: AppUserEntity, name: String, phone: String, email: String, newPassword: String, role: String, isActive: Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteEmployee: (AppUserEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    var showAdd by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<AppUserEntity?>(null) }
    var deleteUserTarget by remember { mutableStateOf<AppUserEntity?>(null) }

    Scaffold(
        topBar = { SubScreenHeader(tr(lang, "কর্মচারী ও অনুমতি", "Staff & Permissions"), onBack) },
        floatingActionButton = { FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Outlined.Add, "Add Staff") } },
    ) { pad ->
        val staffList = users.filter { it.role != UserRoles.CUSTOMER }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (staffList.size <= 1) {
                item { EmptyStateView(tr(lang, "কোনো কর্মচারী নেই", "No staff added yet"), tr(lang, "+ বাটনে ট্যাপ করে ম্যানেজার, সেলসম্যান বা ডেলিভারি ম্যান যোগ করুন", "Tap + to create Manager, Salesman, or Delivery accounts")) }
            }
            items(staffList, key = { it.id }) { u ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.name, fontWeight = FontWeight.Bold)
                            Text("${u.phone} • ${roleLabel(u.role, lang)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (u.role != UserRoles.OWNER) {
                            IconButton(onClick = { editingUser = u }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit Employee")
                            }
                            IconButton(onClick = { deleteUserTarget = u }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete Employee", tint = StatusError)
                            }
                            Switch(checked = u.isActive, onCheckedChange = { onToggleActive(u) })
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(UserRoles.DELIVERY_MAN) }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(tr(lang, "নতুন কর্মচারী", "Create Employee")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(UserRoles.MANAGER, UserRoles.SALESMAN, UserRoles.DELIVERY_MAN).forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(roleLabel(r, lang)) })
                        }
                    }
                    OutlinedTextField(name, { name = it; errorMsg = null }, label = { Text(tr(lang, "নাম *", "Name *")) }, singleLine = true)
                    OutlinedTextField(phone, { phone = it; errorMsg = null }, label = { Text(tr(lang, "লগইন আইডি / মোবাইল *", "Login ID / Phone *")) }, singleLine = true)
                    OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true)
                    OutlinedTextField(pin, { pin = it; errorMsg = null }, label = { Text(tr(lang, "পাসওয়ার্ড / PIN (কমপক্ষে ৪ অক্ষর) *", "Password / PIN (min 4 chars) *")) }, singleLine = true)
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank() || phone.isBlank()) {
                        errorMsg = tr(lang, "নাম এবং লগইন আইডি/মোবাইল দিন", "Name and Login ID/Phone are required")
                        return@Button
                    }
                    if (pin.length < 4) {
                        errorMsg = tr(lang, "কমপক্ষে ৪ অক্ষরের পাসওয়ার্ড/PIN দিন", "Password / PIN must be at least 4 characters")
                        return@Button
                    }
                    onAddEmployee(name.trim(), phone.trim(), email.trim(), pin, role)
                    showAdd = false
                }) { Text(tr(lang, "যোগ করুন", "Create")) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    editingUser?.let { u ->
        var name by remember(u.id) { mutableStateOf(u.name) }
        var phone by remember(u.id) { mutableStateOf(u.phone) }
        var email by remember(u.id) { mutableStateOf(u.email) }
        var newPin by remember(u.id) { mutableStateOf("") }
        var role by remember(u.id) { mutableStateOf(u.role) }
        var active by remember(u.id) { mutableStateOf(u.isActive) }
        var errorMsg by remember(u.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editingUser = null },
            title = { Text(tr(lang, "কর্মচারী সম্পাদনা", "Edit Employee")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(UserRoles.MANAGER, UserRoles.SALESMAN, UserRoles.DELIVERY_MAN).forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(roleLabel(r, lang)) })
                        }
                    }
                    OutlinedTextField(name, { name = it; errorMsg = null }, label = { Text(tr(lang, "নাম *", "Name *")) }, singleLine = true)
                    OutlinedTextField(phone, { phone = it; errorMsg = null }, label = { Text(tr(lang, "লগইন আইডি / মোবাইল *", "Login ID / Phone *")) }, singleLine = true)
                    OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true)
                    OutlinedTextField(newPin, { newPin = it; errorMsg = null }, label = { Text(tr(lang, "নতুন পাসওয়ার্ড / PIN (ঐচ্ছিক)", "New Password / PIN (optional)")) }, singleLine = true)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr(lang, "সক্রিয় অ্যাকাউন্ট", "Active Account"))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    errorMsg?.let { Text(it, color = StatusError, style = MaterialTheme.typography.labelSmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isBlank() || phone.isBlank()) {
                        errorMsg = tr(lang, "নাম এবং লগইন আইডি/মোবাইল দিন", "Name and Login ID/Phone are required")
                        return@Button
                    }
                    if (newPin.isNotBlank() && newPin.trim().length < 4) {
                        errorMsg = tr(lang, "কমপক্ষে ৪ অক্ষরের পাসওয়ার্ড/PIN দিন", "Password / PIN must be at least 4 characters")
                        return@Button
                    }
                    onUpdateEmployee(u, name.trim(), phone.trim(), email.trim(), newPin.trim(), role, active)
                    editingUser = null
                }) { Text(tr(lang, "সংরক্ষণ", "Save")) }
            },
            dismissButton = { TextButton(onClick = { editingUser = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }

    deleteUserTarget?.let { u ->
        AlertDialog(
            onDismissRequest = { deleteUserTarget = null },
            title = { Text(tr(lang, "কর্মচারী মুছে ফেলবেন?", "Delete Employee?")) },
            text = { Text("${u.name} (${u.phone}) — ${tr(lang, "অ্যাকাউন্টটি লোকাল ও Firebase থেকে মুছে যাবে।", "Account will be deleted from local storage & Firebase.")}") },
            confirmButton = {
                Button(
                    onClick = { onDeleteEmployee(u); deleteUserTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteUserTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}

@Composable
fun AdminSyncAuditNotificationsScreen(
    mode: String, // SYNC, NOTIFICATIONS, AUDIT
    syncQueue: List<SyncQueueEntity>,
    notifications: List<AppNotificationEntity>,
    auditLogs: List<AuditLogEntity>,
    rtdbStatus: com.example.data.RtdbStatus = com.example.data.RtdbStatus.CONNECTING,
    rtdbError: String? = null,
    onBack: () -> Unit,
    onSyncNow: () -> Unit,
    onMarkAllRead: () -> Unit,
) {
    val lang = LocalAppLanguage.current
    val title = when (mode) {
        "SYNC" -> tr(lang, "Firebase RTDB সিঙ্ক", "Firebase RTDB Sync")
        "NOTIFICATIONS" -> tr(lang, "নোটিফিকেশন", "Notifications")
        else -> tr(lang, "অডিট লগ", "Audit Logs")
    }
    Scaffold(
        topBar = {
            SubScreenHeader(title, onBack, actions = {
                if (mode == "SYNC") TextButton(onClick = onSyncNow) { Text(tr(lang, "সিঙ্ক", "Sync Now")) }
                if (mode == "NOTIFICATIONS") TextButton(onClick = onMarkAllRead) { Text(tr(lang, "সব পড়া", "Read All")) }
            })
        }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (mode) {
                "SYNC" -> {
                    item {
                        val context = LocalContext.current
                        val isInternetOn = AppPermissionHelper.isInternetAvailable(context)
                        val (label, color) = when {
                            !isInternetOn -> tr(lang, "ইন্টারনেট নেই", "No Internet") to StatusWarning
                            rtdbStatus == com.example.data.RtdbStatus.CONNECTED -> tr(lang, "লাইভ সংযুক্ত", "Connected Live") to StatusSuccess
                            rtdbStatus == com.example.data.RtdbStatus.CONNECTING -> tr(lang, "সংযুক্ত হচ্ছে", "Connecting") to StatusInfo
                            rtdbStatus == com.example.data.RtdbStatus.OFFLINE -> tr(lang, "অফলাইন মোড", "Offline") to StatusWarning
                            else -> tr(lang, "সিঙ্ক ত্রুটি", "Sync Error") to StatusError
                        }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("DB Folder: Gas Manager BD", fontWeight = FontWeight.Bold)
                                    StatusPill(label, color)
                                }
                                Text(
                                    "https://spr-it-zone-default-rtdb.firebaseio.com",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!rtdbError.isNullOrBlank()) {
                                    Text(
                                        rtdbError,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusError,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        if (rtdbError?.contains("permission", ignoreCase = true) == true) {
                            Spacer(Modifier.height(8.dp))
                            val rulesSnippet = """
{
  "rules": {
    "Gas Manager BD": {
      ".read": true,
      ".write": true
    }
  }
}
                            """.trimIndent()
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        tr(lang, "Firebase RTDB Rules আপডেট করুন", "Update Firebase RTDB Rules"),
                                        fontWeight = FontWeight.Bold,
                                        color = StatusError,
                                    )
                                    Text(
                                        tr(
                                            lang,
                                            "Firebase Console → Realtime Database → Rules এ গিয়ে নিচের কোডটি Publish করুন:",
                                            "Open Firebase Console → Realtime Database → Rules and publish:",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(rulesSnippet, style = MaterialTheme.typography.labelSmall)
                                    OutlinedButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Firebase Rules", rulesSnippet))
                                        Toast.makeText(context, tr(lang, "Rules কপি হয়েছে", "Rules copied"), Toast.LENGTH_SHORT).show()
                                    }) {
                                        Text(tr(lang, "Rules কপি করুন", "Copy Rules"))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        AppPermissionsCard(onRetrySync = onSyncNow)
                    }
                    if (syncQueue.isEmpty()) item { EmptyStateView(tr(lang, "কিউ খালি", "Queue is empty"), tr(lang, "সব লেনদেন লোকালি ও ক্লাউডে সিঙ্ক হচ্ছে", "All records sync with Firebase RTDB & Room")) }
                    items(syncQueue, key = { it.id }) { s ->
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${s.entityType} • ${s.action}", fontWeight = FontWeight.Bold)
                                    Text(s.payloadSummary, style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(s.status, if (s.status == "SYNCED") StatusSuccess else StatusWarning)
                            }
                        }
                    }
                }
                "NOTIFICATIONS" -> {
                    if (notifications.isEmpty()) item { EmptyStateView(tr(lang, "কোনো নোটিফিকেশন নেই", "No notifications"), "") }
                    items(notifications, key = { it.id }) { n ->
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = if (n.isRead) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(n.title, fontWeight = FontWeight.Bold)
                                Text(n.message, style = MaterialTheme.typography.bodySmall)
                                Text(formatDateTime(n.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                else -> {
                    items(auditLogs, key = { it.id }) { a ->
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text("${a.action} • ${a.actorName}", fontWeight = FontWeight.Bold)
                                Text("${a.targetType}: ${a.details}", style = MaterialTheme.typography.bodySmall)
                                Text(formatDateTime(a.createdAt), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSettingsScreen(
    settings: ShopSettingsEntity,
    onBack: () -> Unit,
    onSave: (ShopSettingsEntity) -> Unit,
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    var shopName by remember(settings) { mutableStateOf(settings.shopName) }
    var shopNameEn by remember(settings) { mutableStateOf(settings.shopNameEn) }
    var address by remember(settings) { mutableStateOf(settings.address) }
    var phone by remember(settings) { mutableStateOf(settings.phone) }
    var serviceAreas by remember(settings) { mutableStateOf(settings.serviceAreasCsv) }
    val scope = rememberCoroutineScope()
    var delivery2Km by remember(settings) { mutableStateOf(settings.deliveryCharge2Km.toString()) }
    var delivery3Km by remember(settings) { mutableStateOf(settings.deliveryCharge3Km.toString()) }
    var storeLat by remember(settings) { mutableStateOf(if (settings.storeLat != 0.0) settings.storeLat.toString() else "") }
    var storeLng by remember(settings) { mutableStateOf(if (settings.storeLng != 0.0) settings.storeLng.toString() else "") }
    var locMessage by remember { mutableStateOf<String?>(null) }
    var locNeedsGpsOn by remember { mutableStateOf(false) }
    var locNeedsSettings by remember { mutableStateOf(false) }
    var detectingLoc by remember { mutableStateOf(false) }
    var prefix by remember(settings) { mutableStateOf(settings.invoicePrefix) }
    var printerWidth by remember(settings) { mutableStateOf(settings.printerWidthMm) }
    var printerName by remember(settings) { mutableStateOf(settings.printerName) }
    var printerAddr by remember(settings) { mutableStateOf(settings.printerAddress) }
    var autoPrint by remember(settings) { mutableStateOf(settings.autoPrintInvoice) }
    var printers by remember { mutableStateOf<List<PairedPrinter>>(emptyList()) }

    fun captureStoreGps() {
        locNeedsGpsOn = false
        locNeedsSettings = false
        if (!LocationHelper.isLocationEnabled(context)) {
            locNeedsGpsOn = true
            locMessage = tr(lang, "ফোনের GPS বন্ধ আছে। চালু করুন অথবা নিচে Lat/Lng ম্যানুয়ালি লিখুন।", "Phone GPS is off. Turn it on or type Lat/Lng manually below.")
            return
        }
        detectingLoc = true
        locMessage = null
        scope.launch {
            LocationHelper.getCurrentCoordinates(context)
                .onSuccess { (lat, lng) ->
                    storeLat = lat.toString()
                    storeLng = lng.toString()
                    val detected = LocationHelper.reverseGeocode(context, lat, lng)
                    if (detected != null && detected.fullAddress.isNotBlank() && address.isBlank()) {
                        address = detected.fullAddress
                    }
                    locMessage = if (detected != null && detected.fullAddress.isNotBlank()) {
                        tr(lang, "দোকানের GPS শনাক্ত হয়েছে: ${detected.fullAddress}", "Store GPS captured: ${detected.fullAddress}")
                    } else {
                        tr(lang, "দোকানের লোকেশন শনাক্ত হয়েছে!", "Store GPS captured!")
                    }
                }
                .onFailure { locMessage = it.message ?: tr(lang, "লোকেশন পাওয়া যায়নি — ম্যানুয়ালি Lat/Lng লিখুন।", "Failed to get GPS — enter Lat/Lng manually.") }
            detectingLoc = false
        }
    }

    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            locNeedsSettings = false
            captureStoreGps()
        } else {
            locNeedsSettings = true
            locMessage = tr(lang, "লোকেশন পারমিশন দেওয়া হয়নি", "Location permission denied")
        }
    }

    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) printers = ThermalPrinterHelper.listPairedPrinters(context)
    }

    Scaffold(topBar = { SubScreenHeader(tr(lang, "দোকান সেটিংস ও প্রিন্টার", "Settings & Printer"), onBack) }) { pad ->
        Column(
            modifier = Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(shopName, { shopName = it }, label = { Text("দোকানের নাম (বাংলা)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(shopNameEn, { shopNameEn = it }, label = { Text("Shop Name (English)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it }, label = { Text(tr(lang, "মোবাইল নম্বর", "Shop Phone")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(address, { address = it }, label = { Text(tr(lang, "ঠিকানা", "Address")) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(serviceAreas, { serviceAreas = it }, label = { Text(tr(lang, "সার্ভিস এরিয়া (কমা দিয়ে)", "Service Areas (comma separated)")) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(delivery2Km, { delivery2Km = it }, label = { Text(tr(lang, "২ কিমি ডেলিভারি ৳", "2 KM Delivery ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                OutlinedTextField(delivery3Km, { delivery3Km = it }, label = { Text(tr(lang, "৩ কিমি ডেলিভারি ৳", "3 KM Delivery ৳")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            Text(
                tr(lang, "স্টোর পিকআপ: ৳0 (সর্বদা ফ্রি)", "Store Pickup: ৳0 (Always Free)"),
                style = MaterialTheme.typography.labelSmall,
                color = BrandTeal,
            )
            HorizontalDivider()
            Text(tr(lang, "দোকানের GPS লোকেশন (দূরত্ব হিসাবের জন্য)", "Store GPS Location (for KM calculation)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(storeLat, { storeLat = it }, label = { Text("Latitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(storeLng, { storeLng = it }, label = { Text("Longitude") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedButton(
                enabled = !detectingLoc,
                onClick = {
                    if (LocationHelper.hasLocationPermission(context)) captureStoreGps()
                    else locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.MyLocation, null)
                Spacer(Modifier.width(6.dp))
                Text(
                    if (detectingLoc) tr(lang, "লোকেশন খোঁজা হচ্ছে...", "Detecting GPS...")
                    else tr(lang, "বর্তমান লোকেশন স্টোর হিসেবে সেট করুন", "Use Current GPS as Store Location")
                )
            }
            locMessage?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = BrandTeal)
            }
            if (locNeedsGpsOn || locNeedsSettings) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (locNeedsGpsOn) {
                        TextButton(onClick = { AppPermissionHelper.openLocationSettings(context) }) {
                            Text(tr(lang, "GPS চালু করুন", "Turn On GPS"))
                        }
                    }
                    if (locNeedsSettings) {
                        TextButton(onClick = { AppPermissionHelper.openAppSettings(context) }) {
                            Text(tr(lang, "অ্যাপ সেটিংস খুলুন", "Open App Settings"))
                        }
                    }
                }
            }
            AppPermissionsCard()
            OutlinedTextField(prefix, { prefix = it }, label = { Text(tr(lang, "ইনভয়েস প্রিফিক্স", "Invoice Prefix")) }, modifier = Modifier.fillMaxWidth())
            HorizontalDivider()
            Text(tr(lang, "ব্লুটুথ থার্মাল প্রিন্টার", "Bluetooth Thermal Printer"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = printerWidth == 58, onClick = { printerWidth = 58 }, label = { Text("58mm") })
                FilterChip(selected = printerWidth == 80, onClick = { printerWidth = 80 }, label = { Text("80mm") })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(lang, "অর্ডার নিশ্চিত হলে অটো প্রিন্ট (58mm)", "Auto-print 58mm invoice"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        tr(lang, "অর্ডার কনফার্ম বা বিক্রয় শেষে স্বয়ংক্রিয়ভাবে প্রিন্ট ডায়ালগ খুলবে", "Automatically open 58mm print after confirming an order or sale"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = autoPrint, onCheckedChange = { autoPrint = it })
            }
            OutlinedButton(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    printers = ThermalPrinterHelper.listPairedPrinters(context)
                }
            }) {
                Icon(Icons.Outlined.Print, null)
                Spacer(Modifier.width(6.dp))
                Text(tr(lang, "পেয়ার্ড প্রিন্টার খুঁজুন", "Scan Paired Printers"))
            }
            printers.forEach { p ->
                OutlinedButton(onClick = { printerName = p.name; printerAddr = p.address }, modifier = Modifier.fillMaxWidth()) {
                    Text("${p.name} (${p.address})")
                }
            }
            if (printerName.isNotBlank()) {
                Text("${tr(lang, "নির্বাচিত", "Selected")}: $printerName ($printerAddr)", style = MaterialTheme.typography.bodySmall, color = BrandTeal)
            }
            Button(
                onClick = {
                    onSave(
                        settings.copy(
                            shopName = shopName.trim(),
                            shopNameEn = shopNameEn.trim(),
                            phone = phone.trim(),
                            address = address.trim(),
                            serviceAreasCsv = serviceAreas.trim(),
                            deliveryCharge = delivery2Km.toSafeDouble() ?: settings.deliveryCharge2Km,
                            deliveryCharge2Km = delivery2Km.toSafeDouble() ?: settings.deliveryCharge2Km,
                            deliveryCharge3Km = delivery3Km.toSafeDouble() ?: settings.deliveryCharge3Km,
                            storeLat = storeLat.toSafeDouble() ?: 0.0,
                            storeLng = storeLng.toSafeDouble() ?: 0.0,
                            defaultDepositAmount = settings.defaultDepositAmount,
                            invoicePrefix = prefix.trim().ifBlank { "GMB" },
                            printerWidthMm = printerWidth,
                            printerName = printerName,
                            printerAddress = printerAddr,
                            autoPrintInvoice = autoPrint,
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text(tr(lang, "সেটিংস সংরক্ষণ করুন", "Save Settings"), fontWeight = FontWeight.Bold)
            }
        }
    }
}
