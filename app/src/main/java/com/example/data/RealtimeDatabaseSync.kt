package com.example.data

import android.util.Log
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.example.core.NetworkMonitor
import com.example.core.normalizePhoneOrId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

enum class RtdbStatus {
    CONNECTING,
    CONNECTED,
    OFFLINE,
    ERROR,
}

/**
 * Bidirectional real-time sync bridge connecting Room with Firebase Realtime Database.
 * All application data is stored strictly under the root node: "Gas Manager BD".
 */
class RealtimeDatabaseSync(
    private val db: AppDatabase,
) {
    companion object {
        const val ROOT_FOLDER = "Gas Manager BD"
        const val DATABASE_URL = "https://spr-it-zone-default-rtdb.firebaseio.com"
        private const val TAG = "GasRtdbSync"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(RtdbStatus.CONNECTING)
    val status: StateFlow<RtdbStatus> = _status.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(0L)
    val lastSyncAt: StateFlow<Long> = _lastSyncAt.asStateFlow()

    private val _isInitialSyncing = MutableStateFlow(true)
    val isInitialSyncing: StateFlow<Boolean> = _isInitialSyncing.asStateFlow()

    private val pullInProgress = AtomicBoolean(false)
    @Volatile private var lastPullAttemptAt = 0L
    @Volatile private var networkMonitor: NetworkMonitor? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun attachNetworkMonitor(monitor: NetworkMonitor) {
        networkMonitor = monitor
        if (!monitor.refreshNow() && _lastSyncError.value?.contains("permission", ignoreCase = true) != true) {
            _status.value = RtdbStatus.OFFLINE
        }
    }

    private val firebaseDb: FirebaseDatabase? = runCatching {
        FirebaseDatabase.getInstance(DATABASE_URL).also { instance ->
            runCatching { instance.setPersistenceEnabled(true) }
        }
    }.onFailure {
        Log.e(TAG, "Failed to initialize Firebase RTDB", it)
        _status.value = RtdbStatus.ERROR
        _lastSyncError.value = it.message ?: "Firebase init failed"
        _isInitialSyncing.value = false
    }.getOrNull()

    private val rootRef: DatabaseReference? = firebaseDb?.getReference(ROOT_FOLDER)
    private var listenersStarted = false

    fun startRealtimeListeners() {
        if (listenersStarted) return
        val database = firebaseDb ?: return
        val root = rootRef ?: return
        listenersStarted = true
        runCatching { root.keepSynced(true) }

        // Monitor live connection state
        database.getReference(".info/connected").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                val isPermErr = _lastSyncError.value?.contains("permission", ignoreCase = true) == true
                if (connected) {
                    if (!isPermErr) {
                        _lastSyncError.value = null
                        _status.value = RtdbStatus.CONNECTED
                    }
                    scope.launch {
                        runCatching { db.systemDao().markAllSynced() }
                        if (db.productDao().count() == 0) {
                            pullAllNow(force = false)
                        }
                    }
                } else {
                    if (!isPermErr && _status.value != RtdbStatus.ERROR) {
                        _status.value = RtdbStatus.OFFLINE
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                _status.value = RtdbStatus.ERROR
                _lastSyncError.value = error.message
            }
        })

        // 1. Settings (preserve device-local darkTheme and languageCode)
        listenNode(root.child("settings")) { snap ->
            snap.child("default_shop").takeIf { it.exists() }?.let { s ->
                val local = db.shopSettingsDao().getSettings()
                db.shopSettingsDao().upsert(s.toSettingsEntity(local))
            }
        }

        // 2. Users (admin, staff, customers) — ChildEventListener never wipes unsynced local rows
        listenChildren(
            ref = root.child("users"),
            onUpsert = { c ->
                c.toUserEntity()?.let { db.appUserDao().upsert(it) }
            },
            onRemove = { id ->
                if (id != "user_owner_1") db.appUserDao().deleteById(id)
            },
        )

        // 3. Brands
        listenChildren(
            ref = root.child("brands"),
            onUpsert = { c ->
                c.toBrandEntity()?.let { db.brandDao().upsert(it) }
            },
            onRemove = { id -> db.brandDao().deleteById(id) },
        )

        // 4. Products
        listenChildren(
            ref = root.child("products"),
            onUpsert = { c ->
                c.toProductEntity()?.let { db.productDao().upsert(it) }
            },
            onRemove = { id -> db.productDao().deleteById(id) },
        )

        // 5. Stock Movements
        listenChildren(
            ref = root.child("stockMovements"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.stockMovementDao().insert(
                        StockMovementEntity(
                            id = id,
                            productId = c.str("productId"),
                            productName = c.str("productName"),
                            brandName = c.str("brandName"),
                            weightKg = c.int("weightKg", 12),
                            movementType = c.str("movementType"),
                            bucket = c.str("bucket"),
                            delta = c.int("delta"),
                            balanceAfter = c.int("balanceAfter"),
                            sourceType = c.str("sourceType"),
                            sourceId = c.str("sourceId"),
                            note = c.str("note"),
                            createdBy = c.str("createdBy"),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            },
        )

        // 6. Suppliers
        listenChildren(
            ref = root.child("suppliers"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.supplierDao().upsert(
                        SupplierEntity(
                            id = id,
                            name = c.str("name"),
                            company = c.str("company"),
                            phone = c.str("phone"),
                            address = c.str("address"),
                            openingBalance = c.dbl("openingBalance"),
                            totalPurchase = c.dbl("totalPurchase"),
                            totalPaid = c.dbl("totalPaid"),
                            currentDue = c.dbl("currentDue"),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            },
            onRemove = { id -> db.supplierDao().deleteById(id) },
        )

        // 7. Purchases
        listenChildren(
            ref = root.child("purchases"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.purchaseDao().insert(
                        PurchaseEntity(
                            id = id,
                            invoiceNumber = c.str("invoiceNumber"),
                            supplierId = c.str("supplierId"),
                            supplierName = c.str("supplierName"),
                            productId = c.str("productId"),
                            brandName = c.str("brandName"),
                            weightKg = c.int("weightKg", 12),
                            filledQty = c.int("filledQty"),
                            emptyQty = c.int("emptyQty"),
                            purchaseRate = c.dbl("purchaseRate"),
                            transportCost = c.dbl("transportCost"),
                            otherCharges = c.dbl("otherCharges"),
                            totalAmount = c.dbl("totalAmount"),
                            paidAmount = c.dbl("paidAmount"),
                            dueAmount = c.dbl("dueAmount"),
                            purchaseDate = c.lng("purchaseDate", System.currentTimeMillis()),
                            createdBy = c.str("createdBy"),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            },
        )

        // 8. Customers
        listenChildren(
            ref = root.child("customers"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.customerDao().upsert(
                        CustomerEntity(
                            id = id,
                            name = c.str("name"),
                            phone = c.str("phone"),
                            address = c.str("address"),
                            floor = c.str("floor"),
                            flatSide = c.str("flatSide"),
                            openingDue = c.dbl("openingDue"),
                            currentDue = c.dbl("currentDue"),
                            depositBalance = c.dbl("depositBalance"),
                            cylindersHeld = c.int("cylindersHeld"),
                            notes = c.str("notes"),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            },
            onRemove = { id -> db.customerDao().deleteById(id) },
        )

        // 9. Customer Addresses
        listenChildren(
            ref = root.child("customerAddresses"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.customerAddressDao().upsert(
                        CustomerAddressEntity(
                            id = id,
                            customerId = c.str("customerId"),
                            recipientName = c.str("recipientName"),
                            phone = c.str("phone"),
                            district = c.str("district"),
                            area = c.str("area"),
                            fullAddress = c.str("fullAddress"),
                            floor = c.str("floor"),
                            flatSide = c.str("flatSide"),
                            instructions = c.str("instructions"),
                            isDefault = c.bool("isDefault", false),
                        )
                    )
                }
            },
            onRemove = { id -> db.customerAddressDao().deleteById(id) },
        )

        // 10. Sales
        listenChildren(
            ref = root.child("sales"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.saleDao().insert(
                        SaleEntity(
                            id = id,
                            invoiceNumber = c.str("invoiceNumber"),
                            saleType = c.str("saleType"),
                            paymentMode = c.str("paymentMode"),
                            customerId = c.str("customerId").ifBlank { null },
                            customerName = c.str("customerName"),
                            customerPhone = c.str("customerPhone"),
                            customerFloor = c.str("customerFloor"),
                            customerFlat = c.str("customerFlat"),
                            productId = c.str("productId"),
                            productName = c.str("productName"),
                            brandName = c.str("brandName"),
                            weightKg = c.int("weightKg", 12),
                            qty = c.int("qty", 1),
                            unitPrice = c.dbl("unitPrice"),
                            unitCost = c.dbl("unitCost"),
                            emptyReceived = c.int("emptyReceived"),
                            depositAmount = c.dbl("depositAmount"),
                            discount = c.dbl("discount"),
                            deliveryCharge = c.dbl("deliveryCharge"),
                            totalAmount = c.dbl("totalAmount"),
                            paidAmount = c.dbl("paidAmount"),
                            dueAmount = c.dbl("dueAmount"),
                            createdBy = c.str("createdBy"),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            },
        )

        // 11. Online Orders
        listenChildren(
            ref = root.child("onlineOrders"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                val reqId = c.str("clientRequestId", id)
                if (id.isNotBlank()) {
                    val entity = OnlineOrderEntity(
                        id = id,
                        orderNumber = c.str("orderNumber"),
                        clientRequestId = reqId,
                        customerId = c.str("customerId"),
                        customerName = c.str("customerName"),
                        phone = c.str("phone"),
                        district = c.str("district"),
                        area = c.str("area"),
                        deliveryAddress = c.str("deliveryAddress"),
                        customerFloor = c.str("customerFloor"),
                        customerFlat = c.str("customerFlat"),
                        deliveryInstructions = c.str("deliveryInstructions"),
                        expectedEmptyReturn = c.int("expectedEmptyReturn"),
                        actualEmptyReceived = c.int("actualEmptyReceived"),
                        missingEmptyQuantity = c.int("missingEmptyQuantity"),
                        emptyReturnBreakdown = c.str("emptyReturnBreakdown"),
                        isNewCylinderOrder = c.bool("isNewCylinderOrder", false),
                        depositAmount = c.dbl("depositAmount"),
                        deliveryOption = c.str("deliveryOption", DeliveryOptions.HOME_2KM),
                        distanceKm = c.dbl("distanceKm", -1.0),
                        deliveryCharge = c.dbl("deliveryCharge"),
                        discount = c.dbl("discount"),
                        subtotal = c.dbl("subtotal"),
                        totalAmount = c.dbl("totalAmount"),
                        codAmount = c.dbl("codAmount"),
                        codCollected = c.dbl("codCollected"),
                        codVerified = c.bool("codVerified", false),
                        paymentMethod = c.str("paymentMethod", "CASH_ON_DELIVERY"),
                        paymentStatus = c.str("paymentStatus", PaymentStatuses.UNPAID),
                        orderStatus = c.str("orderStatus", OrderStatuses.PENDING),
                        deliveryResult = c.str("deliveryResult"),
                        deliveryPersonId = c.str("deliveryPersonId"),
                        deliveryPersonName = c.str("deliveryPersonName"),
                        deliveryNotes = c.str("deliveryNotes"),
                        cancelRequested = c.bool("cancelRequested", false),
                        cancelReason = c.str("cancelReason"),
                        exceptionReviewed = c.bool("exceptionReviewed", false),
                        createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        updatedAt = c.lng("updatedAt", System.currentTimeMillis()),
                    )
                    runCatching {
                        val existing = db.onlineOrderDao().getById(id)
                        if (existing == null) db.onlineOrderDao().upsertOrder(entity)
                        else if (entity.updatedAt >= existing.updatedAt) db.onlineOrderDao().updateOrder(entity)
                    }
                }
            },
            onRemove = { id ->
                db.onlineOrderDao().deleteItemsByOrderId(id)
                db.onlineOrderDao().deleteById(id)
            },
        )

        // 12. Order Items
        listenChildren(
            ref = root.child("orderItems"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    db.onlineOrderDao().insertItems(
                        listOf(
                            OrderItemEntity(
                                id = id,
                                orderId = c.str("orderId"),
                                productId = c.str("productId"),
                                brandName = c.str("brandName"),
                                productName = c.str("productName"),
                                weightKg = c.int("weightKg", 12),
                                qty = c.int("qty", 1),
                                unitPrice = c.dbl("unitPrice"),
                                unitCost = c.dbl("unitCost"),
                                lineTotal = c.dbl("lineTotal"),
                                isNewCylinder = c.bool("isNewCylinder", false),
                                depositPerUnit = c.dbl("depositPerUnit"),
                            )
                        )
                    )
                }
            },
            onRemove = { id -> db.onlineOrderDao().deleteItemById(id) },
        )

        // 13. Cylinder Ledger, Deposits, Expenses, Dues, Cash, Notifications, Audit
        listenChildren(
            ref = root.child("customerCylinderLedger"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertCylinderLedger(
                    CylinderLedgerEntity(id, c.str("customerId"), c.str("customerName"), c.str("referenceId"), c.str("movementType"), c.int("qtyChange"), c.int("balanceAfter"), c.str("note"), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
        listenChildren(
            ref = root.child("deposits"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertDeposit(
                    DepositEntity(id, c.str("customerId"), c.str("customerName"), c.str("referenceId"), c.str("type"), c.dbl("amount"), c.int("cylinderQty"), c.str("note"), c.str("createdBy"), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
        listenChildren(
            ref = root.child("expenses"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertExpense(
                    ExpenseEntity(id, c.str("category"), c.dbl("amount"), c.str("description"), c.str("paymentMethod", "CASH"), c.str("createdBy"), c.lng("expenseDate", System.currentTimeMillis()), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
        listenChildren(
            ref = root.child("dueCollections"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertDueCollection(
                    DueCollectionEntity(id, c.str("partyType"), c.str("partyId"), c.str("partyName"), c.dbl("amount"), c.str("paymentMethod", "CASH"), c.str("note"), c.str("createdBy"), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
        listenChildren(
            ref = root.child("cashTransactions"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertCashTransaction(
                    CashTransactionEntity(id, c.str("type"), c.str("direction"), c.dbl("amount"), c.str("referenceId"), c.str("description"), c.str("createdBy"), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
        listenChildren(
            ref = root.child("notifications"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.systemDao().insertNotification(
                    AppNotificationEntity(id, c.str("targetRole"), c.str("targetUserId"), c.str("title"), c.str("message"), c.str("type"), c.str("relatedId"), c.bool("isRead", false), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
        listenChildren(
            ref = root.child("auditLogs"),
            onUpsert = { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.systemDao().insertAuditLog(
                    AuditLogEntity(id, c.str("actorId"), c.str("actorName"), c.str("actorRole"), c.str("action"), c.str("targetType"), c.str("targetId"), c.str("details"), c.lng("createdAt", System.currentTimeMillis()))
                )
            },
        )
    }

    private fun listenNode(ref: DatabaseReference, onSnap: suspend (DataSnapshot) -> Unit) {
        ref.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                scope.launch {
                    runCatching { onSnap(snapshot) }
                        .onSuccess {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                        }
                        .onFailure { Log.w(TAG, "Merge error on ${ref.key}: ${it.message}") }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB listener cancelled (${ref.key}): ${error.message}")
                _lastSyncError.value = "${ref.key}: ${error.message}"
                _status.value = RtdbStatus.ERROR
            }
        })
    }

    private fun listenChildren(
        ref: DatabaseReference,
        onUpsert: suspend (DataSnapshot) -> Unit,
        onRemove: (suspend (String) -> Unit)? = null,
    ) {
        ref.addChildEventListener(object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                scope.launch {
                    runCatching { onUpsert(snapshot) }
                        .onSuccess {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                        }
                        .onFailure { Log.w(TAG, "Child add merge error (${ref.key}/${snapshot.key}): ${it.message}") }
                }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                scope.launch {
                    runCatching { onUpsert(snapshot) }
                        .onSuccess {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                        }
                        .onFailure { Log.w(TAG, "Child change merge error (${ref.key}/${snapshot.key}): ${it.message}") }
                }
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val id = snapshot.key ?: return
                if (onRemove != null) {
                    scope.launch {
                        runCatching { onRemove(id) }
                            .onSuccess { _lastSyncAt.value = System.currentTimeMillis() }
                            .onFailure { Log.w(TAG, "Child remove error (${ref.key}/$id): ${it.message}") }
                    }
                }
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB child listener cancelled (${ref.key}): ${error.message}")
                _lastSyncError.value = "${ref.key}: ${error.message}"
                _status.value = RtdbStatus.ERROR
            }
        })
    }

    // ---- Push Helpers (always under "Gas Manager BD/{node}/{id}") ----

    private fun push(node: String, id: String, data: Map<String, Any?>) {
        val ref = rootRef?.child(node)?.child(id) ?: return
        ref.setValue(data)
            .addOnSuccessListener {
                _lastSyncAt.value = System.currentTimeMillis()
                _lastSyncError.value = null
                _status.value = RtdbStatus.CONNECTED
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Push failed ($node/$id): ${e.message}")
                _lastSyncError.value = "Write failed ($node): ${e.message}"
                if (e.message?.contains("permission", ignoreCase = true) == true) {
                    _status.value = RtdbStatus.ERROR
                }
            }
    }

    private fun remove(node: String, id: String) {
        rootRef?.child(node)?.child(id)?.removeValue()
            ?.addOnFailureListener { e ->
                Log.w(TAG, "Remove failed ($node/$id): ${e.message}")
                _lastSyncError.value = "Delete failed ($node): ${e.message}"
            }
    }

    fun pushSettings(s: ShopSettingsEntity) = push(
        "settings", s.shopId,
        mapOf(
            "shopId" to s.shopId, "shopName" to s.shopName, "shopNameEn" to s.shopNameEn,
            "address" to s.address, "phone" to s.phone, "supportPhone" to s.supportPhone,
            "serviceAreasCsv" to s.serviceAreasCsv, "deliveryCharge" to s.deliveryCharge,
            "deliveryCharge2Km" to s.deliveryCharge2Km, "deliveryCharge3Km" to s.deliveryCharge3Km,
            "storeLat" to s.storeLat, "storeLng" to s.storeLng,
            "minOrderQty" to s.minOrderQty, "openingHours" to s.openingHours,
            "defaultDepositAmount" to s.defaultDepositAmount, "cancellationPolicy" to s.cancellationPolicy,
            "invoicePrefix" to s.invoicePrefix, "printerWidthMm" to s.printerWidthMm,
            "printerName" to s.printerName, "printerAddress" to s.printerAddress,
            "autoPrintInvoice" to s.autoPrintInvoice,
            "offerBannerText" to s.offerBannerText, "updatedAt" to s.updatedAt,
        )
    )

    fun pushUser(u: AppUserEntity) = push(
        "users", u.id,
        userToMap(u)
    )

    private fun userToMap(u: AppUserEntity): Map<String, Any?> = mapOf(
        "id" to u.id, "name" to u.name, "phone" to u.phone, "email" to u.email,
        "passwordHash" to u.passwordHash, "role" to u.role, "permissionsCsv" to u.permissionsCsv,
        "address" to u.address, "isActive" to u.isActive, "createdAt" to u.createdAt,
    )

    /**
     * Writes a user record to Firebase RTDB and waits up to [timeoutMs] for confirmation.
     * - Explicit Firebase errors (e.g. permission denied) return Result.failure immediately.
     * - Timeouts (e.g. temporarily offline) return Result.success so Firebase persistence syncs later.
     */
    suspend fun pushUserAwait(u: AppUserEntity, timeoutMs: Long = 6000L): Result<Unit> {
        val ref = rootRef?.child("users")?.child(u.id)
            ?: return Result.failure(IllegalStateException("Firebase Database is not initialized"))
        val outcome: Result<Unit>? = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                ref.setValue(userToMap(u))
                    .addOnSuccessListener {
                        _lastSyncAt.value = System.currentTimeMillis()
                        _lastSyncError.value = null
                        _status.value = RtdbStatus.CONNECTED
                        if (cont.isActive) cont.resume(Result.success(Unit))
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "Push failed (users/${u.id}): ${e.message}")
                        _lastSyncError.value = "Write failed (users): ${e.message}"
                        if (e.message?.contains("permission", ignoreCase = true) == true) {
                            _status.value = RtdbStatus.ERROR
                        }
                        if (cont.isActive) cont.resume(Result.failure(e))
                    }
            }
        }
        return outcome ?: Result.success(Unit)
    }

    fun pushBrand(b: BrandEntity) = push(
        "brands", b.id,
        mapOf("id" to b.id, "name" to b.name, "colorHex" to b.colorHex, "isActive" to b.isActive, "createdAt" to b.createdAt)
    )

    fun deleteBrand(id: String) = remove("brands", id)

    fun pushProduct(p: ProductEntity) = push(
        "products", p.id,
        mapOf(
            "id" to p.id, "brandId" to p.brandId, "brandName" to p.brandName, "name" to p.name,
            "weightKg" to p.weightKg, "purchasePrice" to p.purchasePrice,
            "sellingPrice" to p.sellingPrice, "newCylinderPrice" to p.newCylinderPrice,
            "filledStock" to p.filledStock, "emptyStock" to p.emptyStock, "damagedStock" to p.damagedStock,
            "reservedStock" to p.reservedStock, "customerHeldStock" to p.customerHeldStock,
            "lowStockAlert" to p.lowStockAlert, "imageUrl" to p.imageUrl, "localImageKey" to p.localImageKey,
            "isOnlineAvailable" to p.isOnlineAvailable, "isActive" to p.isActive,
            "createdAt" to p.createdAt, "updatedAt" to p.updatedAt,
        )
    )

    fun deleteProduct(id: String) = remove("products", id)

    fun pushStockMovement(m: StockMovementEntity) = push(
        "stockMovements", m.id,
        mapOf(
            "id" to m.id, "productId" to m.productId, "productName" to m.productName,
            "brandName" to m.brandName, "weightKg" to m.weightKg, "movementType" to m.movementType,
            "bucket" to m.bucket, "delta" to m.delta, "balanceAfter" to m.balanceAfter,
            "sourceType" to m.sourceType, "sourceId" to m.sourceId, "note" to m.note,
            "createdBy" to m.createdBy, "createdAt" to m.createdAt,
        )
    )

    fun pushSupplier(s: SupplierEntity) = push(
        "suppliers", s.id,
        mapOf(
            "id" to s.id, "name" to s.name, "company" to s.company, "phone" to s.phone,
            "address" to s.address, "openingBalance" to s.openingBalance, "totalPurchase" to s.totalPurchase,
            "totalPaid" to s.totalPaid, "currentDue" to s.currentDue, "createdAt" to s.createdAt,
        )
    )

    fun pushPurchase(p: PurchaseEntity) = push(
        "purchases", p.id,
        mapOf(
            "id" to p.id, "invoiceNumber" to p.invoiceNumber, "supplierId" to p.supplierId,
            "supplierName" to p.supplierName, "productId" to p.productId, "brandName" to p.brandName,
            "weightKg" to p.weightKg, "filledQty" to p.filledQty, "emptyQty" to p.emptyQty,
            "purchaseRate" to p.purchaseRate, "transportCost" to p.transportCost,
            "otherCharges" to p.otherCharges, "totalAmount" to p.totalAmount, "paidAmount" to p.paidAmount,
            "dueAmount" to p.dueAmount, "purchaseDate" to p.purchaseDate, "createdBy" to p.createdBy,
            "createdAt" to p.createdAt,
        )
    )

    fun pushCustomer(c: CustomerEntity) = push(
        "customers", c.id,
        mapOf(
            "id" to c.id, "name" to c.name, "phone" to c.phone, "address" to c.address,
            "floor" to c.floor, "flatSide" to c.flatSide,
            "openingDue" to c.openingDue, "currentDue" to c.currentDue, "depositBalance" to c.depositBalance,
            "cylindersHeld" to c.cylindersHeld, "notes" to c.notes, "createdAt" to c.createdAt,
        )
    )

    fun pushAddress(a: CustomerAddressEntity) = push(
        "customerAddresses", a.id,
        mapOf(
            "id" to a.id, "customerId" to a.customerId, "recipientName" to a.recipientName,
            "phone" to a.phone, "district" to a.district, "area" to a.area,
            "fullAddress" to a.fullAddress, "floor" to a.floor, "flatSide" to a.flatSide,
            "instructions" to a.instructions, "isDefault" to a.isDefault,
        )
    )

    fun deleteAddress(id: String) = remove("customerAddresses", id)

    fun pushSale(s: SaleEntity) = push(
        "sales", s.id,
        mapOf(
            "id" to s.id, "invoiceNumber" to s.invoiceNumber, "saleType" to s.saleType,
            "paymentMode" to s.paymentMode, "customerId" to s.customerId, "customerName" to s.customerName,
            "customerPhone" to s.customerPhone, "customerFloor" to s.customerFloor, "customerFlat" to s.customerFlat,
            "productId" to s.productId, "productName" to s.productName,
            "brandName" to s.brandName, "weightKg" to s.weightKg, "qty" to s.qty,
            "unitPrice" to s.unitPrice, "unitCost" to s.unitCost, "emptyReceived" to s.emptyReceived,
            "depositAmount" to s.depositAmount, "discount" to s.discount, "deliveryCharge" to s.deliveryCharge,
            "totalAmount" to s.totalAmount, "paidAmount" to s.paidAmount, "dueAmount" to s.dueAmount,
            "createdBy" to s.createdBy, "createdAt" to s.createdAt,
        )
    )

    fun pushOrder(o: OnlineOrderEntity) = push(
        "onlineOrders", o.id,
        mapOf(
            "id" to o.id, "orderNumber" to o.orderNumber, "clientRequestId" to o.clientRequestId,
            "customerId" to o.customerId, "customerName" to o.customerName, "phone" to o.phone,
            "district" to o.district, "area" to o.area, "deliveryAddress" to o.deliveryAddress,
            "customerFloor" to o.customerFloor, "customerFlat" to o.customerFlat,
            "deliveryInstructions" to o.deliveryInstructions, "expectedEmptyReturn" to o.expectedEmptyReturn,
            "actualEmptyReceived" to o.actualEmptyReceived, "missingEmptyQuantity" to o.missingEmptyQuantity,
            "emptyReturnBreakdown" to o.emptyReturnBreakdown, "isNewCylinderOrder" to o.isNewCylinderOrder,
            "depositAmount" to o.depositAmount, "deliveryOption" to o.deliveryOption,
            "distanceKm" to o.distanceKm, "deliveryCharge" to o.deliveryCharge, "discount" to o.discount,
            "subtotal" to o.subtotal, "totalAmount" to o.totalAmount, "codAmount" to o.codAmount,
            "codCollected" to o.codCollected, "codVerified" to o.codVerified, "paymentMethod" to o.paymentMethod,
            "paymentStatus" to o.paymentStatus, "orderStatus" to o.orderStatus, "deliveryResult" to o.deliveryResult,
            "deliveryPersonId" to o.deliveryPersonId, "deliveryPersonName" to o.deliveryPersonName,
            "deliveryNotes" to o.deliveryNotes, "cancelRequested" to o.cancelRequested,
            "cancelReason" to o.cancelReason, "exceptionReviewed" to o.exceptionReviewed,
            "createdAt" to o.createdAt, "updatedAt" to o.updatedAt,
        )
    )

    fun pushOrderItem(i: OrderItemEntity) = push(
        "orderItems", i.id,
        mapOf(
            "id" to i.id, "orderId" to i.orderId, "productId" to i.productId,
            "brandName" to i.brandName, "productName" to i.productName, "weightKg" to i.weightKg,
            "qty" to i.qty, "unitPrice" to i.unitPrice, "unitCost" to i.unitCost,
            "lineTotal" to i.lineTotal, "isNewCylinder" to i.isNewCylinder, "depositPerUnit" to i.depositPerUnit,
        )
    )

    fun pushCylinderLedger(e: CylinderLedgerEntity) = push(
        "customerCylinderLedger", e.id,
        mapOf(
            "id" to e.id, "customerId" to e.customerId, "customerName" to e.customerName,
            "referenceId" to e.referenceId, "movementType" to e.movementType,
            "qtyChange" to e.qtyChange, "balanceAfter" to e.balanceAfter, "note" to e.note, "createdAt" to e.createdAt,
        )
    )

    fun pushDeposit(d: DepositEntity) = push(
        "deposits", d.id,
        mapOf(
            "id" to d.id, "customerId" to d.customerId, "customerName" to d.customerName,
            "referenceId" to d.referenceId, "type" to d.type, "amount" to d.amount,
            "cylinderQty" to d.cylinderQty, "note" to d.note, "createdBy" to d.createdBy, "createdAt" to d.createdAt,
        )
    )

    fun pushExpense(e: ExpenseEntity) = push(
        "expenses", e.id,
        mapOf(
            "id" to e.id, "category" to e.category, "amount" to e.amount, "description" to e.description,
            "paymentMethod" to e.paymentMethod, "createdBy" to e.createdBy,
            "expenseDate" to e.expenseDate, "createdAt" to e.createdAt,
        )
    )

    fun pushDueCollection(d: DueCollectionEntity) = push(
        "dueCollections", d.id,
        mapOf(
            "id" to d.id, "partyType" to d.partyType, "partyId" to d.partyId, "partyName" to d.partyName,
            "amount" to d.amount, "paymentMethod" to d.paymentMethod, "note" to d.note,
            "createdBy" to d.createdBy, "createdAt" to d.createdAt,
        )
    )

    fun pushCashTx(c: CashTransactionEntity) = push(
        "cashTransactions", c.id,
        mapOf(
            "id" to c.id, "type" to c.type, "direction" to c.direction, "amount" to c.amount,
            "referenceId" to c.referenceId, "description" to c.description,
            "createdBy" to c.createdBy, "createdAt" to c.createdAt,
        )
    )

    fun pushNotification(n: AppNotificationEntity) = push(
        "notifications", n.id,
        mapOf(
            "id" to n.id, "targetRole" to n.targetRole, "targetUserId" to n.targetUserId,
            "title" to n.title, "message" to n.message, "type" to n.type,
            "relatedId" to n.relatedId, "isRead" to n.isRead, "createdAt" to n.createdAt,
        )
    )

    fun pushAudit(a: AuditLogEntity) = push(
        "auditLogs", a.id,
        mapOf(
            "id" to a.id, "actorId" to a.actorId, "actorName" to a.actorName, "actorRole" to a.actorRole,
            "action" to a.action, "targetType" to a.targetType, "targetId" to a.targetId,
            "details" to a.details, "createdAt" to a.createdAt,
        )
    )

    /**
     * Brings Firebase RTDB online, ensures real-time listeners & keepSynced are active,
     * and runs a read-only server pull so freshly installed phones load products & users immediately.
     */
    fun refreshOnline() {
        runCatching { firebaseDb?.goOnline() }
        runCatching { rootRef?.keepSynced(true) }
        startRealtimeListeners()
        val now = System.currentTimeMillis()
        if (now - lastPullAttemptAt > 3000L) {
            scope.launch { pullAllNow(force = false) }
        }
    }

    /**
     * Read-only one-shot pull of core catalog/auth nodes from Firebase RTDB into Room.
     * Never writes or seeds anything back to Firebase.
     */
    suspend fun pullAllNow(force: Boolean = true) {
        val monitor = networkMonitor
        if (monitor != null && !monitor.refreshNow()) {
            _status.value = RtdbStatus.OFFLINE
            _lastSyncError.value = null
            _isInitialSyncing.value = false
            return
        }
        val root = rootRef
        if (!pullInProgress.compareAndSet(false, true)) return
        lastPullAttemptAt = System.currentTimeMillis()
        if (db.productDao().count() == 0) {
            _isInitialSyncing.value = true
        }
        try {
            var anySuccess = false
            var firstError: String? = null
            var hasPermissionError = false

            suspend fun syncNode(
                node: String,
                onSdkSnap: suspend (DataSnapshot) -> Unit,
                onRestJson: suspend (JSONObject) -> Unit,
            ) {
                val sdkRes = if (root != null) {
                    fetchSnapshot(root.child(node), timeoutMs = 6000L)
                } else {
                    Result.failure(IllegalStateException("Firebase SDK unavailable"))
                }
                if (sdkRes.isSuccess) {
                    anySuccess = true
                    runCatching { onSdkSnap(sdkRes.getOrThrow()) }
                    return
                }
                val sdkErr = sdkRes.exceptionOrNull()?.message.orEmpty()
                if (sdkErr.contains("permission", ignoreCase = true)) {
                    hasPermissionError = true
                    if (firstError == null) firstError = "$node: Permission denied"
                    return
                }
                // Fallback to direct Firebase RTDB REST API when SDK WebSocket/cache stalls
                val restRes = fetchNodeJsonRest(node)
                restRes.onSuccess { json ->
                    anySuccess = true
                    if (json != null) runCatching { onRestJson(json) }
                }.onFailure { re ->
                    val rMsg = re.message.orEmpty()
                    if (rMsg.contains("permission", ignoreCase = true) || rMsg.contains("401") || rMsg.contains("403")) {
                        hasPermissionError = true
                    }
                    if (firstError == null) firstError = "$node: ${rMsg.ifBlank { sdkErr }}"
                }
            }

            syncNode(
                node = "settings",
                onSdkSnap = { snap ->
                    snap.child("default_shop").takeIf { it.exists() }?.let { s ->
                        val local = db.shopSettingsDao().getSettings()
                        db.shopSettingsDao().upsert(s.toSettingsEntity(local))
                    }
                },
                onRestJson = { json ->
                    json.optJSONObject("default_shop")?.let { s ->
                        val local = db.shopSettingsDao().getSettings()
                        db.shopSettingsDao().upsert(s.toSettingsEntity(local))
                    }
                },
            )

            coroutineScope {
                val bJob = async {
                    syncNode(
                        node = "brands",
                        onSdkSnap = { snap ->
                            snap.children.forEach { c -> runCatching { c.toBrandEntity()?.let { db.brandDao().upsert(it) } } }
                        },
                        onRestJson = { json ->
                            json.keys().forEach { k ->
                                json.optJSONObject(k)?.let { obj ->
                                    runCatching { obj.toBrandEntity(k)?.let { db.brandDao().upsert(it) } }
                                }
                            }
                        },
                    )
                }
                val pJob = async {
                    syncNode(
                        node = "products",
                        onSdkSnap = { snap ->
                            snap.children.forEach { c -> runCatching { c.toProductEntity()?.let { db.productDao().upsert(it) } } }
                        },
                        onRestJson = { json ->
                            json.keys().forEach { k ->
                                json.optJSONObject(k)?.let { obj ->
                                    runCatching { obj.toProductEntity(k)?.let { db.productDao().upsert(it) } }
                                }
                            }
                        },
                    )
                }
                val uJob = async {
                    syncNode(
                        node = "users",
                        onSdkSnap = { snap ->
                            snap.children.forEach { c -> runCatching { c.toUserEntity()?.let { db.appUserDao().upsert(it) } } }
                        },
                        onRestJson = { json ->
                            json.keys().forEach { k ->
                                json.optJSONObject(k)?.let { obj ->
                                    runCatching { obj.toUserEntity(k)?.let { db.appUserDao().upsert(it) } }
                                }
                            }
                        },
                    )
                }
                awaitAll(bJob, pJob, uJob)
            }

            if (anySuccess && firstError == null) {
                _lastSyncAt.value = System.currentTimeMillis()
                _lastSyncError.value = null
                _status.value = RtdbStatus.CONNECTED
            } else if (anySuccess && !hasPermissionError) {
                _lastSyncAt.value = System.currentTimeMillis()
                _lastSyncError.value = firstError
                _status.value = RtdbStatus.CONNECTED
            } else if (firstError != null) {
                Log.w(TAG, "RTDB pull failed: $firstError")
                _lastSyncError.value = if (hasPermissionError) {
                    "Permission denied — Firebase RTDB rules block read/write under \"Gas Manager BD\"."
                } else {
                    firstError
                }
                _status.value = if (hasPermissionError) RtdbStatus.ERROR else {
                    if (monitor?.refreshNow() == false) RtdbStatus.OFFLINE else RtdbStatus.ERROR
                }
            }
        } finally {
            _isInitialSyncing.value = false
            pullInProgress.set(false)
        }
    }

    /**
     * Queries Firebase RTDB `users` directly (with REST fallback) to find an existing user by phone/email/ID,
     * merges all fetched users into Room, and returns the matching user if found.
     */
    suspend fun fetchUserByIdentifier(rawIdentifier: String, normalizedIdentifier: String): AppUserEntity? {
        val rawLower = rawIdentifier.trim().lowercase()
        val normLower = normalizedIdentifier.trim().lowercase()
        val root = rootRef

        val users = mutableListOf<AppUserEntity>()
        val sdkRes = if (root != null) fetchSnapshot(root.child("users"), timeoutMs = 6000L)
        else Result.failure(IllegalStateException("Firebase unavailable"))

        if (sdkRes.isSuccess) {
            sdkRes.getOrThrow().children.forEach { c ->
                runCatching { c.toUserEntity() }.getOrNull()?.let { users.add(it) }
            }
        } else {
            val restRes = fetchNodeJsonRest("users")
            restRes.onSuccess { json ->
                json?.keys()?.forEach { k ->
                    json.optJSONObject(k)?.let { obj ->
                        runCatching { obj.toUserEntity(k) }.getOrNull()?.let { users.add(it) }
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "Remote user lookup failed: ${e.message}")
                _lastSyncError.value = "users: ${e.message}"
                if (e.message?.contains("permission", ignoreCase = true) == true ||
                    e.message?.contains("401") == true || e.message?.contains("403") == true
                ) {
                    _status.value = RtdbStatus.ERROR
                }
                return null
            }
        }

        var matched: AppUserEntity? = null
        users.forEach { user ->
            runCatching { db.appUserDao().upsert(user) }
            val userPhoneRaw = user.phone.trim().lowercase()
            val userPhoneNorm = normalizePhoneOrId(user.phone).lowercase()
            val userEmail = user.email.trim().lowercase()
            if (matched == null && (
                    userPhoneRaw == rawLower ||
                        userPhoneNorm == normLower ||
                        (userEmail.isNotEmpty() && userEmail == rawLower)
                    )
            ) {
                matched = user
            }
        }
        return matched
    }

    suspend fun fetchUserById(userId: String): AppUserEntity? {
        val root = rootRef
        if (root != null) {
            val snap = fetchSnapshot(root.child("users").child(userId), timeoutMs = 5000L).getOrNull()
            if (snap != null && snap.exists()) {
                val user = runCatching { snap.toUserEntity() }.getOrNull()
                if (user != null) {
                    runCatching { db.appUserDao().upsert(user) }
                    return user
                }
            }
        }
        val json = fetchNodeJsonRest("users/$userId").getOrNull() ?: return null
        val user = runCatching { json.toUserEntity(userId) }.getOrNull() ?: return null
        runCatching { db.appUserDao().upsert(user) }
        return user
    }

    private suspend fun fetchNodeJsonRest(nodePath: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedRoot = URLEncoder.encode(ROOT_FOLDER, "UTF-8").replace("+", "%20")
            val encodedPath = nodePath.split("/").joinToString("/") {
                URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }
            val url = "$DATABASE_URL/$encodedRoot/$encodedPath.json"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) {
                        error("Permission denied (HTTP ${resp.code})")
                    }
                    error("HTTP ${resp.code}")
                }
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isEmpty() || body == "null") null else JSONObject(body)
            }
        }
    }

    private suspend fun fetchSnapshot(ref: DatabaseReference, timeoutMs: Long = 10000L): Result<DataSnapshot> {
        val result: Result<DataSnapshot>? = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                ref.get()
                    .addOnSuccessListener { snap ->
                        if (cont.isActive) cont.resume(Result.success(snap))
                    }
                    .addOnFailureListener { e ->
                        if (cont.isActive) cont.resume(Result.failure(e))
                    }
            }
        }
        return result ?: Result.failure(IllegalStateException("Network timeout (${ref.key})"))
    }

    // ---- Shared JSON Mappers (REST fallback) ----

    private fun JSONObject.toSettingsEntity(local: ShopSettingsEntity?): ShopSettingsEntity =
        ShopSettingsEntity(
            shopId = optString("shopId", "default_shop").ifBlank { "default_shop" },
            shopName = optString("shopName", "গ্যাস ম্যানেজার বিডি"),
            shopNameEn = optString("shopNameEn", "Gas Manager BD"),
            address = optString("address", "মিরপুর ১০, ঢাকা-১২১৬, বাংলাদেশ"),
            phone = optString("phone", "01700-000000"),
            supportPhone = optString("supportPhone", "01700-000000"),
            serviceAreasCsv = optString("serviceAreasCsv", "Mirpur,Pallabi,Kazipara,Shewrapara,Uttara,Dhanmondi"),
            deliveryCharge = optDouble("deliveryCharge", 30.0),
            deliveryCharge2Km = optDouble("deliveryCharge2Km", optDouble("deliveryCharge", 30.0)),
            deliveryCharge3Km = optDouble("deliveryCharge3Km", 50.0),
            storeLat = optDouble("storeLat", 0.0),
            storeLng = optDouble("storeLng", 0.0),
            minOrderQty = optInt("minOrderQty", 1),
            openingHours = optString("openingHours", "8:00 AM - 10:00 PM"),
            defaultDepositAmount = optDouble("defaultDepositAmount", 1400.0),
            cancellationPolicy = optString("cancellationPolicy", ""),
            invoicePrefix = optString("invoicePrefix", "GMB"),
            printerWidthMm = optInt("printerWidthMm", 58),
            printerName = optString("printerName", ""),
            printerAddress = optString("printerAddress", ""),
            autoPrintInvoice = optBool("autoPrintInvoice", false),
            offerBannerText = optString("offerBannerText", ""),
            darkTheme = local?.darkTheme ?: optBoolean("darkTheme", false),
            languageCode = local?.languageCode ?: optString("languageCode", "bn"),
            updatedAt = optLong("updatedAt", System.currentTimeMillis()),
        )

    private fun JSONObject.toUserEntity(fallbackKey: String): AppUserEntity? {
        val id = optString("id", fallbackKey).trim().ifBlank { fallbackKey.trim() }
        val phone = optString("phone").trim()
        val hash = optString("passwordHash").trim()
        if (id.isBlank() || phone.isBlank() || hash.isBlank()) return null
        return AppUserEntity(
            id = id,
            name = optString("name"),
            phone = phone,
            email = optString("email"),
            passwordHash = hash,
            role = optString("role", UserRoles.CUSTOMER),
            permissionsCsv = optString("permissionsCsv", "CUSTOMER"),
            address = optString("address"),
            isActive = optBool("isActive", true),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toBrandEntity(fallbackKey: String): BrandEntity? {
        val id = optString("id", fallbackKey).trim().ifBlank { fallbackKey.trim() }
        val name = optString("name").trim()
        if (id.isBlank() || name.isBlank()) return null
        return BrandEntity(
            id = id,
            name = name,
            colorHex = optLong("colorHex", 0xFF0D9488),
            isActive = optBool("isActive", true),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toProductEntity(fallbackKey: String): ProductEntity? {
        val id = optString("id", fallbackKey).trim().ifBlank { fallbackKey.trim() }
        if (id.isBlank()) return null
        return ProductEntity(
            id = id,
            brandId = optString("brandId"),
            brandName = optString("brandName"),
            name = optString("name"),
            weightKg = optInt("weightKg", 12),
            purchasePrice = optDouble("purchasePrice", 0.0),
            sellingPrice = optDouble("sellingPrice", 0.0),
            newCylinderPrice = optDouble("newCylinderPrice", 0.0),
            filledStock = optInt("filledStock", 0),
            emptyStock = optInt("emptyStock", 0),
            damagedStock = optInt("damagedStock", 0),
            reservedStock = optInt("reservedStock", 0),
            customerHeldStock = optInt("customerHeldStock", 0),
            lowStockAlert = optInt("lowStockAlert", 5),
            imageUrl = optString("imageUrl"),
            localImageKey = optString("localImageKey", "teal"),
            isOnlineAvailable = optBool("isOnlineAvailable", true),
            isActive = optBool("isActive", true),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
            updatedAt = optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.optBool(key: String, default: Boolean): Boolean =
        when (val v = opt(key)) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            is String -> v.equals("true", ignoreCase = true) || v == "1"
            else -> default
        }

    // ---- Shared Snapshot Mappers ----

    private fun DataSnapshot.toSettingsEntity(local: ShopSettingsEntity?): ShopSettingsEntity =
        ShopSettingsEntity(
            shopId = str("shopId", "default_shop"),
            shopName = str("shopName", "গ্যাস ম্যানেজার বিডি"),
            shopNameEn = str("shopNameEn", "Gas Manager BD"),
            address = str("address", "মিরপুর ১০, ঢাকা-১২১৬, বাংলাদেশ"),
            phone = str("phone", "01700-000000"),
            supportPhone = str("supportPhone", "01700-000000"),
            serviceAreasCsv = str("serviceAreasCsv", "Mirpur,Pallabi,Kazipara,Shewrapara,Uttara,Dhanmondi"),
            deliveryCharge = dbl("deliveryCharge", 30.0),
            deliveryCharge2Km = dbl("deliveryCharge2Km", dbl("deliveryCharge", 30.0)),
            deliveryCharge3Km = dbl("deliveryCharge3Km", 50.0),
            storeLat = dbl("storeLat", 0.0),
            storeLng = dbl("storeLng", 0.0),
            minOrderQty = int("minOrderQty", 1),
            openingHours = str("openingHours", "8:00 AM - 10:00 PM"),
            defaultDepositAmount = dbl("defaultDepositAmount", 1400.0),
            cancellationPolicy = str("cancellationPolicy", ""),
            invoicePrefix = str("invoicePrefix", "GMB"),
            printerWidthMm = int("printerWidthMm", 58),
            printerName = str("printerName", ""),
            printerAddress = str("printerAddress", ""),
            autoPrintInvoice = bool("autoPrintInvoice", false),
            offerBannerText = str("offerBannerText", ""),
            darkTheme = local?.darkTheme ?: bool("darkTheme", false),
            languageCode = local?.languageCode ?: str("languageCode", "bn"),
            updatedAt = lng("updatedAt", System.currentTimeMillis()),
        )

    private fun DataSnapshot.toUserEntity(): AppUserEntity? {
        val id = str("id", key ?: "").trim()
        val phone = str("phone").trim()
        val hash = str("passwordHash").trim()
        if (id.isBlank() || phone.isBlank() || hash.isBlank()) return null
        return AppUserEntity(
            id = id,
            name = str("name"),
            phone = phone,
            email = str("email"),
            passwordHash = hash,
            role = str("role", UserRoles.CUSTOMER),
            permissionsCsv = str("permissionsCsv", "CUSTOMER"),
            address = str("address"),
            isActive = bool("isActive", true),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toBrandEntity(): BrandEntity? {
        val id = str("id", key ?: "").trim()
        val name = str("name").trim()
        if (id.isBlank() || name.isBlank()) return null
        return BrandEntity(
            id = id,
            name = name,
            colorHex = lng("colorHex", 0xFF0D9488),
            isActive = bool("isActive", true),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toProductEntity(): ProductEntity? {
        val id = str("id", key ?: "").trim()
        if (id.isBlank()) return null
        return ProductEntity(
            id = id,
            brandId = str("brandId"),
            brandName = str("brandName"),
            name = str("name"),
            weightKg = int("weightKg", 12),
            purchasePrice = dbl("purchasePrice"),
            sellingPrice = dbl("sellingPrice"),
            newCylinderPrice = dbl("newCylinderPrice"),
            filledStock = int("filledStock"),
            emptyStock = int("emptyStock"),
            damagedStock = int("damagedStock"),
            reservedStock = int("reservedStock"),
            customerHeldStock = int("customerHeldStock"),
            lowStockAlert = int("lowStockAlert", 5),
            imageUrl = str("imageUrl"),
            localImageKey = str("localImageKey", "teal"),
            isOnlineAvailable = bool("isOnlineAvailable", true),
            isActive = bool("isActive", true),
            createdAt = lng("createdAt", System.currentTimeMillis()),
            updatedAt = lng("updatedAt", System.currentTimeMillis()),
        )
    }

    // Safe Firebase snapshot primitive extractors (avoids Long/Double/Int cast crashes)
    private fun DataSnapshot.str(key: String, default: String = ""): String =
        child(key).value?.toString() ?: default

    private fun DataSnapshot.int(key: String, default: Int = 0): Int =
        when (val v = child(key).value) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.lng(key: String, default: Long = 0L): Long =
        when (val v = child(key).value) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.dbl(key: String, default: Double = 0.0): Double =
        when (val v = child(key).value) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull() ?: default
            else -> default
        }

    private fun DataSnapshot.bool(key: String, default: Boolean = false): Boolean =
        when (val v = child(key).value) {
            is Boolean -> v
            is Number -> v.toInt() != 0
            is String -> v.equals("true", ignoreCase = true) || v == "1"
            else -> default
        }
}
