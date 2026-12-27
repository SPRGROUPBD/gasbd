package com.example.data

import android.util.Log
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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

    private val firebaseDb: FirebaseDatabase? = runCatching {
        FirebaseDatabase.getInstance(DATABASE_URL).also { instance ->
            runCatching { instance.setPersistenceEnabled(true) }
        }
    }.onFailure {
        Log.e(TAG, "Failed to initialize Firebase RTDB", it)
        _status.value = RtdbStatus.ERROR
        _lastSyncError.value = it.message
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
                if (_status.value != RtdbStatus.ERROR) {
                    _status.value = if (connected) RtdbStatus.CONNECTED else RtdbStatus.OFFLINE
                }
            }

            override fun onCancelled(error: DatabaseError) {
                _status.value = RtdbStatus.ERROR
                _lastSyncError.value = error.message
            }
        })

        // 1. Settings
        listenNode(root.child("settings")) { snap ->
            snap.child("default_shop").takeIf { it.exists() }?.let { s ->
                db.shopSettingsDao().upsert(
                    ShopSettingsEntity(
                        shopId = s.str("shopId", "default_shop"),
                        shopName = s.str("shopName", "গ্যাস ম্যানেজার বিডি"),
                        shopNameEn = s.str("shopNameEn", "Gas Manager BD"),
                        address = s.str("address", "মিরপুর ১০, ঢাকা-১২১৬, বাংলাদেশ"),
                        phone = s.str("phone", "01700-000000"),
                        supportPhone = s.str("supportPhone", "01700-000000"),
                        serviceAreasCsv = s.str("serviceAreasCsv", "Mirpur,Pallabi,Kazipara,Shewrapara,Uttara,Dhanmondi"),
                        deliveryCharge = s.dbl("deliveryCharge", 30.0),
                        deliveryCharge2Km = s.dbl("deliveryCharge2Km", s.dbl("deliveryCharge", 30.0)),
                        deliveryCharge3Km = s.dbl("deliveryCharge3Km", 50.0),
                        minOrderQty = s.int("minOrderQty", 1),
                        openingHours = s.str("openingHours", "8:00 AM - 10:00 PM"),
                        defaultDepositAmount = s.dbl("defaultDepositAmount", 1400.0),
                        cancellationPolicy = s.str("cancellationPolicy", ""),
                        invoicePrefix = s.str("invoicePrefix", "GMB"),
                        printerWidthMm = s.int("printerWidthMm", 58),
                        printerName = s.str("printerName", ""),
                        printerAddress = s.str("printerAddress", ""),
                        offerBannerText = s.str("offerBannerText", ""),
                        darkTheme = s.bool("darkTheme", false),
                        languageCode = s.str("languageCode", "bn"),
                        updatedAt = s.lng("updatedAt", System.currentTimeMillis()),
                    )
                )
            }
        }

        // 2. Users (admin, staff, customers) — reconcile remote deletions, never deleting root admin
        listenNode(root.child("users")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                val phone = c.str("phone")
                val hash = c.str("passwordHash")
                if (id.isNotBlank() && phone.isNotBlank() && hash.isNotBlank()) {
                    remoteIds.add(id)
                    db.appUserDao().upsert(
                        AppUserEntity(
                            id = id,
                            name = c.str("name"),
                            phone = phone,
                            email = c.str("email"),
                            passwordHash = hash,
                            role = c.str("role", UserRoles.CUSTOMER),
                            permissionsCsv = c.str("permissionsCsv", "CUSTOMER"),
                            address = c.str("address"),
                            isActive = c.bool("isActive", true),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
            if (snap.exists()) {
                db.appUserDao().getAll().forEach { local ->
                    if (local.id != "user_owner_1" && local.id !in remoteIds) {
                        db.appUserDao().deleteById(local.id)
                    }
                }
            }
        }

        // 3. Brands — reconcile remote deletions
        listenNode(root.child("brands")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                val name = c.str("name")
                if (id.isNotBlank() && name.isNotBlank()) {
                    remoteIds.add(id)
                    db.brandDao().upsert(
                        BrandEntity(
                            id = id,
                            name = name,
                            colorHex = c.lng("colorHex", 0xFF0D9488),
                            isActive = c.bool("isActive", true),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
            db.brandDao().getAll().forEach { local ->
                if (local.id !in remoteIds) db.brandDao().deleteById(local.id)
            }
        }

        // 4. Products — reconcile remote deletions
        listenNode(root.child("products")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    remoteIds.add(id)
                    db.productDao().upsert(
                        ProductEntity(
                            id = id,
                            brandId = c.str("brandId"),
                            brandName = c.str("brandName"),
                            name = c.str("name"),
                            weightKg = c.int("weightKg", 12),
                            purchasePrice = c.dbl("purchasePrice"),
                            sellingPrice = c.dbl("sellingPrice"),
                            filledStock = c.int("filledStock"),
                            emptyStock = c.int("emptyStock"),
                            damagedStock = c.int("damagedStock"),
                            reservedStock = c.int("reservedStock"),
                            customerHeldStock = c.int("customerHeldStock"),
                            lowStockAlert = c.int("lowStockAlert", 5),
                            imageUrl = c.str("imageUrl"),
                            localImageKey = c.str("localImageKey", "teal"),
                            isOnlineAvailable = c.bool("isOnlineAvailable", true),
                            isActive = c.bool("isActive", true),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                            updatedAt = c.lng("updatedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
            db.productDao().getAll().forEach { local ->
                if (local.id !in remoteIds) db.productDao().deleteById(local.id)
            }
        }

        // 5. Stock Movements
        listenNode(root.child("stockMovements")) { snap ->
            snap.children.forEach { c ->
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
            }
        }

        // 6. Suppliers — reconcile remote deletions
        listenNode(root.child("suppliers")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    remoteIds.add(id)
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
            }
            db.supplierDao().getAll().forEach { local ->
                if (local.id !in remoteIds) db.supplierDao().deleteById(local.id)
            }
        }

        // 7. Purchases
        listenNode(root.child("purchases")) { snap ->
            snap.children.forEach { c ->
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
            }
        }

        // 8. Customers — reconcile remote deletions
        listenNode(root.child("customers")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    remoteIds.add(id)
                    db.customerDao().upsert(
                        CustomerEntity(
                            id = id,
                            name = c.str("name"),
                            phone = c.str("phone"),
                            address = c.str("address"),
                            openingDue = c.dbl("openingDue"),
                            currentDue = c.dbl("currentDue"),
                            depositBalance = c.dbl("depositBalance"),
                            cylindersHeld = c.int("cylindersHeld"),
                            notes = c.str("notes"),
                            createdAt = c.lng("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
            db.customerDao().getAll().forEach { local ->
                if (local.id !in remoteIds) db.customerDao().deleteById(local.id)
            }
        }

        // 9. Customer Addresses — reconcile remote deletions
        listenNode(root.child("customerAddresses")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) {
                    remoteIds.add(id)
                    db.customerAddressDao().upsert(
                        CustomerAddressEntity(
                            id = id,
                            customerId = c.str("customerId"),
                            recipientName = c.str("recipientName"),
                            phone = c.str("phone"),
                            district = c.str("district"),
                            area = c.str("area"),
                            fullAddress = c.str("fullAddress"),
                            instructions = c.str("instructions"),
                            isDefault = c.bool("isDefault", false),
                        )
                    )
                }
            }
            db.customerAddressDao().getAll().forEach { local ->
                if (local.id !in remoteIds) db.customerAddressDao().deleteById(local.id)
            }
        }

        // 10. Sales
        listenNode(root.child("sales")) { snap ->
            snap.children.forEach { c ->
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
            }
        }

        // 11. Online Orders (upsert to avoid ABORT conflicts + reconcile remote deletions)
        listenNode(root.child("onlineOrders")) { snap ->
            val remoteIds = mutableSetOf<String>()
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                val reqId = c.str("clientRequestId", id)
                if (id.isNotBlank()) {
                    remoteIds.add(id)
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
                        deliveryInstructions = c.str("deliveryInstructions"),
                        expectedEmptyReturn = c.int("expectedEmptyReturn"),
                        actualEmptyReceived = c.int("actualEmptyReceived"),
                        missingEmptyQuantity = c.int("missingEmptyQuantity"),
                        emptyReturnBreakdown = c.str("emptyReturnBreakdown"),
                        isNewCylinderOrder = c.bool("isNewCylinderOrder", false),
                        depositAmount = c.dbl("depositAmount"),
                        deliveryOption = c.str("deliveryOption", DeliveryOptions.HOME_2KM),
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
            }
            db.onlineOrderDao().getAllOrders().forEach { local ->
                if (local.id !in remoteIds) {
                    db.onlineOrderDao().deleteItemsByOrderId(local.id)
                    db.onlineOrderDao().deleteById(local.id)
                }
            }
        }

        // 12. Order Items — reconcile remote deletions
        listenNode(root.child("orderItems")) { snap ->
            val remoteIds = mutableSetOf<String>()
            val items = snap.children.mapNotNull { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isBlank()) null else {
                    remoteIds.add(id)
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
                }
            }
            if (items.isNotEmpty()) db.onlineOrderDao().insertItems(items)
            db.onlineOrderDao().getAllItems().forEach { local ->
                if (local.id !in remoteIds) db.onlineOrderDao().deleteItemById(local.id)
            }
        }

        // 13. Cylinder Ledger, Deposits, Expenses, Dues, Cash, Notifications, Audit
        listenNode(root.child("customerCylinderLedger")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertCylinderLedger(
                    CylinderLedgerEntity(id, c.str("customerId"), c.str("customerName"), c.str("referenceId"), c.str("movementType"), c.int("qtyChange"), c.int("balanceAfter"), c.str("note"), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
        listenNode(root.child("deposits")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertDeposit(
                    DepositEntity(id, c.str("customerId"), c.str("customerName"), c.str("referenceId"), c.str("type"), c.dbl("amount"), c.int("cylinderQty"), c.str("note"), c.str("createdBy"), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
        listenNode(root.child("expenses")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertExpense(
                    ExpenseEntity(id, c.str("category"), c.dbl("amount"), c.str("description"), c.str("paymentMethod", "CASH"), c.str("createdBy"), c.lng("expenseDate", System.currentTimeMillis()), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
        listenNode(root.child("dueCollections")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertDueCollection(
                    DueCollectionEntity(id, c.str("partyType"), c.str("partyId"), c.str("partyName"), c.dbl("amount"), c.str("paymentMethod", "CASH"), c.str("note"), c.str("createdBy"), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
        listenNode(root.child("cashTransactions")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.financeDao().insertCashTransaction(
                    CashTransactionEntity(id, c.str("type"), c.str("direction"), c.dbl("amount"), c.str("referenceId"), c.str("description"), c.str("createdBy"), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
        listenNode(root.child("notifications")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.systemDao().insertNotification(
                    AppNotificationEntity(id, c.str("targetRole"), c.str("targetUserId"), c.str("title"), c.str("message"), c.str("type"), c.str("relatedId"), c.bool("isRead", false), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
        listenNode(root.child("auditLogs")) { snap ->
            snap.children.forEach { c ->
                val id = c.str("id", c.key ?: "")
                if (id.isNotBlank()) db.systemDao().insertAuditLog(
                    AuditLogEntity(id, c.str("actorId"), c.str("actorName"), c.str("actorRole"), c.str("action"), c.str("targetType"), c.str("targetId"), c.str("details"), c.lng("createdAt", System.currentTimeMillis()))
                )
            }
        }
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
                _lastSyncError.value = error.message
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
                _lastSyncError.value = e.message
            }
    }

    private fun remove(node: String, id: String) {
        rootRef?.child(node)?.child(id)?.removeValue()
    }

    fun pushSettings(s: ShopSettingsEntity) = push(
        "settings", s.shopId,
        mapOf(
            "shopId" to s.shopId, "shopName" to s.shopName, "shopNameEn" to s.shopNameEn,
            "address" to s.address, "phone" to s.phone, "supportPhone" to s.supportPhone,
            "serviceAreasCsv" to s.serviceAreasCsv, "deliveryCharge" to s.deliveryCharge,
            "deliveryCharge2Km" to s.deliveryCharge2Km, "deliveryCharge3Km" to s.deliveryCharge3Km,
            "minOrderQty" to s.minOrderQty, "openingHours" to s.openingHours,
            "defaultDepositAmount" to s.defaultDepositAmount, "cancellationPolicy" to s.cancellationPolicy,
            "invoicePrefix" to s.invoicePrefix, "printerWidthMm" to s.printerWidthMm,
            "printerName" to s.printerName, "printerAddress" to s.printerAddress,
            "offerBannerText" to s.offerBannerText, "darkTheme" to s.darkTheme,
            "languageCode" to s.languageCode, "updatedAt" to s.updatedAt,
        )
    )

    fun pushUser(u: AppUserEntity) = push(
        "users", u.id,
        mapOf(
            "id" to u.id, "name" to u.name, "phone" to u.phone, "email" to u.email,
            "passwordHash" to u.passwordHash, "role" to u.role, "permissionsCsv" to u.permissionsCsv,
            "address" to u.address, "isActive" to u.isActive, "createdAt" to u.createdAt,
        )
    )

    fun pushBrand(b: BrandEntity) = push(
        "brands", b.id,
        mapOf("id" to b.id, "name" to b.name, "colorHex" to b.colorHex, "isActive" to b.isActive, "createdAt" to b.createdAt)
    )

    fun deleteBrand(id: String) = remove("brands", id)

    fun pushProduct(p: ProductEntity) = push(
        "products", p.id,
        mapOf(
            "id" to p.id, "brandId" to p.brandId, "brandName" to p.brandName, "name" to p.name,
            "weightKg" to p.weightKg, "purchasePrice" to p.purchasePrice, "sellingPrice" to p.sellingPrice,
            "filledStock" to p.filledStock, "emptyStock" to p.emptyStock, "damagedStock" to p.damagedStock,
            "reservedStock" to p.reservedStock, "customerHeldStock" to p.customerHeldStock,
            "lowStockAlert" to p.lowStockAlert, "imageUrl" to p.imageUrl, "localImageKey" to p.localImageKey,
            "isOnlineAvailable" to p.isOnlineAvailable, "isActive" to p.isActive,
            "createdAt" to p.createdAt, "updatedAt" to p.updatedAt,
        )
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
            "openingDue" to c.openingDue, "currentDue" to c.currentDue, "depositBalance" to c.depositBalance,
            "cylindersHeld" to c.cylindersHeld, "notes" to c.notes, "createdAt" to c.createdAt,
        )
    )

    fun pushAddress(a: CustomerAddressEntity) = push(
        "customerAddresses", a.id,
        mapOf(
            "id" to a.id, "customerId" to a.customerId, "recipientName" to a.recipientName,
            "phone" to a.phone, "district" to a.district, "area" to a.area,
            "fullAddress" to a.fullAddress, "instructions" to a.instructions, "isDefault" to a.isDefault,
        )
    )

    fun deleteAddress(id: String) = remove("customerAddresses", id)

    fun pushSale(s: SaleEntity) = push(
        "sales", s.id,
        mapOf(
            "id" to s.id, "invoiceNumber" to s.invoiceNumber, "saleType" to s.saleType,
            "paymentMode" to s.paymentMode, "customerId" to s.customerId, "customerName" to s.customerName,
            "customerPhone" to s.customerPhone, "productId" to s.productId, "productName" to s.productName,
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
            "deliveryInstructions" to o.deliveryInstructions, "expectedEmptyReturn" to o.expectedEmptyReturn,
            "actualEmptyReceived" to o.actualEmptyReceived, "missingEmptyQuantity" to o.missingEmptyQuantity,
            "emptyReturnBreakdown" to o.emptyReturnBreakdown, "isNewCylinderOrder" to o.isNewCylinderOrder,
            "depositAmount" to o.depositAmount, "deliveryOption" to o.deliveryOption,
            "deliveryCharge" to o.deliveryCharge, "discount" to o.discount,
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

    suspend fun pushAllLocalSnapshot() {
        db.shopSettingsDao().getSettings()?.let(::pushSettings)
        db.appUserDao().getAll().forEach(::pushUser)
        db.brandDao().getAll().forEach(::pushBrand)
        db.productDao().getAll().forEach(::pushProduct)
        db.supplierDao().getAll().forEach(::pushSupplier)
        db.purchaseDao().getAll().forEach(::pushPurchase)
        db.customerDao().getAll().forEach(::pushCustomer)
        db.customerAddressDao().getAll().forEach(::pushAddress)
        db.saleDao().getAll().forEach(::pushSale)
        db.onlineOrderDao().getAllOrders().forEach(::pushOrder)
        db.onlineOrderDao().getAllItems().forEach(::pushOrderItem)
        db.stockMovementDao().getAll().forEach(::pushStockMovement)
        db.financeDao().getAllCylinderLedger().forEach(::pushCylinderLedger)
        db.financeDao().getAllDeposits().forEach(::pushDeposit)
        db.financeDao().getAllExpenses().forEach(::pushExpense)
        db.financeDao().getAllDueCollections().forEach(::pushDueCollection)
        db.financeDao().getAllCashTransactions().forEach(::pushCashTx)
        db.systemDao().getAllNotifications().forEach(::pushNotification)
        db.systemDao().getAllAuditLogs().forEach(::pushAudit)
    }

    /**
     * Pushes default shop settings and root admin user ONLY if they do not exist in RTDB yet,
     * so live remote edits are never overwritten on app launch.
     */
    fun ensureDefaultsInCloud(settings: ShopSettingsEntity, adminUser: AppUserEntity) {
        val root = rootRef ?: return
        root.child("settings").child(settings.shopId).get().addOnSuccessListener { snap ->
            if (!snap.exists()) {
                pushSettings(settings)
            }
        }
        root.child("users").child(adminUser.id).get().addOnSuccessListener { snap ->
            if (!snap.exists()) {
                pushUser(adminUser)
            }
        }
    }

    /**
     * Safely removes ONLY the exact hardcoded starter demo IDs from Firebase RTDB.
     * Never touches user_owner_1 (admin) or any user-created records.
     */
    fun removeKnownDemoData() {
        listOf("user_delivery_1", "user_sales_1", "cust_1").forEach { remove("users", it) }
        remove("customers", "cust_1")
        remove("customerAddresses", "addr_1")
        remove("suppliers", "sup_1")
        listOf("br_bashundhara", "br_omera", "br_jamuna", "br_fresh", "br_totalgaz").forEach { remove("brands", it) }
        listOf(
            "prd_bash_12", "prd_omera_12", "prd_jamuna_12", "prd_fresh_12",
            "prd_total_12", "prd_bash_5", "prd_omera_35",
        ).forEach { remove("products", it) }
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
            is String -> v.equals("true", ignoreCase = true)
            else -> default
        }
}
