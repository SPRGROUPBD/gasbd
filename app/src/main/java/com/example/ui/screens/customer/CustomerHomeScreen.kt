package com.example.ui.screens.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.PropaneTank
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.LocalAppLanguage
import com.example.core.formatBdt
import com.example.core.tr
import com.example.data.ProductEntity
import com.example.data.RtdbStatus
import com.example.data.ShopSettingsEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun CustomerHomeScreen(
    settings: ShopSettingsEntity,
    products: List<ProductEntity>,
    onAddToCart: (ProductEntity, isNewCylinder: Boolean) -> Unit,
    isGuest: Boolean = false,
    onSignInClick: () -> Unit = {},
    isInitialSyncing: Boolean = false,
    rtdbStatus: RtdbStatus = RtdbStatus.CONNECTED,
    rtdbError: String? = null,
    onRefresh: () -> Unit = {},
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    var selectedBrand by remember { mutableStateOf("ALL") }
    var selectedWeight by remember { mutableStateOf(0) }

    // Show all active online products even when stock is 0 (marked Out of Stock) so newly added products never vanish.
    val availableProducts = remember(products) { products.filter { it.isActive && it.isOnlineAvailable } }
    val brands = remember(availableProducts) { listOf("ALL") + availableProducts.map { it.brandName }.distinct() }
    val weights = remember(availableProducts) { listOf(0) + availableProducts.map { it.weightKg }.distinct().sorted() }

    val filtered = remember(availableProducts, selectedBrand, selectedWeight) {
        availableProducts.filter {
            (selectedBrand == "ALL" || it.brandName == selectedBrand) &&
                (selectedWeight == 0 || it.weightKg == selectedWeight)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Shop Hero Card with generated delivery illustration
        item {
            Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Box(modifier = Modifier.fillMaxWidth().height(164.dp)) {
                    Image(
                        painter = painterResource(R.drawable.img_delivery_hero),
                        contentDescription = "Fast LPG Home Delivery",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(listOf(BrandEmerald.copy(alpha = 0.90f), BrandEmerald.copy(alpha = 0.25f)))
                        )
                    )
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart).padding(16.dp).fillMaxWidth(0.75f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            if (lang.code == "bn") settings.shopName else settings.shopNameEn,
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            settings.offerBannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                        Surface(shape = RoundedCornerShape(50), color = BrandTeal) {
                            Text(
                                tr(lang, "ক্যাশ অন ডেলিভারি (COD)", "CASH ON DELIVERY ONLY"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isGuest) {
                            IconButton(
                                onClick = onSignInClick,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(BrandTeal.copy(alpha = 0.92f))
                                    .testTag("home_guest_signin_btn"),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = tr(lang, "লগইন", "Sign In"), tint = Color.White)
                            }
                        }
                        IconButton(
                            onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${settings.supportPhone}"))) },
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.35f)),
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = "Support Call", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Info strip
        item {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LocalShipping, null, tint = BrandEmerald)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr(
                            lang,
                            "হোম ডেলিভারি: ২ কিমি ${formatBdt(settings.deliveryCharge2Km)} • ৩ কিমি ${formatBdt(settings.deliveryCharge3Km)} • স্টোর পিকআপ ৳0\nএক্সচেঞ্জে একই ব্র্যান্ডের খালি সিলিন্ডার ফেরত লাগবে। সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়।",
                            "Home Delivery: 2 KM ${formatBdt(settings.deliveryCharge2Km)} • 3 KM ${formatBdt(settings.deliveryCharge3Km)} • Store Pickup ৳0\nExchange requires same-brand empty cylinder. No money is refunded for cylinders.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Brand filter chips
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                brands.forEach { b ->
                    FilterChip(
                        selected = selectedBrand == b,
                        onClick = { selectedBrand = b },
                        label = { Text(if (b == "ALL") tr(lang, "সব ব্র্যান্ড", "All Brands") else b) },
                    )
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                weights.forEach { w ->
                    FilterChip(
                        selected = selectedWeight == w,
                        onClick = { selectedWeight = w },
                        label = { Text(if (w == 0) tr(lang, "সব সাইজ", "All Sizes") else "$w KG") },
                    )
                }
            }
        }

        if (rtdbStatus == RtdbStatus.ERROR && !rtdbError.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusError.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.CloudOff, null, tint = StatusError)
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr(lang, "সার্ভার থেকে পণ্য আনতে সমস্যা হয়েছে", "Could not sync products from server"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusError,
                            )
                            Text(rtdbError, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = onRefresh) {
                            Text(tr(lang, "আবার চেষ্টা", "Retry"))
                        }
                    }
                }
            }
        }

        if (isInitialSyncing && availableProducts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            tr(lang, "পণ্য লোড হচ্ছে...", "Loading products..."),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    EmptyStateView(
                        tr(lang, "এখনো কোনো পণ্য যোগ করা হয়নি", "No products listed yet"),
                        tr(lang, "দোকান মালিক পণ্য যোগ করলে সাথে সাথে এখানে দেখা যাবে", "Products added by the shop owner will appear here in real time"),
                        Icons.Outlined.PropaneTank,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onRefresh, modifier = Modifier.testTag("home_refresh_products_btn")) {
                        Icon(Icons.Outlined.Refresh, null)
                        Spacer(Modifier.width(6.dp))
                        Text(tr(lang, "পুনরায় লোড করুন", "Refresh Products"))
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { p ->
                val inStock = p.availableOnlineStock > 0
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProductThumbnail(p, size = 80.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${p.brandName} LPG", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${p.weightKg} KG", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${tr(lang, "এক্সচেঞ্জ", "Exchange")}: ${formatBdt(p.sellingPrice)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandTeal,
                                )
                                Text(
                                    "${tr(lang, "নতুন সিলিন্ডার", "New Cylinder")}: ${formatBdt(p.effectiveNewCylinderPrice)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                StatusPill(
                                    if (inStock) {
                                        tr(lang, "স্টকে আছে: ${p.availableOnlineStock}", "In Stock: ${p.availableOnlineStock}")
                                    } else {
                                        tr(lang, "স্টক শেষ", "Out of Stock")
                                    },
                                    when {
                                        !inStock -> StatusError
                                        p.availableOnlineStock <= p.lowStockAlert -> StatusWarning
                                        else -> StatusSuccess
                                    },
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = tr(
                                    lang,
                                    "এক্সচেঞ্জে ${p.brandName} ${p.weightKg}KG খালি সিলিন্ডার ফেরত লাগবে • কোনো টাকা ফেরতযোগ্য নয়",
                                    "Exchange requires ${p.brandName} ${p.weightKg}KG empty cylinder • Non-refundable",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAddToCart(p, false) },
                                enabled = inStock,
                                modifier = Modifier.weight(1f).testTag("order_exchange_${p.id}"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Outlined.AddShoppingCart, null)
                                Spacer(Modifier.width(4.dp))
                                Text(tr(lang, "এক্সচেঞ্জ", "Exchange"), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { onAddToCart(p, true) },
                                enabled = inStock,
                                modifier = Modifier.weight(1f).testTag("order_new_${p.id}"),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(tr(lang, "নতুন সিলিন্ডার", "New Cylinder"), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
