package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.AppLanguage
import com.example.core.AppPermissionHelper
import com.example.core.InvoiceData
import com.example.core.InvoiceHelper
import com.example.core.LocalAppLanguage
import com.example.core.tr
import kotlinx.coroutines.launch
import com.example.data.OrderStatuses
import com.example.data.UserRoles
import com.example.ui.MainViewModel
import com.example.ui.components.InvoicePreviewDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.admin.AdminBrandsScreen
import com.example.ui.screens.admin.AdminCustomersScreen
import com.example.ui.screens.admin.AdminDashboardScreen
import com.example.ui.screens.admin.AdminDepositsScreen
import com.example.ui.screens.admin.AdminDuesScreen
import com.example.ui.screens.admin.AdminExpensesScreen
import com.example.ui.screens.admin.AdminInventoryScreen
import com.example.ui.screens.admin.AdminMoreScreen
import com.example.ui.screens.admin.AdminOrdersScreen
import com.example.ui.screens.admin.AdminPurchasesScreen
import com.example.ui.screens.admin.AdminReportsScreen
import com.example.ui.screens.admin.AdminRoute
import com.example.ui.screens.admin.AdminSalesScreen
import com.example.ui.screens.admin.AdminSettingsScreen
import com.example.ui.screens.admin.AdminStaffScreen
import com.example.ui.screens.admin.AdminSuppliersScreen
import com.example.ui.screens.admin.AdminSyncAuditNotificationsScreen
import com.example.ui.screens.customer.CustomerCartCheckoutScreen
import com.example.ui.screens.customer.CustomerHomeScreen
import com.example.ui.screens.customer.CustomerOrdersScreen
import com.example.ui.screens.customer.CustomerProfileScreen
import com.example.ui.screens.delivery.DeliveryConsoleScreen
import com.example.ui.theme.GasManagerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as GasManagerApp).repository
        setContent {
            val vm: MainViewModel = viewModel(factory = MainViewModel.Factory(repo))
            GasManagerRoot(vm)
        }
    }

    override fun onResume() {
        super.onResume()
        (application as GasManagerApp).repository.rtdb.refreshOnline()
    }
}

@Composable
private fun GasManagerRoot(vm: MainViewModel) {
    val initialized by vm.initialized.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val currentUser by vm.currentUser.collectAsStateWithLifecycle()
    val showAuthModal by vm.showAuthModal.collectAsStateWithLifecycle()
    val rtdbStatus by vm.rtdbStatus.collectAsStateWithLifecycle()
    val rtdbError by vm.rtdbError.collectAsStateWithLifecycle()
    val isInitialSyncing by vm.isInitialSyncing.collectAsStateWithLifecycle()
    val isAuthBusy by vm.isAuthBusy.collectAsStateWithLifecycle()
    val authError by vm.authError.collectAsStateWithLifecycle()
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()

    val brands by vm.brands.collectAsStateWithLifecycle()
    val products by vm.products.collectAsStateWithLifecycle()
    val stockMovements by vm.stockMovements.collectAsStateWithLifecycle()
    val suppliers by vm.suppliers.collectAsStateWithLifecycle()
    val purchases by vm.purchases.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val sales by vm.sales.collectAsStateWithLifecycle()
    val orders by vm.orders.collectAsStateWithLifecycle()
    val orderItems by vm.orderItems.collectAsStateWithLifecycle()
    val cylinderLedger by vm.cylinderLedger.collectAsStateWithLifecycle()
    val deposits by vm.deposits.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val dueCollections by vm.dueCollections.collectAsStateWithLifecycle()
    val cashTransactions by vm.cashTransactions.collectAsStateWithLifecycle()
    val syncQueue by vm.syncQueue.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val users by vm.users.collectAsStateWithLifecycle()
    val deliveryStaff by vm.deliveryStaff.collectAsStateWithLifecycle()
    val cart by vm.cart.collectAsStateWithLifecycle()
    val dateFilter by vm.dateFilter.collectAsStateWithLifecycle()
    val isSubmitting by vm.isSubmittingOrder.collectAsStateWithLifecycle()

    val lang = if (settings.languageCode == AppLanguage.ENGLISH.code) AppLanguage.ENGLISH else AppLanguage.BENGALI
    val snackbarHostState = remember { SnackbarHostState() }
    var previewInvoice by remember { mutableStateOf<InvoiceData?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled smoothly by AppPermissionsCard status */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !AppPermissionHelper.hasNotificationPermission(context)) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearToast()
        }
    }

    CompositionLocalProvider(LocalAppLanguage provides lang) {
        GasManagerTheme(darkTheme = settings.darkTheme, isBengali = lang == AppLanguage.BENGALI) {
            if (!initialized) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                return@GasManagerTheme
            }

            if (currentUser == null && showAuthModal) {
                BackHandler { vm.closeAuthModal() }
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                ) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        AuthScreen(
                            darkTheme = settings.darkTheme,
                            authError = authError,
                            onToggleTheme = vm::toggleTheme,
                            onToggleLanguage = vm::toggleLanguage,
                            onLogin = vm::login,
                            onRegisterCustomer = vm::registerCustomer,
                            onResetPassword = vm::resetPassword,
                            onClearError = vm::clearAuthError,
                            onBackToStore = vm::closeAuthModal,
                            isAuthBusy = isAuthBusy,
                        )
                    }
                }
            } else if (currentUser == null || currentUser?.role == UserRoles.CUSTOMER) {
                val user = currentUser
                val userId = user?.id
                var custTab by remember(userId) {
                    mutableIntStateOf(if (user != null && vm.consumeReturnToCartFlag()) 1 else 0)
                }
                val savedAddressesFlow = remember(userId) {
                    if (userId != null) vm.repo.observeCustomerAddresses(userId)
                    else kotlinx.coroutines.flow.flowOf(emptyList())
                }
                val savedAddresses by savedAddressesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val myOrders = remember(orders, userId) {
                    if (userId != null) orders.filter { it.customerId == userId } else emptyList()
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = custTab == 0,
                                onClick = { custTab = 0 },
                                icon = { Icon(if (custTab == 0) Icons.Filled.Home else Icons.Outlined.Home, null) },
                                label = { Text(tr(lang, "হোম", "Home")) },
                            )
                            NavigationBarItem(
                                selected = custTab == 1,
                                onClick = { custTab = 1 },
                                icon = {
                                    BadgedBox(badge = { if (cart.isNotEmpty()) Badge { Text("${cart.sumOf { it.qty }}") } }) {
                                        Icon(if (custTab == 1) Icons.Filled.ShoppingCart else Icons.Outlined.ShoppingCart, null)
                                    }
                                },
                                label = { Text(tr(lang, "কার্ট", "Cart")) },
                            )
                            NavigationBarItem(
                                selected = custTab == 2,
                                onClick = { custTab = 2 },
                                icon = { Icon(if (custTab == 2) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong, null) },
                                label = { Text(tr(lang, "অর্ডার", "Orders")) },
                            )
                            NavigationBarItem(
                                selected = custTab == 3,
                                onClick = { custTab = 3 },
                                icon = { Icon(if (custTab == 3) Icons.Filled.Person else Icons.Outlined.Person, null) },
                                label = { Text(tr(lang, "প্রোফাইল", "Profile")) },
                            )
                        }
                    },
                ) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        if (custTab != 0) BackHandler { custTab = 0 }
                        when (custTab) {
                            0 -> CustomerHomeScreen(
                                settings = settings,
                                products = products,
                                onAddToCart = vm::addToCart,
                                isGuest = user == null,
                                onSignInClick = { vm.openAuthModal(returnToCart = false) },
                                isInitialSyncing = isInitialSyncing,
                                rtdbStatus = rtdbStatus,
                                rtdbError = rtdbError,
                                onRefresh = vm::refreshCatalog,
                            )
                            1 -> CustomerCartCheckoutScreen(
                                user = user,
                                settings = settings,
                                cart = cart,
                                savedAddresses = savedAddresses,
                                isSubmitting = isSubmitting,
                                onUpdateQty = vm::updateCartQty,
                                onSaveAddress = vm::saveAddress,
                                onDeleteAddress = vm::deleteAddress,
                                onRequireLogin = { vm.openAuthModal(returnToCart = true) },
                                onPlaceOrder = { rName, phone, dist, area, addr, instr, delOpt, distKm, flr, flat ->
                                    vm.placeOrder(rName, phone, dist, area, addr, instr, delOpt, distKm, flr, flat) {
                                        custTab = 2
                                    }
                                },
                            )
                            2 -> if (user == null) {
                                CustomerProfileScreen(
                                    user = null,
                                    settings = settings,
                                    darkTheme = settings.darkTheme,
                                    onToggleTheme = vm::toggleTheme,
                                    onToggleLanguage = vm::toggleLanguage,
                                    onChangePassword = vm::changePassword,
                                    onSignInClick = { vm.openAuthModal(returnToCart = false) },
                                    onLogout = vm::logout,
                                )
                            } else {
                                val myDue = remember(customers, userId) {
                                    customers.firstOrNull { it.id == userId }?.currentDue ?: 0.0
                                }
                                CustomerOrdersScreen(
                                    orders = myOrders,
                                    orderItems = orderItems,
                                    settings = settings,
                                    customerDue = myDue,
                                    onRequestCancel = { oid, reason ->
                                        vm.runAction("বাতিলের অনুরোধ পাঠানো হয়েছে") {
                                            vm.repo.requestCancellation(it, oid, reason)
                                        }
                                    },
                                    onViewInvoice = { previewInvoice = it },
                                )
                            }
                            else -> CustomerProfileScreen(
                                user = user,
                                settings = settings,
                                darkTheme = settings.darkTheme,
                                onToggleTheme = vm::toggleTheme,
                                onToggleLanguage = vm::toggleLanguage,
                                onChangePassword = vm::changePassword,
                                onSignInClick = { vm.openAuthModal(returnToCart = false) },
                                onLogout = vm::logout,
                            )
                        }
                    }
                }
            } else {
                val user = currentUser!!
                when (user.role) {

                    UserRoles.DELIVERY_MAN -> {
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets.safeDrawing,
                        ) { pad ->
                            Box(Modifier.fillMaxSize().padding(pad)) {
                                DeliveryConsoleScreen(
                                    user = user,
                                    orders = orders,
                                    orderItems = orderItems,
                                    showBack = false,
                                    onBack = {},
                                    onLogout = vm::logout,
                                    onCompleteDelivery = { oid, actualEmpty, cash, res, notes ->
                                        vm.runAction("ডেলিভারি আপডেট হয়েছে") {
                                            vm.repo.completeDelivery(it, oid, actualEmpty, cash, res, notes)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    else -> {
                        // Owner / Manager / Salesman Workspace
                        var adminRoute by remember(user.id) { mutableStateOf(AdminRoute.DASHBOARD) }
                        val metrics = remember(dateFilter, products, sales, purchases, orders, orderItems, expenses, customers, suppliers) {
                            vm.computeMetrics(dateFilter, products, sales, purchases, orders, orderItems, expenses, customers, suppliers)
                        }
                        val lowStock = remember(products) { products.filter { it.isActive && it.availableOnlineStock <= it.lowStockAlert } }
                        val unreadNotif = remember(notifications) { notifications.count { !it.isRead } }
                        val pendingSync = remember(syncQueue) { syncQueue.count { it.status == "PENDING" } }
                        val pendingOrderCount = remember(orders) { orders.count { it.orderStatus == OrderStatuses.PENDING } }

                        val topLevelTabs = setOf(
                            AdminRoute.DASHBOARD, AdminRoute.ORDERS, AdminRoute.SALES,
                            AdminRoute.INVENTORY, AdminRoute.MORE
                        )

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets.safeDrawing,
                            bottomBar = {
                                if (adminRoute in topLevelTabs) {
                                    NavigationBar {
                                        NavigationBarItem(
                                            selected = adminRoute == AdminRoute.DASHBOARD,
                                            onClick = { adminRoute = AdminRoute.DASHBOARD },
                                            icon = { Icon(if (adminRoute == AdminRoute.DASHBOARD) Icons.Filled.Dashboard else Icons.Outlined.Dashboard, null) },
                                            label = { Text(tr(lang, "হোম", "Home")) },
                                        )
                                        NavigationBarItem(
                                            selected = adminRoute == AdminRoute.ORDERS,
                                            onClick = { adminRoute = AdminRoute.ORDERS },
                                            icon = {
                                                BadgedBox(badge = { if (pendingOrderCount > 0) Badge { Text("$pendingOrderCount") } }) {
                                                    Icon(if (adminRoute == AdminRoute.ORDERS) Icons.Filled.ShoppingBag else Icons.Outlined.ShoppingBag, null)
                                                }
                                            },
                                            label = { Text(tr(lang, "অর্ডার", "Orders")) },
                                        )
                                        NavigationBarItem(
                                            selected = adminRoute == AdminRoute.SALES,
                                            onClick = { adminRoute = AdminRoute.SALES },
                                            icon = { Icon(if (adminRoute == AdminRoute.SALES) Icons.Filled.PointOfSale else Icons.Outlined.PointOfSale, null) },
                                            label = { Text(tr(lang, "বিক্রি", "Sales")) },
                                        )
                                        NavigationBarItem(
                                            selected = adminRoute == AdminRoute.INVENTORY,
                                            onClick = { adminRoute = AdminRoute.INVENTORY },
                                            icon = { Icon(if (adminRoute == AdminRoute.INVENTORY) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2, null) },
                                            label = { Text(tr(lang, "স্টক", "Stock")) },
                                        )
                                        NavigationBarItem(
                                            selected = adminRoute == AdminRoute.MORE,
                                            onClick = { adminRoute = AdminRoute.MORE },
                                            icon = { Icon(if (adminRoute == AdminRoute.MORE) Icons.Filled.Menu else Icons.Outlined.Menu, null) },
                                            label = { Text(tr(lang, "আরো", "More")) },
                                        )
                                    }
                                }
                            },
                        ) { pad ->
                            Box(Modifier.fillMaxSize().padding(pad)) {
                                if (adminRoute !in topLevelTabs) {
                                    BackHandler { adminRoute = AdminRoute.MORE }
                                } else if (adminRoute != AdminRoute.DASHBOARD) {
                                    BackHandler { adminRoute = AdminRoute.DASHBOARD }
                                }

                                when (adminRoute) {
                                    AdminRoute.DASHBOARD -> AdminDashboardScreen(
                                        user = user,
                                        settings = settings,
                                        metrics = metrics,
                                        dateFilter = dateFilter,
                                        lowStockProducts = lowStock,
                                        unreadNotifications = unreadNotif,
                                        pendingSyncCount = pendingSync,
                                        rtdbStatus = rtdbStatus,
                                        onDateFilterChange = vm::setDateFilter,
                                        onNavigate = { adminRoute = it },
                                    )
                                    AdminRoute.ORDERS -> AdminOrdersScreen(
                                        orders = orders,
                                        allOrderItems = orderItems,
                                        deliveryStaff = deliveryStaff,
                                        customers = customers,
                                        onConfirm = { oid ->
                                            vm.runAction("অর্ডার নিশ্চিত ও স্টক সংরক্ষিত") { actor ->
                                                val res = vm.repo.confirmOrder(actor, oid)
                                                if (res.isSuccess && settings.autoPrintInvoice) {
                                                    val confirmedOrder = orders.firstOrNull { it.id == oid }
                                                    if (confirmedOrder != null) {
                                                        val itemsForOrder = orderItems.filter { it.orderId == oid }
                                                        val prevDue = customers.firstOrNull { it.id == confirmedOrder.customerId }?.currentDue ?: 0.0
                                                        val inv = InvoiceHelper.fromOrder(confirmedOrder, itemsForOrder, previousDue = prevDue)
                                                        InvoiceHelper.printHtml58mm(context, settings, inv) { vm.showMessage(it) }
                                                    }
                                                }
                                                res
                                            }
                                        },
                                        onCancel = { oid, rsn -> vm.runAction("অর্ডার বাতিল ও স্টক রিলিজ") { vm.repo.cancelOrder(it, oid, rsn) } },
                                        onAssignDelivery = { oid, st -> vm.runAction("ডেলিভারি অ্যাসাইন সম্পন্ন") { vm.repo.assignDelivery(it, oid, st) } },
                                        onUpdateStatus = { oid, st -> vm.runAction("স্ট্যাটাস আপডেট হয়েছে") { vm.repo.updateOrderStatus(it, oid, st) } },
                                        onVerifyCod = { oid -> vm.runAction("COD কালেকশন যাচাই সম্পন্ন") { vm.repo.verifyCodCollection(it, oid) } },
                                        onReviewException = { oid -> vm.runAction("ঘাটতি কেস পর্যালোচনা সম্পন্ন") { vm.repo.markExceptionReviewed(it, oid) } },
                                        onViewInvoice = { previewInvoice = it },
                                        onDeleteOrder = { ord -> vm.runAction("অর্ডার মুছে ফেলা হয়েছে") { vm.repo.deleteOrder(it, ord) } },
                                    )
                                    AdminRoute.SALES -> AdminSalesScreen(
                                        sales = sales,
                                        products = products,
                                        customers = customers,
                                        settings = settings,
                                        onCreateSale = { st, pm, cid, cn, cp, pid, q, up, er, dep, disc, del, paid, cFloor, cFlat ->
                                            scope.launch {
                                                vm.repo.recordSale(user, st, pm, cid, cn, cp, pid, q, up, er, dep, disc, del, paid, cFloor, cFlat)
                                                    .onSuccess { sale ->
                                                        vm.showMessage("বিক্রয় সম্পন্ন হয়েছে")
                                                        if (settings.autoPrintInvoice) {
                                                            val cust = cid?.let { id -> customers.firstOrNull { it.id == id } }
                                                            val prevDue = cust?.currentDue ?: 0.0
                                                            val inv = InvoiceHelper.fromSale(sale, previousDue = prevDue, customerAddress = cust?.address.orEmpty())
                                                            InvoiceHelper.printHtml58mm(context, settings, inv) { vm.showMessage(it) }
                                                        }
                                                    }
                                                    .onFailure { vm.showMessage(it.message ?: "Operation failed") }
                                            }
                                        },
                                        onViewInvoice = { previewInvoice = it },
                                        onOpenProducts = { adminRoute = AdminRoute.INVENTORY },
                                        onUpdateSale = { sid, cn, cp, cFloor, cFlat, q, up, er, disc, del, paid ->
                                            vm.runAction("বিক্রয় আপডেট হয়েছে") {
                                                vm.repo.updateSale(it, sid, cn, cp, cFloor, cFlat, q, up, er, disc, del, paid)
                                            }
                                        },
                                        onDeleteSale = { sale ->
                                            vm.runAction("বিক্রয় মুছে ফেলা হয়েছে") { vm.repo.deleteSale(it, sale) }
                                        },
                                    )
                                    AdminRoute.INVENTORY -> AdminInventoryScreen(
                                        products = products,
                                        brands = brands,
                                        movements = stockMovements,
                                        canEdit = vm.canManageInventory(user),
                                        onOpenBrands = { adminRoute = AdminRoute.BRANDS },
                                        onSaveProduct = { p -> vm.runAction("পণ্য সংরক্ষিত হয়েছে") { vm.repo.saveProduct(it, p) } },
                                        onDeleteProduct = { p -> vm.runAction("পণ্য মুছে ফেলা হয়েছে") { vm.repo.deleteProduct(it, p) } },
                                        onAdjustStock = { pid, bkt, delta, type, note ->
                                            vm.runAction("স্টক আপডেট হয়েছে") { vm.repo.adjustStock(it, pid, bkt, delta, type, note) }
                                        },
                                    )
                                    AdminRoute.MORE -> AdminMoreScreen(
                                        user = user,
                                        darkTheme = settings.darkTheme,
                                        onNavigate = { adminRoute = it },
                                        onToggleTheme = vm::toggleTheme,
                                        onToggleLanguage = vm::toggleLanguage,
                                        onLogout = vm::logout,
                                    )
                                    AdminRoute.BRANDS -> AdminBrandsScreen(
                                        brands = brands,
                                        onBack = { adminRoute = AdminRoute.INVENTORY },
                                        onSave = { b -> vm.runAction("ব্র্যান্ড সংরক্ষিত") { vm.repo.saveBrand(it, b) } },
                                        onDelete = { b -> vm.runAction("ব্র্যান্ড মুছে ফেলা হয়েছে") { vm.repo.deleteBrand(it, b) } },
                                    )
                                    AdminRoute.PRODUCTS -> { adminRoute = AdminRoute.INVENTORY }
                                    AdminRoute.PURCHASES -> AdminPurchasesScreen(
                                        purchases = purchases,
                                        suppliers = suppliers,
                                        products = products,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onCreatePurchase = { sid, pid, fq, eq, rate, trc, oth, paid, inv ->
                                            vm.runAction("ক্রয় সম্পন্ন ও স্টক আপডেট হয়েছে") {
                                                vm.repo.recordPurchase(it, sid, pid, fq, eq, rate, trc, oth, paid, inv)
                                            }
                                        },
                                        onOpenSuppliers = { adminRoute = AdminRoute.SUPPLIERS },
                                        onOpenProducts = { adminRoute = AdminRoute.INVENTORY },
                                        onUpdatePurchase = { pid, fq, eq, rate, trc, oth, paid, inv ->
                                            vm.runAction("ক্রয় আপডেট হয়েছে") {
                                                vm.repo.updatePurchase(it, pid, fq, eq, rate, trc, oth, paid, inv)
                                            }
                                        },
                                        onDeletePurchase = { pur ->
                                            vm.runAction("ক্রয় মুছে ফেলা হয়েছে") { vm.repo.deletePurchase(it, pur) }
                                        },
                                    )
                                    AdminRoute.CUSTOMERS -> AdminCustomersScreen(
                                        customers = customers,
                                        ledger = cylinderLedger,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onSaveCustomer = { c -> vm.runAction("গ্রাহক সংরক্ষিত") { vm.repo.saveCustomer(it, c) } },
                                        onDeleteCustomer = { c -> vm.runAction("গ্রাহক মুছে ফেলা হয়েছে") { vm.repo.deleteCustomer(it, c) } },
                                    )
                                    AdminRoute.SUPPLIERS -> AdminSuppliersScreen(
                                        suppliers = suppliers,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onSaveSupplier = { s -> vm.runAction("সাপ্লায়ার সংরক্ষিত") { vm.repo.saveSupplier(it, s) } },
                                        onDeleteSupplier = { s -> vm.runAction("সাপ্লায়ার মুছে ফেলা হয়েছে") { vm.repo.deleteSupplier(it, s) } },
                                    )
                                    AdminRoute.DEPOSITS -> AdminDepositsScreen(
                                        customers = customers,
                                        deposits = deposits,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onAdjust = { cid, type, amt, qty, note ->
                                            vm.runAction("ডিপোজিট আপডেট হয়েছে") { vm.repo.recordDepositAdjustment(it, cid, type, amt, qty, note) }
                                        },
                                    )
                                    AdminRoute.EXPENSES -> AdminExpensesScreen(
                                        expenses = expenses,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onAddExpense = { cat, amt, desc, meth ->
                                            vm.runAction("খরচ রেকর্ড হয়েছে") { vm.repo.recordExpense(it, cat, amt, desc, meth) }
                                        },
                                        onUpdateExpense = { exp ->
                                            vm.runAction("খরচ আপডেট হয়েছে") { vm.repo.updateExpense(it, exp) }
                                        },
                                        onDeleteExpense = { exp ->
                                            vm.runAction("খরচ মুছে ফেলা হয়েছে") { vm.repo.deleteExpense(it, exp) }
                                        },
                                    )
                                    AdminRoute.DUES -> AdminDuesScreen(
                                        customers = customers,
                                        suppliers = suppliers,
                                        dueHistory = dueCollections,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onCollect = { pType, pid, amt, note ->
                                            vm.runAction("বাকি লেনদেন সম্পন্ন") { vm.repo.collectDue(it, pType, pid, amt, "CASH", note) }
                                        },
                                    )
                                    AdminRoute.REPORTS -> AdminReportsScreen(
                                        metrics = metrics,
                                        sales = sales,
                                        purchases = purchases,
                                        orders = orders,
                                        products = products,
                                        cashTx = cashTransactions,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                    )
                                    AdminRoute.STAFF -> AdminStaffScreen(
                                        users = users,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onAddEmployee = { n, ph, em, pin, rl ->
                                            vm.runAction("কর্মচারী অ্যাকাউন্ট তৈরি হয়েছে") {
                                                vm.repo.saveEmployee(it, n, ph, em, pin, rl, rl)
                                            }
                                        },
                                        onToggleActive = { target ->
                                            vm.runAction("অ্যাকাউন্ট স্ট্যাটাস আপডেট") { vm.repo.toggleUserActive(it, target) }
                                        },
                                        onUpdateEmployee = { target, n, ph, em, pin, rl, active ->
                                            vm.runAction("কর্মচারী তথ্য আপডেট হয়েছে") {
                                                vm.repo.updateEmployee(it, target, n, ph, em, pin, rl, active)
                                            }
                                        },
                                        onDeleteEmployee = { target ->
                                            vm.runAction("কর্মচারী মুছে ফেলা হয়েছে") { vm.repo.deleteEmployee(it, target) }
                                        },
                                    )
                                    AdminRoute.SETTINGS -> AdminSettingsScreen(
                                        settings = settings,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onSave = { s -> vm.runAction("সেটিংস সংরক্ষিত") { vm.repo.saveSettings(it, s) } },
                                    )
                                    AdminRoute.SYNC -> AdminSyncAuditNotificationsScreen(
                                        mode = "SYNC",
                                        syncQueue = syncQueue,
                                        notifications = notifications,
                                        auditLogs = auditLogs,
                                        rtdbStatus = rtdbStatus,
                                        rtdbError = rtdbError,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onSyncNow = vm::syncNow,
                                        onMarkAllRead = vm::markAllNotificationsRead,
                                    )
                                    AdminRoute.NOTIFICATIONS -> AdminSyncAuditNotificationsScreen(
                                        mode = "NOTIFICATIONS",
                                        syncQueue = syncQueue,
                                        notifications = notifications,
                                        auditLogs = auditLogs,
                                        rtdbStatus = rtdbStatus,
                                        rtdbError = rtdbError,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onSyncNow = vm::syncNow,
                                        onMarkAllRead = vm::markAllNotificationsRead,
                                    )
                                    AdminRoute.AUDIT -> AdminSyncAuditNotificationsScreen(
                                        mode = "AUDIT",
                                        syncQueue = syncQueue,
                                        notifications = notifications,
                                        auditLogs = auditLogs,
                                        rtdbStatus = rtdbStatus,
                                        rtdbError = rtdbError,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onSyncNow = vm::syncNow,
                                        onMarkAllRead = vm::markAllNotificationsRead,
                                    )
                                    AdminRoute.DELIVERY_CONSOLE -> DeliveryConsoleScreen(
                                        user = user,
                                        orders = orders,
                                        orderItems = orderItems,
                                        showBack = true,
                                        onBack = { adminRoute = AdminRoute.MORE },
                                        onLogout = vm::logout,
                                        onCompleteDelivery = { oid, actualEmpty, cash, res, notes ->
                                            vm.runAction("ডেলিভারি আপডেট হয়েছে") {
                                                vm.repo.completeDelivery(it, oid, actualEmpty, cash, res, notes)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            previewInvoice?.let { inv ->
                InvoicePreviewDialog(
                    invoice = inv,
                    settings = settings,
                    onDismiss = { previewInvoice = null },
                    onMessage = vm::showMessage,
                )
            }
        }
    }
}
