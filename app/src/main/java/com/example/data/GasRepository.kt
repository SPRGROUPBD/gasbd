package com.example.data

import android.content.SharedPreferences
import androidx.room.withTransaction
import com.example.core.normalizeDigits
import com.example.core.normalizePhoneOrId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

class GasRepository(
    private val db: AppDatabase,
    private val prefs: SharedPreferences? = null,
) {
    companion object {
        private const val PREF_SESSION_USER_ID = "session_user_id"
    }

    val rtdb = RealtimeDatabaseSync(db)
    val rtdbStatus: StateFlow<RtdbStatus> = rtdb.status
    val rtdbError: StateFlow<String?> = rtdb.lastSyncError
    val rtdbLastSyncAt: StateFlow<Long> = rtdb.lastSyncAt
    val isInitialSyncing: StateFlow<Boolean> = rtdb.isInitialSyncing

    private val settingsDao = db.shopSettingsDao()
    private val userDao = db.appUserDao()
    private val brandDao = db.brandDao()
    private val productDao = db.productDao()
    private val stockDao = db.stockMovementDao()
    private val supplierDao = db.supplierDao()
    private val purchaseDao = db.purchaseDao()
    private val customerDao = db.customerDao()
    private val addressDao = db.customerAddressDao()
    private val saleDao = db.saleDao()
    private val orderDao = db.onlineOrderDao()
    private val financeDao = db.financeDao()
    private val systemDao = db.systemDao()

    val settingsFlow: Flow<ShopSettingsEntity?> = settingsDao.observeSettings()
    val usersFlow: Flow<List<AppUserEntity>> = userDao.observeAllUsers()
    val deliveryStaffFlow: Flow<List<AppUserEntity>> = userDao.observeByRole(UserRoles.DELIVERY_MAN)
    val brandsFlow: Flow<List<BrandEntity>> = brandDao.observeAll()
    val productsFlow: Flow<List<ProductEntity>> = productDao.observeAll()
    val onlineProductsFlow: Flow<List<ProductEntity>> = productDao.observeOnlineAvailable()
    val stockMovementsFlow: Flow<List<StockMovementEntity>> = stockDao.observeRecent()
    val suppliersFlow: Flow<List<SupplierEntity>> = supplierDao.observeAll()
    val purchasesFlow: Flow<List<PurchaseEntity>> = purchaseDao.observeAll()
    val customersFlow: Flow<List<CustomerEntity>> = customerDao.observeAll()
    val salesFlow: Flow<List<SaleEntity>> = saleDao.observeAll()
    val ordersFlow: Flow<List<OnlineOrderEntity>> = orderDao.observeAll()
    val orderItemsFlow: Flow<List<OrderItemEntity>> = orderDao.observeAllItems()
    val cylinderLedgerFlow: Flow<List<CylinderLedgerEntity>> = financeDao.observeCylinderLedger()
    val depositsFlow: Flow<List<DepositEntity>> = financeDao.observeDeposits()
    val expensesFlow: Flow<List<ExpenseEntity>> = financeDao.observeExpenses()
    val dueCollectionsFlow: Flow<List<DueCollectionEntity>> = financeDao.observeDueCollections()
    val cashTransactionsFlow: Flow<List<CashTransactionEntity>> = financeDao.observeCashTransactions()
    val syncQueueFlow: Flow<List<SyncQueueEntity>> = systemDao.observeSyncQueue()
    val notificationsFlow: Flow<List<AppNotificationEntity>> = systemDao.observeNotifications()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = systemDao.observeAuditLogs()

    fun observeCustomerAddresses(customerId: String): Flow<List<CustomerAddressEntity>> =
        addressDao.observeByCustomer(customerId)

    fun observeOrdersForCustomer(customerId: String): Flow<List<OnlineOrderEntity>> =
        orderDao.observeByCustomer(customerId)

    fun observeOrdersForDelivery(deliveryPersonId: String): Flow<List<OnlineOrderEntity>> =
        orderDao.observeByDeliveryPerson(deliveryPersonId)

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    private fun Result<Unit>.throwIfPermissionDenied() {
        val msg = exceptionOrNull()?.message ?: return
        if (msg.contains("permission", ignoreCase = true) ||
            msg.contains("401") ||
            msg.contains("403")
        ) {
            error("Firebase sync denied: $msg")
        }
    }

    private suspend fun deleteCashByRef(refId: String, pushes: MutableList<() -> Unit>) {
        if (refId.isBlank()) return
        val linked = financeDao.getAllCashTransactions().filter { it.referenceId == refId }
        if (linked.isNotEmpty()) {
            financeDao.deleteCashByReferenceId(refId)
            linked.forEach { tx -> pushes.add { rtdb.deleteCashTx(tx.id) } }
        }
    }

    suspend fun ensureInitialized() {
        val currentSettings = settingsDao.getSettings() ?: ShopSettingsEntity().also {
            settingsDao.upsert(it)
        }

        // Local-only Owner fallback login (id="admin", password="admin").
        // NEVER auto-pushed to Firebase RTDB on app open or login!
        if (userDao.findByPhone("admin") == null) {
            userDao.upsert(
                AppUserEntity(
                    id = "user_owner_1",
                    name = "Admin (Owner)",
                    phone = "admin",
                    email = "admin@gasmanager.bd",
                    passwordHash = PasswordHasher.hash("admin"),
                    role = UserRoles.OWNER,
                    permissionsCsv = "ALL",
                    address = currentSettings.address,
                )
            )
        }

        // Read-only background real-time listeners (keepSynced + remote delete sync)
        rtdb.refreshOnline()
    }

    // ---- Auth & Users ----

    fun saveSessionUser(userId: String) {
        prefs?.edit()?.putString(PREF_SESSION_USER_ID, userId)?.apply()
    }

    fun clearSession() {
        prefs?.edit()?.remove(PREF_SESSION_USER_ID)?.apply()
    }

    suspend fun restoreSessionUser(): AppUserEntity? {
        val savedId = prefs?.getString(PREF_SESSION_USER_ID, null)?.trim()
        if (savedId.isNullOrEmpty()) return null
        val local = userDao.findById(savedId)
        if (local != null && local.isActive) return local
        if (savedId == "user_owner_1") return null
        val remote = rtdb.fetchUserById(savedId)
        return if (remote != null && remote.isActive) remote else null
    }

    suspend fun login(identifier: String, password: String): Result<AppUserEntity> {
        val raw = identifier.trim()
        val normalized = normalizePhoneOrId(raw)
        val rawPass = password
        val cleanPass = normalizeDigits(password).trim()
        if (raw.isEmpty() || rawPass.isEmpty()) {
            return Result.failure(IllegalArgumentException("মোবাইল/আইডি ও পাসওয়ার্ড দিন / Phone/ID and password required"))
        }
        var user = userDao.findByPhone(normalized)
            ?: userDao.findByPhone(raw)
            ?: userDao.findByEmail(raw)
            ?: userDao.getAll().firstOrNull {
                normalizePhoneOrId(it.phone).equals(normalized, ignoreCase = true) ||
                    (it.email.isNotBlank() && it.email.equals(raw, ignoreCase = true))
            }

        // If not yet in local Room cache (e.g. fresh install or registered on another phone), query Firebase directly
        if (user == null) {
            user = rtdb.fetchUserByIdentifier(raw, normalized)
        }

        if (user == null) {
            val rtdbErr = rtdb.lastSyncError.value
            val msg = if (!rtdbErr.isNullOrBlank() && rtdb.status.value == RtdbStatus.ERROR) {
                "অ্যাকাউন্ট পাওয়া যায়নি (সার্ভার ত্রুটি: $rtdbErr)"
            } else {
                "অ্যাকাউন্ট পাওয়া যায়নি / Account not found"
            }
            return Result.failure(IllegalArgumentException(msg))
        }
        if (!user.isActive) {
            return Result.failure(IllegalStateException("অ্যাকাউন্ট নিষ্ক্রিয় করা হয়েছে / Account is deactivated"))
        }
        val passOk = PasswordHasher.verify(rawPass, user.passwordHash) ||
            PasswordHasher.verify(rawPass.trim(), user.passwordHash) ||
            PasswordHasher.verify(cleanPass, user.passwordHash)
        if (!passOk) {
            return Result.failure(IllegalArgumentException("পাসওয়ার্ড বা পিন ভুল / Invalid password or PIN"))
        }
        saveSessionUser(user.id)
        return Result.success(user)
    }

    suspend fun registerCustomer(
        name: String,
        phone: String,
        password: String,
        address: String,
    ): Result<AppUserEntity> = runCatching {
        val cleanName = name.trim()
        val cleanPhone = normalizePhoneOrId(phone)
        val cleanPin = normalizeDigits(password).trim()
        val cleanAddress = address.trim()
        require(cleanName.isNotBlank()) { "নাম লিখুন / Name required" }
        require(cleanPhone.length >= 10) { "সঠিক মোবাইল নম্বর দিন / Valid mobile number required" }
        require(cleanPin.length >= 4) { "পিন কমপক্ষে ৪ অক্ষরের হতে হবে / PIN must be at least 4 characters" }

        // Check both local cache AND Firebase RTDB so reinstalling doesn't create duplicate accounts
        val localExisting = userDao.findByPhone(cleanPhone)
            ?: userDao.getAll().firstOrNull { normalizePhoneOrId(it.phone) == cleanPhone }
        val remoteExisting = if (localExisting == null) {
            rtdb.fetchUserByIdentifier(phone.trim(), cleanPhone)
        } else null
        if (localExisting != null || remoteExisting != null) {
            error("এই মোবাইল নম্বরটি আগেই নিবন্ধিত আছে। অনুগ্রহ করে লগইন করুন। / Mobile number already registered. Please sign in.")
        }

        val id = "cust_${newId()}"
        val user = AppUserEntity(
            id = id,
            name = cleanName,
            phone = cleanPhone,
            passwordHash = PasswordHasher.hash(cleanPin),
            role = UserRoles.CUSTOMER,
            permissionsCsv = "CUSTOMER",
            address = cleanAddress,
        )
        val customerEntity = CustomerEntity(
            id = id,
            name = user.name,
            phone = user.phone,
            address = user.address,
        )
        val addrEntity = if (cleanAddress.isNotBlank()) {
            CustomerAddressEntity(
                id = "addr_${newId()}",
                customerId = id,
                recipientName = user.name,
                phone = user.phone,
                district = "Dhaka",
                area = "Mirpur",
                fullAddress = user.address,
                isDefault = true,
            )
        } else null

        // Push user to Firebase first and catch explicit errors (e.g. permission denied).
        // Offline timeouts still succeed locally and sync via Firebase persistence when online.
        val pushRes = rtdb.pushUserAwait(user)
        pushRes.getOrElse { e ->
            error("অ্যাকাউন্ট সার্ভারে সংরক্ষণ হয়নি: ${e.message ?: "Firebase error"}")
        }

        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            userDao.upsert(user)
            customerDao.upsert(customerEntity)
            if (addrEntity != null) addressDao.upsert(addrEntity)
            recordAudit(user, "REGISTER_CUSTOMER", "USER", id, "Customer registered: ${user.name}", pushes)
            enqueueSync("CUSTOMER", id, "UPSERT", user.name)
        }
        rtdb.pushCustomer(customerEntity)
        if (addrEntity != null) rtdb.pushAddress(addrEntity)
        pushes.forEach { it() }
        saveSessionUser(user.id)
        user
    }

    suspend fun saveEmployee(
        actor: AppUserEntity,
        name: String,
        phone: String,
        email: String,
        password: String,
        role: String,
        permissionsCsv: String,
    ): Result<Unit> = runCatching {
        require(actor.role == UserRoles.OWNER) { "Only Owner can manage employees" }
        val cleanPhone = normalizePhoneOrId(phone)
        val cleanPin = normalizeDigits(password).trim()
        require(name.isNotBlank() && cleanPhone.isNotBlank() && cleanPin.length >= 4) { "Fill all required fields" }
        if (userDao.findByPhone(cleanPhone) != null ||
            rtdb.fetchUserByIdentifier(phone.trim(), cleanPhone) != null
        ) {
            error("Login ID / Phone '$cleanPhone' is already in use")
        }
        val id = "emp_${newId()}"
        val emp = AppUserEntity(
            id = id,
            name = name.trim(),
            phone = cleanPhone,
            email = email.trim(),
            passwordHash = PasswordHasher.hash(cleanPin),
            role = role,
            permissionsCsv = permissionsCsv,
        )
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            userDao.upsert(emp)
            recordAudit(actor, "CREATE_EMPLOYEE", "USER", id, "$name ($role)", pushes)
            enqueueSync("USER", id, "CREATE", "$name ($role)")
        }
        rtdb.pushUserAwait(emp).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun updateEmployee(
        actor: AppUserEntity,
        target: AppUserEntity,
        name: String,
        phone: String,
        email: String,
        newPassword: String,
        role: String,
        isActive: Boolean,
    ): Result<Unit> = runCatching {
        require(actor.role == UserRoles.OWNER) { "Only Owner can update employees" }
        val cleanPhone = normalizePhoneOrId(phone)
        require(name.isNotBlank() && cleanPhone.isNotBlank()) { "Name and Login ID / Phone required" }
        val duplicate = userDao.findByPhone(cleanPhone)
        require(duplicate == null || duplicate.id == target.id) {
            "Login ID / Phone '$cleanPhone' is already in use"
        }
        val cleanPin = normalizeDigits(newPassword).trim()
        if (cleanPin.isNotEmpty()) {
            require(cleanPin.length >= 4) { "New password must be at least 4 characters" }
        }
        val safeRole = if (target.id == "user_owner_1" || target.id == actor.id) target.role else role
        val safeActive = if (target.id == "user_owner_1" || target.id == actor.id) true else isActive
        val updated = target.copy(
            name = name.trim(),
            phone = cleanPhone,
            email = email.trim(),
            passwordHash = if (cleanPin.isNotEmpty()) PasswordHasher.hash(cleanPin) else target.passwordHash,
            role = safeRole,
            permissionsCsv = safeRole,
            isActive = safeActive,
        )
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            userDao.upsert(updated)
            recordAudit(actor, "UPDATE_EMPLOYEE", "USER", updated.id, "${updated.name} ($safeRole)", pushes)
            enqueueSync("USER", updated.id, "UPDATE", "${updated.name} ($safeRole)")
        }
        if (updated.id != "user_owner_1") {
            rtdb.pushUserAwait(updated).throwIfPermissionDenied()
        }
        pushes.forEach { it() }
    }

    suspend fun deleteEmployee(actor: AppUserEntity, target: AppUserEntity): Result<Unit> = runCatching {
        require(actor.role == UserRoles.OWNER) { "Only Owner can delete employees" }
        require(target.id != actor.id && target.id != "user_owner_1" && target.role != UserRoles.OWNER) {
            "Cannot delete Owner account"
        }
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            userDao.deleteById(target.id)
            recordAudit(actor, "DELETE_EMPLOYEE", "USER", target.id, target.name, pushes)
            enqueueSync("USER", target.id, "DELETE", target.name)
        }
        rtdb.deleteUserAwait(target.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun toggleUserActive(actor: AppUserEntity, target: AppUserEntity): Result<Unit> = runCatching {
        require(actor.role == UserRoles.OWNER) { "Only Owner can update accounts" }
        require(target.id != actor.id) { "Cannot deactivate yourself" }
        val updated = target.copy(isActive = !target.isActive)
        userDao.update(updated)
        val pushes = mutableListOf<() -> Unit>()
        recordAudit(actor, "TOGGLE_USER", "USER", target.id, "active=${updated.isActive}", pushes)
        rtdb.pushUserAwait(updated).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun changePassword(userId: String, oldPass: String, newPass: String): Result<Unit> = runCatching {
        val user = userDao.findById(userId) ?: error("User not found")
        val oldClean = normalizeDigits(oldPass).trim()
        val newClean = normalizeDigits(newPass).trim()
        require(PasswordHasher.verify(oldPass, user.passwordHash) || PasswordHasher.verify(oldClean, user.passwordHash)) {
            "Current password is incorrect"
        }
        require(newClean.length >= 4) { "New password must be at least 4 characters" }
        val updated = user.copy(passwordHash = PasswordHasher.hash(newClean))
        userDao.update(updated)
        rtdb.pushUser(updated)
    }

    suspend fun resetPasswordByPhone(phone: String, newPass: String): Result<Unit> = runCatching {
        val cleanPhone = normalizePhoneOrId(phone)
        val newClean = normalizeDigits(newPass).trim()
        val user = userDao.findByPhone(cleanPhone)
            ?: rtdb.fetchUserByIdentifier(phone.trim(), cleanPhone)
            ?: error("মোবাইল নম্বর পাওয়া যায়নি / Mobile number not found")
        if (user.role != UserRoles.CUSTOMER) {
            error("Security restriction: Admin and staff passwords cannot be reset here. Contact the Owner.")
        }
        require(newClean.length >= 4) { "New PIN must be at least 4 characters" }
        val updated = user.copy(passwordHash = PasswordHasher.hash(newClean))
        userDao.update(updated)
        rtdb.pushUser(updated)
    }

    // ---- Settings ----

    suspend fun saveSettings(actor: AppUserEntity, settings: ShopSettingsEntity): Result<Unit> = runCatching {
        val updated = settings.copy(updatedAt = System.currentTimeMillis())
        settingsDao.upsert(updated)
        val pushes = mutableListOf<() -> Unit>()
        recordAudit(actor, "UPDATE_SETTINGS", "SETTINGS", updated.shopId, updated.shopName, pushes)
        enqueueSync("SETTINGS", updated.shopId, "UPDATE", updated.shopName)
        rtdb.pushSettingsAwait(updated).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun updateThemeAndLanguage(darkTheme: Boolean, languageCode: String) {
        val current = settingsDao.getSettings() ?: ShopSettingsEntity()
        val updated = current.copy(darkTheme = darkTheme, languageCode = languageCode)
        // Store theme & language locally ONLY — never write default settings to Firebase RTDB
        settingsDao.upsert(updated)
    }

    // ---- Brands ----

    suspend fun saveBrand(actor: AppUserEntity, brand: BrandEntity): Result<Unit> = runCatching {
        val cleanName = brand.name.trim()
        require(cleanName.isNotBlank()) { "Brand name required" }
        val existing = brandDao.getAll().firstOrNull {
            it.name.equals(cleanName, ignoreCase = true) && it.id != brand.id
        }
        require(existing == null) { "Brand '$cleanName' already exists" }
        val isEdit = brand.id.isNotBlank()
        val finalBrand = if (!isEdit) {
            brand.copy(id = "br_${newId()}", name = cleanName)
        } else {
            brand.copy(name = cleanName)
        }
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            brandDao.upsert(finalBrand)
            if (isEdit) {
                productDao.getAll().filter { it.brandId == finalBrand.id && it.brandName != cleanName }.forEach { prod ->
                    val updatedProd = prod.copy(brandName = cleanName, updatedAt = System.currentTimeMillis())
                    productDao.upsert(updatedProd)
                    pushes.add { rtdb.pushProduct(updatedProd) }
                }
            }
            recordAudit(actor, "SAVE_BRAND", "BRAND", finalBrand.id, finalBrand.name, pushes)
            enqueueSync("BRAND", finalBrand.id, "UPSERT", finalBrand.name)
        }
        rtdb.pushBrandAwait(finalBrand).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun deleteBrand(actor: AppUserEntity, brand: BrandEntity): Result<Unit> = runCatching {
        val count = productDao.countByBrand(brand.id)
        require(count == 0) { "Cannot delete brand with $count linked product(s)" }
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            brandDao.deleteById(brand.id)
            recordAudit(actor, "DELETE_BRAND", "BRAND", brand.id, brand.name, pushes)
            enqueueSync("BRAND", brand.id, "DELETE", brand.name)
        }
        rtdb.deleteBrandAwait(brand.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    // ---- Products ----

    suspend fun saveProduct(actor: AppUserEntity, product: ProductEntity): Result<Unit> = runCatching {
        val cleanBrandName = product.brandName.trim()
        require(cleanBrandName.isNotBlank()) { "Brand name is required" }
        require(product.purchasePrice >= 0 && product.sellingPrice > 0) { "Exchange selling price must be greater than 0" }
        require(product.newCylinderPrice >= 0) { "New cylinder price cannot be negative" }
        require(product.filledStock >= 0 && product.emptyStock >= 0) { "Stock cannot be negative" }

        val pushes = mutableListOf<() -> Unit>()
        var resolvedBrandId = product.brandId.trim()
        var resolvedBrandName = cleanBrandName
        if (resolvedBrandId.isBlank()) {
            val matched = brandDao.getAll().firstOrNull { it.name.equals(cleanBrandName, ignoreCase = true) }
            if (matched != null) {
                resolvedBrandId = matched.id
                resolvedBrandName = matched.name
            } else {
                val createdBrand = BrandEntity(id = "br_${newId()}", name = cleanBrandName)
                brandDao.upsert(createdBrand)
                pushes.add { rtdb.pushBrand(createdBrand) }
                resolvedBrandId = createdBrand.id
                resolvedBrandName = createdBrand.name
            }
        }

        val cleanName = product.name.trim().ifBlank { "$resolvedBrandName LPG" }
        val isNew = product.id.isBlank()
        val existingProd = if (!isNew) productDao.getById(product.id) else null
        val finalProduct = product.copy(
            id = if (isNew) "prd_${newId()}" else product.id,
            brandId = resolvedBrandId,
            brandName = resolvedBrandName,
            name = cleanName,
            updatedAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            productDao.upsert(finalProduct)
            if (isNew && finalProduct.filledStock > 0) {
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = finalProduct.id,
                    productName = finalProduct.name,
                    brandName = finalProduct.brandName,
                    weightKg = finalProduct.weightKg,
                    movementType = "STOCK_IN",
                    bucket = "FILLED",
                    delta = finalProduct.filledStock,
                    balanceAfter = finalProduct.filledStock,
                    sourceType = "OPENING_STOCK",
                    sourceId = finalProduct.id,
                    note = "Initial stock on product creation",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            } else if (existingProd != null && finalProduct.filledStock != existingProd.filledStock) {
                val delta = finalProduct.filledStock - existingProd.filledStock
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = finalProduct.id,
                    productName = finalProduct.name,
                    brandName = finalProduct.brandName,
                    weightKg = finalProduct.weightKg,
                    movementType = if (delta > 0) "STOCK_IN" else "STOCK_OUT",
                    bucket = "FILLED",
                    delta = delta,
                    balanceAfter = finalProduct.filledStock,
                    sourceType = "PRODUCT_EDIT",
                    sourceId = finalProduct.id,
                    note = "Edited filled stock",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            }
            if (isNew && finalProduct.emptyStock > 0) {
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = finalProduct.id,
                    productName = finalProduct.name,
                    brandName = finalProduct.brandName,
                    weightKg = finalProduct.weightKg,
                    movementType = "STOCK_IN",
                    bucket = "EMPTY",
                    delta = finalProduct.emptyStock,
                    balanceAfter = finalProduct.emptyStock,
                    sourceType = "OPENING_STOCK",
                    sourceId = finalProduct.id,
                    note = "Initial empty cylinders",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            } else if (existingProd != null && finalProduct.emptyStock != existingProd.emptyStock) {
                val delta = finalProduct.emptyStock - existingProd.emptyStock
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = finalProduct.id,
                    productName = finalProduct.name,
                    brandName = finalProduct.brandName,
                    weightKg = finalProduct.weightKg,
                    movementType = if (delta > 0) "STOCK_IN" else "STOCK_OUT",
                    bucket = "EMPTY",
                    delta = delta,
                    balanceAfter = finalProduct.emptyStock,
                    sourceType = "PRODUCT_EDIT",
                    sourceId = finalProduct.id,
                    note = "Edited empty stock",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            }
            recordAudit(actor, "SAVE_PRODUCT", "PRODUCT", finalProduct.id, "${finalProduct.brandName} ${finalProduct.weightKg}KG @ ${finalProduct.sellingPrice}", pushes)
            enqueueSync("PRODUCT", finalProduct.id, "UPSERT", "${finalProduct.brandName} ${finalProduct.weightKg}KG")
        }
        rtdb.pushProductAwait(finalProduct).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun deleteProduct(actor: AppUserEntity, product: ProductEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            productDao.deleteById(product.id)
            recordAudit(actor, "DELETE_PRODUCT", "PRODUCT", product.id, "${product.brandName} ${product.weightKg}KG", pushes)
            enqueueSync("PRODUCT", product.id, "DELETE", "${product.brandName} ${product.weightKg}KG")
        }
        rtdb.deleteProductAwait(product.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    // ---- Stock Management ----

    suspend fun adjustStock(
        actor: AppUserEntity,
        productId: String,
        bucket: String, // FILLED, EMPTY, DAMAGED
        delta: Int,
        movementType: String,
        note: String,
    ): Result<Unit> = runCatching {
        require(delta != 0) { "Quantity cannot be zero" }
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val product = productDao.getById(productId) ?: error("Product not found")
            val updated = when (bucket) {
                "FILLED" -> {
                    val next = product.filledStock + delta
                    require(next >= product.reservedStock) { "Cannot reduce filled stock below reserved (${product.reservedStock})" }
                    product.copy(filledStock = next, updatedAt = System.currentTimeMillis())
                }
                "EMPTY" -> {
                    val next = product.emptyStock + delta
                    require(next >= 0) { "Empty stock cannot be negative" }
                    product.copy(emptyStock = next, updatedAt = System.currentTimeMillis())
                }
                "DAMAGED" -> {
                    val next = product.damagedStock + delta
                    require(next >= 0) { "Damaged stock cannot be negative" }
                    product.copy(damagedStock = next, updatedAt = System.currentTimeMillis())
                }
                else -> error("Unknown stock bucket")
            }
            productDao.upsert(updated)
            pushes.add { rtdb.pushProduct(updated) }
            val balance = when (bucket) {
                "FILLED" -> updated.filledStock
                "EMPTY" -> updated.emptyStock
                else -> updated.damagedStock
            }
            val mov = StockMovementEntity(
                id = "mov_${newId()}",
                productId = product.id,
                productName = product.name,
                brandName = product.brandName,
                weightKg = product.weightKg,
                movementType = movementType,
                bucket = bucket,
                delta = delta,
                balanceAfter = balance,
                sourceType = "MANUAL_ADJUSTMENT",
                sourceId = actor.id,
                note = note.ifBlank { movementType },
                createdBy = actor.name,
            )
            stockDao.insert(mov)
            pushes.add { rtdb.pushStockMovement(mov) }
            checkLowStockNotification(updated, pushes)
            recordAudit(actor, "STOCK_ADJUST", "PRODUCT", product.id, "$bucket $delta ($note)", pushes)
            enqueueSync("STOCK", product.id, movementType, "${product.brandName} $bucket $delta")
        }
        pushes.forEach { it() }
    }

    // ---- Suppliers & Purchases ----

    suspend fun saveSupplier(actor: AppUserEntity, supplier: SupplierEntity): Result<Unit> = runCatching {
        require(supplier.name.isNotBlank()) { "Supplier name required" }
        val final = if (supplier.id.isBlank()) {
            supplier.copy(id = "sup_${newId()}", currentDue = supplier.openingBalance)
        } else supplier
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            supplierDao.upsert(final)
            recordAudit(actor, "SAVE_SUPPLIER", "SUPPLIER", final.id, final.name, pushes)
            enqueueSync("SUPPLIER", final.id, "UPSERT", final.name)
        }
        rtdb.pushSupplierAwait(final).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun deleteSupplier(actor: AppUserEntity, supplier: SupplierEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            supplierDao.deleteById(supplier.id)
            recordAudit(actor, "DELETE_SUPPLIER", "SUPPLIER", supplier.id, supplier.name, pushes)
            enqueueSync("SUPPLIER", supplier.id, "DELETE", supplier.name)
        }
        rtdb.deleteSupplierAwait(supplier.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun recordPurchase(
        actor: AppUserEntity,
        supplierId: String,
        productId: String,
        filledQty: Int,
        emptyQty: Int,
        purchaseRate: Double,
        transportCost: Double,
        otherCharges: Double,
        paidAmount: Double,
        invoiceNumber: String,
    ): Result<Unit> = runCatching {
        require(filledQty > 0 || emptyQty > 0) { "Enter filled or empty quantity" }
        require(purchaseRate >= 0 && transportCost >= 0 && otherCharges >= 0 && paidAmount >= 0) { "Invalid amounts" }
        val pushes = mutableListOf<() -> Unit>()
        var savedPurchase: PurchaseEntity? = null
        db.withTransaction {
            val supplier = supplierDao.getById(supplierId) ?: error("Select a supplier")
            val product = productDao.getById(productId) ?: error("Select a product")
            val total = (filledQty * purchaseRate) + transportCost + otherCharges
            val due = (total - paidAmount).coerceAtLeast(0.0)
            val id = "pur_${newId()}"
            val inv = invoiceNumber.ifBlank { "PO-${System.currentTimeMillis().toString().takeLast(6)}" }
            val purchase = PurchaseEntity(
                id = id,
                invoiceNumber = inv,
                supplierId = supplier.id,
                supplierName = supplier.name,
                productId = product.id,
                brandName = product.brandName,
                weightKg = product.weightKg,
                filledQty = filledQty,
                emptyQty = emptyQty,
                purchaseRate = purchaseRate,
                transportCost = transportCost,
                otherCharges = otherCharges,
                totalAmount = total,
                paidAmount = paidAmount,
                dueAmount = due,
                createdBy = actor.name,
            )
            purchaseDao.insert(purchase)
            savedPurchase = purchase
            // Update stock
            val nextFilled = product.filledStock + filledQty
            val nextEmpty = product.emptyStock + emptyQty
            val updatedProduct = product.copy(
                filledStock = nextFilled,
                emptyStock = nextEmpty,
                purchasePrice = if (purchaseRate > 0) purchaseRate else product.purchasePrice,
                updatedAt = System.currentTimeMillis(),
            )
            productDao.upsert(updatedProduct)
            pushes.add { rtdb.pushProduct(updatedProduct) }
            if (filledQty > 0) {
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = product.id,
                    productName = product.name,
                    brandName = product.brandName,
                    weightKg = product.weightKg,
                    movementType = "PURCHASE",
                    bucket = "FILLED",
                    delta = filledQty,
                    balanceAfter = nextFilled,
                    sourceType = "PURCHASE",
                    sourceId = inv,
                    note = "Supplier: ${supplier.name}",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            }
            if (emptyQty > 0) {
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = product.id,
                    productName = product.name,
                    brandName = product.brandName,
                    weightKg = product.weightKg,
                    movementType = "PURCHASE",
                    bucket = "EMPTY",
                    delta = emptyQty,
                    balanceAfter = nextEmpty,
                    sourceType = "PURCHASE",
                    sourceId = inv,
                    note = "Empty cylinders from ${supplier.name}",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            }
            // Supplier ledger
            val updatedSupplier = supplier.copy(
                totalPurchase = supplier.totalPurchase + total,
                totalPaid = supplier.totalPaid + paidAmount,
                currentDue = supplier.currentDue + due,
            )
            supplierDao.upsert(updatedSupplier)
            pushes.add { rtdb.pushSupplier(updatedSupplier) }
            if (paidAmount > 0) {
                val cash = CashTransactionEntity(
                    id = "cash_${newId()}",
                    type = "PURCHASE_PAYMENT",
                    direction = "OUT",
                    amount = paidAmount,
                    referenceId = inv,
                    description = "Purchase ${product.brandName} ${product.weightKg}KG x$filledQty",
                    createdBy = actor.name,
                )
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
            }
            recordAudit(actor, "PURCHASE", "PURCHASE", id, "$inv total ৳$total", pushes)
            enqueueSync("PURCHASE", id, "CREATE", "$inv ${product.brandName} x$filledQty")
        }
        savedPurchase?.let { rtdb.pushPurchaseAwait(it).throwIfPermissionDenied() }
        pushes.forEach { it() }
    }

    suspend fun updatePurchase(
        actor: AppUserEntity,
        purchaseId: String,
        filledQty: Int,
        emptyQty: Int,
        purchaseRate: Double,
        transportCost: Double,
        otherCharges: Double,
        paidAmount: Double,
        invoiceNumber: String,
    ): Result<Unit> = runCatching {
        require(filledQty > 0 || emptyQty > 0) { "Enter filled or empty quantity" }
        require(purchaseRate >= 0 && transportCost >= 0 && otherCharges >= 0 && paidAmount >= 0) { "Invalid amounts" }
        val pushes = mutableListOf<() -> Unit>()
        var updatedPurchase: PurchaseEntity? = null
        db.withTransaction {
            val old = purchaseDao.getById(purchaseId) ?: error("Purchase not found")
            val newInv = invoiceNumber.trim().ifBlank { old.invoiceNumber }
            val total = (filledQty * purchaseRate) + transportCost + otherCharges
            val due = (total - paidAmount).coerceAtLeast(0.0)
            val updated = old.copy(
                invoiceNumber = newInv,
                filledQty = filledQty,
                emptyQty = emptyQty,
                purchaseRate = purchaseRate,
                transportCost = transportCost,
                otherCharges = otherCharges,
                totalAmount = total,
                paidAmount = paidAmount,
                dueAmount = due,
            )
            purchaseDao.insert(updated)
            updatedPurchase = updated

            productDao.getById(old.productId)?.let { product ->
                val nextFilled = (product.filledStock + (filledQty - old.filledQty)).coerceAtLeast(0)
                val nextEmpty = (product.emptyStock + (emptyQty - old.emptyQty)).coerceAtLeast(0)
                val upProd = product.copy(
                    filledStock = nextFilled,
                    emptyStock = nextEmpty,
                    purchasePrice = if (purchaseRate > 0) purchaseRate else product.purchasePrice,
                    updatedAt = System.currentTimeMillis(),
                )
                productDao.upsert(upProd)
                pushes.add { rtdb.pushProduct(upProd) }
            }

            supplierDao.getById(old.supplierId)?.let { sup ->
                val upSup = sup.copy(
                    totalPurchase = (sup.totalPurchase + (total - old.totalAmount)).coerceAtLeast(0.0),
                    totalPaid = (sup.totalPaid + (paidAmount - old.paidAmount)).coerceAtLeast(0.0),
                    currentDue = (sup.currentDue + (due - old.dueAmount)).coerceAtLeast(0.0),
                )
                supplierDao.upsert(upSup)
                pushes.add { rtdb.pushSupplier(upSup) }
            }

            deleteCashByRef(old.invoiceNumber, pushes)
            if (paidAmount > 0) {
                val cash = CashTransactionEntity(
                    id = "cash_${newId()}",
                    type = "PURCHASE_PAYMENT",
                    direction = "OUT",
                    amount = paidAmount,
                    referenceId = newInv,
                    description = "Purchase ${old.brandName} ${old.weightKg}KG x$filledQty",
                    createdBy = actor.name,
                )
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
            }
            recordAudit(actor, "UPDATE_PURCHASE", "PURCHASE", purchaseId, "$newInv total ৳$total", pushes)
            enqueueSync("PURCHASE", purchaseId, "UPDATE", "$newInv ৳$total")
        }
        updatedPurchase?.let { rtdb.pushPurchaseAwait(it).throwIfPermissionDenied() }
        pushes.forEach { it() }
    }

    suspend fun deletePurchase(actor: AppUserEntity, purchase: PurchaseEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val current = purchaseDao.getById(purchase.id) ?: purchase
            productDao.getById(current.productId)?.let { product ->
                val upProd = product.copy(
                    filledStock = (product.filledStock - current.filledQty).coerceAtLeast(0),
                    emptyStock = (product.emptyStock - current.emptyQty).coerceAtLeast(0),
                    updatedAt = System.currentTimeMillis(),
                )
                productDao.upsert(upProd)
                pushes.add { rtdb.pushProduct(upProd) }
            }
            supplierDao.getById(current.supplierId)?.let { sup ->
                val upSup = sup.copy(
                    totalPurchase = (sup.totalPurchase - current.totalAmount).coerceAtLeast(0.0),
                    totalPaid = (sup.totalPaid - current.paidAmount).coerceAtLeast(0.0),
                    currentDue = (sup.currentDue - current.dueAmount).coerceAtLeast(0.0),
                )
                supplierDao.upsert(upSup)
                pushes.add { rtdb.pushSupplier(upSup) }
            }
            deleteCashByRef(current.invoiceNumber, pushes)
            purchaseDao.deleteById(current.id)
            recordAudit(actor, "DELETE_PURCHASE", "PURCHASE", current.id, current.invoiceNumber, pushes)
            enqueueSync("PURCHASE", current.id, "DELETE", current.invoiceNumber)
        }
        rtdb.deletePurchaseAwait(purchase.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    // ---- Customers ----

    suspend fun saveCustomer(actor: AppUserEntity, customer: CustomerEntity): Result<Unit> = runCatching {
        require(customer.name.isNotBlank() && customer.phone.isNotBlank()) { "Name and phone required" }
        val final = if (customer.id.isBlank()) {
            customer.copy(id = "cust_${newId()}", currentDue = customer.openingDue)
        } else customer
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            customerDao.upsert(final)
            recordAudit(actor, "SAVE_CUSTOMER", "CUSTOMER", final.id, final.name, pushes)
            enqueueSync("CUSTOMER", final.id, "UPSERT", final.name)
        }
        rtdb.pushCustomerAwait(final).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun deleteCustomer(actor: AppUserEntity, customer: CustomerEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            customerDao.deleteById(customer.id)
            recordAudit(actor, "DELETE_CUSTOMER", "CUSTOMER", customer.id, customer.name, pushes)
            enqueueSync("CUSTOMER", customer.id, "DELETE", customer.name)
        }
        rtdb.deleteCustomerAwait(customer.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun saveAddress(address: CustomerAddressEntity): Result<Unit> = runCatching {
        require(address.fullAddress.isNotBlank() && address.recipientName.isNotBlank()) { "Address required" }
        val final = if (address.id.isBlank()) address.copy(id = "addr_${newId()}") else address
        addressDao.upsert(final)
        rtdb.pushAddress(final)
    }

    suspend fun deleteAddress(id: String) {
        addressDao.deleteById(id)
        rtdb.deleteAddress(id)
    }

    // ---- Counter / Direct Sales ----

    suspend fun recordSale(
        actor: AppUserEntity,
        saleType: String, // WALK_IN, CUSTOMER, EXCHANGE, NEW_CYLINDER
        paymentMode: String, // CASH, CREDIT
        customerId: String?,
        customerName: String,
        customerPhone: String,
        productId: String,
        qty: Int,
        unitPrice: Double,
        emptyReceived: Int,
        depositAmount: Double,
        discount: Double,
        deliveryCharge: Double,
        paidAmount: Double,
        customerFloor: String = "",
        customerFlat: String = "",
    ): Result<SaleEntity> = runCatching {
        require(qty > 0) { "Quantity must be greater than zero" }
        require(unitPrice > 0) { "Unit price must be greater than zero" }
        var createdSale: SaleEntity? = null
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val settings = settingsDao.getSettings() ?: ShopSettingsEntity()
            val product = productDao.getById(productId) ?: error("Product not found")
            require(product.filledStock - product.reservedStock >= qty) {
                "Insufficient available stock (Available: ${product.availableOnlineStock})"
            }
            val safeEmpty = if (saleType == "NEW_CYLINDER") 0 else emptyReceived.coerceIn(0, qty)
            // No refundable deposit for cylinders — New Cylinder and Exchange use direct selling prices
            val safeDeposit = 0.0
            val total = ((qty * unitPrice) + deliveryCharge - discount).coerceAtLeast(0.0)
            val actualPaid = if (paymentMode == "CASH" && paidAmount <= 0.0) total else paidAmount.coerceIn(0.0, total)
            val due = (total - actualPaid).coerceAtLeast(0.0)
            val inv = "${settings.invoicePrefix}-S-${System.currentTimeMillis().toString().takeLast(6)}"
            val saleId = "sale_${newId()}"

            val sale = SaleEntity(
                id = saleId,
                invoiceNumber = inv,
                saleType = saleType,
                paymentMode = paymentMode,
                customerId = customerId,
                customerName = customerName.ifBlank { "Walk-in Customer" },
                customerPhone = customerPhone,
                customerFloor = customerFloor.trim(),
                customerFlat = customerFlat.trim(),
                productId = product.id,
                productName = product.name,
                brandName = product.brandName,
                weightKg = product.weightKg,
                qty = qty,
                unitPrice = unitPrice,
                unitCost = product.purchasePrice,
                emptyReceived = safeEmpty,
                depositAmount = safeDeposit,
                discount = discount,
                deliveryCharge = deliveryCharge,
                totalAmount = total,
                paidAmount = actualPaid,
                dueAmount = due,
                createdBy = actor.name,
            )
            saleDao.insert(sale)
            createdSale = sale

            // Stock updates: subtract filled, add ONLY physically received same-brand empty.
            // Outright new cylinder sales are non-refundable and do not count as held cylinders owed back.
            val heldDelta = if (saleType == "NEW_CYLINDER") 0 else (qty - safeEmpty).coerceAtLeast(0)
            val updatedProduct = product.copy(
                filledStock = product.filledStock - qty,
                emptyStock = product.emptyStock + safeEmpty,
                customerHeldStock = product.customerHeldStock + heldDelta,
                updatedAt = System.currentTimeMillis(),
            )
            productDao.upsert(updatedProduct)
            pushes.add { rtdb.pushProduct(updatedProduct) }
            val movFilled = StockMovementEntity(
                id = "mov_${newId()}",
                productId = product.id,
                productName = product.name,
                brandName = product.brandName,
                weightKg = product.weightKg,
                movementType = "SALE",
                bucket = "FILLED",
                delta = -qty,
                balanceAfter = updatedProduct.filledStock,
                sourceType = "SALE",
                sourceId = inv,
                note = sale.customerName,
                createdBy = actor.name,
            )
            stockDao.insert(movFilled)
            pushes.add { rtdb.pushStockMovement(movFilled) }
            if (safeEmpty > 0) {
                val movEmpty = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = product.id,
                    productName = product.name,
                    brandName = product.brandName,
                    weightKg = product.weightKg,
                    movementType = "EMPTY_RETURN",
                    bucket = "EMPTY",
                    delta = safeEmpty,
                    balanceAfter = updatedProduct.emptyStock,
                    sourceType = "SALE",
                    sourceId = inv,
                    note = "Physically received ${product.brandName} ${product.weightKg}KG empty on sale",
                    createdBy = actor.name,
                )
                stockDao.insert(movEmpty)
                pushes.add { rtdb.pushStockMovement(movEmpty) }
            }
            checkLowStockNotification(updatedProduct, pushes)

            // Customer ledger & separate deposit tracking
            if (!customerId.isNullOrBlank()) {
                val cust = customerDao.getById(customerId)
                if (cust != null) {
                    val nextHeld = cust.cylindersHeld + heldDelta
                    val updatedCust = cust.copy(
                        currentDue = cust.currentDue + due,
                        depositBalance = cust.depositBalance + safeDeposit,
                        cylindersHeld = nextHeld,
                    )
                    customerDao.upsert(updatedCust)
                    pushes.add { rtdb.pushCustomer(updatedCust) }
                    if (heldDelta > 0) {
                        val cl = CylinderLedgerEntity(
                            id = "cl_${newId()}",
                            customerId = cust.id,
                            customerName = cust.name,
                            referenceId = inv,
                            movementType = if (saleType == "NEW_CYLINDER") "NEW_HELD" else "MISSING_EXCEPTION",
                            qtyChange = heldDelta,
                            balanceAfter = nextHeld,
                            note = "$saleType sale (${product.brandName} ${product.weightKg}KG)",
                        )
                        financeDao.insertCylinderLedger(cl)
                        pushes.add { rtdb.pushCylinderLedger(cl) }
                    }
                    if (safeDeposit > 0) {
                        val dep = DepositEntity(
                            id = "dep_${newId()}",
                            customerId = cust.id,
                            customerName = cust.name,
                            referenceId = inv,
                            type = "RECEIVED",
                            amount = safeDeposit,
                            cylinderQty = qty,
                            note = "Cylinder deposit (separate from gas revenue)",
                            createdBy = actor.name,
                        )
                        financeDao.insertDeposit(dep)
                        pushes.add { rtdb.pushDeposit(dep) }
                    }
                }
            }

            // Cash Book: split gas payment vs deposit liability
            val depositPaidPart = safeDeposit.coerceAtMost(actualPaid)
            val gasPaidPart = (actualPaid - depositPaidPart).coerceAtLeast(0.0)
            if (gasPaidPart > 0) {
                val cash = CashTransactionEntity(
                    id = "cash_${newId()}",
                    type = "SALE",
                    direction = "IN",
                    amount = gasPaidPart,
                    referenceId = inv,
                    description = "Sale ${product.brandName} ${product.weightKg}KG x$qty",
                    createdBy = actor.name,
                )
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
            }
            if (depositPaidPart > 0) {
                val cash = CashTransactionEntity(
                    id = "cash_${newId()}",
                    type = "DEPOSIT_IN",
                    direction = "IN",
                    amount = depositPaidPart,
                    referenceId = inv,
                    description = "Cylinder deposit ($inv)",
                    createdBy = actor.name,
                )
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
            }
            recordAudit(actor, "CREATE_SALE", "SALE", saleId, "$inv total ৳$total", pushes)
            enqueueSync("SALE", saleId, "CREATE", "$inv ৳$total")
        }
        rtdb.pushSaleAwait(createdSale!!).throwIfPermissionDenied()
        pushes.forEach { it() }
        createdSale!!
    }

    suspend fun updateSale(
        actor: AppUserEntity,
        saleId: String,
        customerName: String,
        customerPhone: String,
        customerFloor: String,
        customerFlat: String,
        qty: Int,
        unitPrice: Double,
        emptyReceived: Int,
        discount: Double,
        deliveryCharge: Double,
        paidAmount: Double,
    ): Result<Unit> = runCatching {
        require(qty > 0) { "Quantity must be greater than zero" }
        require(unitPrice > 0) { "Unit price must be greater than zero" }
        val pushes = mutableListOf<() -> Unit>()
        var updatedSale: SaleEntity? = null
        db.withTransaction {
            val old = saleDao.getById(saleId) ?: error("Sale not found")
            val safeEmpty = if (old.saleType == "NEW_CYLINDER") 0 else emptyReceived.coerceIn(0, qty)
            val total = ((qty * unitPrice) + deliveryCharge - discount).coerceAtLeast(0.0)
            val actualPaid = paidAmount.coerceIn(0.0, total)
            val due = (total - actualPaid).coerceAtLeast(0.0)
            val oldHeld = if (old.saleType == "NEW_CYLINDER") 0 else (old.qty - old.emptyReceived).coerceAtLeast(0)
            val newHeld = if (old.saleType == "NEW_CYLINDER") 0 else (qty - safeEmpty).coerceAtLeast(0)

            val product = productDao.getById(old.productId)
            if (product != null) {
                val filledDelta = qty - old.qty
                require(product.filledStock - product.reservedStock >= filledDelta) {
                    "Insufficient available stock (Available: ${product.availableOnlineStock})"
                }
                val upProd = product.copy(
                    filledStock = (product.filledStock - filledDelta).coerceAtLeast(0),
                    emptyStock = (product.emptyStock + (safeEmpty - old.emptyReceived)).coerceAtLeast(0),
                    customerHeldStock = (product.customerHeldStock + (newHeld - oldHeld)).coerceAtLeast(0),
                    updatedAt = System.currentTimeMillis(),
                )
                productDao.upsert(upProd)
                pushes.add { rtdb.pushProduct(upProd) }
            }

            if (!old.customerId.isNullOrBlank()) {
                customerDao.getById(old.customerId)?.let { cust ->
                    val upCust = cust.copy(
                        currentDue = (cust.currentDue + (due - old.dueAmount)).coerceAtLeast(0.0),
                        cylindersHeld = (cust.cylindersHeld + (newHeld - oldHeld)).coerceAtLeast(0),
                    )
                    customerDao.upsert(upCust)
                    pushes.add { rtdb.pushCustomer(upCust) }
                }
            }

            deleteCashByRef(old.invoiceNumber, pushes)
            if (actualPaid > 0) {
                val cash = CashTransactionEntity(
                    id = "cash_${newId()}",
                    type = "SALE",
                    direction = "IN",
                    amount = actualPaid,
                    referenceId = old.invoiceNumber,
                    description = "Sale ${old.brandName} ${old.weightKg}KG x$qty",
                    createdBy = actor.name,
                )
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
            }

            val updated = old.copy(
                customerName = customerName.trim().ifBlank { "Walk-in Customer" },
                customerPhone = customerPhone.trim(),
                customerFloor = customerFloor.trim(),
                customerFlat = customerFlat.trim(),
                qty = qty,
                unitPrice = unitPrice,
                emptyReceived = safeEmpty,
                discount = discount,
                deliveryCharge = deliveryCharge,
                totalAmount = total,
                paidAmount = actualPaid,
                dueAmount = due,
            )
            saleDao.insert(updated)
            updatedSale = updated
            recordAudit(actor, "UPDATE_SALE", "SALE", saleId, "${old.invoiceNumber} total ৳$total", pushes)
            enqueueSync("SALE", saleId, "UPDATE", "${old.invoiceNumber} ৳$total")
        }
        updatedSale?.let { rtdb.pushSaleAwait(it).throwIfPermissionDenied() }
        pushes.forEach { it() }
    }

    suspend fun deleteSale(actor: AppUserEntity, sale: SaleEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val current = saleDao.getById(sale.id) ?: sale
            val oldHeld = if (current.saleType == "NEW_CYLINDER") 0 else (current.qty - current.emptyReceived).coerceAtLeast(0)
            productDao.getById(current.productId)?.let { product ->
                val upProd = product.copy(
                    filledStock = product.filledStock + current.qty,
                    emptyStock = (product.emptyStock - current.emptyReceived).coerceAtLeast(0),
                    customerHeldStock = (product.customerHeldStock - oldHeld).coerceAtLeast(0),
                    updatedAt = System.currentTimeMillis(),
                )
                productDao.upsert(upProd)
                pushes.add { rtdb.pushProduct(upProd) }
            }
            if (!current.customerId.isNullOrBlank()) {
                customerDao.getById(current.customerId)?.let { cust ->
                    val upCust = cust.copy(
                        currentDue = (cust.currentDue - current.dueAmount).coerceAtLeast(0.0),
                        depositBalance = (cust.depositBalance - current.depositAmount).coerceAtLeast(0.0),
                        cylindersHeld = (cust.cylindersHeld - oldHeld).coerceAtLeast(0),
                    )
                    customerDao.upsert(upCust)
                    pushes.add { rtdb.pushCustomer(upCust) }
                }
            }
            deleteCashByRef(current.invoiceNumber, pushes)
            saleDao.deleteById(current.id)
            recordAudit(actor, "DELETE_SALE", "SALE", current.id, current.invoiceNumber, pushes)
            enqueueSync("SALE", current.id, "DELETE", current.invoiceNumber)
        }
        rtdb.deleteSaleAwait(sale.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    // ---- Customer Online Orders (COD ONLY + Auto Empty Return) ----

    suspend fun placeCustomerOrder(
        customer: AppUserEntity,
        cart: List<CartItem>,
        recipientName: String,
        phone: String,
        district: String,
        area: String,
        fullAddress: String,
        instructions: String,
        clientRequestId: String,
        deliveryOption: String = DeliveryOptions.HOME_2KM,
        distanceKm: Double = -1.0,
        customerFloor: String = "",
        customerFlat: String = "",
    ): Result<OnlineOrderEntity> = runCatching {
        val isStorePickup = deliveryOption == DeliveryOptions.STORE_PICKUP
        require(cart.isNotEmpty()) { "Cart is empty" }
        require(phone.isNotBlank()) { "Mobile number required" }
        require(isStorePickup || fullAddress.isNotBlank()) { "Delivery address & mobile required" }
        // Prevent duplicate submissions using unique clientRequestId
        val existing = orderDao.findByClientRequestId(clientRequestId)
        if (existing != null) return@runCatching existing

        var savedOrder: OnlineOrderEntity? = null
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val settings = settingsDao.getSettings() ?: ShopSettingsEntity()
            val totalQty = cart.sumOf { it.qty }
            require(totalQty >= settings.minOrderQty) { "Minimum order quantity is ${settings.minOrderQty}" }

            // Check live available stock
            for (item in cart) {
                val p = productDao.getById(item.product.id) ?: error("Product unavailable: ${item.product.name}")
                require(p.isActive && p.isOnlineAvailable && p.availableOnlineStock >= item.qty) {
                    "Insufficient stock for ${p.brandName} ${p.weightKg}KG (Available: ${p.availableOnlineStock})"
                }
            }

            // Automatic non-editable brand-matched empty cylinder return calculation
            val expectedEmptyReturn = cart.sumOf { it.expectedEmptyReturn }
            val breakdown = formatBrandEmptyBreakdownFromCart(cart)
            val hasNewCylinder = cart.any { it.isNewCylinder }
            val gasSubtotal = cart.sumOf { it.gasSubtotal }
            val depositAmount = cart.sumOf { it.depositSubtotal }
            val deliveryCharge = when (deliveryOption) {
                DeliveryOptions.HOME_2KM -> settings.deliveryCharge2Km
                DeliveryOptions.HOME_3KM -> settings.deliveryCharge3Km
                DeliveryOptions.STORE_PICKUP -> 0.0
                else -> settings.deliveryCharge2Km
            }
            val effectiveAddress = if (isStorePickup) {
                fullAddress.trim().ifBlank { "Store Pickup — ${settings.address}" }
            } else fullAddress.trim()
            val effectiveArea = if (isStorePickup) area.trim().ifBlank { "Store Pickup" } else area.trim()
            val grandTotal = gasSubtotal + depositAmount + deliveryCharge

            val orderId = "ord_${newId()}"
            val orderNum = "${settings.invoicePrefix}-${System.currentTimeMillis().toString().takeLast(6)}"

            val order = OnlineOrderEntity(
                id = orderId,
                orderNumber = orderNum,
                clientRequestId = clientRequestId,
                customerId = customer.id,
                customerName = recipientName.ifBlank { customer.name },
                phone = phone.trim(),
                district = district.trim(),
                area = effectiveArea,
                deliveryAddress = effectiveAddress,
                customerFloor = customerFloor.trim(),
                customerFlat = customerFlat.trim(),
                deliveryInstructions = instructions.trim(),
                expectedEmptyReturn = expectedEmptyReturn,
                actualEmptyReceived = 0,
                missingEmptyQuantity = 0,
                emptyReturnBreakdown = breakdown,
                isNewCylinderOrder = hasNewCylinder,
                depositAmount = depositAmount,
                deliveryOption = deliveryOption,
                distanceKm = distanceKm,
                deliveryCharge = deliveryCharge,
                discount = 0.0,
                subtotal = gasSubtotal,
                totalAmount = grandTotal,
                codAmount = grandTotal,
                codCollected = 0.0,
                codVerified = false,
                paymentMethod = "CASH_ON_DELIVERY", // COD ONLY!
                paymentStatus = PaymentStatuses.UNPAID,
                orderStatus = OrderStatuses.PENDING,
            )
            orderDao.insertOrder(order)
            pushes.add { rtdb.pushOrder(order) }

            val items = cart.map { c ->
                OrderItemEntity(
                    id = "oi_${newId()}",
                    orderId = orderId,
                    productId = c.product.id,
                    brandName = c.product.brandName,
                    productName = c.product.name,
                    weightKg = c.product.weightKg,
                    qty = c.qty,
                    unitPrice = c.unitPrice,
                    unitCost = c.product.purchasePrice,
                    lineTotal = c.lineTotal,
                    isNewCylinder = c.isNewCylinder,
                    depositPerUnit = 0.0,
                )
            }
            orderDao.insertItems(items)
            pushes.add { items.forEach(rtdb::pushOrderItem) }

            // Ensure customer directory record exists
            if (customerDao.getById(customer.id) == null) {
                val cust = CustomerEntity(
                    id = customer.id,
                    name = customer.name,
                    phone = phone.trim(),
                    address = fullAddress.trim(),
                    floor = customerFloor.trim(),
                    flatSide = customerFlat.trim(),
                )
                customerDao.upsert(cust)
                pushes.add { rtdb.pushCustomer(cust) }
            }

            val emptyMsg = if (breakdown.isNotBlank()) "খালি ফেরত (একই ব্র্যান্ড): $breakdown" else "নতুন সিলিন্ডার (খালি ফেরত নেই)"
            val deliveryLbl = DeliveryOptions.label(deliveryOption, true)
            val ownerNotif = AppNotificationEntity(
                id = "ntf_${newId()}",
                targetRole = UserRoles.OWNER,
                title = "নতুন অনলাইন অর্ডার • $orderNum",
                message = "${order.customerName} — ${totalQty}টি • $deliveryLbl • COD ৳${grandTotal.toInt()} • $emptyMsg",
                type = "ORDER",
                relatedId = orderId,
            )
            systemDao.insertNotification(ownerNotif)
            pushes.add { rtdb.pushNotification(ownerNotif) }
            val custNotif = AppNotificationEntity(
                id = "ntf_${newId()}",
                targetRole = UserRoles.CUSTOMER,
                targetUserId = customer.id,
                title = "অর্ডার গ্রহণ করা হয়েছে • $orderNum",
                message = "$deliveryLbl • COD (৳${grandTotal.toInt()}) • $emptyMsg",
                type = "ORDER",
                relatedId = orderId,
            )
            systemDao.insertNotification(custNotif)
            pushes.add { rtdb.pushNotification(custNotif) }
            recordAudit(customer, "PLACE_ONLINE_ORDER", "ORDER", orderId, "$orderNum $deliveryOption COD ৳$grandTotal | $emptyMsg", pushes)
            enqueueSync("ORDER", orderId, "CREATE", "$orderNum ৳$grandTotal")
            savedOrder = order
        }
        pushes.forEach { it() }
        savedOrder!!
    }

    // ---- Admin Order Management (Safe Stock Reserve & Release) ----

    suspend fun confirmOrder(actor: AppUserEntity, orderId: String): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val order = orderDao.getById(orderId) ?: error("Order not found")
            require(order.orderStatus == OrderStatuses.PENDING) { "Only PENDING orders can be confirmed" }
            val items = orderDao.getItemsForOrder(orderId)
            // Safely reserve available stock
            for (item in items) {
                val p = productDao.getById(item.productId) ?: error("Product missing: ${item.productName}")
                require(p.filledStock - p.reservedStock >= item.qty) {
                    "Insufficient stock to reserve ${p.brandName} ${p.weightKg}KG (Available: ${p.availableOnlineStock})"
                }
                val nextReserved = p.reservedStock + item.qty
                val updatedP = p.copy(reservedStock = nextReserved, updatedAt = System.currentTimeMillis())
                productDao.upsert(updatedP)
                pushes.add { rtdb.pushProduct(updatedP) }
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = p.id,
                    productName = p.name,
                    brandName = p.brandName,
                    weightKg = p.weightKg,
                    movementType = "RESERVE",
                    bucket = "RESERVED",
                    delta = item.qty,
                    balanceAfter = nextReserved,
                    sourceType = "ONLINE_ORDER",
                    sourceId = order.orderNumber,
                    note = "Stock reserved on confirm",
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            }
            val updatedOrder = order.copy(orderStatus = OrderStatuses.CONFIRMED, updatedAt = System.currentTimeMillis())
            orderDao.updateOrder(updatedOrder)
            pushes.add { rtdb.pushOrder(updatedOrder) }
            notifyCustomerOrder(order, "অর্ডার নিশ্চিত হয়েছে", "আপনার অর্ডার ${order.orderNumber} নিশ্চিত করা হয়েছে এবং স্টক সংরক্ষিত হয়েছে।", pushes)
            recordAudit(actor, "CONFIRM_ORDER", "ORDER", orderId, order.orderNumber, pushes)
            enqueueSync("ORDER", orderId, "CONFIRM", order.orderNumber)
        }
        pushes.forEach { it() }
    }

    suspend fun updateOrderStatus(actor: AppUserEntity, orderId: String, newStatus: String): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val order = orderDao.getById(orderId) ?: error("Order not found")
            if (newStatus == OrderStatuses.CANCELLED) {
                cancelOrderInternal(actor, order, "Cancelled by ${actor.name}", pushes)
                return@withTransaction
            }
            val updatedOrder = order.copy(orderStatus = newStatus, updatedAt = System.currentTimeMillis())
            orderDao.updateOrder(updatedOrder)
            pushes.add { rtdb.pushOrder(updatedOrder) }
            notifyCustomerOrder(order, "অর্ডার স্ট্যাটাস আপডেট", "${order.orderNumber} এখন $newStatus অবস্থায় আছে।", pushes)
            recordAudit(actor, "ORDER_STATUS", "ORDER", orderId, newStatus, pushes)
        }
        pushes.forEach { it() }
    }

    suspend fun assignDelivery(actor: AppUserEntity, orderId: String, deliveryUser: AppUserEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val order = orderDao.getById(orderId) ?: error("Order not found")
            require(order.orderStatus != OrderStatuses.CANCELLED && order.orderStatus != OrderStatuses.DELIVERED) {
                "Cannot assign delivery for ${order.orderStatus} order"
            }
            // Auto reserve if still pending
            if (order.orderStatus == OrderStatuses.PENDING) {
                val items = orderDao.getItemsForOrder(orderId)
                for (item in items) {
                    val p = productDao.getById(item.productId) ?: error("Product missing")
                    require(p.availableOnlineStock >= item.qty) { "Insufficient stock for ${p.brandName}" }
                    val updatedP = p.copy(reservedStock = p.reservedStock + item.qty, updatedAt = System.currentTimeMillis())
                    productDao.upsert(updatedP)
                    pushes.add { rtdb.pushProduct(updatedP) }
                }
            }
            val updatedOrder = order.copy(
                deliveryPersonId = deliveryUser.id,
                deliveryPersonName = deliveryUser.name,
                orderStatus = OrderStatuses.OUT_FOR_DELIVERY,
                updatedAt = System.currentTimeMillis(),
            )
            orderDao.updateOrder(updatedOrder)
            pushes.add { rtdb.pushOrder(updatedOrder) }
            val emptyInfo = if (order.emptyReturnBreakdown.isNotBlank()) "খালি ফেরত (একই ব্র্যান্ড): ${order.emptyReturnBreakdown}" else "খালি ফেরত: ${order.expectedEmptyReturn}"
            val notif = AppNotificationEntity(
                id = "ntf_${newId()}",
                targetRole = UserRoles.DELIVERY_MAN,
                targetUserId = deliveryUser.id,
                title = "নতুন ডেলিভারি • ${order.orderNumber}",
                message = "${order.customerName} (${order.area}) • $emptyInfo • COD ৳${order.codAmount.toInt()}",
                type = "DELIVERY",
                relatedId = orderId,
            )
            systemDao.insertNotification(notif)
            pushes.add { rtdb.pushNotification(notif) }
            notifyCustomerOrder(order, "ডেলিভারির জন্য বের হয়েছে", "${deliveryUser.name} আপনার অর্ডার ${order.orderNumber} নিয়ে আসছেন। ($emptyInfo)", pushes)
            recordAudit(actor, "ASSIGN_DELIVERY", "ORDER", orderId, "${deliveryUser.name} | $emptyInfo", pushes)
        }
        pushes.forEach { it() }
    }

    suspend fun requestCancellation(customer: AppUserEntity, orderId: String, reason: String): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val order = orderDao.getById(orderId) ?: error("Order not found")
            require(order.customerId == customer.id) { "Unauthorized" }
            require(order.orderStatus == OrderStatuses.PENDING || order.orderStatus == OrderStatuses.CONFIRMED || order.orderStatus == OrderStatuses.PROCESSING) {
                "Order already dispatched; cannot request cancellation"
            }
            val updatedOrder = order.copy(
                cancelRequested = true,
                cancelReason = reason.ifBlank { "Customer requested cancellation" },
                updatedAt = System.currentTimeMillis(),
            )
            orderDao.updateOrder(updatedOrder)
            pushes.add { rtdb.pushOrder(updatedOrder) }
            val notif = AppNotificationEntity(
                id = "ntf_${newId()}",
                targetRole = UserRoles.OWNER,
                title = "বাতিলের অনুরোধ • ${order.orderNumber}",
                message = "${customer.name}: $reason",
                type = "ORDER",
                relatedId = orderId,
            )
            systemDao.insertNotification(notif)
            pushes.add { rtdb.pushNotification(notif) }
        }
        pushes.forEach { it() }
    }

    suspend fun cancelOrder(actor: AppUserEntity, orderId: String, reason: String): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val order = orderDao.getById(orderId) ?: error("Order not found")
            cancelOrderInternal(actor, order, reason, pushes)
        }
        pushes.forEach { it() }
    }

    private suspend fun cancelOrderInternal(
        actor: AppUserEntity,
        order: OnlineOrderEntity,
        reason: String,
        pushes: MutableList<() -> Unit>,
    ) {
        require(order.orderStatus != OrderStatuses.DELIVERED && order.orderStatus != OrderStatuses.CANCELLED) {
            "Order cannot be cancelled"
        }
        // Release reserved stock if it had been confirmed / processing / out for delivery
        if (order.orderStatus == OrderStatuses.CONFIRMED ||
            order.orderStatus == OrderStatuses.PROCESSING ||
            order.orderStatus == OrderStatuses.OUT_FOR_DELIVERY
        ) {
            val items = orderDao.getItemsForOrder(order.id)
            for (item in items) {
                val p = productDao.getById(item.productId) ?: continue
                val nextReserved = (p.reservedStock - item.qty).coerceAtLeast(0)
                val updatedP = p.copy(reservedStock = nextReserved, updatedAt = System.currentTimeMillis())
                productDao.upsert(updatedP)
                pushes.add { rtdb.pushProduct(updatedP) }
                val mov = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = p.id,
                    productName = p.name,
                    brandName = p.brandName,
                    weightKg = p.weightKg,
                    movementType = "RELEASE",
                    bucket = "RESERVED",
                    delta = -item.qty,
                    balanceAfter = nextReserved,
                    sourceType = "ORDER_CANCELLED",
                    sourceId = order.orderNumber,
                    note = reason,
                    createdBy = actor.name,
                )
                stockDao.insert(mov)
                pushes.add { rtdb.pushStockMovement(mov) }
            }
        }
        val updatedOrder = order.copy(
            orderStatus = OrderStatuses.CANCELLED,
            cancelRequested = false,
            cancelReason = reason,
            updatedAt = System.currentTimeMillis(),
        )
        orderDao.updateOrder(updatedOrder)
        pushes.add { rtdb.pushOrder(updatedOrder) }
        notifyCustomerOrder(order, "অর্ডার বাতিল হয়েছে", "${order.orderNumber} বাতিল করা হয়েছে। কারণ: $reason", pushes)
        recordAudit(actor, "CANCEL_ORDER", "ORDER", order.id, reason, pushes)
        enqueueSync("ORDER", order.id, "CANCEL", order.orderNumber)
    }

    suspend fun deleteOrder(actor: AppUserEntity, order: OnlineOrderEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val current = orderDao.getById(order.id) ?: order
            val items = orderDao.getItemsForOrder(current.id)
            if (current.orderStatus == OrderStatuses.CONFIRMED ||
                current.orderStatus == OrderStatuses.PROCESSING ||
                current.orderStatus == OrderStatuses.OUT_FOR_DELIVERY
            ) {
                for (item in items) {
                    val p = productDao.getById(item.productId) ?: continue
                    val nextReserved = (p.reservedStock - item.qty).coerceAtLeast(0)
                    val updatedP = p.copy(reservedStock = nextReserved, updatedAt = System.currentTimeMillis())
                    productDao.upsert(updatedP)
                    pushes.add { rtdb.pushProduct(updatedP) }
                }
            }
            deleteCashByRef(current.orderNumber, pushes)
            orderDao.deleteItemsByOrderId(current.id)
            items.forEach { item -> pushes.add { rtdb.deleteOrderItem(item.id) } }
            orderDao.deleteById(current.id)
            recordAudit(actor, "DELETE_ORDER", "ORDER", current.id, current.orderNumber, pushes)
            enqueueSync("ORDER", current.id, "DELETE", current.orderNumber)
        }
        rtdb.deleteOrderAwait(order.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    // ---- Delivery Completion + Physical Empty Return + COD Collection ----

    suspend fun completeDelivery(
        actor: AppUserEntity,
        orderId: String,
        actualEmptyReceived: Int,
        cashCollected: Double,
        deliveryResult: String, // COMPLETED, PARTIAL, FAILED
        notes: String,
    ): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val order = orderDao.getById(orderId) ?: error("Order not found")
            require(order.orderStatus != OrderStatuses.DELIVERED && order.orderStatus != OrderStatuses.CANCELLED) {
                "Order already finalized"
            }
            if (deliveryResult == DeliveryResults.FAILED) {
                val updatedOrder = order.copy(
                    deliveryResult = DeliveryResults.FAILED,
                    deliveryNotes = notes,
                    updatedAt = System.currentTimeMillis(),
                )
                orderDao.updateOrder(updatedOrder)
                pushes.add { rtdb.pushOrder(updatedOrder) }
                val notif = AppNotificationEntity(
                    id = "ntf_${newId()}",
                    targetRole = UserRoles.OWNER,
                    title = "ডেলিভারি ব্যর্থ • ${order.orderNumber}",
                    message = "${actor.name}: $notes",
                    type = "DELIVERY",
                    relatedId = orderId,
                )
                systemDao.insertNotification(notif)
                pushes.add { rtdb.pushNotification(notif) }
                return@withTransaction
            }

            val items = orderDao.getItemsForOrder(orderId)
            val safeActualEmpty = actualEmptyReceived.coerceIn(0, order.expectedEmptyReturn)
            val missingEmpty = (order.expectedEmptyReturn - safeActualEmpty).coerceAtLeast(0)
            val safeCash = cashCollected.coerceAtLeast(0.0)
            val newPayStatus = when {
                safeCash >= order.codAmount -> PaymentStatuses.PAID
                safeCash > 0.0 -> PaymentStatuses.PARTIALLY_PAID
                else -> PaymentStatuses.UNPAID
            }
            val outstandingCod = (order.codAmount - safeCash).coerceAtLeast(0.0)

            // Distribute physically received SAME-BRAND empty stock ONLY (never add missing empties!)
            var remainingEmptyToDistribute = safeActualEmpty
            var newCylHeldTotal = 0
            for (item in items) {
                val p = productDao.getById(item.productId) ?: continue
                val exchangeForItem = if (item.isNewCylinder) 0 else item.qty
                val receivedForItem = remainingEmptyToDistribute.coerceAtMost(exchangeForItem)
                remainingEmptyToDistribute -= receivedForItem
                // Outright new cylinder orders are non-refundable sales; only missing exchange returns increase held count.
                val heldForItem = if (item.isNewCylinder) 0 else (item.qty - receivedForItem).coerceAtLeast(0)
                newCylHeldTotal += heldForItem

                val nextFilled = (p.filledStock - item.qty).coerceAtLeast(0)
                val nextReserved = (p.reservedStock - item.qty).coerceAtLeast(0)
                val nextEmpty = p.emptyStock + receivedForItem // ONLY physically received same-brand!
                val nextHeld = p.customerHeldStock + heldForItem

                val updatedP = p.copy(
                    filledStock = nextFilled,
                    reservedStock = nextReserved,
                    emptyStock = nextEmpty,
                    customerHeldStock = nextHeld,
                    updatedAt = System.currentTimeMillis(),
                )
                productDao.upsert(updatedP)
                pushes.add { rtdb.pushProduct(updatedP) }
                val movFilled = StockMovementEntity(
                    id = "mov_${newId()}",
                    productId = p.id,
                    productName = p.name,
                    brandName = p.brandName,
                    weightKg = p.weightKg,
                    movementType = "DELIVERY",
                    bucket = "FILLED",
                    delta = -item.qty,
                    balanceAfter = nextFilled,
                    sourceType = "ONLINE_ORDER",
                    sourceId = order.orderNumber,
                    note = "Delivered by ${actor.name}",
                    createdBy = actor.name,
                )
                stockDao.insert(movFilled)
                pushes.add { rtdb.pushStockMovement(movFilled) }
                if (receivedForItem > 0) {
                    val movEmpty = StockMovementEntity(
                        id = "mov_${newId()}",
                        productId = p.id,
                        productName = p.name,
                        brandName = p.brandName,
                        weightKg = p.weightKg,
                        movementType = "EMPTY_RETURN",
                        bucket = "EMPTY",
                        delta = receivedForItem,
                        balanceAfter = nextEmpty,
                        sourceType = "ONLINE_ORDER",
                        sourceId = order.orderNumber,
                        note = "Same-brand empty (${p.brandName} ${p.weightKg}KG) collected by ${actor.name}",
                        createdBy = actor.name,
                    )
                    stockDao.insert(movEmpty)
                    pushes.add { rtdb.pushStockMovement(movEmpty) }
                }
                checkLowStockNotification(updatedP, pushes)
            }

            // Customer ledger, deposit separation, due balance
            val cust = customerDao.getById(order.customerId)
            if (cust != null) {
                val nextHeld = cust.cylindersHeld + newCylHeldTotal
                val updatedCust = cust.copy(
                    currentDue = cust.currentDue + outstandingCod,
                    depositBalance = cust.depositBalance + order.depositAmount,
                    cylindersHeld = nextHeld,
                )
                customerDao.upsert(updatedCust)
                pushes.add { rtdb.pushCustomer(updatedCust) }
                if (newCylHeldTotal > 0) {
                    val cl = CylinderLedgerEntity(
                        id = "cl_${newId()}",
                        customerId = cust.id,
                        customerName = cust.name,
                        referenceId = order.orderNumber,
                        movementType = "MISSING_EXCEPTION",
                        qtyChange = newCylHeldTotal,
                        balanceAfter = nextHeld,
                        note = "Missing $missingEmpty same-brand empty cylinder(s) [${order.emptyReturnBreakdown}]",
                    )
                    financeDao.insertCylinderLedger(cl)
                    pushes.add { rtdb.pushCylinderLedger(cl) }
                }
                if (order.depositAmount > 0) {
                    val dep = DepositEntity(
                        id = "dep_${newId()}",
                        customerId = cust.id,
                        customerName = cust.name,
                        referenceId = order.orderNumber,
                        type = "RECEIVED",
                        amount = order.depositAmount,
                        cylinderQty = items.filter { it.isNewCylinder }.sumOf { it.qty },
                        note = "Online new cylinder deposit",
                        createdBy = actor.name,
                    )
                    financeDao.insertDeposit(dep)
                    pushes.add { rtdb.pushDeposit(dep) }
                }
            }

            val finalBreakdown = order.emptyReturnBreakdown.ifBlank { formatBrandEmptyBreakdownFromItems(items) }
            val updatedOrder = order.copy(
                actualEmptyReceived = safeActualEmpty,
                missingEmptyQuantity = missingEmpty,
                emptyReturnBreakdown = finalBreakdown,
                codCollected = safeCash,
                paymentStatus = newPayStatus,
                orderStatus = OrderStatuses.DELIVERED,
                deliveryResult = deliveryResult,
                deliveryNotes = notes,
                updatedAt = System.currentTimeMillis(),
            )
            orderDao.updateOrder(updatedOrder)
            pushes.add { rtdb.pushOrder(updatedOrder) }

            // Record COD Cash Book entry
            if (safeCash > 0) {
                val depPart = order.depositAmount.coerceAtMost(safeCash)
                val gasPart = (safeCash - depPart).coerceAtLeast(0.0)
                if (gasPart > 0) {
                    val cash = CashTransactionEntity(
                        id = "cash_${newId()}",
                        type = "COD",
                        direction = "IN",
                        amount = gasPart,
                        referenceId = order.orderNumber,
                        description = "COD collected by ${actor.name}",
                        createdBy = actor.name,
                    )
                    financeDao.insertCashTransaction(cash)
                    pushes.add { rtdb.pushCashTx(cash) }
                }
                if (depPart > 0) {
                    val cash = CashTransactionEntity(
                        id = "cash_${newId()}",
                        type = "DEPOSIT_IN",
                        direction = "IN",
                        amount = depPart,
                        referenceId = order.orderNumber,
                        description = "COD deposit liability (${order.orderNumber})",
                        createdBy = actor.name,
                    )
                    financeDao.insertCashTransaction(cash)
                    pushes.add { rtdb.pushCashTx(cash) }
                }
            }

            if (missingEmpty > 0) {
                val notif = AppNotificationEntity(
                    id = "ntf_${newId()}",
                    targetRole = UserRoles.OWNER,
                    title = "EMPTY_RETURN_EXCEPTION • ${order.orderNumber}",
                    message = "প্রত্যাশিত ${order.expectedEmptyReturn} ($finalBreakdown), প্রাপ্ত $safeActualEmpty। ঘাটতি: $missingEmpty টি!",
                    type = "EXCEPTION",
                    relatedId = orderId,
                )
                systemDao.insertNotification(notif)
                pushes.add { rtdb.pushNotification(notif) }
            }
            if (outstandingCod > 0) {
                val notif = AppNotificationEntity(
                    id = "ntf_${newId()}",
                    targetRole = UserRoles.OWNER,
                    title = "COD বাকি • ${order.orderNumber}",
                    message = "সংগ্রহ: ৳${safeCash.toInt()} / মোট: ৳${order.codAmount.toInt()}। বাকি: ৳${outstandingCod.toInt()}",
                    type = "COD",
                    relatedId = orderId,
                )
                systemDao.insertNotification(notif)
                pushes.add { rtdb.pushNotification(notif) }
            }
            notifyCustomerOrder(order, "ডেলিভারি সম্পন্ন", "${order.orderNumber} ডেলিভারি হয়েছে। একই ব্র্যান্ডের খালি ফেরত: $safeActualEmpty টি, নগদ প্রদান: ৳${safeCash.toInt()}", pushes)
            recordAudit(actor, "COMPLETE_DELIVERY", "ORDER", orderId, "empty=$safeActualEmpty/${order.expectedEmptyReturn} [$finalBreakdown] cash=৳$safeCash", pushes)
            enqueueSync("ORDER", orderId, "DELIVER", "${order.orderNumber} cash=$safeCash empty=$safeActualEmpty")
        }
        pushes.forEach { it() }
    }

    suspend fun verifyCodCollection(actor: AppUserEntity, orderId: String): Result<Unit> = runCatching {
        val order = orderDao.getById(orderId) ?: error("Order not found")
        val updated = order.copy(codVerified = true, updatedAt = System.currentTimeMillis())
        orderDao.updateOrder(updated)
        val pushes = mutableListOf<() -> Unit>()
        recordAudit(actor, "VERIFY_COD", "ORDER", orderId, "${order.orderNumber} ৳${order.codCollected}", pushes)
        rtdb.pushOrder(updated)
        pushes.forEach { it() }
    }

    suspend fun markExceptionReviewed(actor: AppUserEntity, orderId: String): Result<Unit> = runCatching {
        val order = orderDao.getById(orderId) ?: error("Order not found")
        val updated = order.copy(exceptionReviewed = true, updatedAt = System.currentTimeMillis())
        orderDao.updateOrder(updated)
        val pushes = mutableListOf<() -> Unit>()
        recordAudit(actor, "REVIEW_EMPTY_EXCEPTION", "ORDER", orderId, order.orderNumber, pushes)
        rtdb.pushOrder(updated)
        pushes.forEach { it() }
    }

    // ---- Expenses, Dues, Deposits ----

    suspend fun recordExpense(
        actor: AppUserEntity,
        category: String,
        amount: Double,
        description: String,
        paymentMethod: String,
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        val pushes = mutableListOf<() -> Unit>()
        var savedExp: ExpenseEntity? = null
        db.withTransaction {
            val id = "exp_${newId()}"
            val exp = ExpenseEntity(
                id = id,
                category = category,
                amount = amount,
                description = description.trim(),
                paymentMethod = paymentMethod,
                createdBy = actor.name,
            )
            financeDao.insertExpense(exp)
            savedExp = exp
            val cash = CashTransactionEntity(
                id = "cash_${newId()}",
                type = "EXPENSE",
                direction = "OUT",
                amount = amount,
                referenceId = id,
                description = "$category: $description",
                createdBy = actor.name,
            )
            financeDao.insertCashTransaction(cash)
            pushes.add { rtdb.pushCashTx(cash) }
            recordAudit(actor, "ADD_EXPENSE", "EXPENSE", id, "$category ৳$amount", pushes)
            enqueueSync("EXPENSE", id, "CREATE", "$category ৳$amount")
        }
        savedExp?.let { rtdb.pushExpenseAwait(it).throwIfPermissionDenied() }
        pushes.forEach { it() }
    }

    suspend fun updateExpense(actor: AppUserEntity, expense: ExpenseEntity): Result<Unit> = runCatching {
        require(expense.amount > 0) { "Amount must be greater than zero" }
        val clean = expense.copy(description = expense.description.trim())
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            financeDao.insertExpense(clean)
            deleteCashByRef(clean.id, pushes)
            val cash = CashTransactionEntity(
                id = "cash_${newId()}",
                type = "EXPENSE",
                direction = "OUT",
                amount = clean.amount,
                referenceId = clean.id,
                description = "${clean.category}: ${clean.description}",
                createdBy = actor.name,
            )
            financeDao.insertCashTransaction(cash)
            pushes.add { rtdb.pushCashTx(cash) }
            recordAudit(actor, "UPDATE_EXPENSE", "EXPENSE", clean.id, "${clean.category} ৳${clean.amount}", pushes)
            enqueueSync("EXPENSE", clean.id, "UPDATE", "${clean.category} ৳${clean.amount}")
        }
        rtdb.pushExpenseAwait(clean).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun deleteExpense(actor: AppUserEntity, expense: ExpenseEntity): Result<Unit> = runCatching {
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            deleteCashByRef(expense.id, pushes)
            financeDao.deleteExpenseById(expense.id)
            recordAudit(actor, "DELETE_EXPENSE", "EXPENSE", expense.id, "${expense.category} ৳${expense.amount}", pushes)
            enqueueSync("EXPENSE", expense.id, "DELETE", expense.category)
        }
        rtdb.deleteExpenseAwait(expense.id).throwIfPermissionDenied()
        pushes.forEach { it() }
    }

    suspend fun collectDue(
        actor: AppUserEntity,
        partyType: String, // CUSTOMER, SUPPLIER
        partyId: String,
        amount: Double,
        paymentMethod: String,
        note: String,
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val id = "due_${newId()}"
            if (partyType == "CUSTOMER") {
                val c = customerDao.getById(partyId) ?: error("Customer not found")
                val updatedC = c.copy(currentDue = (c.currentDue - amount).coerceAtLeast(0.0))
                customerDao.upsert(updatedC)
                pushes.add { rtdb.pushCustomer(updatedC) }
                val due = DueCollectionEntity(id, "CUSTOMER", c.id, c.name, amount, paymentMethod, note, actor.name)
                financeDao.insertDueCollection(due)
                pushes.add { rtdb.pushDueCollection(due) }
                val cash = CashTransactionEntity("cash_${newId()}", "DUE_COLLECTION", "IN", amount, id, "Due from ${c.name}", actor.name)
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
                recordAudit(actor, "CUSTOMER_DUE_COLLECTION", "CUSTOMER", c.id, "৳$amount", pushes)
            } else {
                val s = supplierDao.getById(partyId) ?: error("Supplier not found")
                val updatedS = s.copy(totalPaid = s.totalPaid + amount, currentDue = (s.currentDue - amount).coerceAtLeast(0.0))
                supplierDao.upsert(updatedS)
                pushes.add { rtdb.pushSupplier(updatedS) }
                val due = DueCollectionEntity(id, "SUPPLIER", s.id, s.name, amount, paymentMethod, note, actor.name)
                financeDao.insertDueCollection(due)
                pushes.add { rtdb.pushDueCollection(due) }
                val cash = CashTransactionEntity("cash_${newId()}", "SUPPLIER_PAYMENT", "OUT", amount, id, "Paid ${s.name}", actor.name)
                financeDao.insertCashTransaction(cash)
                pushes.add { rtdb.pushCashTx(cash) }
                recordAudit(actor, "SUPPLIER_PAYMENT", "SUPPLIER", s.id, "৳$amount", pushes)
            }
        }
        pushes.forEach { it() }
    }

    suspend fun recordDepositAdjustment(
        actor: AppUserEntity,
        customerId: String,
        type: String, // RECEIVED, REFUNDED, ADJUSTMENT
        amount: Double,
        cylinderQty: Int,
        note: String,
    ): Result<Unit> = runCatching {
        require(amount > 0) { "Amount must be greater than zero" }
        val pushes = mutableListOf<() -> Unit>()
        db.withTransaction {
            val c = customerDao.getById(customerId) ?: error("Customer not found")
            val deltaAmount = if (type == "REFUNDED") -amount else amount
            val deltaCyl = if (type == "REFUNDED") -cylinderQty else cylinderQty
            val nextBalance = (c.depositBalance + deltaAmount).coerceAtLeast(0.0)
            val nextHeld = (c.cylindersHeld + deltaCyl).coerceAtLeast(0)
            val updatedC = c.copy(depositBalance = nextBalance, cylindersHeld = nextHeld)
            customerDao.upsert(updatedC)
            pushes.add { rtdb.pushCustomer(updatedC) }
            val id = "dep_${newId()}"
            val dep = DepositEntity(id, c.id, c.name, id, type, amount, cylinderQty, note, actor.name)
            financeDao.insertDeposit(dep)
            pushes.add { rtdb.pushDeposit(dep) }
            val cash = CashTransactionEntity(
                id = "cash_${newId()}",
                type = if (type == "REFUNDED") "DEPOSIT_REFUND" else "DEPOSIT_IN",
                direction = if (type == "REFUNDED") "OUT" else "IN",
                amount = amount,
                referenceId = id,
                description = "Deposit $type: ${c.name}",
                createdBy = actor.name,
            )
            financeDao.insertCashTransaction(cash)
            pushes.add { rtdb.pushCashTx(cash) }
            recordAudit(actor, "DEPOSIT_$type", "CUSTOMER", c.id, "৳$amount ($cylinderQty cyl)", pushes)
        }
        pushes.forEach { it() }
    }

    // ---- Sync & Notifications ----

    suspend fun processPendingSyncQueue() {
        // Refresh real-time Firebase connection & force pull without auto-uploading local defaults
        rtdb.refreshOnline()
        rtdb.pullAllNow(force = true)
        systemDao.markAllSynced()
    }

    suspend fun refreshFromServer() {
        rtdb.refreshOnline()
        rtdb.pullAllNow(force = true)
    }

    suspend fun markNotificationRead(id: String) = systemDao.markNotificationRead(id)
    suspend fun markAllNotificationsRead() = systemDao.markAllNotificationsRead()

    private suspend fun checkLowStockNotification(product: ProductEntity, pushes: MutableList<() -> Unit>) {
        if (product.availableOnlineStock <= product.lowStockAlert) {
            val notif = AppNotificationEntity(
                id = "ntf_${newId()}",
                targetRole = UserRoles.OWNER,
                title = "লো স্টক সতর্কতা • ${product.brandName} ${product.weightKg}KG",
                message = "বর্তমান বিক্রয়যোগ্য স্টক মাত্র ${product.availableOnlineStock} টি (লিমিট: ${product.lowStockAlert})।",
                type = "LOW_STOCK",
                relatedId = product.id,
            )
            systemDao.insertNotification(notif)
            pushes.add { rtdb.pushNotification(notif) }
        }
    }

    private suspend fun notifyCustomerOrder(
        order: OnlineOrderEntity,
        title: String,
        message: String,
        pushes: MutableList<() -> Unit>,
    ) {
        val notif = AppNotificationEntity(
            id = "ntf_${newId()}",
            targetRole = UserRoles.CUSTOMER,
            targetUserId = order.customerId,
            title = title,
            message = message,
            type = "ORDER",
            relatedId = order.id,
        )
        systemDao.insertNotification(notif)
        pushes.add { rtdb.pushNotification(notif) }
    }

    private suspend fun enqueueSync(entityType: String, entityId: String, action: String, summary: String) {
        val status = if (rtdb.status.value == RtdbStatus.CONNECTED) "SYNCED" else "PENDING"
        systemDao.upsertSync(
            SyncQueueEntity(
                id = "syn_${newId()}",
                entityType = entityType,
                entityId = entityId,
                action = action,
                payloadSummary = summary,
                status = status,
            )
        )
    }

    private suspend fun recordAudit(
        actor: AppUserEntity,
        action: String,
        targetType: String,
        targetId: String,
        details: String,
        pushes: MutableList<() -> Unit>,
    ) {
        val audit = AuditLogEntity(
            id = "aud_${newId()}",
            actorId = actor.id,
            actorName = actor.name,
            actorRole = actor.role,
            action = action,
            targetType = targetType,
            targetId = targetId,
            details = details,
        )
        systemDao.insertAuditLog(audit)
        pushes.add { rtdb.pushAudit(audit) }
    }
}
