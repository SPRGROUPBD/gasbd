package com.example.ui.screens.admin

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.InvoiceData
import com.example.core.InvoiceHelper
import com.example.core.LocalAppLanguage
import com.example.core.LocationHelper
import com.example.core.formatBdt
import com.example.core.formatDateTime
import com.example.core.orderStatusLabel
import com.example.core.paymentStatusLabel
import com.example.core.tr
import com.example.data.AppUserEntity
import com.example.data.CustomerEntity
import com.example.data.DeliveryOptions
import com.example.data.OnlineOrderEntity
import com.example.data.OrderItemEntity
import com.example.data.OrderStatuses
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.formatFlatFloorSummary
import com.example.ui.components.orderStatusColor
import com.example.ui.components.paymentStatusColor
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminOrdersScreen(
    orders: List<OnlineOrderEntity>,
    allOrderItems: List<OrderItemEntity>,
    deliveryStaff: List<AppUserEntity>,
    customers: List<CustomerEntity> = emptyList(),
    onConfirm: (String) -> Unit,
    onCancel: (String, String) -> Unit,
    onAssignDelivery: (String, AppUserEntity) -> Unit,
    onUpdateStatus: (String, String) -> Unit,
    onVerifyCod: (String) -> Unit,
    onReviewException: (String) -> Unit,
    onViewInvoice: (InvoiceData) -> Unit,
    onDeleteOrder: (OnlineOrderEntity) -> Unit = {},
) {
    val lang = LocalAppLanguage.current
    val tabs = listOf(
        tr(lang, "নতুন", "New"),
        tr(lang, "নিশ্চিত", "Confirmed"),
        tr(lang, "ডেলিভারিতে", "Out"),
        tr(lang, "সম্পন্ন", "Delivered"),
        tr(lang, "বাতিল", "Cancelled"),
        tr(lang, "ঘাটতি", "Exceptions"),
    )
    var selectedTab by remember { mutableIntStateOf(0) }
    var assignTarget by remember { mutableStateOf<OnlineOrderEntity?>(null) }
    var cancelTarget by remember { mutableStateOf<OnlineOrderEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<OnlineOrderEntity?>(null) }

    val filtered = remember(orders, selectedTab) {
        when (selectedTab) {
            0 -> orders.filter { it.orderStatus == OrderStatuses.PENDING }
            1 -> orders.filter { it.orderStatus == OrderStatuses.CONFIRMED || it.orderStatus == OrderStatuses.PROCESSING }
            2 -> orders.filter { it.orderStatus == OrderStatuses.OUT_FOR_DELIVERY }
            3 -> orders.filter { it.orderStatus == OrderStatuses.DELIVERED }
            4 -> orders.filter { it.orderStatus == OrderStatuses.CANCELLED }
            else -> orders.filter { it.missingEmptyQuantity > 0 }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(tr(lang, "অনলাইন অর্ডারসমূহ", "Online Orders"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(label) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            EmptyStateView(
                tr(lang, "এই সেকশনে কোনো অর্ডার নেই", "No orders here"),
                tr(lang, "গ্রাহক অনলাইন অর্ডার দিলে এখানে দেখা যাবে", "Customer COD orders will appear here in real time"),
                Icons.Outlined.ShoppingBag,
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(filtered, key = { it.id }) { order ->
                    val itemsForOrder = allOrderItems.filter { it.orderId == order.id }
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("#${order.orderNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(formatDateTime(order.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(orderStatusLabel(order.orderStatus, lang), orderStatusColor(order.orderStatus))
                            }
                            Text("${order.customerName} • ${order.phone}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${DeliveryOptions.label(order.deliveryOption, lang.code == "bn")}" +
                                    (if (order.distanceKm >= 0) " • ${LocationHelper.formatKm(order.distanceKm)}" else "") +
                                    " (${if (order.deliveryCharge <= 0.0) "৳0" else formatBdt(order.deliveryCharge)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandTeal,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("${order.deliveryAddress}, ${order.area}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val flatFloor = formatFlatFloorSummary(order.customerFlat, order.customerFloor)
                            if (flatFloor.isNotBlank()) {
                                Text(flatFloor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                            HorizontalDivider()
                            itemsForOrder.forEach { it ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${it.brandName} ${it.weightKg}KG x${it.qty}${if (it.isNewCylinder) " (New)" else ""}", style = MaterialTheme.typography.bodySmall)
                                    Text(formatBdt(it.lineTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${tr(lang, "প্রত্যাশিত খালি", "Exp Empty")}: ${order.expectedEmptyReturn}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        Text("${tr(lang, "প্রাপ্ত খালি", "Rcv Empty")}: ${order.actualEmptyReceived}", style = MaterialTheme.typography.labelSmall)
                                        if (order.emptyReturnBreakdown.isNotBlank()) {
                                            Text(
                                                tr(lang, "একই ব্র্যান্ড: ${order.emptyReturnBreakdown}", "Brand match: ${order.emptyReturnBreakdown}"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = BrandTeal,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("COD: ${formatBdt(order.codAmount)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = BrandTeal)
                                        StatusPill(paymentStatusLabel(order.paymentStatus, lang), paymentStatusColor(order.paymentStatus))
                                    }
                                }
                            }

                            if (order.cancelRequested) {
                                StatusPill("${tr(lang, "গ্রাহক বাতিলের অনুরোধ", "Cancel Requested")}: ${order.cancelReason}", StatusError)
                            }
                            if (order.missingEmptyQuantity > 0) {
                                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.WarningAmber, null, tint = StatusError)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            tr(lang, "EMPTY_RETURN_EXCEPTION: ${order.missingEmptyQuantity} টি খালি সিলিন্ডার ঘাটতি!", "Missing ${order.missingEmptyQuantity} empty cylinder(s)!"),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (!order.exceptionReviewed) {
                                            TextButton(onClick = { onReviewException(order.id) }) {
                                                Text(tr(lang, "যাচাই", "Review"))
                                            }
                                        }
                                    }
                                }
                            }
                            if (order.deliveryPersonName.isNotBlank()) {
                                Text("${tr(lang, "ডেলিভারি", "Rider")}: ${order.deliveryPersonName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (order.orderStatus == OrderStatuses.PENDING) {
                                    Button(onClick = { onConfirm(order.id) }) {
                                        Icon(Icons.Outlined.CheckCircle, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr(lang, "নিশ্চিত ও স্টক রিজার্ভ", "Confirm"))
                                    }
                                }
                                if (order.orderStatus == OrderStatuses.CONFIRMED) {
                                    OutlinedButton(onClick = { onUpdateStatus(order.id, OrderStatuses.PROCESSING) }) {
                                        Text(tr(lang, "প্রসেসিং", "Process"))
                                    }
                                }
                                if (order.orderStatus == OrderStatuses.PENDING || order.orderStatus == OrderStatuses.CONFIRMED || order.orderStatus == OrderStatuses.PROCESSING) {
                                    OutlinedButton(onClick = { assignTarget = order }) {
                                        Icon(Icons.Outlined.LocalShipping, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text(tr(lang, "ডেলিভারি দিন", "Assign"))
                                    }
                                    TextButton(
                                        onClick = { cancelTarget = order },
                                        colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                                    ) {
                                        Text(tr(lang, "বাতিল", "Cancel"))
                                    }
                                }
                                if (order.orderStatus == OrderStatuses.DELIVERED && !order.codVerified && order.codCollected > 0) {
                                    Button(onClick = { onVerifyCod(order.id) }) {
                                        Text(tr(lang, "COD যাচাই", "Verify COD"))
                                    }
                                }
                                OutlinedButton(onClick = {
                                    val cust = customers.firstOrNull { it.id == order.customerId }
                                    val orderDue = (order.codAmount - order.codCollected).coerceAtLeast(0.0)
                                    val prevDue = if (cust != null) {
                                        if (order.orderStatus == OrderStatuses.DELIVERED) (cust.currentDue - orderDue).coerceAtLeast(0.0)
                                        else cust.currentDue.coerceAtLeast(0.0)
                                    } else 0.0
                                    onViewInvoice(InvoiceHelper.fromOrder(order, itemsForOrder, previousDue = prevDue))
                                }) {
                                    Icon(Icons.Outlined.ReceiptLong, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr(lang, "ইনভয়েস", "Invoice"))
                                }
                                TextButton(
                                    onClick = { deleteTarget = order },
                                    colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                                ) {
                                    Icon(Icons.Outlined.Delete, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr(lang, "মুছুন", "Delete"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    assignTarget?.let { order ->
        AlertDialog(
            onDismissRequest = { assignTarget = null },
            title = { Text(tr(lang, "ডেলিভারি ম্যান নির্বাচন", "Assign Delivery Person")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (deliveryStaff.isEmpty()) {
                        Text(tr(lang, "কোনো সক্রিয় ডেলিভারি ম্যান নেই। স্টাফ মেনু থেকে যোগ করুন।", "No active delivery staff found. Add one in Staff menu."))
                    } else {
                        deliveryStaff.forEach { staff ->
                            OutlinedButton(
                                onClick = {
                                    onAssignDelivery(order.id, staff)
                                    assignTarget = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("${staff.name} (${staff.phone})")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { assignTarget = null }) { Text(tr(lang, "বন্ধ", "Close")) } },
        )
    }

    cancelTarget?.let { order ->
        var reason by remember { mutableStateOf(order.cancelReason.ifBlank { "Out of stock / Customer request" }) }
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text(tr(lang, "অর্ডার বাতিল নিশ্চিত করুন", "Confirm Cancellation")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(lang, "রিজার্ভ করা স্টক স্বয়ংক্রিয়ভাবে রিলিজ হবে।", "Any reserved stock will be released automatically."))
                    OutlinedTextField(reason, { reason = it }, label = { Text(tr(lang, "কারণ", "Reason")) })
                }
            },
            confirmButton = {
                Button(
                    onClick = { onCancel(order.id, reason); cancelTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "বাতিল করুন", "Cancel Order")) }
            },
            dismissButton = { TextButton(onClick = { cancelTarget = null }) { Text(tr(lang, "না", "Keep")) } },
        )
    }

    deleteTarget?.let { order ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(tr(lang, "অর্ডার মুছে ফেলবেন?", "Delete Order?")) },
            text = {
                Text("#${order.orderNumber} (${order.customerName}) — ${tr(lang, "অর্ডারটি লোকাল ও Firebase থেকে মুছে যাবে এবং রিজার্ভড স্টক রিলিজ হবে।", "Order will be deleted from local storage & Firebase, releasing any reserved stock.")}")
            },
            confirmButton = {
                Button(
                    onClick = { onDeleteOrder(order); deleteTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusError),
                ) { Text(tr(lang, "মুছে ফেলুন", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}
