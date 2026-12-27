package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.AppPermissionHelper
import com.example.core.LocalAppLanguage
import com.example.core.LocationHelper
import com.example.core.tr
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun AppPermissionsCard(
    modifier: Modifier = Modifier,
    onRetrySync: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isOnline by remember { mutableStateOf(AppPermissionHelper.isInternetAvailable(context)) }
    var hasLocPerm by remember { mutableStateOf(AppPermissionHelper.hasLocationPermission(context)) }
    var gpsEnabled by remember { mutableStateOf(LocationHelper.isLocationEnabled(context)) }
    var hasNotifPerm by remember { mutableStateOf(AppPermissionHelper.hasNotificationPermission(context)) }

    fun refreshStates() {
        isOnline = AppPermissionHelper.isInternetAvailable(context)
        hasLocPerm = AppPermissionHelper.hasLocationPermission(context)
        gpsEnabled = LocationHelper.isLocationEnabled(context)
        hasNotifPerm = AppPermissionHelper.hasNotificationPermission(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshStates()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshStates()
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshStates()
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                tr(lang, "ইন্টারনেট ও অ্যাপ পারমিশন", "Internet & App Permissions"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )

            PermissionStatusRow(
                icon = Icons.Outlined.Wifi,
                label = tr(lang, "ইন্টারনেট সংযোগ", "Internet Connection"),
                statusText = if (isOnline) tr(lang, "সংযুক্ত", "Online") else tr(lang, "অফলাইন", "Offline"),
                statusColor = if (isOnline) StatusSuccess else StatusError,
                actionLabel = if (onRetrySync != null) tr(lang, "চেক", "Retry") else null,
                onAction = {
                    refreshStates()
                    onRetrySync?.invoke()
                },
            )
            HorizontalDivider()

            val (locLabel, locColor, locAction) = when {
                !hasLocPerm -> Triple(
                    tr(lang, "অনুমতি নেই", "Not Allowed"),
                    StatusError,
                    tr(lang, "অনুমতি দিন", "Allow"),
                )
                !gpsEnabled -> Triple(
                    tr(lang, "GPS বন্ধ", "GPS Off"),
                    StatusWarning,
                    tr(lang, "চালু করুন", "Turn On"),
                )
                else -> Triple(
                    tr(lang, "সক্রিয়", "Ready"),
                    StatusSuccess,
                    null,
                )
            }
            PermissionStatusRow(
                icon = Icons.Outlined.LocationOn,
                label = tr(lang, "লোকেশন (GPS)", "Location (GPS)"),
                statusText = locLabel,
                statusColor = locColor,
                actionLabel = locAction,
                onAction = {
                    when {
                        !hasLocPerm -> locLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                        !gpsEnabled -> AppPermissionHelper.openLocationSettings(context)
                        else -> AppPermissionHelper.openAppSettings(context)
                    }
                },
            )
            HorizontalDivider()

            PermissionStatusRow(
                icon = Icons.Outlined.Notifications,
                label = tr(lang, "নোটিফিকেশন", "Notifications"),
                statusText = if (hasNotifPerm) tr(lang, "অনুমোদিত", "Allowed") else tr(lang, "বন্ধ", "Blocked"),
                statusColor = if (hasNotifPerm) StatusSuccess else StatusWarning,
                actionLabel = if (!hasNotifPerm) tr(lang, "অনুমতি দিন", "Allow") else null,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        AppPermissionHelper.openNotificationSettings(context)
                    }
                },
            )
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    label: String,
    statusText: String,
    statusColor: androidx.compose.ui.graphics.Color,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = BrandTeal)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            StatusPill(statusText, statusColor)
        }
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}
