package com.example.ui.screens.customer

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppPermissionHelper
import com.example.core.LocalAppLanguage
import com.example.core.LocationHelper
import com.example.core.formatBdt
import com.example.core.toSafeDouble
import com.example.core.tr
import kotlinx.coroutines.launch
import com.example.data.AppUserEntity
import com.example.data.CartItem
import com.example.data.CustomerAddressEntity
import com.example.data.DeliveryOptions
import com.example.data.ShopSettingsEntity
import com.example.data.formatBrandEmptyBreakdownFromCart
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FloorFlatFields
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.components.formatFlatFloorSummary
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning

@Composable
fun CustomerCartCheckoutScreen(
    user: AppUserEntity?,
    settings: ShopSettingsEntity,
    cart: List<CartItem>,
    savedAddresses: List<CustomerAddressEntity>,
    isSubmitting: Boolean,
    onUpdateQty: (productId: String, isNew: Boolean, delta: Int) -> Unit,
    onSaveAddress: (CustomerAddressEntity) -> Unit,
    onDeleteAddress: (String) -> Unit,
    onRequireLogin: () -> Unit,
    onPlaceOrder: (name: String, phone: String, district: String, area: String, fullAddr: String, instructions: String, deliveryOption: String, distanceKm: Double, floor: String, flatSide: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = LocalAppLanguage.current
    val areas = remember(settings.serviceAreasCsv) { settings.serviceAreasCsv.split(",").map { it.trim() }.filter { it.isNotBlank() } }
    val hasStoreCoords = settings.storeLat != 0.0 || settings.storeLng != 0.0

    var deliveryOption by remember { mutableStateOf(DeliveryOptions.HOME_2KM) }
    var detectedDistanceKm by remember { mutableDoubleStateOf(-1.0) }
    var manualKmText by remember { mutableStateOf("") }
    var isDetectingLocation by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var locationNeedsSettings by remember { mutableStateOf(false) }
    var locationNeedsGpsOn by remember { mutableStateOf(false) }
    var outsideDeliveryArea by remember { mutableStateOf(false) }

    var recipient by remember(user?.id) { mutableStateOf(user?.name ?: "") }
    var phone by remember(user?.id) { mutableStateOf(user?.phone ?: "") }
    var district by remember { mutableStateOf("Dhaka") }
    var area by remember(areas) { mutableStateOf(areas.firstOrNull() ?: "Mirpur") }
    var fullAddress by remember(user?.id) { mutableStateOf(user?.address ?: "") }
    var floor by remember { mutableStateOf("") }
    var flatSide by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }

    fun applyDistanceKm(km: Double, sourceLabel: String) {
        detectedDistanceKm = km
        when {
            km <= 2.0 -> {
                deliveryOption = DeliveryOptions.HOME_2KM
                outsideDeliveryArea = false
                locationMessage = tr(
                    lang,
                    "$sourceLabel: ${LocationHelper.formatKm(km)} — ২ কিমি হোম ডেলিভারি (${formatBdt(settings.deliveryCharge2Km)}) নির্বাচিত।",
                    "$sourceLabel: ${LocationHelper.formatKm(km)} — 2 KM Home Delivery (${formatBdt(settings.deliveryCharge2Km)}) selected.",
                )
            }
            km <= 3.0 -> {
                deliveryOption = DeliveryOptions.HOME_3KM
                outsideDeliveryArea = false
                locationMessage = tr(
                    lang,
                    "$sourceLabel: ${LocationHelper.formatKm(km)} — ৩ কিমি হোম ডেলিভারি (${formatBdt(settings.deliveryCharge3Km)}) নির্বাচিত।",
                    "$sourceLabel: ${LocationHelper.formatKm(km)} — 3 KM Home Delivery (${formatBdt(settings.deliveryCharge3Km)}) selected.",
                )
            }
            else -> {
                deliveryOption = DeliveryOptions.STORE_PICKUP
                outsideDeliveryArea = true
                locationMessage = tr(
                    lang,
                    "$sourceLabel: ${LocationHelper.formatKm(km)} — ৩ কিমি ডেলিভারি এরিয়ার বাইরে। স্টোর পিকআপ (৳0) নির্বাচিত।",
                    "$sourceLabel: ${LocationHelper.formatKm(km)} — Outside 3 KM delivery zone. Store Pickup (৳0) selected.",
                )
            }
        }
    }

    fun detectAndCalculateDistance() {
        locationNeedsSettings = false
        locationNeedsGpsOn = false
        if (!LocationHelper.isLocationEnabled(context)) {
            locationNeedsGpsOn = true
            locationMessage = tr(
                lang,
                "ফোনের GPS / Location বন্ধ আছে। চালু করুন অথবা নিচে ম্যানুয়ালি দূরত্ব/ঠিকানা লিখুন।",
                "Phone GPS / Location is turned off. Turn it on or enter distance/address manually below.",
            )
            return
        }
        isDetectingLocation = true
        locationMessage = null
        scope.launch {
            LocationHelper.getCurrentCoordinates(context)
                .onSuccess { (lat, lng) ->
                    // Reverse-geocode GPS into human-readable address when available
                    val detected = LocationHelper.reverseGeocode(context, lat, lng)
                    if (detected != null) {
                        if (detected.fullAddress.isNotBlank()) fullAddress = detected.fullAddress
                        if (detected.area.isNotBlank()) area = detected.area
                        if (detected.district.isNotBlank()) district = detected.district
                    }
                    if (hasStoreCoords) {
                        val km = LocationHelper.distanceKm(lat, lng, settings.storeLat, settings.storeLng)
                        manualKmText = String.format(java.util.Locale.US, "%.2f", km)
                        applyDistanceKm(km, tr(lang, "GPS দূরত্ব", "GPS distance"))
                    } else {
                        locationMessage = tr(
                            lang,
                            "GPS ঠিকানা শনাক্ত হয়েছে (${String.format(java.util.Locale.US, "%.4f, %.4f", lat, lng)})। দোকানের GPS সেট না থাকায় নিচে দূরত্ব (KM) বা ডেলিভারি অপশন ম্যানুয়ালি দিন।",
                            "GPS address detected (${String.format(java.util.Locale.US, "%.4f, %.4f", lat, lng)}). Enter distance (KM) or pick a delivery option manually.",
                        )
                    }
                }
                .onFailure {
                    locationMessage = it.message ?: tr(lang, "লোকেশন শনাক্ত করা যায়নি — ম্যানুয়ালি লিখুন।", "Could not detect location — please enter manually.")
                }
            isDetectingLocation = false
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            locationNeedsSettings = false
            detectAndCalculateDistance()
        } else {
            locationNeedsSettings = true
            locationMessage = tr(
                lang,
                "লোকেশন অনুমতি দেওয়া হয়নি। সেটিংস থেকে অনুমতি দিন অথবা ম্যানুয়ালি ঠিকানা ও দূরত্ব লিখুন।",
                "Location permission denied. Open Settings to allow or enter address & KM manually.",
            )
        }
    }

    // Automatically detect distance once on checkout open if permission is already granted & store GPS is set
    LaunchedEffect(hasStoreCoords, cart.isNotEmpty()) {
        if (cart.isNotEmpty() && hasStoreCoords && detectedDistanceKm < 0 && LocationHelper.hasLocationPermission(context)) {
            detectAndCalculateDistance()
        }
    }

    val isStorePickup = deliveryOption == DeliveryOptions.STORE_PICKUP

    // Mandatory AUTOMATIC & NON-EDITABLE brand-matched empty cylinder return calculation
    val expectedEmptyReturn = remember(cart) { cart.sumOf { it.expectedEmptyReturn } }
    val emptyBreakdown = remember(cart) { formatBrandEmptyBreakdownFromCart(cart) }
    val gasSubtotal = remember(cart) { cart.sumOf { it.gasSubtotal } }
    val depositTotal = remember(cart) { cart.sumOf { it.depositSubtotal } }
    val deliveryCharge = if (cart.isEmpty()) 0.0 else when (deliveryOption) {
        DeliveryOptions.HOME_2KM -> settings.deliveryCharge2Km
        DeliveryOptions.HOME_3KM -> settings.deliveryCharge3Km
        DeliveryOptions.STORE_PICKUP -> 0.0
        else -> settings.deliveryCharge2Km
    }
    val grandTotal = gasSubtotal + depositTotal + deliveryCharge

    if (cart.isEmpty()) {
        EmptyStateView(
            tr(lang, "আপনার কার্ট খালি", "Your cart is empty"),
            tr(lang, "হোম থেকে এলপিজি সিলিন্ডার নির্বাচন করুন", "Add LPG cylinders from Home to place a COD order"),
            Icons.Outlined.ShoppingCart,
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(tr(lang, "কার্ট ও চেকআউট", "Cart & Checkout"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        items(cart, key = { "${it.product.id}_${it.isNewCylinder}" }) { item ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProductThumbnail(item.product, size = 60.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${item.product.brandName} ${item.product.weightKg}KG", fontWeight = FontWeight.Bold)
                        StatusPill(
                            if (item.isNewCylinder) tr(lang, "নতুন সিলিন্ডার (${formatBdt(item.unitPrice)} • অফেরতযোগ্য)", "New Cylinder (${formatBdt(item.unitPrice)} • Non-refundable)")
                            else tr(lang, "এক্সচেঞ্জ: ${item.requiredEmptyCylinderLabel} খালি x${item.expectedEmptyReturn}", "Exchange: ${item.requiredEmptyCylinderLabel} empty x${item.expectedEmptyReturn}"),
                            if (item.isNewCylinder) StatusWarning else BrandTeal,
                        )
                        Text(formatBdt(item.lineTotal), fontWeight = FontWeight.Bold, color = BrandTeal)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onUpdateQty(item.product.id, item.isNewCylinder, -1) }) {
                            Icon(Icons.Outlined.Remove, contentDescription = "Decrease")
                        }
                        Text("${item.qty}", fontWeight = FontWeight.Bold)
                        IconButton(onClick = { onUpdateQty(item.product.id, item.isNewCylinder, +1) }) {
                            Icon(Icons.Outlined.Add, contentDescription = "Increase")
                        }
                    }
                }
            }
        }

        // MANDATORY NON-EDITABLE AUTOMATIC EMPTY CYLINDER RETURN BANNER
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, null, tint = BrandEmerald)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr(lang, "স্বয়ংক্রিয় খালি সিলিন্ডার ফেরত (লকড)", "Auto Empty Cylinder Return (Locked)"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            if (expectedEmptyReturn > 0) {
                                tr(
                                    lang,
                                    "একই ব্র্যান্ডের খালি সিলিন্ডার ফেরত দিতে হবে: $emptyBreakdown\n(সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়)",
                                    "Must return exact same-brand empty cylinder(s): $emptyBreakdown\n(No money is refunded for cylinders)",
                                )
                            } else {
                                tr(
                                    lang,
                                    "নতুন সিলিন্ডার অর্ডার — খালি ফেরত লাগবে না (অফেরতযোগ্য)।",
                                    "New cylinder order — no empty return required (non-refundable).",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "$expectedEmptyReturn",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = BrandEmerald,
                    )
                }
            }
        }

        // Delivery Method Selector (Auto-detect GPS KM + 2 KM / 3 KM / Store Pickup)
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(lang, "ডেলিভারি / পিকআপ নির্বাচন করুন", "Select Delivery / Pickup Option"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedButton(
                        enabled = !isDetectingLocation,
                        onClick = {
                            if (LocationHelper.hasLocationPermission(context)) {
                                detectAndCalculateDistance()
                            } else {
                                locationPermLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("auto_detect_distance_btn"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Outlined.MyLocation, null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isDetectingLocation) tr(lang, "GPS লোকেশন শনাক্ত হচ্ছে...", "Detecting GPS & address...")
                            else tr(lang, "অটো GPS লোকেশন ও দূরত্ব (KM) নিন", "Auto-Detect GPS Address & KM"),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = manualKmText,
                            onValueChange = { raw ->
                                manualKmText = raw
                                val km = raw.toSafeDouble()
                                if (km != null && km >= 0.0) {
                                    applyDistanceKm(km, tr(lang, "ম্যানুয়াল দূরত্ব", "Manual distance"))
                                }
                            },
                            label = { Text(tr(lang, "ম্যানুয়াল দূরত্ব (KM)", "Manual Distance (KM)")) },
                            placeholder = { Text("1.5") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("manual_km_input"),
                        )
                    }
                    if (locationNeedsGpsOn || locationNeedsSettings) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (locationNeedsGpsOn) {
                                TextButton(onClick = { AppPermissionHelper.openLocationSettings(context) }) {
                                    Text(tr(lang, "GPS চালু করুন", "Turn On GPS"))
                                }
                            }
                            if (locationNeedsSettings) {
                                TextButton(onClick = { AppPermissionHelper.openAppSettings(context) }) {
                                    Text(tr(lang, "অ্যাপ সেটিংস খুলুন", "Open App Settings"))
                                }
                            }
                        }
                    }
                    locationMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (outsideDeliveryArea) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                msg,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (outsideDeliveryArea) StatusError else BrandEmerald,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    val options = listOf(
                        Triple(
                            DeliveryOptions.HOME_2KM,
                            tr(lang, "হোম ডেলিভারি (২ কিমি-এর মধ্যে)", "Home Delivery (within 2 KM)"),
                            settings.deliveryCharge2Km,
                        ),
                        Triple(
                            DeliveryOptions.HOME_3KM,
                            tr(lang, "হোম ডেলিভারি (৩ কিমি-এর মধ্যে)", "Home Delivery (within 3 KM)"),
                            settings.deliveryCharge3Km,
                        ),
                        Triple(
                            DeliveryOptions.STORE_PICKUP,
                            tr(lang, "স্টোর পিকআপ (দোকান থেকে সংগ্রহ)", "Store Pickup (Collect from shop)"),
                            0.0,
                        ),
                    )
                    options.forEach { (key, label, fee) ->
                        val selected = deliveryOption == key
                        FilterChip(
                            selected = selected,
                            onClick = { deliveryOption = key },
                            modifier = Modifier.fillMaxWidth().testTag("delivery_option_$key"),
                            label = {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                    Text(
                                        if (fee <= 0.0) tr(lang, "৳0 (ফ্রি)", "৳0 (Free)") else formatBdt(fee),
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) BrandEmerald else BrandTeal,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }

        // Saved addresses quick pick (only when signed in & home delivery)
        if (user != null && !isStorePickup && savedAddresses.isNotEmpty()) {
            item {
                Text(tr(lang, "সংরক্ষিত ঠিকানা", "Saved Addresses"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                savedAddresses.forEach { addr ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        onClick = {
                            recipient = addr.recipientName
                            phone = addr.phone
                            district = addr.district
                            area = addr.area
                            fullAddress = addr.fullAddress
                            floor = addr.floor
                            flatSide = addr.flatSide
                            instructions = addr.instructions
                        },
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${addr.recipientName} (${addr.area})", fontWeight = FontWeight.SemiBold)
                                val flatFloor = formatFlatFloorSummary(addr.flatSide, addr.floor)
                                Text(
                                    if (flatFloor.isNotBlank()) "${addr.fullAddress} ($flatFloor)" else addr.fullAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            IconButton(onClick = { onDeleteAddress(addr.id) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = StatusError)
                            }
                        }
                    }
                }
            }
        }

        // Delivery address / pickup info form (signed-in users) OR login prompt (guest users)
        if (user != null) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isStorePickup) tr(lang, "পিকআপ যোগাযোগের তথ্য", "Pickup Contact Info")
                            else tr(lang, "ডেলিভারি ঠিকানা", "Delivery Address"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(recipient, { recipient = it }, label = { Text(tr(lang, "প্রাপকের নাম", "Recipient Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(phone, { phone = it }, label = { Text(tr(lang, "মোবাইল নম্বর", "Mobile Number")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (isStorePickup) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(tr(lang, "দোকান থেকে সংগ্রহের ঠিকানা:", "Pickup Shop Address:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(settings.address, style = MaterialTheme.typography.bodySmall)
                                    Text(settings.openingHours, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            OutlinedTextField(instructions, { instructions = it }, label = { Text(tr(lang, "নোট / আসার সময় (ঐচ্ছিক)", "Pickup Note / Time (optional)")) }, modifier = Modifier.fillMaxWidth())
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(district, { district = it }, label = { Text(tr(lang, "জেলা", "District")) }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(area, { area = it }, label = { Text(tr(lang, "এলাকা", "Area")) }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            OutlinedTextField(fullAddress, { fullAddress = it }, label = { Text(tr(lang, "পূর্ণ ঠিকানা (বাড়ি/রোড)", "Full Address (House/Road)")) }, modifier = Modifier.fillMaxWidth())
                            FloorFlatFields(
                                flatSide = flatSide,
                                floor = floor,
                                onFlatSideChange = { flatSide = it },
                                onFloorChange = { floor = it },
                            )
                            OutlinedTextField(instructions, { instructions = it }, label = { Text(tr(lang, "নির্দেশনা (ঐচ্ছিক)", "Delivery Instructions")) }, modifier = Modifier.fillMaxWidth())
                            TextButton(onClick = {
                                onSaveAddress(
                                    CustomerAddressEntity(
                                        id = "",
                                        customerId = user.id,
                                        recipientName = recipient,
                                        phone = phone,
                                        district = district,
                                        area = area,
                                        fullAddress = fullAddress,
                                        floor = floor.trim(),
                                        flatSide = flatSide.trim(),
                                        instructions = instructions,
                                        isDefault = false,
                                    )
                                )
                            }) {
                                Text(tr(lang, "+ এই ঠিকানা সংরক্ষণ করুন", "+ Save this address"))
                            }
                        }
                    }
                }
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            tr(lang, "চেকআউটের জন্য লগইন বা একাউন্ট তৈরি করুন", "Login or Create Account to Checkout"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            tr(
                                lang,
                                "পণ্য ব্রাউজ ও কার্টে যোগ করতে লগইন লাগে না। অর্ডার কনফার্ম করতে লগইন করুন — আপনার কার্ট সংরক্ষিত থাকবে।",
                                "No login is needed to browse. Sign in or create an account to confirm your COD order — your cart will be kept.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        // COD ONLY Payment Notice + Totals
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Payments, null, tint = BrandTeal)
                        Spacer(Modifier.width(8.dp))
                        Text(tr(lang, "পেমেন্ট পদ্ধতি: CASH ON DELIVERY (COD)", "Payment: CASH ON DELIVERY (COD)"), fontWeight = FontWeight.Bold)
                    }
                    Text(
                        tr(lang, "কোনো অনলাইন পেমেন্ট বা অগ্রিম নেওয়া হয় না। পণ্য হাতে পেয়ে নগদ পরিশোধ করুন।", "Cash on Delivery ONLY. No bKash, Nagad, card, or advance online payments."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    SummaryRow(tr(lang, "পণ্যের মূল্য", "Subtotal"), formatBdt(gasSubtotal))
                    SummaryRow(
                        DeliveryOptions.label(deliveryOption, lang.code == "bn"),
                        if (deliveryCharge <= 0.0) "৳0" else formatBdt(deliveryCharge),
                    )
                    SummaryRow(tr(lang, "মোট প্রদেয় (COD)", "Total Payable (COD)"), formatBdt(grandTotal), bold = true)
                    Text(
                        tr(lang, "সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়।", "No money is refunded for cylinders."),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (user == null) {
                        Button(
                            onClick = onRequireLogin,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("guest_checkout_login_btn"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Login, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr(lang, "লগইন / একাউন্ট তৈরি করে অর্ডার করুন", "Login / Sign Up to Checkout"), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            enabled = !isSubmitting && phone.isNotBlank() && (isStorePickup || fullAddress.isNotBlank()),
                            onClick = { showConfirm = true },
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("review_place_order_btn"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null)
                            Spacer(Modifier.width(6.dp))
                            Text(tr(lang, "অর্ডার নিশ্চিত করুন", "Review & Place Order"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(tr(lang, "চূড়ান্ত অর্ডার নিশ্চিতকরণ", "Final Order Confirmation")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${tr(lang, "গ্রাহক", "Customer")}: $recipient ($phone)", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${tr(lang, "ধরন", "Method")}: ${DeliveryOptions.label(deliveryOption, lang.code == "bn")}" +
                            if (detectedDistanceKm >= 0) " (${LocationHelper.formatKm(detectedDistanceKm)})" else "",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandTeal,
                    )
                    Text(
                        if (isStorePickup) "${tr(lang, "পিকআপ ঠিকানা", "Pickup Shop")}: ${settings.address}"
                        else "${tr(lang, "ঠিকানা", "Address")}: $fullAddress, $area, $district",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!isStorePickup && (flatSide.isNotBlank() || floor.isNotBlank())) {
                        Text(
                            formatFlatFloorSummary(flatSide, floor),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    HorizontalDivider()
                    cart.forEach {
                        Text("• ${it.product.brandName} ${it.product.weightKg}KG x${it.qty}${if (it.isNewCylinder) " (New)" else ""}: ${formatBdt(it.lineTotal)}", style = MaterialTheme.typography.bodySmall)
                    }
                    HorizontalDivider()
                    Text("${tr(lang, "খালি সিলিন্ডার ফেরত (একই ব্র্যান্ড)", "Expected Empty Return (Same Brand)")}: $expectedEmptyReturn${if (emptyBreakdown.isNotBlank()) " ($emptyBreakdown)" else ""}", fontWeight = FontWeight.Bold, color = BrandEmerald)
                    Text("${tr(lang, "সিলিন্ডার বাবদ কোনো টাকা ফেরতযোগ্য নয়।", "No money is refunded for cylinders.")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${tr(lang, "ডেলিভারি চার্জ", "Delivery Charge")}: ${formatBdt(deliveryCharge)}", style = MaterialTheme.typography.bodySmall)
                    Text("${tr(lang, "মোট প্রদেয় (COD)", "Total Payable (COD)")}: ${formatBdt(grandTotal)}", fontWeight = FontWeight.Bold)
                    Text(tr(lang, "পেমেন্ট: শুধুমাত্র ক্যাশ অন ডেলিভারি", "Payment Method: Cash on Delivery"), style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSubmitting,
                    onClick = {
                        showConfirm = false
                        onPlaceOrder(
                            recipient,
                            phone,
                            district,
                            if (isStorePickup) "Store Pickup" else area,
                            if (isStorePickup) "Store Pickup — ${settings.address}" else fullAddress,
                            instructions,
                            deliveryOption,
                            detectedDistanceKm,
                            if (isStorePickup) "" else floor.trim(),
                            if (isStorePickup) "" else flatSide.trim(),
                        )
                    },
                    modifier = Modifier.testTag("final_place_order_btn"),
                ) {
                    Text(tr(lang, "অর্ডার দিন (COD)", "Place Order"))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showConfirm = false }) { Text(tr(lang, "বাতিল", "Back")) }
            },
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, color = if (bold) BrandTeal else MaterialTheme.colorScheme.onSurface)
    }
}
