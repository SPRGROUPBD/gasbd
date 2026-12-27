package com.example.ui.screens.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.DeliveryOptions
import com.example.data.OnlineOrderEntity
import com.example.data.OrderItemEntity
import com.example.data.OrderStatuses
import com.example.data.ShopSettingsEntity
import com.example.ui.components.AppPermissionsCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.formatFlatFloorSummary
import com.example.ui.components.orderStatusColor
import com.example.ui.components.paymentStatusColor
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@Composable
fun CustomerOrdersScreen(
    orders: List<OnlineOrderEntity>,
    orderItems: List<OrderItemEntity>,
    settings: ShopSettingsEntity,
    customerDue: Double = 0.0,
    onRequestCancel: (orderId: String, reason: String) -> Unit,
    onViewInvoice: (InvoiceData) -> Unit,
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    var cancelTarget by remember { mutableStateOf<OnlineOrderEntity?>(null) }

    if (orders.isEmpty()) {
        EmptyStateView(
            tr(lang, "কোনো অর্ডার ইতিহাস নেই", "No orders yet"),
            tr(lang, "আপনার সব COD অর্ডার এখানে ট্র্যাক করতে পারবেন", "Track your live LPG orders and invoices here"),
            Icons.Outlined.ReceiptLong,
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(tr(lang, "আমার অর্ডারসমূহ", "My Orders"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        items(orders, key = { it.id }) { order ->
            val items = orderItems.filter { it.orderId == order.id }
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("#${order.orderNumber}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(formatDateTime(order.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(orderStatusLabel(order.orderStatus, lang), orderStatusColor(order.orderStatus))
                    }
                    Text(
                        "${DeliveryOptions.label(order.deliveryOption, lang.code == "bn")}" +
                            (if (order.distanceKm >= 0) " • ${LocationHelper.formatKm(order.distanceKm)}" else "") +
                            " • ${if (order.deliveryCharge <= 0.0) "৳0" else formatBdt(order.deliveryCharge)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandTeal,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val flatFloor = formatFlatFloorSummary(order.customerFlat, order.customerFloor)
                    if (flatFloor.isNotBlank()) {
                        Text(flatFloor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    }
                    OrderTrackingTimeline(order.orderStatus)
                    HorizontalDivider()
                    items.forEach {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${it.brandName} ${it.weightKg}KG x${it.qty}", style = MaterialTheme.typography.bodySmall)
                            Text(formatBdt(it.lineTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${tr(lang, "খালি ফেরত", "Empty")}: ${order.actualEmptyReceived}/${order.expectedEmptyReturn}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (order.emptyReturnBreakdown.isNotBlank()) {
                                Text(
                                    tr(lang, "একই ব্র্যান্ড: ${order.emptyReturnBreakdown}", "Same brand: ${order.emptyReturnBreakdown}"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BrandTeal,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            StatusPill(paymentStatusLabel(order.paymentStatus, lang), paymentStatusColor(order.paymentStatus))
                            Text(formatBdt(order.totalAmount), fontWeight = FontWeight.Bold, color = BrandTeal)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val orderDue = (order.codAmount - order.codCollected).coerceAtLeast(0.0)
                            val prevDue = if (order.orderStatus == OrderStatuses.DELIVERED) (customerDue - orderDue).coerceAtLeast(0.0)
                            else customerDue.coerceAtLeast(0.0)
                            onViewInvoice(InvoiceHelper.fromOrder(order, items, previousDue = prevDue))
                        }, modifier = Modifier.weight(1f)) {
                            Text(tr(lang, "ইনভয়েস", "Invoice"))
                        }
                        OutlinedButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${settings.supportPhone}")))
                        }) {
                            Icon(Icons.Outlined.Call, contentDescription = "Call Shop")
                        }
                        if (!order.cancelRequested &&
                            (order.orderStatus == OrderStatuses.PENDING || order.orderStatus == OrderStatuses.CONFIRMED || order.orderStatus == OrderStatuses.PROCESSING)
                        ) {
                            TextButton(
                                onClick = { cancelTarget = order },
                                colors = ButtonDefaults.textButtonColors(contentColor = StatusError),
                            ) { Text(tr(lang, "বাতিল", "Cancel")) }
                        }
                    }
                }
            }
        }
    }

    cancelTarget?.let { order ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text(tr(lang, "বাতিলের অনুরোধ", "Request Cancellation")) },
            text = {
                OutlinedTextField(reason, { reason = it }, label = { Text(tr(lang, "কারণ লিখুন", "Reason")) })
            },
            confirmButton = {
                Button(onClick = { onRequestCancel(order.id, reason); cancelTarget = null }) {
                    Text(tr(lang, "অনুরোধ পাঠান", "Send Request"))
                }
            },
            dismissButton = { TextButton(onClick = { cancelTarget = null }) { Text(tr(lang, "না", "Back")) } },
        )
    }
}

@Composable
private fun OrderTrackingTimeline(currentStatus: String) {
    val steps = listOf(
        OrderStatuses.PENDING to "P",
        OrderStatuses.CONFIRMED to "C",
        OrderStatuses.PROCESSING to "Pr",
        OrderStatuses.OUT_FOR_DELIVERY to "D",
        OrderStatuses.DELIVERED to "✓",
    )
    if (currentStatus == OrderStatuses.CANCELLED) {
        StatusPill("CANCELLED", StatusError)
        return
    }
    val currentIdx = steps.indexOfFirst { it.first == currentStatus }.coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        steps.forEachIndexed { idx, (_, short) ->
            val reached = idx <= currentIdx
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (reached) StatusSuccess else MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    short,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reached) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (idx < steps.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(if (idx < currentIdx) StatusSuccess else MaterialTheme.colorScheme.surfaceVariant)
                )
            }
        }
    }
}

@Composable
fun CustomerProfileScreen(
    user: AppUserEntity?,
    settings: ShopSettingsEntity,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onChangePassword: (old: String, new: String, (Boolean) -> Unit) -> Unit,
    onSignInClick: () -> Unit = {},
    onLogout: () -> Unit,
) {
    val lang = LocalAppLanguage.current
    var showChangePass by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(tr(lang, "প্রোফাইল", "Profile"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(54.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Person, null, tint = BrandTeal, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(12.dp))
                if (user != null) {
                    Column {
                        Text(user.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(user.phone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(user.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        Text(tr(lang, "অতিথি গ্রাহক", "Guest Visitor"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            tr(lang, "অর্ডার বা অ্যাডমিন ড্যাশবোর্ডে যেতে লগইন করুন", "Sign in for checkout, orders, or staff dashboard"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (user == null) {
            Button(
                onClick = onSignInClick,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Login, null)
                Spacer(Modifier.width(8.dp))
                Text(tr(lang, "লগইন / একাউন্ট তৈরি করুন", "Login / Create Account"), fontWeight = FontWeight.Bold)
            }
        }

        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "ডার্ক থিম", "Dark Theme"))
                    Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "ভাষা", "Language"))
                    OutlinedButton(onClick = onToggleLanguage) { Text(if (lang.code == "bn") "English" else "বাংলা") }
                }
                if (user != null) {
                    OutlinedButton(onClick = { showChangePass = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(tr(lang, "পাসওয়ার্ড পরিবর্তন", "Change Password"))
                    }
                }
            }
        }

        AppPermissionsCard()

        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text(if (lang.code == "bn") settings.shopName else settings.shopNameEn, fontWeight = FontWeight.Bold)
                Text("${settings.address} • ${settings.supportPhone}", style = MaterialTheme.typography.bodySmall)
                Text(settings.openingHours, style = MaterialTheme.typography.labelSmall)
            }
        }

        if (user != null) {
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Outlined.Logout, null, tint = StatusError)
                Spacer(Modifier.width(8.dp))
                Text(tr(lang, "লগআউট", "Sign Out"), color = StatusError)
            }
        }
    }

    if (showChangePass) {
        var oldP by remember { mutableStateOf("") }
        var newP by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePass = false },
            title = { Text(tr(lang, "পাসওয়ার্ড পরিবর্তন", "Change Password")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(oldP, { oldP = it }, label = { Text(tr(lang, "বর্তমান পিন", "Current PIN")) }, singleLine = true)
                    OutlinedTextField(newP, { newP = it }, label = { Text(tr(lang, "নতুন পিন", "New PIN")) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onChangePassword(oldP, newP) { ok -> if (ok) showChangePass = false } }) {
                    Text(tr(lang, "আপডেট", "Update"))
                }
            },
            dismissButton = { TextButton(onClick = { showChangePass = false }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}
