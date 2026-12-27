package com.example.ui.screens.delivery

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppLanguage
import com.example.core.LocationHelper
import com.example.core.formatBdt
import com.example.core.orderStatusLabel
import com.example.core.tr
import com.example.data.AppUserEntity
import com.example.data.DeliveryOptions
import com.example.data.DeliveryResults
import com.example.data.OnlineOrderEntity
import com.example.data.OrderItemEntity
import com.example.data.OrderStatuses
import com.example.data.UserRoles
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.SubScreenHeader
import com.example.ui.components.formatFlatFloorSummary
import com.example.ui.components.orderStatusColor
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning

@Composable
fun DeliveryConsoleScreen(
    user: AppUserEntity,
    orders: List<OnlineOrderEntity>,
    orderItems: List<OrderItemEntity>,
    showBack: Boolean,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onCompleteDelivery: (orderId: String, actualEmpty: Int, cashCollected: Double, result: String, notes: String) -> Unit,
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val assignedOrders = remember(orders, user) {
        if (user.role == UserRoles.DELIVERY_MAN) {
            orders.filter { it.deliveryPersonId == user.id }
        } else {
            orders.filter { it.orderStatus == OrderStatuses.OUT_FOR_DELIVERY || it.orderStatus == OrderStatuses.CONFIRMED || it.orderStatus == OrderStatuses.DELIVERED }
        }
    }
    var completingOrder by remember { mutableStateOf<OnlineOrderEntity?>(null) }

    Scaffold(
        topBar = {
            if (showBack) {
                SubScreenHeader(tr(lang, "ডেলিভারি কনসোল", "Delivery Console"), onBack)
            } else {
                Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tr(lang, "আমার ডেলিভারিসমূহ", "My Deliveries"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(user.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onLogout) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = "Logout", tint = StatusError)
                        }
                    }
                }
            }
        }
    ) { pad ->
        if (assignedOrders.isEmpty()) {
            EmptyStateView(
                tr(lang, "কোনো নির্ধারিত ডেলিভারি নেই", "No assigned deliveries"),
                tr(lang, "অ্যাডমিন অর্ডার অ্যাসাইন করলে এখানে দেখাবে", "Assigned orders will appear here with COD & empty return details"),
                Icons.Outlined.LocalShipping,
                modifier = Modifier.padding(pad),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(assignedOrders, key = { it.id }) { order ->
                    val items = orderItems.filter { it.orderId == order.id }
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("#${order.orderNumber}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                StatusPill(orderStatusLabel(order.orderStatus, lang), orderStatusColor(order.orderStatus))
                            }
                            Text("${order.customerName} • ${order.phone}", fontWeight = FontWeight.SemiBold)
                            Text(
                                "${DeliveryOptions.label(order.deliveryOption, lang.code == "bn")}" +
                                    (if (order.distanceKm >= 0) " • ${LocationHelper.formatKm(order.distanceKm)}" else "") +
                                    " • ${if (order.deliveryCharge <= 0.0) "৳0" else formatBdt(order.deliveryCharge)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrandTeal,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("${order.deliveryAddress}, ${order.area}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val flatFloor = formatFlatFloorSummary(order.customerFlat, order.customerFloor)
                            if (flatFloor.isNotBlank()) {
                                Text(flatFloor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            if (order.deliveryInstructions.isNotBlank()) {
                                Text("Note: ${order.deliveryInstructions}", style = MaterialTheme.typography.labelSmall, color = BrandTeal)
                            }
                            items.forEach {
                                Text("• ${it.brandName} ${it.weightKg}KG x${it.qty}${if (it.isNewCylinder) " (New)" else ""}", style = MaterialTheme.typography.bodySmall)
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${tr(lang, "খালি ফেরত নিতে হবে", "Expected Empty")}: ${order.expectedEmptyReturn}", fontWeight = FontWeight.Bold)
                                        Text("COD: ${formatBdt(order.codAmount)}", fontWeight = FontWeight.Bold, color = BrandTeal)
                                    }
                                    if (order.emptyReturnBreakdown.isNotBlank()) {
                                        Text(
                                            tr(lang, "একই ব্র্যান্ডের খালি নিন: ${order.emptyReturnBreakdown}", "Same-brand empty ONLY: ${order.emptyReturnBreakdown}"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = BrandTeal,
                                        )
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${order.phone}")))
                                }) {
                                    Icon(Icons.Outlined.Call, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr(lang, "কল", "Call"))
                                }
                                if (order.orderStatus == OrderStatuses.OUT_FOR_DELIVERY || order.orderStatus == OrderStatuses.CONFIRMED) {
                                    Button(onClick = { completingOrder = order }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Outlined.CheckCircle, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr(lang, "ডেলিভারি সম্পন্ন ফর্ম", "Complete Delivery"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    completingOrder?.let { order ->
        var actualEmptyText by remember { mutableStateOf(order.expectedEmptyReturn.toString()) }
        var cashText by remember { mutableStateOf(order.codAmount.toInt().toString()) }
        var result by remember { mutableStateOf(DeliveryResults.COMPLETED) }
        var confirmed by remember { mutableStateOf(false) }
        var notes by remember { mutableStateOf("") }

        val actualEmpty = actualEmptyText.toIntOrNull() ?: 0
        val missing = (order.expectedEmptyReturn - actualEmpty).coerceAtLeast(0)
        val cash = cashText.toDoubleOrNull() ?: 0.0

        AlertDialog(
            onDismissRequest = { completingOrder = null },
            title = { Text("${tr(lang, "ডেলিভারি সম্পন্ন", "Delivery Completion")} #${order.orderNumber}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${tr(lang, "প্রত্যাশিত খালি সিলিন্ডার", "Expected Empty Return")}: ${order.expectedEmptyReturn}",
                        fontWeight = FontWeight.Bold,
                    )
                    if (order.emptyReturnBreakdown.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                tr(
                                    lang,
                                    "শুধুমাত্র একই ব্র্যান্ডের খালি সিলিন্ডার গ্রহণ করুন:\n${order.emptyReturnBreakdown}",
                                    "Accept EXACT same-brand empty cylinder(s) ONLY:\n${order.emptyReturnBreakdown}",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        actualEmptyText,
                        { actualEmptyText = it },
                        label = { Text(tr(lang, "আসলে প্রাপ্ত খালি সিলিন্ডার", "Actually Received Empty")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    if (missing > 0) {
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.WarningAmber, null, tint = StatusError)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    tr(
                                        lang,
                                        "$missing টি ঘাটতি! EMPTY_RETURN_EXCEPTION তৈরি হবে এবং ঘাটতি স্টকে যোগ হবে না।",
                                        "$missing missing! EMPTY_RETURN_EXCEPTION will be raised. Only received empties enter stock.",
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        cashText,
                        { cashText = it },
                        label = { Text("${tr(lang, "নগদ COD সংগ্রহ (মোট", "Cash Collected (Total")} ${formatBdt(order.codAmount)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    if (cash < order.codAmount && result != DeliveryResults.FAILED) {
                        Text(
                            tr(lang, "বাকি ৳${(order.codAmount - cash).toInt()} বকেয়া হিসেবে রেকর্ড হবে।", "Pending balance of ${formatBdt(order.codAmount - cash)} will be recorded."),
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusWarning,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(DeliveryResults.COMPLETED, DeliveryResults.PARTIAL, DeliveryResults.FAILED).forEach { r ->
                            FilterChip(selected = result == r, onClick = { result = r }, label = { Text(r) })
                        }
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text(tr(lang, "ডেলিভারি নোট", "Delivery Notes")) })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                        Text(tr(lang, "গ্রাহক সিলিন্ডার বুঝে পেয়েছেন", "Customer confirmed receipt"), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = confirmed || result == DeliveryResults.FAILED,
                    onClick = {
                        onCompleteDelivery(order.id, actualEmpty, cash, result, notes)
                        completingOrder = null
                    },
                ) { Text(tr(lang, "নিশ্চিত করুন", "Submit")) }
            },
            dismissButton = { TextButton(onClick = { completingOrder = null }) { Text(tr(lang, "বাতিল", "Cancel")) } },
        )
    }
}
