package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.LocalAppLanguage
import com.example.core.tr
import com.example.ui.theme.BrandEmerald
import com.example.ui.theme.BrandTeal

@Composable
fun AuthScreen(
    darkTheme: Boolean,
    authError: String?,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onLogin: (String, String) -> Unit,
    onRegisterCustomer: (String, String, String, String) -> Unit,
    onResetPassword: (String, String, (Boolean) -> Unit) -> Unit,
    onClearError: () -> Unit,
    onBackToStore: (() -> Unit)? = null,
) {
    val lang = LocalAppLanguage.current
    var mode by remember { mutableIntStateOf(0) } // 0 = Login, 1 = Customer Registration
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }

    var regName by remember { mutableStateOf("") }
    var regPhone by remember { mutableStateOf("") }
    var regAddress by remember { mutableStateOf("") }
    var regPin by remember { mutableStateOf("") }
    var showOtpDialog by remember { mutableStateOf(false) }
    var generatedOtp by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }
    var otpError by remember { mutableStateOf<String?>(null) }

    var showResetDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()),
    ) {
        // Hero Header with generated LPG artwork
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.img_hero_lpg),
                contentDescription = "Gas Manager BD",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                BrandEmerald.copy(alpha = 0.35f),
                                BrandEmerald.copy(alpha = 0.88f),
                            )
                        )
                    ),
            )
            if (onBackToStore != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.35f),
                    modifier = Modifier.align(Alignment.TopStart).padding(top = 12.dp, start = 12.dp),
                ) {
                    IconButton(onClick = onBackToStore, modifier = Modifier.testTag("auth_back_to_store_btn")) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = tr(lang, "স্টোরে ফিরুন", "Back to Store"),
                            tint = Color.White,
                        )
                    }
                }
            }
            // Theme + Language controls
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.32f),
                ) {
                    IconButton(onClick = onToggleLanguage, modifier = Modifier.testTag("auth_lang_toggle")) {
                        Icon(Icons.Outlined.Translate, contentDescription = "Language", tint = Color.White)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.32f),
                ) {
                    IconButton(onClick = onToggleTheme, modifier = Modifier.testTag("auth_theme_toggle")) {
                        Icon(
                            if (darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = "Theme",
                            tint = Color.White,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BrandTeal),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, tint = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Gas Manager BD",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = tr(
                                lang,
                                "এলপিজি ব্যবসা পরিচালনা ও অনলাইন অর্ডার সিস্টেম",
                                "LPG Retail Operations & Online Ordering",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f),
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0,
                    onClick = { mode = 0; onClearError() },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("auth_tab_login"),
                ) {
                    Text(tr(lang, "লগইন", "Sign In"))
                }
                SegmentedButton(
                    selected = mode == 1,
                    onClick = { mode = 1; onClearError() },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("auth_tab_register"),
                ) {
                    Text(tr(lang, "গ্রাহক নিবন্ধন", "Customer Sign Up"))
                }
            }

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (mode == 0) {
                        Text(
                            tr(lang, "আপনার অ্যাকাউন্টে প্রবেশ করুন", "Access Your Workspace"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = identifier,
                            onValueChange = { identifier = it; onClearError() },
                            label = { Text(tr(lang, "অ্যাডমিন আইডি / মোবাইল বা ইমেইল", "Admin ID / Mobile or Email")) },
                            leadingIcon = { Icon(Icons.Outlined.Phone, null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("login_identifier_input"),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; onClearError() },
                            label = { Text(tr(lang, "পাসওয়ার্ড / পিন", "Password / PIN")) },
                            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                            trailingIcon = {
                                IconButton(onClick = { showPass = !showPass }) {
                                    Icon(
                                        if (showPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "Toggle password",
                                    )
                                }
                            },
                            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("login_password_input"),
                        )
                        if (!authError.isNullOrBlank()) {
                            Text(authError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = { onLogin(identifier, password) },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("login_submit_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(tr(lang, "লগইন করুন", "Sign In"), fontWeight = FontWeight.Bold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { showResetDialog = true }) {
                                Text(tr(lang, "পাসওয়ার্ড ভুলে গেছেন?", "Forgot Password?"))
                            }
                        }
                    } else {
                        Text(
                            tr(lang, "নতুন গ্রাহক অ্যাকাউন্ট", "New Customer Registration"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        OutlinedTextField(
                            value = regName,
                            onValueChange = { regName = it },
                            label = { Text(tr(lang, "পূর্ণ নাম", "Full Name")) },
                            leadingIcon = { Icon(Icons.Outlined.Person, null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("reg_name_input"),
                        )
                        OutlinedTextField(
                            value = regPhone,
                            onValueChange = { regPhone = it },
                            label = { Text(tr(lang, "মোবাইল নম্বর (01XXXXXXXXX)", "Mobile Number")) },
                            leadingIcon = { Icon(Icons.Outlined.Phone, null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("reg_phone_input"),
                        )
                        OutlinedTextField(
                            value = regAddress,
                            onValueChange = { regAddress = it },
                            label = { Text(tr(lang, "ডেলিভারি ঠিকানা", "Delivery Address")) },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("reg_address_input"),
                        )
                        OutlinedTextField(
                            value = regPin,
                            onValueChange = { regPin = it },
                            label = { Text(tr(lang, "পিন সেট করুন (কমপক্ষে ৪ অক্ষর)", "Set PIN (min 4 chars)")) },
                            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("reg_pin_input"),
                        )
                        if (!authError.isNullOrBlank()) {
                            Text(authError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        Button(
                            onClick = {
                                if (regName.isBlank() || regPhone.length < 10 || regPin.length < 4) {
                                    onRegisterCustomer(regName, regPhone, regPin, regAddress)
                                } else {
                                    generatedOtp = (100000..999999).random().toString()
                                    otpInput = ""
                                    otpError = null
                                    showOtpDialog = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("reg_verify_otp_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(tr(lang, "OTP যাচাই ও নিবন্ধন", "Verify OTP & Register"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (onBackToStore != null) {
                OutlinedButton(
                    onClick = onBackToStore,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("continue_guest_btn"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(tr(lang, "লগইন ছাড়াই পণ্য দেখুন", "Continue Browsing as Guest"))
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = tr(
                        lang,
                        "Firebase Realtime Database সংযুক্ত (ফোল্ডার: \"Gas Manager BD\") + Room অফলাইন ক্যাশ। লগইন করলে ভূমিকা অনুযায়ী ড্যাশবোর্ড স্বয়ংক্রিয়ভাবে ওপেন হবে।",
                        "Connected to Firebase Realtime Database (folder: \"Gas Manager BD\") + Room offline cache. Signing in auto-routes to your role dashboard.",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }

    if (showOtpDialog) {
        AlertDialog(
            onDismissRequest = { showOtpDialog = false },
            title = { Text(tr(lang, "মোবাইল OTP যাচাই", "Mobile OTP Verification")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            lang,
                            "$regPhone নম্বরের জন্য লোকাল যাচাই কোড: $generatedOtp",
                            "Local verification code for $regPhone: $generatedOtp",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = otpInput,
                        onValueChange = { otpInput = it; otpError = null },
                        label = { Text("6-digit OTP") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    otpError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (otpInput.trim() == generatedOtp) {
                        showOtpDialog = false
                        onRegisterCustomer(regName, regPhone, regPin, regAddress)
                    } else {
                        otpError = tr(lang, "ভুল OTP কোড", "Invalid OTP code")
                    }
                }) {
                    Text(tr(lang, "যাচাই করুন", "Verify"))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showOtpDialog = false }) { Text(tr(lang, "বাতিল", "Cancel")) }
            },
        )
    }

    if (showResetDialog) {
        var rPhone by remember { mutableStateOf(identifier) }
        var rPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(tr(lang, "পাসওয়ার্ড রিসেট (শুধুমাত্র গ্রাহক)", "Reset Password (Customers Only)")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(
                            lang,
                            "নিরাপত্তার জন্য অ্যাডমিন বা স্টাফ পাসওয়ার্ড এখান থেকে রিসেট করা যাবে না।",
                            "For security, Admin and staff passwords cannot be reset here.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(rPhone, { rPhone = it }, label = { Text(tr(lang, "গ্রাহকের মোবাইল নম্বর", "Customer Mobile")) }, singleLine = true)
                    OutlinedTextField(rPin, { rPin = it }, label = { Text(tr(lang, "নতুন পিন", "New PIN")) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { onResetPassword(rPhone, rPin) { ok -> if (ok) showResetDialog = false } }) {
                    Text(tr(lang, "রিসেট", "Reset"))
                }
            },
            dismissButton = { TextButton(onClick = { showResetDialog = false }) { Text(tr(lang, "বন্ধ", "Close")) } },
        )
    }
}
