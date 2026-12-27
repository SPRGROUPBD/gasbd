package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object UserRoles {
    const val OWNER = "OWNER"
    const val MANAGER = "MANAGER"
    const val SALESMAN = "SALESMAN"
    const val DELIVERY_MAN = "DELIVERY_MAN"
    const val CUSTOMER = "CUSTOMER"
}

object OrderStatuses {
    const val PENDING = "PENDING"
    const val CONFIRMED = "CONFIRMED"
    const val PROCESSING = "PROCESSING"
    const val OUT_FOR_DELIVERY = "OUT_FOR_DELIVERY"
    const val DELIVERED = "DELIVERED"
    const val CANCELLED = "CANCELLED"
}

object PaymentStatuses {
    const val UNPAID = "UNPAID"
    const val PAID = "PAID"
    const val PARTIALLY_PAID = "PARTIALLY_PAID"
    const val REFUND_PENDING = "REFUND_PENDING"
    const val REFUNDED = "REFUNDED"
}

object DeliveryResults {
    const val COMPLETED = "COMPLETED"
    const val PARTIAL = "PARTIAL"
    const val FAILED = "FAILED"
}

object DeliveryOptions {
    const val HOME_2KM = "HOME_2KM"
    const val HOME_3KM = "HOME_3KM"
    const val STORE_PICKUP = "STORE_PICKUP"

    fun label(option: String, isBengali: Boolean): String = when (option) {
        HOME_3KM -> if (isBengali) "হোম ডেলিভারি (৩ কিমি)" else "Home Delivery (3 KM)"
        STORE_PICKUP -> if (isBengali) "স্টোর পিকআপ (ফ্রি)" else "Store Pickup (Free)"
        else -> if (isBengali) "হোম ডেলিভারি (২ কিমি)" else "Home Delivery (2 KM)"
    }
}

@Entity(tableName = "shop_settings")
data class ShopSettingsEntity(
    @PrimaryKey val shopId: String = "default_shop",
    val shopName: String = "গ্যাস ম্যানেজার বিডি",
    val shopNameEn: String = "Gas Manager BD",
    val address: String = "মিরপুর ১০, ঢাকা-১২১৬, বাংলাদেশ",
    val phone: String = "01700-000000",
    val supportPhone: String = "01700-000000",
    val serviceAreasCsv: String = "Mirpur,Pallabi,Kazipara,Shewrapara,Uttara,Dhanmondi",
    val deliveryCharge: Double = 30.0,
    val deliveryCharge2Km: Double = 30.0,
    val deliveryCharge3Km: Double = 50.0,
    val storeLat: Double = 0.0,
    val storeLng: Double = 0.0,
    val minOrderQty: Int = 1,
    val openingHours: String = "8:00 AM - 10:00 PM",
    val defaultDepositAmount: Double = 1400.0,
    val cancellationPolicy: String = "ডেলিভারি বের হওয়ার আগে বাতিলের অনুরোধ করা যাবে। অ্যাডমিন অনুমোদনের পর বাতিল কার্যকর হবে।",
    val invoicePrefix: String = "GMB",
    val printerWidthMm: Int = 58,
    val printerName: String = "",
    val printerAddress: String = "",
    val autoPrintInvoice: Boolean = false,
    val offerBannerText: String = "ঢাকায় দ্রুত হোম ডেলিভারি • শুধুমাত্র ক্যাশ অন ডেলিভারি (COD)",
    val darkTheme: Boolean = false,
    val languageCode: String = "bn",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "app_users",
    indices = [Index(value = ["phone"], unique = true)]
)
data class AppUserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val email: String = "",
    val passwordHash: String,
    val role: String,
    val permissionsCsv: String = "ALL",
    val address: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "brands")
data class BrandEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: Long = 0xFF0D9488,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey val id: String,
    val brandId: String,
    val brandName: String,
    val name: String,
    val weightKg: Int,
    val purchasePrice: Double,
    val sellingPrice: Double,        // Exchange / Refill selling price (requires same-brand empty return)
    val newCylinderPrice: Double = 0.0, // Complete New Cylinder selling price (non-refundable, no empty return)
    val filledStock: Int,
    val emptyStock: Int,
    val damagedStock: Int = 0,
    val reservedStock: Int = 0,
    val customerHeldStock: Int = 0,
    val lowStockAlert: Int = 5,
    val imageUrl: String = "",
    val localImageKey: String = "teal",
    val isOnlineAvailable: Boolean = true,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val availableOnlineStock: Int get() = (filledStock - reservedStock).coerceAtLeast(0)
    val effectiveNewCylinderPrice: Double get() = if (newCylinderPrice > 0.0) newCylinderPrice else sellingPrice
}

@Entity(tableName = "stock_movements")
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val productName: String,
    val brandName: String,
    val weightKg: Int,
    val movementType: String, // STOCK_IN, STOCK_OUT, ADJUSTMENT, PURCHASE, SALE, RESERVE, RELEASE, DELIVERY, EMPTY_RETURN, DAMAGE
    val bucket: String,       // FILLED, EMPTY, DAMAGED, RESERVED, CUSTOMER_HELD
    val delta: Int,
    val balanceAfter: Int,
    val sourceType: String,
    val sourceId: String,
    val note: String,
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey val id: String,
    val name: String,
    val company: String,
    val phone: String,
    val address: String,
    val openingBalance: Double = 0.0,
    val totalPurchase: Double = 0.0,
    val totalPaid: Double = 0.0,
    val currentDue: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "purchases")
data class PurchaseEntity(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val supplierId: String,
    val supplierName: String,
    val productId: String,
    val brandName: String,
    val weightKg: Int,
    val filledQty: Int,
    val emptyQty: Int,
    val purchaseRate: Double,
    val transportCost: Double = 0.0,
    val otherCharges: Double = 0.0,
    val totalAmount: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val purchaseDate: Long = System.currentTimeMillis(),
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val address: String = "",
    val floor: String = "",
    val flatSide: String = "",
    val openingDue: Double = 0.0,
    val currentDue: Double = 0.0,
    val depositBalance: Double = 0.0,
    val cylindersHeld: Int = 0,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "customer_addresses")
data class CustomerAddressEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val recipientName: String,
    val phone: String,
    val district: String,
    val area: String,
    val fullAddress: String,
    val floor: String = "",
    val flatSide: String = "",
    val instructions: String = "",
    val isDefault: Boolean = false,
)

@Entity(tableName = "sales")
data class SaleEntity(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val saleType: String,    // WALK_IN, CUSTOMER, EXCHANGE, NEW_CYLINDER
    val paymentMode: String, // CASH, CREDIT
    val customerId: String?,
    val customerName: String,
    val customerPhone: String,
    val customerFloor: String = "",
    val customerFlat: String = "",
    val productId: String,
    val productName: String,
    val brandName: String,
    val weightKg: Int,
    val qty: Int,
    val unitPrice: Double,
    val unitCost: Double,
    val emptyReceived: Int,
    val depositAmount: Double = 0.0,
    val discount: Double = 0.0,
    val deliveryCharge: Double = 0.0,
    val totalAmount: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "online_orders",
    indices = [Index(value = ["clientRequestId"], unique = true)]
)
data class OnlineOrderEntity(
    @PrimaryKey val id: String,
    val orderNumber: String,
    val clientRequestId: String, // Guards against duplicate submissions
    val customerId: String,
    val customerName: String,
    val phone: String,
    val district: String,
    val area: String,
    val deliveryAddress: String,
    val customerFloor: String = "",
    val customerFlat: String = "",
    val deliveryInstructions: String = "",
    val expectedEmptyReturn: Int,
    val actualEmptyReceived: Int = 0,
    val missingEmptyQuantity: Int = 0,
    val emptyReturnBreakdown: String = "", // Exact brand & weight required e.g. "Bashundhara 12KG: 2"
    val isNewCylinderOrder: Boolean = false,
    val depositAmount: Double = 0.0,
    val deliveryOption: String = DeliveryOptions.HOME_2KM,
    val distanceKm: Double = -1.0,
    val deliveryCharge: Double = 0.0,
    val discount: Double = 0.0,
    val subtotal: Double = 0.0,
    val totalAmount: Double = 0.0,
    val codAmount: Double = 0.0,
    val codCollected: Double = 0.0,
    val codVerified: Boolean = false,
    val paymentMethod: String = "CASH_ON_DELIVERY",
    val paymentStatus: String = PaymentStatuses.UNPAID,
    val orderStatus: String = OrderStatuses.PENDING,
    val deliveryResult: String = "",
    val deliveryPersonId: String = "",
    val deliveryPersonName: String = "",
    val deliveryNotes: String = "",
    val cancelRequested: Boolean = false,
    val cancelReason: String = "",
    val exceptionReviewed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "order_items")
data class OrderItemEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val productId: String,
    val brandName: String,
    val productName: String,
    val weightKg: Int,
    val qty: Int,
    val unitPrice: Double,
    val unitCost: Double,
    val lineTotal: Double,
    val isNewCylinder: Boolean = false,
    val depositPerUnit: Double = 0.0,
)

@Entity(tableName = "customer_cylinder_ledger")
data class CylinderLedgerEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val customerName: String,
    val referenceId: String,
    val movementType: String, // DELIVERED_FILLED, RETURNED_EMPTY, MISSING_EXCEPTION, NEW_HELD, RETURNED_HELD
    val qtyChange: Int,
    val balanceAfter: Int,
    val note: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "deposits")
data class DepositEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val customerName: String,
    val referenceId: String,
    val type: String, // RECEIVED, REFUNDED, ADJUSTMENT
    val amount: Double,
    val cylinderQty: Int,
    val note: String,
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val category: String,
    val amount: Double,
    val description: String,
    val paymentMethod: String = "CASH",
    val createdBy: String,
    val expenseDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "due_collections")
data class DueCollectionEntity(
    @PrimaryKey val id: String,
    val partyType: String, // CUSTOMER, SUPPLIER
    val partyId: String,
    val partyName: String,
    val amount: Double,
    val paymentMethod: String = "CASH",
    val note: String = "",
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cash_transactions")
data class CashTransactionEntity(
    @PrimaryKey val id: String,
    val type: String,      // SALE, COD, DUE_COLLECTION, PURCHASE_PAYMENT, EXPENSE, SUPPLIER_PAYMENT, DEPOSIT_IN, DEPOSIT_REFUND
    val direction: String, // IN, OUT
    val amount: Double,
    val referenceId: String,
    val description: String,
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "sync_queue")
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val payloadSummary: String,
    val status: String = "PENDING", // PENDING, SYNCED, FAILED
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notifications")
data class AppNotificationEntity(
    @PrimaryKey val id: String,
    val targetRole: String, // OWNER, DELIVERY_MAN, CUSTOMER, ALL
    val targetUserId: String = "",
    val title: String,
    val message: String,
    val type: String,       // ORDER, EXCEPTION, LOW_STOCK, COD, DELIVERY, SYSTEM
    val relatedId: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val actorId: String,
    val actorName: String,
    val actorRole: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class CartItem(
    val product: ProductEntity,
    val qty: Int,
    val isNewCylinder: Boolean = false,
    val depositPerUnit: Double = 0.0,
) {
    /**
     * Mandatory automatic empty cylinder return rule:
     * Exchange items require exactly 1 same-brand empty cylinder per filled cylinder ordered (no money refund).
     * New Cylinder items are sold outright at newCylinderPrice with 0 empty returns and 0 refundable deposit.
     */
    val expectedEmptyReturn: Int get() = if (isNewCylinder) 0 else qty
    val requiredEmptyCylinderLabel: String get() = "${product.brandName} ${product.weightKg}KG"
    val unitPrice: Double get() = if (isNewCylinder) product.effectiveNewCylinderPrice else product.sellingPrice
    val gasSubtotal: Double get() = unitPrice * qty
    val depositSubtotal: Double get() = 0.0
    val lineTotal: Double get() = gasSubtotal
}

/**
 * Formats exact brand-matched empty cylinder return requirements.
 * Rule: e.g. Bashundhara LPG requires Bashundhara empty cylinder of the same weight.
 */
fun formatBrandEmptyBreakdownFromCart(cart: List<CartItem>): String =
    cart.filter { !it.isNewCylinder && it.qty > 0 }
        .groupBy { "${it.product.brandName} ${it.product.weightKg}KG" }
        .entries
        .joinToString(", ") { (label, list) -> "$label: ${list.sumOf { it.qty }}" }

fun formatBrandEmptyBreakdownFromItems(items: List<OrderItemEntity>): String =
    items.filter { !it.isNewCylinder && it.qty > 0 }
        .groupBy { "${it.brandName} ${it.weightKg}KG" }
        .entries
        .joinToString(", ") { (label, list) -> "$label: ${list.sumOf { it.qty }}" }
