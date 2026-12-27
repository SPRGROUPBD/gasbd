package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppLanguage
import com.example.data.AppNotificationEntity
import com.example.data.AppUserEntity
import com.example.data.AuditLogEntity
import com.example.data.BrandEntity
import com.example.data.CartItem
import com.example.data.CashTransactionEntity
import com.example.data.CustomerAddressEntity
import com.example.data.CustomerEntity
import com.example.data.CylinderLedgerEntity
import com.example.data.DeliveryOptions
import com.example.data.DepositEntity
import com.example.data.DueCollectionEntity
import com.example.data.ExpenseEntity
import com.example.data.GasRepository
import com.example.data.OnlineOrderEntity
import com.example.data.OrderItemEntity
import com.example.data.OrderStatuses
import com.example.data.ProductEntity
import com.example.data.PurchaseEntity
import com.example.data.RtdbStatus
import com.example.data.SaleEntity
import com.example.data.ShopSettingsEntity
import com.example.data.StockMovementEntity
import com.example.data.SupplierEntity
import com.example.data.SyncQueueEntity
import com.example.data.UserRoles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

enum class DateFilter(val bnLabel: String, val enLabel: String) {
    TODAY("আজ", "Today"),
    YESTERDAY("গতকাল", "Yesterday"),
    WEEK("এই সপ্তাহ", "This Week"),
    MONTH("এই মাস", "This Month"),
    ALL("সব", "All Time"),
}

data class DashboardMetrics(
    val salesTotal: Double = 0.0,
    val purchaseTotal: Double = 0.0,
    val codCollection: Double = 0.0,
    val expensesTotal: Double = 0.0,
    val trueProfit: Double = 0.0,
    val totalCustomerDue: Double = 0.0,
    val totalSupplierDue: Double = 0.0,
    val totalDepositLiability: Double = 0.0,
    val filledStock: Int = 0,
    val emptyStock: Int = 0,
    val damagedStock: Int = 0,
    val customerHeldCylinders: Int = 0,
    val pendingOrders: Int = 0,
    val confirmedOrders: Int = 0,
    val outForDeliveryOrders: Int = 0,
    val deliveredOrders: Int = 0,
    val cancelledOrders: Int = 0,
    val emptyExceptions: Int = 0,
    val stockValuation: Double = 0.0,
)

class MainViewModel(val repo: GasRepository) : ViewModel() {

    private val _initialized = MutableStateFlow(false)
    val initialized: StateFlow<Boolean> = _initialized.asStateFlow()

    private val _currentUser = MutableStateFlow<AppUserEntity?>(null)
    val currentUser: StateFlow<AppUserEntity?> = _currentUser.asStateFlow()

    private val _showAuthModal = MutableStateFlow(false)
    val showAuthModal: StateFlow<Boolean> = _showAuthModal.asStateFlow()

    private val _returnToCartAfterLogin = MutableStateFlow(false)
    val returnToCartAfterLogin: StateFlow<Boolean> = _returnToCartAfterLogin.asStateFlow()

    val rtdbStatus: StateFlow<RtdbStatus> = repo.rtdbStatus
    val rtdbError: StateFlow<String?> = repo.rtdbError
    val rtdbLastSyncAt: StateFlow<Long> = repo.rtdbLastSyncAt
    val isInitialSyncing: StateFlow<Boolean> = repo.isInitialSyncing

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    private val _pendingCheckoutRequestId = MutableStateFlow(UUID.randomUUID().toString())
    val pendingCheckoutRequestId: StateFlow<String> = _pendingCheckoutRequestId.asStateFlow()

    private val _isSubmittingOrder = MutableStateFlow(false)
    val isSubmittingOrder: StateFlow<Boolean> = _isSubmittingOrder.asStateFlow()

    private val _dateFilter = MutableStateFlow(DateFilter.TODAY)
    val dateFilter: StateFlow<DateFilter> = _dateFilter.asStateFlow()

    val settings: StateFlow<ShopSettingsEntity> = repo.settingsFlow
        .let { flow ->
            val out = MutableStateFlow(ShopSettingsEntity())
            viewModelScope.launch {
                flow.collect { if (it != null) out.value = it }
            }
            out.asStateFlow()
        }

    val users: StateFlow<List<AppUserEntity>> = repo.usersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val deliveryStaff: StateFlow<List<AppUserEntity>> = repo.deliveryStaffFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val brands: StateFlow<List<BrandEntity>> = repo.brandsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val products: StateFlow<List<ProductEntity>> = repo.productsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val onlineProducts: StateFlow<List<ProductEntity>> = repo.onlineProductsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stockMovements: StateFlow<List<StockMovementEntity>> = repo.stockMovementsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val suppliers: StateFlow<List<SupplierEntity>> = repo.suppliersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val purchases: StateFlow<List<PurchaseEntity>> = repo.purchasesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customers: StateFlow<List<CustomerEntity>> = repo.customersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sales: StateFlow<List<SaleEntity>> = repo.salesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val orders: StateFlow<List<OnlineOrderEntity>> = repo.ordersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val orderItems: StateFlow<List<OrderItemEntity>> = repo.orderItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cylinderLedger: StateFlow<List<CylinderLedgerEntity>> = repo.cylinderLedgerFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val deposits: StateFlow<List<DepositEntity>> = repo.depositsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val expenses: StateFlow<List<ExpenseEntity>> = repo.expensesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val dueCollections: StateFlow<List<DueCollectionEntity>> = repo.dueCollectionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cashTransactions: StateFlow<List<CashTransactionEntity>> = repo.cashTransactionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val syncQueue: StateFlow<List<SyncQueueEntity>> = repo.syncQueueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notifications: StateFlow<List<AppNotificationEntity>> = repo.notificationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repo.ensureInitialized()
            val savedUser = repo.restoreSessionUser()
            if (savedUser != null) {
                _currentUser.value = savedUser
            }
            _initialized.value = true
        }
    }

    fun clearToast() { _toastMessage.value = null }
    fun clearAuthError() { _authError.value = null }
    fun showMessage(msg: String) { _toastMessage.value = msg }

    fun setDateFilter(filter: DateFilter) { _dateFilter.value = filter }

    fun toggleTheme() {
        viewModelScope.launch {
            val s = settings.value
            repo.updateThemeAndLanguage(!s.darkTheme, s.languageCode)
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val s = settings.value
            val next = if (s.languageCode == AppLanguage.BENGALI.code) AppLanguage.ENGLISH.code else AppLanguage.BENGALI.code
            repo.updateThemeAndLanguage(s.darkTheme, next)
        }
    }

    // ---- Auth ----

    fun openAuthModal(returnToCart: Boolean = false) {
        _authError.value = null
        _returnToCartAfterLogin.value = returnToCart
        _showAuthModal.value = true
    }

    fun closeAuthModal() {
        _authError.value = null
        _showAuthModal.value = false
    }

    fun consumeReturnToCartFlag(): Boolean {
        val flag = _returnToCartAfterLogin.value
        _returnToCartAfterLogin.value = false
        return flag
    }

    fun login(identifier: String, password: String) {
        if (_isAuthBusy.value) return
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            try {
                repo.login(identifier, password)
                    .onSuccess { user ->
                        _currentUser.value = user
                        _showAuthModal.value = false
                        // Keep customer cart when signing in from guest checkout; clear for staff roles
                        if (user.role != UserRoles.CUSTOMER) {
                            _cart.value = emptyList()
                            _returnToCartAfterLogin.value = false
                        }
                    }
                    .onFailure { _authError.value = it.message ?: "Login failed" }
            } finally {
                _isAuthBusy.value = false
            }
        }
    }

    fun registerCustomer(name: String, phone: String, password: String, address: String) {
        if (_isAuthBusy.value) return
        viewModelScope.launch {
            _isAuthBusy.value = true
            _authError.value = null
            try {
                repo.registerCustomer(name, phone, password, address)
                    .onSuccess { user ->
                        _currentUser.value = user
                        _showAuthModal.value = false
                        _toastMessage.value = "স্বাগতম ${user.name}! অ্যাকাউন্ট তৈরি হয়েছে।"
                    }
                    .onFailure { _authError.value = it.message ?: "Registration failed" }
            } finally {
                _isAuthBusy.value = false
            }
        }
    }

    fun logout() {
        repo.clearSession()
        _currentUser.value = null
        _cart.value = emptyList()
        _authError.value = null
        _showAuthModal.value = false
        _returnToCartAfterLogin.value = false
    }

    fun changePassword(oldPass: String, newPass: String, onDone: (Boolean) -> Unit = {}) {
        val uid = _currentUser.value?.id ?: return
        viewModelScope.launch {
            repo.changePassword(uid, oldPass, newPass)
                .onSuccess { _toastMessage.value = "পাসওয়ার্ড আপডেট হয়েছে"; onDone(true) }
                .onFailure { _toastMessage.value = it.message ?: "Failed"; onDone(false) }
        }
    }

    fun resetPassword(phone: String, newPass: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            repo.resetPasswordByPhone(phone, newPass)
                .onSuccess { _toastMessage.value = "পাসওয়ার্ড রিসেট সম্পন্ন"; onDone(true) }
                .onFailure { _toastMessage.value = it.message ?: "Failed"; onDone(false) }
        }
    }

    // ---- Cart (Customer Ordering + Auto Empty Cylinder Return) ----

    fun addToCart(product: ProductEntity, isNewCylinder: Boolean) {
        _cart.update { current ->
            val idx = current.indexOfFirst { it.product.id == product.id && it.isNewCylinder == isNewCylinder }
            if (idx >= 0) {
                val existing = current[idx]
                val nextQty = (existing.qty + 1).coerceAtMost(product.availableOnlineStock.coerceAtLeast(1))
                current.toMutableList().apply { set(idx, existing.copy(qty = nextQty, depositPerUnit = 0.0)) }
            } else {
                current + CartItem(product = product, qty = 1, isNewCylinder = isNewCylinder, depositPerUnit = 0.0)
            }
        }
        val price = if (isNewCylinder) product.effectiveNewCylinderPrice else product.sellingPrice
        _toastMessage.value = if (isNewCylinder) {
            "${product.brandName} ${product.weightKg}KG (নতুন • ৳${price.toInt()}) কার্টে যোগ হয়েছে"
        } else {
            "${product.brandName} ${product.weightKg}KG (এক্সচেঞ্জ • ৳${price.toInt()}) কার্টে যোগ হয়েছে"
        }
    }

    fun updateCartQty(productId: String, isNewCylinder: Boolean, delta: Int) {
        _cart.update { current ->
            current.mapNotNull { item ->
                if (item.product.id == productId && item.isNewCylinder == isNewCylinder) {
                    val next = item.qty + delta
                    when {
                        next <= 0 -> null
                        next > item.product.availableOnlineStock -> {
                            _toastMessage.value = "সর্বোচ্চ স্টক: ${item.product.availableOnlineStock} টি"
                            item
                        }
                        else -> item.copy(qty = next)
                    }
                } else item
            }
        }
    }

    fun clearCart() { _cart.value = emptyList() }

    fun placeOrder(
        recipientName: String,
        phone: String,
        district: String,
        area: String,
        fullAddress: String,
        instructions: String,
        deliveryOption: String = DeliveryOptions.HOME_2KM,
        distanceKm: Double = -1.0,
        customerFloor: String = "",
        customerFlat: String = "",
        onSuccess: (OnlineOrderEntity) -> Unit,
    ) {
        val user = _currentUser.value
        if (user == null) {
            openAuthModal(returnToCart = true)
            return
        }
        if (_isSubmittingOrder.value) return // Duplicate click guard
        _isSubmittingOrder.value = true
        val reqId = _pendingCheckoutRequestId.value
        viewModelScope.launch {
            repo.placeCustomerOrder(
                customer = user,
                cart = _cart.value,
                recipientName = recipientName,
                phone = phone,
                district = district,
                area = area,
                fullAddress = fullAddress,
                instructions = instructions,
                clientRequestId = reqId,
                deliveryOption = deliveryOption,
                distanceKm = distanceKm,
                customerFloor = customerFloor,
                customerFlat = customerFlat,
            ).onSuccess { order ->
                _cart.value = emptyList()
                _pendingCheckoutRequestId.value = UUID.randomUUID().toString()
                _toastMessage.value = "অর্ডার সফল! #${order.orderNumber}"
                onSuccess(order)
            }.onFailure {
                _toastMessage.value = it.message ?: "অর্ডার ব্যর্থ হয়েছে"
            }
            _isSubmittingOrder.value = false
        }
    }

    // ---- Admin/Staff Operations ----

    fun runAction(successMessage: String, block: suspend (AppUserEntity) -> Result<Unit>) {
        val actor = _currentUser.value ?: return
        viewModelScope.launch {
            block(actor)
                .onSuccess { _toastMessage.value = successMessage }
                .onFailure { _toastMessage.value = it.message ?: "Operation failed" }
        }
    }

    fun saveAddress(address: CustomerAddressEntity) {
        viewModelScope.launch {
            repo.saveAddress(address)
                .onSuccess { _toastMessage.value = "ঠিকানা সংরক্ষিত হয়েছে" }
                .onFailure { _toastMessage.value = it.message ?: "Failed" }
        }
    }

    fun deleteAddress(id: String) {
        viewModelScope.launch { repo.deleteAddress(id) }
    }

    fun syncNow() {
        viewModelScope.launch {
            repo.processPendingSyncQueue()
            _toastMessage.value = "Firebase RTDB (Gas Manager BD) সিঙ্ক সম্পন্ন!"
        }
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            repo.refreshFromServer()
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repo.markAllNotificationsRead() }
    }

    // ---- Date Filter & Metrics Computation (True COGS Profit, Separate Deposits!) ----

    fun isInRange(timestamp: Long, filter: DateFilter): Boolean {
        if (filter == DateFilter.ALL) return true
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        return when (filter) {
            DateFilter.TODAY -> timestamp >= todayStart
            DateFilter.YESTERDAY -> timestamp in (todayStart - 86_400_000L) until todayStart
            DateFilter.WEEK -> timestamp >= todayStart - (6L * 86_400_000L)
            DateFilter.MONTH -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                timestamp >= cal.timeInMillis
            }
            DateFilter.ALL -> true
        }
    }

    fun computeMetrics(
        filter: DateFilter,
        products: List<ProductEntity>,
        sales: List<SaleEntity>,
        purchases: List<PurchaseEntity>,
        orders: List<OnlineOrderEntity>,
        orderItems: List<OrderItemEntity>,
        expenses: List<ExpenseEntity>,
        customers: List<CustomerEntity>,
        suppliers: List<SupplierEntity>,
    ): DashboardMetrics {
        val fSales = sales.filter { isInRange(it.createdAt, filter) }
        val fPurchases = purchases.filter { isInRange(it.createdAt, filter) }
        val fExpenses = expenses.filter { isInRange(it.expenseDate, filter) }
        val fDeliveredOrders = orders.filter { it.orderStatus == OrderStatuses.DELIVERED && isInRange(it.updatedAt, filter) }
        val fDeliveredIds = fDeliveredOrders.map { it.id }.toSet()
        val fOrderItems = orderItems.filter { it.orderId in fDeliveredIds }

        // Revenue EXCLUDES cylinder deposits!
        val counterGasRevenue = fSales.sumOf { (it.qty * it.unitPrice) + it.deliveryCharge - it.discount }
        val onlineGasRevenue = fDeliveredOrders.sumOf { it.subtotal + it.deliveryCharge - it.discount }
        val totalRevenue = counterGasRevenue + onlineGasRevenue

        // Actual Cost of Goods Sold (COGS)
        val counterCogs = fSales.sumOf { it.qty * it.unitCost }
        val onlineCogs = fOrderItems.sumOf { it.qty * it.unitCost }
        val expensesSum = fExpenses.sumOf { it.amount }
        val trueProfit = totalRevenue - (counterCogs + onlineCogs) - expensesSum

        return DashboardMetrics(
            salesTotal = totalRevenue,
            purchaseTotal = fPurchases.sumOf { it.totalAmount },
            codCollection = fDeliveredOrders.sumOf { it.codCollected },
            expensesTotal = expensesSum,
            trueProfit = trueProfit,
            totalCustomerDue = customers.sumOf { it.currentDue },
            totalSupplierDue = suppliers.sumOf { it.currentDue },
            totalDepositLiability = customers.sumOf { it.depositBalance },
            filledStock = products.sumOf { it.filledStock },
            emptyStock = products.sumOf { it.emptyStock },
            damagedStock = products.sumOf { it.damagedStock },
            customerHeldCylinders = customers.sumOf { it.cylindersHeld },
            pendingOrders = orders.count { it.orderStatus == OrderStatuses.PENDING },
            confirmedOrders = orders.count { it.orderStatus == OrderStatuses.CONFIRMED || it.orderStatus == OrderStatuses.PROCESSING },
            outForDeliveryOrders = orders.count { it.orderStatus == OrderStatuses.OUT_FOR_DELIVERY },
            deliveredOrders = orders.count { it.orderStatus == OrderStatuses.DELIVERED },
            cancelledOrders = orders.count { it.orderStatus == OrderStatuses.CANCELLED },
            emptyExceptions = orders.count { it.missingEmptyQuantity > 0 && !it.exceptionReviewed },
            stockValuation = products.sumOf { it.filledStock * it.purchasePrice },
        )
    }

    fun canManageInventory(user: AppUserEntity): Boolean =
        user.role == UserRoles.OWNER || user.role == UserRoles.MANAGER

    fun canViewFinance(user: AppUserEntity): Boolean =
        user.role == UserRoles.OWNER || user.role == UserRoles.MANAGER

    class Factory(private val repo: GasRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(repo) as T
    }
}
