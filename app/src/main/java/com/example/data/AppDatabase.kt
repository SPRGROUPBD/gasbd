package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ShopSettingsEntity::class,
        AppUserEntity::class,
        BrandEntity::class,
        ProductEntity::class,
        StockMovementEntity::class,
        SupplierEntity::class,
        PurchaseEntity::class,
        CustomerEntity::class,
        CustomerAddressEntity::class,
        SaleEntity::class,
        OnlineOrderEntity::class,
        OrderItemEntity::class,
        CylinderLedgerEntity::class,
        DepositEntity::class,
        ExpenseEntity::class,
        DueCollectionEntity::class,
        CashTransactionEntity::class,
        SyncQueueEntity::class,
        AppNotificationEntity::class,
        AuditLogEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shopSettingsDao(): ShopSettingsDao
    abstract fun appUserDao(): AppUserDao
    abstract fun brandDao(): BrandDao
    abstract fun productDao(): ProductDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun supplierDao(): SupplierDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun customerDao(): CustomerDao
    abstract fun customerAddressDao(): CustomerAddressDao
    abstract fun saleDao(): SaleDao
    abstract fun onlineOrderDao(): OnlineOrderDao
    abstract fun financeDao(): FinanceDao
    abstract fun systemDao(): SystemDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gas_manager_bd.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
