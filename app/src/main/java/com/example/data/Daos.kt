package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShopSettingsDao {
    @Query("SELECT * FROM shop_settings WHERE shopId = 'default_shop' LIMIT 1")
    fun observeSettings(): Flow<ShopSettingsEntity?>

    @Query("SELECT * FROM shop_settings WHERE shopId = 'default_shop' LIMIT 1")
    suspend fun getSettings(): ShopSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: ShopSettingsEntity)
}

@Dao
interface AppUserDao {
    @Query("SELECT * FROM app_users ORDER BY createdAt ASC")
    fun observeAllUsers(): Flow<List<AppUserEntity>>

    @Query("SELECT * FROM app_users ORDER BY createdAt ASC")
    suspend fun getAll(): List<AppUserEntity>

    @Query("SELECT * FROM app_users WHERE role = :role AND isActive = 1 ORDER BY name ASC")
    fun observeByRole(role: String): Flow<List<AppUserEntity>>

    @Query("SELECT * FROM app_users WHERE phone = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): AppUserEntity?

    @Query("SELECT * FROM app_users WHERE email = :email AND email != '' LIMIT 1")
    suspend fun findByEmail(email: String): AppUserEntity?

    @Query("SELECT * FROM app_users WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): AppUserEntity?

    @Query("SELECT COUNT(*) FROM app_users")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: AppUserEntity)

    @Update
    suspend fun update(user: AppUserEntity)

    @Query("DELETE FROM app_users WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BrandDao {
    @Query("SELECT * FROM brands ORDER BY name ASC")
    fun observeAll(): Flow<List<BrandEntity>>

    @Query("SELECT * FROM brands ORDER BY name ASC")
    suspend fun getAll(): List<BrandEntity>

    @Query("SELECT COUNT(*) FROM brands")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(brand: BrandEntity)

    @Query("DELETE FROM brands WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY brandName ASC, weightKg ASC")
    fun observeAll(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY brandName ASC, weightKg ASC")
    suspend fun getAll(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE isActive = 1 AND isOnlineAvailable = 1 ORDER BY brandName ASC, weightKg ASC")
    fun observeOnlineAvailable(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProductEntity?

    @Query("SELECT COUNT(*) FROM products WHERE brandId = :brandId")
    suspend fun countByBrand(brandId: String): Int

    @Query("SELECT COUNT(*) FROM products")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface StockMovementDao {
    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 200")
    suspend fun getAll(): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(movement: StockMovementEntity)

    @Query("DELETE FROM stock_movements WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY name ASC")
    fun observeAll(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers ORDER BY name ASC")
    suspend fun getAll(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SupplierEntity?

    @Query("SELECT COUNT(*) FROM suppliers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(supplier: SupplierEntity)

    @Query("DELETE FROM suppliers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PurchaseDao {
    @Query("SELECT * FROM purchases ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases ORDER BY createdAt DESC")
    suspend fun getAll(): List<PurchaseEntity>

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PurchaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(purchase: PurchaseEntity)

    @Query("DELETE FROM purchases WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY name ASC")
    suspend fun getAll(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): CustomerEntity?

    @Query("SELECT COUNT(*) FROM customers")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: CustomerEntity)

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CustomerAddressDao {
    @Query("SELECT * FROM customer_addresses WHERE customerId = :customerId ORDER BY isDefault DESC")
    fun observeByCustomer(customerId: String): Flow<List<CustomerAddressEntity>>

    @Query("SELECT * FROM customer_addresses")
    suspend fun getAll(): List<CustomerAddressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(address: CustomerAddressEntity)

    @Query("DELETE FROM customer_addresses WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales ORDER BY createdAt DESC")
    suspend fun getAll(): List<SaleEntity>

    @Query("SELECT * FROM sales WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SaleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(sale: SaleEntity)

    @Query("DELETE FROM sales WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface OnlineOrderDao {
    @Query("SELECT * FROM online_orders ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<OnlineOrderEntity>>

    @Query("SELECT * FROM online_orders WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeByCustomer(customerId: String): Flow<List<OnlineOrderEntity>>

    @Query("SELECT * FROM online_orders WHERE deliveryPersonId = :deliveryPersonId ORDER BY createdAt DESC")
    fun observeByDeliveryPerson(deliveryPersonId: String): Flow<List<OnlineOrderEntity>>

    @Query("SELECT * FROM online_orders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OnlineOrderEntity?

    @Query("SELECT * FROM online_orders WHERE clientRequestId = :reqId LIMIT 1")
    suspend fun findByClientRequestId(reqId: String): OnlineOrderEntity?

    @Query("SELECT * FROM order_items")
    fun observeAllItems(): Flow<List<OrderItemEntity>>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId")
    suspend fun getItemsForOrder(orderId: String): List<OrderItemEntity>

    @Query("SELECT * FROM online_orders ORDER BY createdAt DESC")
    suspend fun getAllOrders(): List<OnlineOrderEntity>

    @Query("SELECT * FROM order_items")
    suspend fun getAllItems(): List<OrderItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrder(order: OnlineOrderEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOrder(order: OnlineOrderEntity)

    @Update
    suspend fun updateOrder(order: OnlineOrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<OrderItemEntity>)

    @Query("DELETE FROM online_orders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM order_items WHERE orderId = :orderId")
    suspend fun deleteItemsByOrderId(orderId: String)

    @Query("DELETE FROM order_items WHERE id = :id")
    suspend fun deleteItemById(id: String)
}

@Dao
interface FinanceDao {
    @Query("SELECT * FROM customer_cylinder_ledger ORDER BY createdAt DESC LIMIT 300")
    fun observeCylinderLedger(): Flow<List<CylinderLedgerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCylinderLedger(entry: CylinderLedgerEntity)

    @Query("SELECT * FROM deposits ORDER BY createdAt DESC")
    fun observeDeposits(): Flow<List<DepositEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeposit(deposit: DepositEntity)

    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("SELECT * FROM due_collections ORDER BY createdAt DESC")
    fun observeDueCollections(): Flow<List<DueCollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDueCollection(due: DueCollectionEntity)

    @Query("SELECT * FROM cash_transactions ORDER BY createdAt DESC")
    fun observeCashTransactions(): Flow<List<CashTransactionEntity>>

    @Query("SELECT * FROM customer_cylinder_ledger ORDER BY createdAt DESC LIMIT 300")
    suspend fun getAllCylinderLedger(): List<CylinderLedgerEntity>

    @Query("SELECT * FROM deposits ORDER BY createdAt DESC")
    suspend fun getAllDeposits(): List<DepositEntity>

    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    suspend fun getAllExpenses(): List<ExpenseEntity>

    @Query("SELECT * FROM due_collections ORDER BY createdAt DESC")
    suspend fun getAllDueCollections(): List<DueCollectionEntity>

    @Query("SELECT * FROM cash_transactions ORDER BY createdAt DESC")
    suspend fun getAllCashTransactions(): List<CashTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashTransaction(tx: CashTransactionEntity)

    @Query("DELETE FROM customer_cylinder_ledger WHERE id = :id")
    suspend fun deleteCylinderLedgerById(id: String)

    @Query("DELETE FROM deposits WHERE id = :id")
    suspend fun deleteDepositById(id: String)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: String)

    @Query("DELETE FROM due_collections WHERE id = :id")
    suspend fun deleteDueCollectionById(id: String)

    @Query("DELETE FROM cash_transactions WHERE id = :id")
    suspend fun deleteCashTransactionById(id: String)

    @Query("DELETE FROM cash_transactions WHERE referenceId = :referenceId")
    suspend fun deleteCashByReferenceId(referenceId: String)
}

@Dao
interface SystemDao {
    @Query("SELECT * FROM sync_queue ORDER BY createdAt DESC LIMIT 200")
    fun observeSyncQueue(): Flow<List<SyncQueueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSync(entry: SyncQueueEntity)

    @Query("UPDATE sync_queue SET status = 'SYNCED' WHERE status = 'PENDING'")
    suspend fun markAllSynced()

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 100")
    fun observeNotifications(): Flow<List<AppNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: AppNotificationEntity)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markNotificationRead(id: String)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllNotificationsRead()

    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 100")
    suspend fun getAllNotifications(): List<AppNotificationEntity>

    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
    suspend fun getAllAuditLogs(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("DELETE FROM notifications WHERE id = :id")
    suspend fun deleteNotificationById(id: String)

    @Query("DELETE FROM audit_logs WHERE id = :id")
    suspend fun deleteAuditLogById(id: String)
}
