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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.PropaneTank
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppLanguage
import com.example.core.formatBdt
import com.example.core.roleLabel
import com.example.core.tr
import com.example.data.AppUserEntity
import com.example.data.ProductEntity
import com.example.data.RtdbStatus
import com.example.data.ShopSettingsEntity
import com.example.ui.DashboardMetrics
import com.example.ui.DateFilter
import com.example.ui.components.BrandHeroHeader
import com.example.ui.components.KpiCard
import com.example.ui.components.SectionTitle
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

enum class AdminRoute {
    DASHBOARD, ORDERS, SALES, INVENTORY, MORE,
    BRANDS, PRODUCTS, PURCHASES, CUSTOMERS, SUPPLIERS,
    DEPOSITS, EXPENSES, DUES, REPORTS, STAFF,
    SETTINGS, SYNC, NOTIFICATIONS, AUDIT, DELIVERY_CONSOLE
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardScreen(
    user: AppUserEntity,
    settings: ShopSettingsEntity,
    metrics: DashboardMetrics,
    dateFilter: DateFilter,
    lowStockProducts: List<ProductEntity>,
    unreadNotifications: Int,
    pendingSyncCount: Int,
    rtdbStatus: RtdbStatus = RtdbStatus.CONNECTING,
    onDateFilterChange: (DateFilter) -> Unit,
    onNavigate: (AdminRoute) -> Unit,
) {
    val lang = LocalAppLanguage.current
    val showFinance = user.role == "OWNER" || user.role == "MANAGER"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            BrandHeroHeader(
                title = if (lang.code == "bn") settings.shopName else settings.shopNameEn,
                subtitle = "${user.name} • ${roleLabel(user.role, lang)}",
                trailing = {
                    Row {
                        IconButton(
                            onClick = { onNavigate(AdminRoute.SYNC) },
                            modifier = Modifier.testTag("dashboard_sync_btn"),
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = "Sync", tint = Color.White)
                        }
                        IconButton(
                            onClick = { onNavigate(AdminRoute.NOTIFICATIONS) },
                            modifier = Modifier.testTag("dashboard_notif_btn"),
                        ) {
                            Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = Color.White)
                        }
                    }
                },
            )
        }

        item {
            val (rtdbLabel, rtdbColor) = when (rtdbStatus) {
                RtdbStatus.CONNECTED -> tr(lang, "RTDB লাইভ • Gas Manager BD", "RTDB Live • Gas Manager BD") to StatusSuccess
                RtdbStatus.CONNECTING -> tr(lang, "RTDB সংযুক্ত হচ্ছে...", "RTDB Connecting...") to StatusInfo
                RtdbStatus.OFFLINE -> tr(lang, "RTDB অফলাইন (ক্যাশ সক্রিয়)", "RTDB Offline (Cache active)") to StatusWarning
                RtdbStatus.ERROR -> tr(lang, "RTDB রুল/সংযোগ ত্রুটি", "RTDB Rules/Sync Error") to StatusError
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(rtdbLabel, rtdbColor)
                androidx.compose.material3.TextButton(onClick = { onNavigate(AdminRoute.SYNC) }) {
                    Text(
                        tr(lang, "সিঙ্ক ও লগ", "Sync & Logs"),
                        style = MaterialTheme.typography.labelSmall,
                        color = BrandTeal,
                    )
                }
            }
        }

        // Date Filter Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DateFilter.entries.forEach { f ->
                    FilterChip(
                        selected = dateFilter == f,
                        onClick = { onDateFilterChange(f) },
                        label = { Text(if (lang.code == "bn") f.bnLabel else f.enLabel) },
                        modifier = Modifier.testTag("filter_${f.name.lowercase()}"),
                    )
                }
            }
        }

        // Exception / Low Stock / Sync Alert Banner
        if (metrics.emptyExceptions > 0 || lowStockProducts.isNotEmpty() || pendingSyncCount > 0) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)),
                    onClick = {
                        when {
                            metrics.emptyExceptions > 0 -> onNavigate(AdminRoute.ORDERS)
                            lowStockProducts.isNotEmpty() -> onNavigate(AdminRoute.INVENTORY)
                            else -> onNavigate(AdminRoute.SYNC)
                        }
                    },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusWarning)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            if (metrics.emptyExceptions > 0) {
                                Text(
                                    tr(lang, "${metrics.emptyExceptions} টি খালি সিলিন্ডার ঘাটতি কেস পর্যালোচনার বাকি", "${metrics.emptyExceptions} Empty Return Exception(s) need review"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            if (lowStockProducts.isNotEmpty()) {
                                Text(
                                    tr(lang, "${lowStockProducts.size} টি পণ্যের স্টক কম", "${lowStockProducts.size} product(s) low on stock"),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            if (pendingSyncCount > 0) {
                                Text(
                                    tr(lang, "অফলাইন কিউতে $pendingSyncCount টি লেনদেন বাকি", "$pendingSyncCount pending offline sync record(s)"),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        if (unreadNotifications > 0) {
                            StatusPill("$unreadNotifications", StatusError)
                        }
                    }
                }
            }
        }

        // Quick Actions
        item {
            SectionTitle(tr(lang, "দ্রুত কাজ", "Quick Actions"))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AssistChip(
                    onClick = { onNavigate(AdminRoute.SALES) },
                    label = { Text(tr(lang, "নতুন বিক্রি", "New Sale")) },
                    leadingIcon = { Icon(Icons.Outlined.PointOfSale, null, Modifier.size(18.dp)) },
                )
                if (showFinance) {
                    AssistChip(
                        onClick = { onNavigate(AdminRoute.INVENTORY) },
                        label = { Text(tr(lang, "পণ্য ও স্টক", "Products & Stock")) },
                        leadingIcon = { Icon(Icons.Outlined.PropaneTank, null, Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = { onNavigate(AdminRoute.PURCHASES) },
                        label = { Text(tr(lang, "ক্রয় এন্ট্রি", "Purchase")) },
                        leadingIcon = { Icon(Icons.Outlined.AddShoppingCart, null, Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = { onNavigate(AdminRoute.EXPENSES) },
                        label = { Text(tr(lang, "খরচ", "Expense")) },
                        leadingIcon = { Icon(Icons.Outlined.ReceiptLong, null, Modifier.size(18.dp)) },
                    )
                    AssistChip(
                        onClick = { onNavigate(AdminRoute.REPORTS) },
                        label = { Text(tr(lang, "রিপোর্ট", "Reports")) },
                        leadingIcon = { Icon(Icons.Outlined.Assessment, null, Modifier.size(18.dp)) },
                    )
                }
                AssistChip(
                    onClick = { onNavigate(AdminRoute.ORDERS) },
                    label = { Text(tr(lang, "অনলাইন অর্ডার", "Online Orders")) },
                    leadingIcon = { Icon(Icons.Outlined.ShoppingBag, null, Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = { onNavigate(AdminRoute.DUES) },
                    label = { Text(tr(lang, "বাকি আদায়", "Due Collect")) },
                    leadingIcon = { Icon(Icons.Outlined.Payments, null, Modifier.size(18.dp)) },
                )
            }
        }

        // Financial KPIs
        if (showFinance) {
            item {
                SectionTitle(tr(lang, "আর্থিক সারসংক্ষেপ", "Financial Overview"))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(tr(lang, "বিক্রি", "Sales"), formatBdt(metrics.salesTotal), Icons.Outlined.PointOfSale, BrandTeal, Modifier.weight(1f))
                    KpiCard(tr(lang, "প্রকৃত লাভ (COGS)", "True Profit"), formatBdt(metrics.trueProfit), Icons.Outlined.TrendingUp, if (metrics.trueProfit >= 0) StatusSuccess else StatusError, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(tr(lang, "ক্রয়", "Purchases"), formatBdt(metrics.purchaseTotal), Icons.Outlined.AddShoppingCart, StatusInfo, Modifier.weight(1f))
                    KpiCard(tr(lang, "COD সংগ্রহ", "COD Collected"), formatBdt(metrics.codCollection), Icons.Outlined.Payments, StatusSuccess, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(tr(lang, "খরচ", "Expenses"), formatBdt(metrics.expensesTotal), Icons.Outlined.ReceiptLong, StatusWarning, Modifier.weight(1f))
                    KpiCard(tr(lang, "ডিপোজিট দায়", "Deposit Liability"), formatBdt(metrics.totalDepositLiability), Icons.Outlined.Savings, BrandEmerald, Modifier.weight(1f), onClick = { onNavigate(AdminRoute.DEPOSITS) })
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiCard(tr(lang, "গ্রাহক বাকি", "Customer Due"), formatBdt(metrics.totalCustomerDue), Icons.Outlined.AccountBalanceWallet, StatusError, Modifier.weight(1f), onClick = { onNavigate(AdminRoute.DUES) })
                    KpiCard(tr(lang, "সাপ্লায়ার বাকি", "Supplier Due"), formatBdt(metrics.totalSupplierDue), Icons.Outlined.AccountBalanceWallet, StatusWarning, Modifier.weight(1f), onClick = { onNavigate(AdminRoute.DUES) })
                }
            }
        }

        // Cylinder Stock Summary
        item {
            SectionTitle(tr(lang, "সিলিন্ডার স্টক অবস্থা", "Cylinder Stock Summary"))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(tr(lang, "ভর্তি সিলিন্ডার", "Filled Stock"), "${metrics.filledStock}", Icons.Outlined.PropaneTank, BrandTeal, Modifier.weight(1f), onClick = { onNavigate(AdminRoute.INVENTORY) })
                KpiCard(tr(lang, "খালি সিলিন্ডার", "Empty Stock"), "${metrics.emptyStock}", Icons.Outlined.PropaneTank, StatusInfo, Modifier.weight(1f), onClick = { onNavigate(AdminRoute.INVENTORY) })
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard(tr(lang, "গ্রাহকের কাছে", "Customer Held"), "${metrics.customerHeldCylinders}", Icons.Outlined.LocalShipping, StatusWarning, Modifier.weight(1f))
                KpiCard(tr(lang, "স্টক মূল্য", "Stock Value"), formatBdt(metrics.stockValuation), Icons.Outlined.Savings, BrandEmerald, Modifier.weight(1f))
            }
        }

        // Online Order Pipeline
        item {
            SectionTitle(tr(lang, "অনলাইন অর্ডার পাইপলাইন", "Online Order Pipeline"))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                onClick = { onNavigate(AdminRoute.ORDERS) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    PipelineCount(tr(lang, "অপেক্ষমাণ", "Pending"), metrics.pendingOrders, StatusWarning)
                    PipelineCount(tr(lang, "নিশ্চিত", "Confirmed"), metrics.confirmedOrders, StatusInfo)
                    PipelineCount(tr(lang, "পথে আছে", "Delivery"), metrics.outForDeliveryOrders, BrandTeal)
                    PipelineCount(tr(lang, "সম্পন্ন", "Delivered"), metrics.deliveredOrders, StatusSuccess)
                }
            }
        }
    }
}

@Composable
private fun PipelineCount(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = "$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = color)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
