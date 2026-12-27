package com.example.data

import android.util.Log
import com.example.core.NetworkMonitor
import com.example.core.normalizePhoneOrId
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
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
        private const val TOMBSTONE_TTL_MS = 15_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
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

    // Tracks recent local deletes/writes so stale SDK events or in-flight pulls do not resurrect deleted rows
    private val recentlyDeleted = ConcurrentHashMap<String, Long>()
    private val recentlyWritten = ConcurrentHashMap<String, Long>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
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

    private fun markDeleted(node: String, id: String) {
        val key = "$node/$id"
        recentlyDeleted[key] = System.currentTimeMillis()
        recentlyWritten.remove(key)
    }

    private fun markWritten(node: String, id: String) {
        val key = "$node/$id"
        recentlyWritten[key] = System.currentTimeMillis()
        recentlyDeleted.remove(key)
    }

    private fun isRecentlyDeleted(node: String, id: String): Boolean {
        val ts = recentlyDeleted["$node/$id"] ?: return false
        if (System.currentTimeMillis() - ts > TOMBSTONE_TTL_MS) {
            recentlyDeleted.remove("$node/$id")
            return false
        }
        return true
    }

    private fun isRecentlyWritten(node: String, id: String): Boolean {
        val ts = recentlyWritten["$node/$id"] ?: return false
        if (System.currentTimeMillis() - ts > TOMBSTONE_TTL_MS) {
            recentlyWritten.remove("$node/$id")
            return false
        }
        return true
    }

    fun startRealtimeListeners() {
        if (listenersStarted) return
        val database = firebaseDb ?: return
        val root = rootRef ?: return
        listenersStarted = true
        runCatching { root.keepSynced(true) }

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

        // 2. Users
        listenChildren(
            node = "users",
            ref = root.child("users"),
            onUpsert = { c ->
                c.toUserEntity()?.let { if (!isRecentlyDeleted("users", it.id)) db.appUserDao().upsert(it) }
            },
            onRemove = { id ->
                if (id != "user_owner_1") db.appUserDao().deleteById(id)
            },
        )

        // 3. Brands
        listenChildren(
            node = "brands",
            ref = root.child("brands"),
            onUpsert = { c ->
                c.toBrandEntity()?.let { if (!isRecentlyDeleted("brands", it.id)) db.brandDao().upsert(it) }
            },
            onRemove = { id -> db.brandDao().deleteById(id) },
        )

        // 4. Products
        listenChildren(
            node = "products",
            ref = root.child("products"),
            onUpsert = { c ->
                c.toProductEntity()?.let { if (!isRecentlyDeleted("products", it.id)) db.productDao().upsert(it) }
            },
            onRemove = { id -> db.productDao().deleteById(id) },
        )

        // 5. Stock Movements
        listenChildren(
            node = "stockMovements",
            ref = root.child("stockMovements"),
            onUpsert = { c ->
                c.toStockMovementEntity()?.let { if (!isRecentlyDeleted("stockMovements", it.id)) db.stockMovementDao().insert(it) }
            },
            onRemove = { id -> db.stockMovementDao().deleteById(id) },
        )

        // 6. Suppliers
        listenChildren(
            node = "suppliers",
            ref = root.child("suppliers"),
            onUpsert = { c ->
                c.toSupplierEntity()?.let { if (!isRecentlyDeleted("suppliers", it.id)) db.supplierDao().upsert(it) }
            },
            onRemove = { id -> db.supplierDao().deleteById(id) },
        )

        // 7. Purchases
        listenChildren(
            node = "purchases",
            ref = root.child("purchases"),
            onUpsert = { c ->
                c.toPurchaseEntity()?.let { if (!isRecentlyDeleted("purchases", it.id)) db.purchaseDao().insert(it) }
            },
            onRemove = { id -> db.purchaseDao().deleteById(id) },
        )

        // 8. Customers
        listenChildren(
            node = "customers",
            ref = root.child("customers"),
            onUpsert = { c ->
                c.toCustomerEntity()?.let { if (!isRecentlyDeleted("customers", it.id)) db.customerDao().upsert(it) }
            },
            onRemove = { id -> db.customerDao().deleteById(id) },
        )

        // 9. Customer Addresses
        listenChildren(
            node = "customerAddresses",
            ref = root.child("customerAddresses"),
            onUpsert = { c ->
                c.toAddressEntity()?.let { if (!isRecentlyDeleted("customerAddresses", it.id)) db.customerAddressDao().upsert(it) }
            },
            onRemove = { id -> db.customerAddressDao().deleteById(id) },
        )

        // 10. Sales
        listenChildren(
            node = "sales",
            ref = root.child("sales"),
            onUpsert = { c ->
                c.toSaleEntity()?.let { if (!isRecentlyDeleted("sales", it.id)) db.saleDao().insert(it) }
            },
            onRemove = { id -> db.saleDao().deleteById(id) },
        )

        // 11. Online Orders
        listenChildren(
            node = "onlineOrders",
            ref = root.child("onlineOrders"),
            onUpsert = { c ->
                val entity = c.toOrderEntity() ?: return@listenChildren
                if (isRecentlyDeleted("onlineOrders", entity.id)) return@listenChildren
                runCatching {
                    val existing = db.onlineOrderDao().getById(entity.id)
                    if (existing == null) db.onlineOrderDao().upsertOrder(entity)
                    else if (entity.updatedAt >= existing.updatedAt) db.onlineOrderDao().updateOrder(entity)
                }
            },
            onRemove = { id ->
                db.onlineOrderDao().deleteItemsByOrderId(id)
                db.onlineOrderDao().deleteById(id)
            },
        )

        // 12. Order Items
        listenChildren(
            node = "orderItems",
            ref = root.child("orderItems"),
            onUpsert = { c ->
                c.toOrderItemEntity()?.let {
                    if (!isRecentlyDeleted("orderItems", it.id) && !isRecentlyDeleted("onlineOrders", it.orderId)) {
                        db.onlineOrderDao().insertItems(listOf(it))
                    }
                }
            },
            onRemove = { id -> db.onlineOrderDao().deleteItemById(id) },
        )

        // 13. Cylinder Ledger, Deposits, Expenses, Dues, Cash, Notifications, Audit
        listenChildren(
            node = "customerCylinderLedger",
            ref = root.child("customerCylinderLedger"),
            onUpsert = { c -> c.toCylinderLedgerEntity()?.let { db.financeDao().insertCylinderLedger(it) } },
            onRemove = { id -> db.financeDao().deleteCylinderLedgerById(id) },
        )
        listenChildren(
            node = "deposits",
            ref = root.child("deposits"),
            onUpsert = { c -> c.toDepositEntity()?.let { db.financeDao().insertDeposit(it) } },
            onRemove = { id -> db.financeDao().deleteDepositById(id) },
        )
        listenChildren(
            node = "expenses",
            ref = root.child("expenses"),
            onUpsert = { c ->
                c.toExpenseEntity()?.let { if (!isRecentlyDeleted("expenses", it.id)) db.financeDao().insertExpense(it) }
            },
            onRemove = { id -> db.financeDao().deleteExpenseById(id) },
        )
        listenChildren(
            node = "dueCollections",
            ref = root.child("dueCollections"),
            onUpsert = { c ->
                c.toDueCollectionEntity()?.let { if (!isRecentlyDeleted("dueCollections", it.id)) db.financeDao().insertDueCollection(it) }
            },
            onRemove = { id -> db.financeDao().deleteDueCollectionById(id) },
        )
        listenChildren(
            node = "cashTransactions",
            ref = root.child("cashTransactions"),
            onUpsert = { c ->
                c.toCashTxEntity()?.let { if (!isRecentlyDeleted("cashTransactions", it.id)) db.financeDao().insertCashTransaction(it) }
            },
            onRemove = { id -> db.financeDao().deleteCashTransactionById(id) },
        )
        listenChildren(
            node = "notifications",
            ref = root.child("notifications"),
            onUpsert = { c -> c.toNotificationEntity()?.let { db.systemDao().insertNotification(it) } },
            onRemove = { id -> db.systemDao().deleteNotificationById(id) },
        )
        listenChildren(
            node = "auditLogs",
            ref = root.child("auditLogs"),
            onUpsert = { c -> c.toAuditLogEntity()?.let { db.systemDao().insertAuditLog(it) } },
            onRemove = { id -> db.systemDao().deleteAuditLogById(id) },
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
        node: String,
        ref: DatabaseReference,
        onUpsert: suspend (DataSnapshot) -> Unit,
        onRemove: (suspend (String) -> Unit)? = null,
    ) {
        ref.addChildEventListener(object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val id = snapshot.key ?: ""
                if (id.isNotBlank() && isRecentlyDeleted(node, id)) return
                scope.launch {
                    runCatching { onUpsert(snapshot) }
                        .onSuccess {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                        }
                        .onFailure { Log.w(TAG, "Child add merge error ($node/${snapshot.key}): ${it.message}") }
                }
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                val id = snapshot.key ?: ""
                if (id.isNotBlank() && isRecentlyDeleted(node, id)) return
                scope.launch {
                    runCatching { onUpsert(snapshot) }
                        .onSuccess {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                        }
                        .onFailure { Log.w(TAG, "Child change merge error ($node/${snapshot.key}): ${it.message}") }
                }
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {
                val id = snapshot.key ?: return
                if (onRemove != null) {
                    scope.launch {
                        runCatching { onRemove(id) }
                            .onSuccess { _lastSyncAt.value = System.currentTimeMillis() }
                            .onFailure { Log.w(TAG, "Child remove error ($node/$id): ${it.message}") }
                    }
                }
            }

            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) = Unit

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "RTDB child listener cancelled ($node): ${error.message}")
                _lastSyncError.value = "$node: ${error.message}"
                _status.value = RtdbStatus.ERROR
            }
        })
    }

    // ---- Push & Delete Helpers (SDK + immediate REST fallback under "Gas Manager BD/{node}/{id}") ----

    private fun push(node: String, id: String, data: Map<String, Any?>) {
        markWritten(node, id)
        scope.launch {
            pushAwait(node, id, data)
        }
    }

    private fun remove(node: String, id: String) {
        markDeleted(node, id)
        scope.launch {
            removeAwait(node, id)
        }
    }

    suspend fun pushAwait(node: String, id: String, data: Map<String, Any?>, timeoutMs: Long = 3000L): Result<Unit> {
        markWritten(node, id)
        val ref = rootRef?.child(node)?.child(id)
        if (ref != null) {
            val sdkOutcome: Result<Unit>? = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    ref.setValue(data)
                        .addOnSuccessListener {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                            _status.value = RtdbStatus.CONNECTED
                            if (cont.isActive) cont.resume(Result.success(Unit))
                        }
                        .addOnFailureListener { e ->
                            if (cont.isActive) cont.resume(Result.failure(e))
                        }
                }
            }
            if (sdkOutcome?.isSuccess == true) return Result.success(Unit)
            val errMsg = sdkOutcome?.exceptionOrNull()?.message.orEmpty()
            if (errMsg.contains("permission", ignoreCase = true)) {
                _lastSyncError.value = "Write failed ($node): $errMsg"
                _status.value = RtdbStatus.ERROR
                return Result.failure(IllegalStateException(errMsg))
            }
        }
        // Fallback to direct REST PUT if SDK is unavailable or WebSocket timed out
        val restRes = putNodeJsonRest("$node/$id", JSONObject(data))
        return restRes.onSuccess {
            _lastSyncAt.value = System.currentTimeMillis()
            _lastSyncError.value = null
            _status.value = RtdbStatus.CONNECTED
        }.onFailure { e ->
            Log.w(TAG, "Push failed ($node/$id): ${e.message}")
            _lastSyncError.value = "Write failed ($node): ${e.message}"
            if (e.message?.contains("permission", ignoreCase = true) == true ||
                e.message?.contains("401") == true || e.message?.contains("403") == true
            ) {
                _status.value = RtdbStatus.ERROR
            }
        }
    }

    suspend fun removeAwait(node: String, id: String, timeoutMs: Long = 3000L): Result<Unit> {
        markDeleted(node, id)
        val ref = rootRef?.child(node)?.child(id)
        if (ref != null) {
            val sdkOutcome: Result<Unit>? = withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    ref.removeValue()
                        .addOnSuccessListener {
                            _lastSyncAt.value = System.currentTimeMillis()
                            _lastSyncError.value = null
                            _status.value = RtdbStatus.CONNECTED
                            if (cont.isActive) cont.resume(Result.success(Unit))
                        }
                        .addOnFailureListener { e ->
                            if (cont.isActive) cont.resume(Result.failure(e))
                        }
                }
            }
            if (sdkOutcome?.isSuccess == true) {
                // Fire REST DELETE too as belt-and-suspenders when connected, ignore non-fatal errors
                deleteNodeRest("$node/$id")
                return Result.success(Unit)
            }
            val errMsg = sdkOutcome?.exceptionOrNull()?.message.orEmpty()
            if (errMsg.contains("permission", ignoreCase = true)) {
                _lastSyncError.value = "Delete failed ($node): $errMsg"
                _status.value = RtdbStatus.ERROR
                return Result.failure(IllegalStateException(errMsg))
            }
        }
        val restRes = deleteNodeRest("$node/$id")
        return restRes.onSuccess {
            _lastSyncAt.value = System.currentTimeMillis()
            _lastSyncError.value = null
            _status.value = RtdbStatus.CONNECTED
        }.onFailure { e ->
            Log.w(TAG, "Delete failed ($node/$id): ${e.message}")
            _lastSyncError.value = "Delete failed ($node): ${e.message}"
            if (e.message?.contains("permission", ignoreCase = true) == true ||
                e.message?.contains("401") == true || e.message?.contains("403") == true
            ) {
                _status.value = RtdbStatus.ERROR
            }
        }
    }

    fun pushSettings(s: ShopSettingsEntity) = push("settings", s.shopId, settingsToMap(s))
    suspend fun pushSettingsAwait(s: ShopSettingsEntity): Result<Unit> = pushAwait("settings", s.shopId, settingsToMap(s))

    private fun settingsToMap(s: ShopSettingsEntity): Map<String, Any?> = mapOf(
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

    fun pushUser(u: AppUserEntity) = push("users", u.id, userToMap(u))

    private fun userToMap(u: AppUserEntity): Map<String, Any?> = mapOf(
        "id" to u.id, "name" to u.name, "phone" to u.phone, "email" to u.email,
        "passwordHash" to u.passwordHash, "role" to u.role, "permissionsCsv" to u.permissionsCsv,
        "address" to u.address, "isActive" to u.isActive, "createdAt" to u.createdAt,
    )

    suspend fun pushUserAwait(u: AppUserEntity, timeoutMs: Long = 5000L): Result<Unit> =
        pushAwait("users", u.id, userToMap(u), timeoutMs)

    suspend fun deleteUserAwait(id: String): Result<Unit> = removeAwait("users", id)

    fun pushBrand(b: BrandEntity) = push("brands", b.id, brandToMap(b))
    suspend fun pushBrandAwait(b: BrandEntity): Result<Unit> = pushAwait("brands", b.id, brandToMap(b))
    fun deleteBrand(id: String) = remove("brands", id)
    suspend fun deleteBrandAwait(id: String): Result<Unit> = removeAwait("brands", id)

    private fun brandToMap(b: BrandEntity): Map<String, Any?> = mapOf(
        "id" to b.id, "name" to b.name, "colorHex" to b.colorHex,
        "isActive" to b.isActive, "createdAt" to b.createdAt,
    )

    fun pushProduct(p: ProductEntity) = push("products", p.id, productToMap(p))
    suspend fun pushProductAwait(p: ProductEntity): Result<Unit> = pushAwait("products", p.id, productToMap(p))
    fun deleteProduct(id: String) = remove("products", id)
    suspend fun deleteProductAwait(id: String): Result<Unit> = removeAwait("products", id)

    private fun productToMap(p: ProductEntity): Map<String, Any?> = mapOf(
        "id" to p.id, "brandId" to p.brandId, "brandName" to p.brandName, "name" to p.name,
        "weightKg" to p.weightKg, "purchasePrice" to p.purchasePrice,
        "sellingPrice" to p.sellingPrice, "newCylinderPrice" to p.newCylinderPrice,
        "filledStock" to p.filledStock, "emptyStock" to p.emptyStock, "damagedStock" to p.damagedStock,
        "reservedStock" to p.reservedStock, "customerHeldStock" to p.customerHeldStock,
        "lowStockAlert" to p.lowStockAlert, "imageUrl" to p.imageUrl, "localImageKey" to p.localImageKey,
        "isOnlineAvailable" to p.isOnlineAvailable, "isActive" to p.isActive,
        "createdAt" to p.createdAt, "updatedAt" to p.updatedAt,
    )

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

    fun pushSupplier(s: SupplierEntity) = push("suppliers", s.id, supplierToMap(s))
    suspend fun pushSupplierAwait(s: SupplierEntity): Result<Unit> = pushAwait("suppliers", s.id, supplierToMap(s))
    suspend fun deleteSupplierAwait(id: String): Result<Unit> = removeAwait("suppliers", id)

    private fun supplierToMap(s: SupplierEntity): Map<String, Any?> = mapOf(
        "id" to s.id, "name" to s.name, "company" to s.company, "phone" to s.phone,
        "address" to s.address, "openingBalance" to s.openingBalance, "totalPurchase" to s.totalPurchase,
        "totalPaid" to s.totalPaid, "currentDue" to s.currentDue, "createdAt" to s.createdAt,
    )

    fun pushPurchase(p: PurchaseEntity) = push("purchases", p.id, purchaseToMap(p))
    suspend fun pushPurchaseAwait(p: PurchaseEntity): Result<Unit> = pushAwait("purchases", p.id, purchaseToMap(p))
    suspend fun deletePurchaseAwait(id: String): Result<Unit> = removeAwait("purchases", id)

    private fun purchaseToMap(p: PurchaseEntity): Map<String, Any?> = mapOf(
        "id" to p.id, "invoiceNumber" to p.invoiceNumber, "supplierId" to p.supplierId,
        "supplierName" to p.supplierName, "productId" to p.productId, "brandName" to p.brandName,
        "weightKg" to p.weightKg, "filledQty" to p.filledQty, "emptyQty" to p.emptyQty,
        "purchaseRate" to p.purchaseRate, "transportCost" to p.transportCost,
        "otherCharges" to p.otherCharges, "totalAmount" to p.totalAmount, "paidAmount" to p.paidAmount,
        "dueAmount" to p.dueAmount, "purchaseDate" to p.purchaseDate, "createdBy" to p.createdBy,
        "createdAt" to p.createdAt,
    )

    fun pushCustomer(c: CustomerEntity) = push("customers", c.id, customerToMap(c))
    suspend fun pushCustomerAwait(c: CustomerEntity): Result<Unit> = pushAwait("customers", c.id, customerToMap(c))
    suspend fun deleteCustomerAwait(id: String): Result<Unit> = removeAwait("customers", id)

    private fun customerToMap(c: CustomerEntity): Map<String, Any?> = mapOf(
        "id" to c.id, "name" to c.name, "phone" to c.phone, "address" to c.address,
        "floor" to c.floor, "flatSide" to c.flatSide,
        "openingDue" to c.openingDue, "currentDue" to c.currentDue, "depositBalance" to c.depositBalance,
        "cylindersHeld" to c.cylindersHeld, "notes" to c.notes, "createdAt" to c.createdAt,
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

    fun pushSale(s: SaleEntity) = push("sales", s.id, saleToMap(s))
    suspend fun pushSaleAwait(s: SaleEntity): Result<Unit> = pushAwait("sales", s.id, saleToMap(s))
    suspend fun deleteSaleAwait(id: String): Result<Unit> = removeAwait("sales", id)

    private fun saleToMap(s: SaleEntity): Map<String, Any?> = mapOf(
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

    fun pushOrder(o: OnlineOrderEntity) = push("onlineOrders", o.id, orderToMap(o))
    suspend fun pushOrderAwait(o: OnlineOrderEntity): Result<Unit> = pushAwait("onlineOrders", o.id, orderToMap(o))
    suspend fun deleteOrderAwait(id: String): Result<Unit> = removeAwait("onlineOrders", id)

    private fun orderToMap(o: OnlineOrderEntity): Map<String, Any?> = mapOf(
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

    fun pushOrderItem(i: OrderItemEntity) = push(
        "orderItems", i.id,
        mapOf(
            "id" to i.id, "orderId" to i.orderId, "productId" to i.productId,
            "brandName" to i.brandName, "productName" to i.productName, "weightKg" to i.weightKg,
            "qty" to i.qty, "unitPrice" to i.unitPrice, "unitCost" to i.unitCost,
            "lineTotal" to i.lineTotal, "isNewCylinder" to i.isNewCylinder, "depositPerUnit" to i.depositPerUnit,
        )
    )

    fun deleteOrderItem(id: String) = remove("orderItems", id)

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

    fun pushExpense(e: ExpenseEntity) = push("expenses", e.id, expenseToMap(e))
    suspend fun pushExpenseAwait(e: ExpenseEntity): Result<Unit> = pushAwait("expenses", e.id, expenseToMap(e))
    suspend fun deleteExpenseAwait(id: String): Result<Unit> = removeAwait("expenses", id)

    private fun expenseToMap(e: ExpenseEntity): Map<String, Any?> = mapOf(
        "id" to e.id, "category" to e.category, "amount" to e.amount, "description" to e.description,
        "paymentMethod" to e.paymentMethod, "createdBy" to e.createdBy,
        "expenseDate" to e.expenseDate, "createdAt" to e.createdAt,
    )

    fun pushDueCollection(d: DueCollectionEntity) = push(
        "dueCollections", d.id,
        mapOf(
            "id" to d.id, "partyType" to d.partyType, "partyId" to d.partyId, "partyName" to d.partyName,
            "amount" to d.amount, "paymentMethod" to d.paymentMethod, "note" to d.note,
            "createdBy" to d.createdBy, "createdAt" to d.createdAt,
        )
    )

    fun deleteDueCollection(id: String) = remove("dueCollections", id)

    fun pushCashTx(c: CashTransactionEntity) = push(
        "cashTransactions", c.id,
        mapOf(
            "id" to c.id, "type" to c.type, "direction" to c.direction, "amount" to c.amount,
            "referenceId" to c.referenceId, "description" to c.description,
            "createdBy" to c.createdBy, "createdAt" to c.createdAt,
        )
    )

    fun deleteCashTx(id: String) = remove("cashTransactions", id)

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
     * and runs a read-only server pull across all nodes so every device stays immediately in sync.
     */
    fun refreshOnline() {
        runCatching { firebaseDb?.goOnline() }
        runCatching { rootRef?.keepSynced(true) }
        startRealtimeListeners()
        val now = System.currentTimeMillis()
        if (now - lastPullAttemptAt > 2500L) {
            scope.launch { pullAllNow(force = false) }
        }
    }

    /**
     * Pulls ALL nodes from Firebase RTDB into Room (with REST fallback) and reconciles deletions.
     * Never auto-seeds or overwrites local-only user_owner_1 or unsaved recent local writes.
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
                onRestJson: suspend (JSONObject?) -> Unit,
            ) {
                val sdkRes = if (root != null) {
                    fetchSnapshot(root.child(node), timeoutMs = 4500L)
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
                    runCatching { onRestJson(json) }
                }.onFailure { re ->
                    val rMsg = re.message.orEmpty()
                    if (rMsg.contains("permission", ignoreCase = true) || rMsg.contains("401") || rMsg.contains("403")) {
                        hasPermissionError = true
                    }
                    if (firstError == null) firstError = "$node: ${rMsg.ifBlank { sdkErr }}"
                }
            }

            suspend fun <T> syncCollection(
                node: String,
                fromSnap: (DataSnapshot) -> T?,
                fromJson: (JSONObject, String) -> T?,
                getId: (T) -> String,
                upsert: suspend (T) -> Unit,
                localIds: suspend () -> List<String>,
                deleteLocal: suspend (String) -> Unit,
                protectLocalId: ((String) -> Boolean)? = null,
            ) {
                syncNode(
                    node = node,
                    onSdkSnap = { snap ->
                        val remoteIds = HashSet<String>()
                        snap.children.forEach { c ->
                            runCatching {
                                fromSnap(c)?.let { item ->
                                    val id = getId(item)
                                    remoteIds.add(id)
                                    if (!isRecentlyDeleted(node, id)) upsert(item)
                                }
                            }
                        }
                        localIds().forEach { localId ->
                            if (localId !in remoteIds &&
                                !isRecentlyWritten(node, localId) &&
                                protectLocalId?.invoke(localId) != true
                            ) {
                                deleteLocal(localId)
                            }
                        }
                    },
                    onRestJson = { json ->
                        val remoteIds = HashSet<String>()
                        json?.keys()?.forEach { k ->
                            json.optJSONObject(k)?.let { obj ->
                                runCatching {
                                    fromJson(obj, k)?.let { item ->
                                        val id = getId(item)
                                        remoteIds.add(id)
                                        if (!isRecentlyDeleted(node, id)) upsert(item)
                                    }
                                }
                            }
                        }
                        localIds().forEach { localId ->
                            if (localId !in remoteIds &&
                                !isRecentlyWritten(node, localId) &&
                                protectLocalId?.invoke(localId) != true
                            ) {
                                deleteLocal(localId)
                            }
                        }
                    },
                )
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
                    json?.optJSONObject("default_shop")?.let { s ->
                        val local = db.shopSettingsDao().getSettings()
                        db.shopSettingsDao().upsert(s.toSettingsEntity(local))
                    }
                },
            )

            // Batch 1: Core Catalog, Users, Customers & Suppliers
            coroutineScope {
                val jobs = listOf(
                    async {
                        syncCollection(
                            node = "brands",
                            fromSnap = { it.toBrandEntity() },
                            fromJson = { obj, k -> obj.toBrandEntity(k) },
                            getId = { it.id },
                            upsert = { db.brandDao().upsert(it) },
                            localIds = { db.brandDao().getAll().map { it.id } },
                            deleteLocal = { db.brandDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "products",
                            fromSnap = { it.toProductEntity() },
                            fromJson = { obj, k -> obj.toProductEntity(k) },
                            getId = { it.id },
                            upsert = { db.productDao().upsert(it) },
                            localIds = { db.productDao().getAll().map { it.id } },
                            deleteLocal = { db.productDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "users",
                            fromSnap = { it.toUserEntity() },
                            fromJson = { obj, k -> obj.toUserEntity(k) },
                            getId = { it.id },
                            upsert = { db.appUserDao().upsert(it) },
                            localIds = { db.appUserDao().getAll().map { it.id } },
                            deleteLocal = { db.appUserDao().deleteById(it) },
                            protectLocalId = { it == "user_owner_1" },
                        )
                    },
                    async {
                        syncCollection(
                            node = "customers",
                            fromSnap = { it.toCustomerEntity() },
                            fromJson = { obj, k -> obj.toCustomerEntity(k) },
                            getId = { it.id },
                            upsert = { db.customerDao().upsert(it) },
                            localIds = { db.customerDao().getAll().map { it.id } },
                            deleteLocal = { db.customerDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "suppliers",
                            fromSnap = { it.toSupplierEntity() },
                            fromJson = { obj, k -> obj.toSupplierEntity(k) },
                            getId = { it.id },
                            upsert = { db.supplierDao().upsert(it) },
                            localIds = { db.supplierDao().getAll().map { it.id } },
                            deleteLocal = { db.supplierDao().deleteById(it) },
                        )
                    },
                )
                jobs.awaitAll()
            }

            // Batch 2: Transactions, Orders, Stock Movements & Ledgers
            coroutineScope {
                val jobs = listOf(
                    async {
                        syncCollection(
                            node = "customerAddresses",
                            fromSnap = { it.toAddressEntity() },
                            fromJson = { obj, k -> obj.toAddressEntity(k) },
                            getId = { it.id },
                            upsert = { db.customerAddressDao().upsert(it) },
                            localIds = { db.customerAddressDao().getAll().map { it.id } },
                            deleteLocal = { db.customerAddressDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "sales",
                            fromSnap = { it.toSaleEntity() },
                            fromJson = { obj, k -> obj.toSaleEntity(k) },
                            getId = { it.id },
                            upsert = { db.saleDao().insert(it) },
                            localIds = { db.saleDao().getAll().map { it.id } },
                            deleteLocal = { db.saleDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "purchases",
                            fromSnap = { it.toPurchaseEntity() },
                            fromJson = { obj, k -> obj.toPurchaseEntity(k) },
                            getId = { it.id },
                            upsert = { db.purchaseDao().insert(it) },
                            localIds = { db.purchaseDao().getAll().map { it.id } },
                            deleteLocal = { db.purchaseDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "onlineOrders",
                            fromSnap = { it.toOrderEntity() },
                            fromJson = { obj, k -> obj.toOrderEntity(k) },
                            getId = { it.id },
                            upsert = { entity ->
                                val existing = db.onlineOrderDao().getById(entity.id)
                                if (existing == null) db.onlineOrderDao().upsertOrder(entity)
                                else if (entity.updatedAt >= existing.updatedAt) db.onlineOrderDao().updateOrder(entity)
                            },
                            localIds = { db.onlineOrderDao().getAllOrders().map { it.id } },
                            deleteLocal = {
                                db.onlineOrderDao().deleteItemsByOrderId(it)
                                db.onlineOrderDao().deleteById(it)
                            },
                        )
                    },
                    async {
                        syncCollection(
                            node = "orderItems",
                            fromSnap = { it.toOrderItemEntity() },
                            fromJson = { obj, k -> obj.toOrderItemEntity(k) },
                            getId = { it.id },
                            upsert = { db.onlineOrderDao().insertItems(listOf(it)) },
                            localIds = { db.onlineOrderDao().getAllItems().map { it.id } },
                            deleteLocal = { db.onlineOrderDao().deleteItemById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "expenses",
                            fromSnap = { it.toExpenseEntity() },
                            fromJson = { obj, k -> obj.toExpenseEntity(k) },
                            getId = { it.id },
                            upsert = { db.financeDao().insertExpense(it) },
                            localIds = { db.financeDao().getAllExpenses().map { it.id } },
                            deleteLocal = { db.financeDao().deleteExpenseById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "dueCollections",
                            fromSnap = { it.toDueCollectionEntity() },
                            fromJson = { obj, k -> obj.toDueCollectionEntity(k) },
                            getId = { it.id },
                            upsert = { db.financeDao().insertDueCollection(it) },
                            localIds = { db.financeDao().getAllDueCollections().map { it.id } },
                            deleteLocal = { db.financeDao().deleteDueCollectionById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "deposits",
                            fromSnap = { it.toDepositEntity() },
                            fromJson = { obj, k -> obj.toDepositEntity(k) },
                            getId = { it.id },
                            upsert = { db.financeDao().insertDeposit(it) },
                            localIds = { db.financeDao().getAllDeposits().map { it.id } },
                            deleteLocal = { db.financeDao().deleteDepositById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "customerCylinderLedger",
                            fromSnap = { it.toCylinderLedgerEntity() },
                            fromJson = { obj, k -> obj.toCylinderLedgerEntity(k) },
                            getId = { it.id },
                            upsert = { db.financeDao().insertCylinderLedger(it) },
                            localIds = { db.financeDao().getAllCylinderLedger().map { it.id } },
                            deleteLocal = { db.financeDao().deleteCylinderLedgerById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "cashTransactions",
                            fromSnap = { it.toCashTxEntity() },
                            fromJson = { obj, k -> obj.toCashTxEntity(k) },
                            getId = { it.id },
                            upsert = { db.financeDao().insertCashTransaction(it) },
                            localIds = { db.financeDao().getAllCashTransactions().map { it.id } },
                            deleteLocal = { db.financeDao().deleteCashTransactionById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "stockMovements",
                            fromSnap = { it.toStockMovementEntity() },
                            fromJson = { obj, k -> obj.toStockMovementEntity(k) },
                            getId = { it.id },
                            upsert = { db.stockMovementDao().insert(it) },
                            localIds = { db.stockMovementDao().getAll().map { it.id } },
                            deleteLocal = { db.stockMovementDao().deleteById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "notifications",
                            fromSnap = { it.toNotificationEntity() },
                            fromJson = { obj, k -> obj.toNotificationEntity(k) },
                            getId = { it.id },
                            upsert = { db.systemDao().insertNotification(it) },
                            localIds = { db.systemDao().getAllNotifications().map { it.id } },
                            deleteLocal = { db.systemDao().deleteNotificationById(it) },
                        )
                    },
                    async {
                        syncCollection(
                            node = "auditLogs",
                            fromSnap = { it.toAuditLogEntity() },
                            fromJson = { obj, k -> obj.toAuditLogEntity(k) },
                            getId = { it.id },
                            upsert = { db.systemDao().insertAuditLog(it) },
                            localIds = { db.systemDao().getAllAuditLogs().map { it.id } },
                            deleteLocal = { db.systemDao().deleteAuditLogById(it) },
                        )
                    },
                )
                jobs.awaitAll()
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

    suspend fun fetchUserByIdentifier(rawIdentifier: String, normalizedIdentifier: String): AppUserEntity? {
        val rawLower = rawIdentifier.trim().lowercase()
        val normLower = normalizedIdentifier.trim().lowercase()
        val root = rootRef

        val users = mutableListOf<AppUserEntity>()
        val sdkRes = if (root != null) fetchSnapshot(root.child("users"), timeoutMs = 4500L)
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
            val snap = fetchSnapshot(root.child("users").child(userId), timeoutMs = 4000L).getOrNull()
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

    // ---- OkHttp REST helpers ----

    private fun buildNodeUrl(nodePath: String): String {
        val encodedRoot = URLEncoder.encode(ROOT_FOLDER, "UTF-8").replace("+", "%20")
        val encodedPath = nodePath.split("/").joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        return "$DATABASE_URL/$encodedRoot/$encodedPath.json"
    }

    private suspend fun fetchNodeJsonRest(nodePath: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(buildNodeUrl(nodePath)).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) error("Permission denied (HTTP ${resp.code})")
                    error("HTTP ${resp.code}")
                }
                val body = resp.body?.string()?.trim().orEmpty()
                if (body.isEmpty() || body == "null") null else JSONObject(body)
            }
        }
    }

    private suspend fun putNodeJsonRest(nodePath: String, payload: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = payload.toString().toRequestBody(JSON_MEDIA_TYPE)
            val req = Request.Builder().url(buildNodeUrl(nodePath)).put(body).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) error("Permission denied (HTTP ${resp.code})")
                    error("HTTP ${resp.code}")
                }
            }
        }
    }

    private suspend fun deleteNodeRest(nodePath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(buildNodeUrl(nodePath)).delete().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 401 || resp.code == 403) error("Permission denied (HTTP ${resp.code})")
                    error("HTTP ${resp.code}")
                }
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
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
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
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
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
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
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

    private fun JSONObject.toCustomerEntity(fallbackKey: String): CustomerEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return CustomerEntity(
            id = id,
            name = optString("name"),
            phone = optString("phone"),
            address = optString("address"),
            floor = optString("floor"),
            flatSide = optString("flatSide"),
            openingDue = optDouble("openingDue", 0.0),
            currentDue = optDouble("currentDue", 0.0),
            depositBalance = optDouble("depositBalance", 0.0),
            cylindersHeld = optInt("cylindersHeld", 0),
            notes = optString("notes"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toAddressEntity(fallbackKey: String): CustomerAddressEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return CustomerAddressEntity(
            id = id,
            customerId = optString("customerId"),
            recipientName = optString("recipientName"),
            phone = optString("phone"),
            district = optString("district"),
            area = optString("area"),
            fullAddress = optString("fullAddress"),
            floor = optString("floor"),
            flatSide = optString("flatSide"),
            instructions = optString("instructions"),
            isDefault = optBool("isDefault", false),
        )
    }

    private fun JSONObject.toSupplierEntity(fallbackKey: String): SupplierEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return SupplierEntity(
            id = id,
            name = optString("name"),
            company = optString("company"),
            phone = optString("phone"),
            address = optString("address"),
            openingBalance = optDouble("openingBalance", 0.0),
            totalPurchase = optDouble("totalPurchase", 0.0),
            totalPaid = optDouble("totalPaid", 0.0),
            currentDue = optDouble("currentDue", 0.0),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toPurchaseEntity(fallbackKey: String): PurchaseEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return PurchaseEntity(
            id = id,
            invoiceNumber = optString("invoiceNumber"),
            supplierId = optString("supplierId"),
            supplierName = optString("supplierName"),
            productId = optString("productId"),
            brandName = optString("brandName"),
            weightKg = optInt("weightKg", 12),
            filledQty = optInt("filledQty", 0),
            emptyQty = optInt("emptyQty", 0),
            purchaseRate = optDouble("purchaseRate", 0.0),
            transportCost = optDouble("transportCost", 0.0),
            otherCharges = optDouble("otherCharges", 0.0),
            totalAmount = optDouble("totalAmount", 0.0),
            paidAmount = optDouble("paidAmount", 0.0),
            dueAmount = optDouble("dueAmount", 0.0),
            purchaseDate = optLong("purchaseDate", System.currentTimeMillis()),
            createdBy = optString("createdBy"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toSaleEntity(fallbackKey: String): SaleEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return SaleEntity(
            id = id,
            invoiceNumber = optString("invoiceNumber"),
            saleType = optString("saleType"),
            paymentMode = optString("paymentMode"),
            customerId = optString("customerId").ifBlank { null },
            customerName = optString("customerName"),
            customerPhone = optString("customerPhone"),
            customerFloor = optString("customerFloor"),
            customerFlat = optString("customerFlat"),
            productId = optString("productId"),
            productName = optString("productName"),
            brandName = optString("brandName"),
            weightKg = optInt("weightKg", 12),
            qty = optInt("qty", 1),
            unitPrice = optDouble("unitPrice", 0.0),
            unitCost = optDouble("unitCost", 0.0),
            emptyReceived = optInt("emptyReceived", 0),
            depositAmount = optDouble("depositAmount", 0.0),
            discount = optDouble("discount", 0.0),
            deliveryCharge = optDouble("deliveryCharge", 0.0),
            totalAmount = optDouble("totalAmount", 0.0),
            paidAmount = optDouble("paidAmount", 0.0),
            dueAmount = optDouble("dueAmount", 0.0),
            createdBy = optString("createdBy"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toOrderEntity(fallbackKey: String): OnlineOrderEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        val reqId = optString("clientRequestId", id).ifBlank { id }
        return OnlineOrderEntity(
            id = id,
            orderNumber = optString("orderNumber"),
            clientRequestId = reqId,
            customerId = optString("customerId"),
            customerName = optString("customerName"),
            phone = optString("phone"),
            district = optString("district"),
            area = optString("area"),
            deliveryAddress = optString("deliveryAddress"),
            customerFloor = optString("customerFloor"),
            customerFlat = optString("customerFlat"),
            deliveryInstructions = optString("deliveryInstructions"),
            expectedEmptyReturn = optInt("expectedEmptyReturn", 0),
            actualEmptyReceived = optInt("actualEmptyReceived", 0),
            missingEmptyQuantity = optInt("missingEmptyQuantity", 0),
            emptyReturnBreakdown = optString("emptyReturnBreakdown"),
            isNewCylinderOrder = optBool("isNewCylinderOrder", false),
            depositAmount = optDouble("depositAmount", 0.0),
            deliveryOption = optString("deliveryOption", DeliveryOptions.HOME_2KM),
            distanceKm = optDouble("distanceKm", -1.0),
            deliveryCharge = optDouble("deliveryCharge", 0.0),
            discount = optDouble("discount", 0.0),
            subtotal = optDouble("subtotal", 0.0),
            totalAmount = optDouble("totalAmount", 0.0),
            codAmount = optDouble("codAmount", 0.0),
            codCollected = optDouble("codCollected", 0.0),
            codVerified = optBool("codVerified", false),
            paymentMethod = optString("paymentMethod", "CASH_ON_DELIVERY"),
            paymentStatus = optString("paymentStatus", PaymentStatuses.UNPAID),
            orderStatus = optString("orderStatus", OrderStatuses.PENDING),
            deliveryResult = optString("deliveryResult"),
            deliveryPersonId = optString("deliveryPersonId"),
            deliveryPersonName = optString("deliveryPersonName"),
            deliveryNotes = optString("deliveryNotes"),
            cancelRequested = optBool("cancelRequested", false),
            cancelReason = optString("cancelReason"),
            exceptionReviewed = optBool("exceptionReviewed", false),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
            updatedAt = optLong("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toOrderItemEntity(fallbackKey: String): OrderItemEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return OrderItemEntity(
            id = id,
            orderId = optString("orderId"),
            productId = optString("productId"),
            brandName = optString("brandName"),
            productName = optString("productName"),
            weightKg = optInt("weightKg", 12),
            qty = optInt("qty", 1),
            unitPrice = optDouble("unitPrice", 0.0),
            unitCost = optDouble("unitCost", 0.0),
            lineTotal = optDouble("lineTotal", 0.0),
            isNewCylinder = optBool("isNewCylinder", false),
            depositPerUnit = optDouble("depositPerUnit", 0.0),
        )
    }

    private fun JSONObject.toStockMovementEntity(fallbackKey: String): StockMovementEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return StockMovementEntity(
            id = id,
            productId = optString("productId"),
            productName = optString("productName"),
            brandName = optString("brandName"),
            weightKg = optInt("weightKg", 12),
            movementType = optString("movementType"),
            bucket = optString("bucket"),
            delta = optInt("delta", 0),
            balanceAfter = optInt("balanceAfter", 0),
            sourceType = optString("sourceType"),
            sourceId = optString("sourceId"),
            note = optString("note"),
            createdBy = optString("createdBy"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toExpenseEntity(fallbackKey: String): ExpenseEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return ExpenseEntity(
            id = id,
            category = optString("category"),
            amount = optDouble("amount", 0.0),
            description = optString("description"),
            paymentMethod = optString("paymentMethod", "CASH"),
            createdBy = optString("createdBy"),
            expenseDate = optLong("expenseDate", System.currentTimeMillis()),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toDueCollectionEntity(fallbackKey: String): DueCollectionEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return DueCollectionEntity(
            id = id,
            partyType = optString("partyType"),
            partyId = optString("partyId"),
            partyName = optString("partyName"),
            amount = optDouble("amount", 0.0),
            paymentMethod = optString("paymentMethod", "CASH"),
            note = optString("note"),
            createdBy = optString("createdBy"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toDepositEntity(fallbackKey: String): DepositEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return DepositEntity(
            id = id,
            customerId = optString("customerId"),
            customerName = optString("customerName"),
            referenceId = optString("referenceId"),
            type = optString("type"),
            amount = optDouble("amount", 0.0),
            cylinderQty = optInt("cylinderQty", 0),
            note = optString("note"),
            createdBy = optString("createdBy"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toCylinderLedgerEntity(fallbackKey: String): CylinderLedgerEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return CylinderLedgerEntity(
            id = id,
            customerId = optString("customerId"),
            customerName = optString("customerName"),
            referenceId = optString("referenceId"),
            movementType = optString("movementType"),
            qtyChange = optInt("qtyChange", 0),
            balanceAfter = optInt("balanceAfter", 0),
            note = optString("note"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toCashTxEntity(fallbackKey: String): CashTransactionEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return CashTransactionEntity(
            id = id,
            type = optString("type"),
            direction = optString("direction"),
            amount = optDouble("amount", 0.0),
            referenceId = optString("referenceId"),
            description = optString("description"),
            createdBy = optString("createdBy"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toNotificationEntity(fallbackKey: String): AppNotificationEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return AppNotificationEntity(
            id = id,
            targetRole = optString("targetRole"),
            targetUserId = optString("targetUserId"),
            title = optString("title"),
            message = optString("message"),
            type = optString("type"),
            relatedId = optString("relatedId"),
            isRead = optBool("isRead", false),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun JSONObject.toAuditLogEntity(fallbackKey: String): AuditLogEntity? {
        val id = fallbackKey.trim().ifBlank { optString("id").trim() }
        if (id.isBlank()) return null
        return AuditLogEntity(
            id = id,
            actorId = optString("actorId"),
            actorName = optString("actorName"),
            actorRole = optString("actorRole"),
            action = optString("action"),
            targetType = optString("targetType"),
            targetId = optString("targetId"),
            details = optString("details"),
            createdAt = optLong("createdAt", System.currentTimeMillis()),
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
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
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
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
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
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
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

    private fun DataSnapshot.toCustomerEntity(): CustomerEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return CustomerEntity(
            id = id,
            name = str("name"),
            phone = str("phone"),
            address = str("address"),
            floor = str("floor"),
            flatSide = str("flatSide"),
            openingDue = dbl("openingDue"),
            currentDue = dbl("currentDue"),
            depositBalance = dbl("depositBalance"),
            cylindersHeld = int("cylindersHeld"),
            notes = str("notes"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toAddressEntity(): CustomerAddressEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return CustomerAddressEntity(
            id = id,
            customerId = str("customerId"),
            recipientName = str("recipientName"),
            phone = str("phone"),
            district = str("district"),
            area = str("area"),
            fullAddress = str("fullAddress"),
            floor = str("floor"),
            flatSide = str("flatSide"),
            instructions = str("instructions"),
            isDefault = bool("isDefault", false),
        )
    }

    private fun DataSnapshot.toSupplierEntity(): SupplierEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return SupplierEntity(
            id = id,
            name = str("name"),
            company = str("company"),
            phone = str("phone"),
            address = str("address"),
            openingBalance = dbl("openingBalance"),
            totalPurchase = dbl("totalPurchase"),
            totalPaid = dbl("totalPaid"),
            currentDue = dbl("currentDue"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toPurchaseEntity(): PurchaseEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return PurchaseEntity(
            id = id,
            invoiceNumber = str("invoiceNumber"),
            supplierId = str("supplierId"),
            supplierName = str("supplierName"),
            productId = str("productId"),
            brandName = str("brandName"),
            weightKg = int("weightKg", 12),
            filledQty = int("filledQty"),
            emptyQty = int("emptyQty"),
            purchaseRate = dbl("purchaseRate"),
            transportCost = dbl("transportCost"),
            otherCharges = dbl("otherCharges"),
            totalAmount = dbl("totalAmount"),
            paidAmount = dbl("paidAmount"),
            dueAmount = dbl("dueAmount"),
            purchaseDate = lng("purchaseDate", System.currentTimeMillis()),
            createdBy = str("createdBy"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toSaleEntity(): SaleEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return SaleEntity(
            id = id,
            invoiceNumber = str("invoiceNumber"),
            saleType = str("saleType"),
            paymentMode = str("paymentMode"),
            customerId = str("customerId").ifBlank { null },
            customerName = str("customerName"),
            customerPhone = str("customerPhone"),
            customerFloor = str("customerFloor"),
            customerFlat = str("customerFlat"),
            productId = str("productId"),
            productName = str("productName"),
            brandName = str("brandName"),
            weightKg = int("weightKg", 12),
            qty = int("qty", 1),
            unitPrice = dbl("unitPrice"),
            unitCost = dbl("unitCost"),
            emptyReceived = int("emptyReceived"),
            depositAmount = dbl("depositAmount"),
            discount = dbl("discount"),
            deliveryCharge = dbl("deliveryCharge"),
            totalAmount = dbl("totalAmount"),
            paidAmount = dbl("paidAmount"),
            dueAmount = dbl("dueAmount"),
            createdBy = str("createdBy"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toOrderEntity(): OnlineOrderEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        val reqId = str("clientRequestId", id).ifBlank { id }
        return OnlineOrderEntity(
            id = id,
            orderNumber = str("orderNumber"),
            clientRequestId = reqId,
            customerId = str("customerId"),
            customerName = str("customerName"),
            phone = str("phone"),
            district = str("district"),
            area = str("area"),
            deliveryAddress = str("deliveryAddress"),
            customerFloor = str("customerFloor"),
            customerFlat = str("customerFlat"),
            deliveryInstructions = str("deliveryInstructions"),
            expectedEmptyReturn = int("expectedEmptyReturn"),
            actualEmptyReceived = int("actualEmptyReceived"),
            missingEmptyQuantity = int("missingEmptyQuantity"),
            emptyReturnBreakdown = str("emptyReturnBreakdown"),
            isNewCylinderOrder = bool("isNewCylinderOrder", false),
            depositAmount = dbl("depositAmount"),
            deliveryOption = str("deliveryOption", DeliveryOptions.HOME_2KM),
            distanceKm = dbl("distanceKm", -1.0),
            deliveryCharge = dbl("deliveryCharge"),
            discount = dbl("discount"),
            subtotal = dbl("subtotal"),
            totalAmount = dbl("totalAmount"),
            codAmount = dbl("codAmount"),
            codCollected = dbl("codCollected"),
            codVerified = bool("codVerified", false),
            paymentMethod = str("paymentMethod", "CASH_ON_DELIVERY"),
            paymentStatus = str("paymentStatus", PaymentStatuses.UNPAID),
            orderStatus = str("orderStatus", OrderStatuses.PENDING),
            deliveryResult = str("deliveryResult"),
            deliveryPersonId = str("deliveryPersonId"),
            deliveryPersonName = str("deliveryPersonName"),
            deliveryNotes = str("deliveryNotes"),
            cancelRequested = bool("cancelRequested", false),
            cancelReason = str("cancelReason"),
            exceptionReviewed = bool("exceptionReviewed", false),
            createdAt = lng("createdAt", System.currentTimeMillis()),
            updatedAt = lng("updatedAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toOrderItemEntity(): OrderItemEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return OrderItemEntity(
            id = id,
            orderId = str("orderId"),
            productId = str("productId"),
            brandName = str("brandName"),
            productName = str("productName"),
            weightKg = int("weightKg", 12),
            qty = int("qty", 1),
            unitPrice = dbl("unitPrice"),
            unitCost = dbl("unitCost"),
            lineTotal = dbl("lineTotal"),
            isNewCylinder = bool("isNewCylinder", false),
            depositPerUnit = dbl("depositPerUnit"),
        )
    }

    private fun DataSnapshot.toStockMovementEntity(): StockMovementEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return StockMovementEntity(
            id = id,
            productId = str("productId"),
            productName = str("productName"),
            brandName = str("brandName"),
            weightKg = int("weightKg", 12),
            movementType = str("movementType"),
            bucket = str("bucket"),
            delta = int("delta"),
            balanceAfter = int("balanceAfter"),
            sourceType = str("sourceType"),
            sourceId = str("sourceId"),
            note = str("note"),
            createdBy = str("createdBy"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toExpenseEntity(): ExpenseEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return ExpenseEntity(
            id = id, category = str("category"), amount = dbl("amount"),
            description = str("description"), paymentMethod = str("paymentMethod", "CASH"),
            createdBy = str("createdBy"), expenseDate = lng("expenseDate", System.currentTimeMillis()),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toDueCollectionEntity(): DueCollectionEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return DueCollectionEntity(
            id = id, partyType = str("partyType"), partyId = str("partyId"), partyName = str("partyName"),
            amount = dbl("amount"), paymentMethod = str("paymentMethod", "CASH"),
            note = str("note"), createdBy = str("createdBy"), createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toDepositEntity(): DepositEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return DepositEntity(
            id = id, customerId = str("customerId"), customerName = str("customerName"),
            referenceId = str("referenceId"), type = str("type"), amount = dbl("amount"),
            cylinderQty = int("cylinderQty"), note = str("note"), createdBy = str("createdBy"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toCylinderLedgerEntity(): CylinderLedgerEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return CylinderLedgerEntity(
            id = id, customerId = str("customerId"), customerName = str("customerName"),
            referenceId = str("referenceId"), movementType = str("movementType"),
            qtyChange = int("qtyChange"), balanceAfter = int("balanceAfter"),
            note = str("note"), createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toCashTxEntity(): CashTransactionEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return CashTransactionEntity(
            id = id, type = str("type"), direction = str("direction"), amount = dbl("amount"),
            referenceId = str("referenceId"), description = str("description"),
            createdBy = str("createdBy"), createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toNotificationEntity(): AppNotificationEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return AppNotificationEntity(
            id = id, targetRole = str("targetRole"), targetUserId = str("targetUserId"),
            title = str("title"), message = str("message"), type = str("type"),
            relatedId = str("relatedId"), isRead = bool("isRead", false),
            createdAt = lng("createdAt", System.currentTimeMillis()),
        )
    }

    private fun DataSnapshot.toAuditLogEntity(): AuditLogEntity? {
        val id = (key ?: "").trim().ifBlank { str("id").trim() }
        if (id.isBlank()) return null
        return AuditLogEntity(
            id = id, actorId = str("actorId"), actorName = str("actorName"),
            actorRole = str("actorRole"), action = str("action"), targetType = str("targetType"),
            targetId = str("targetId"), details = str("details"),
            createdAt = lng("createdAt", System.currentTimeMillis()),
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
