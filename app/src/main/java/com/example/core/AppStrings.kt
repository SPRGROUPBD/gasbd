package com.example.core

import androidx.compose.runtime.compositionLocalOf
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguage(val code: String, val label: String) {
    BENGALI("bn", "বাংলা"),
    ENGLISH("en", "English"),
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.BENGALI }

/**
 * Compact bilingual text resolver for instant Bengali (default) / English switching
 * across every screen without requiring an Activity recreate.
 */
fun tr(lang: AppLanguage, bn: String, en: String): String =
    if (lang == AppLanguage.BENGALI) bn else en

fun formatBdt(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        maximumFractionDigits = 2
    }
    return "৳${formatter.format(amount)}"
}

fun normalizeDigits(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) {
        sb.append(
            when (ch) {
                '০' -> '0'
                '১' -> '1'
                '২' -> '2'
                '৩' -> '3'
                '৪' -> '4'
                '৫' -> '5'
                '৬' -> '6'
                '৭' -> '7'
                '৮' -> '8'
                '৯' -> '9'
                else -> ch
            }
        )
    }
    return sb.toString().trim()
}

fun String.toSafeDouble(): Double? = normalizeDigits(this).replace(",", "").toDoubleOrNull()

fun String.toSafeInt(): Int? = normalizeDigits(this).replace(",", "").toIntOrNull()

/**
 * Normalizes phone numbers (Bengali digits, spaces, dashes, +880/880 prefix)
 * while leaving usernames/emails (e.g. "admin", "admin@gasmanager.bd") untouched.
 */
fun normalizePhoneOrId(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.any { it.isLetter() || it == '@' }) return trimmed
    val digits = normalizeDigits(trimmed).filter { it.isDigit() }
    return when {
        digits.startsWith("8801") && digits.length == 13 -> digits.removePrefix("88")
        else -> digits.ifBlank { normalizeDigits(trimmed) }
    }
}

fun formatDate(millis: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(millis))

fun formatDateTime(millis: Long): String =
    SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(millis))

fun formatInvoiceDateTime(millis: Long): String =
    SimpleDateFormat("dd-MM-yyyy | hh:mm a", Locale.US).format(Date(millis))

fun formatShortTime(millis: Long): String =
    SimpleDateFormat("hh:mm a", Locale.US).format(Date(millis))

fun roleLabel(role: String, lang: AppLanguage): String = when (role.uppercase()) {
    "OWNER" -> tr(lang, "মালিক / অ্যাডমিন", "Owner / Admin")
    "MANAGER" -> tr(lang, "ম্যানেজার", "Manager")
    "SALESMAN" -> tr(lang, "সেলসম্যান", "Salesman")
    "DELIVERY_MAN" -> tr(lang, "ডেলিভারি ম্যান", "Delivery Man")
    "CUSTOMER" -> tr(lang, "গ্রাহক", "Customer")
    else -> role
}

fun orderStatusLabel(status: String, lang: AppLanguage): String = when (status.uppercase()) {
    "PENDING" -> tr(lang, "অপেক্ষমাণ", "Pending")
    "CONFIRMED" -> tr(lang, "নিশ্চিত", "Confirmed")
    "PROCESSING" -> tr(lang, "প্রস্তুত হচ্ছে", "Processing")
    "OUT_FOR_DELIVERY" -> tr(lang, "ডেলিভারিতে আছে", "Out for Delivery")
    "DELIVERED" -> tr(lang, "ডেলিভারি সম্পন্ন", "Delivered")
    "CANCELLED" -> tr(lang, "বাতিল", "Cancelled")
    else -> status
}

fun paymentStatusLabel(status: String, lang: AppLanguage): String = when (status.uppercase()) {
    "UNPAID" -> tr(lang, "অপরিশোধিত", "Unpaid")
    "PAID" -> tr(lang, "পরিশোধিত", "Paid")
    "PARTIALLY_PAID" -> tr(lang, "আংশিক পরিশোধিত", "Partially Paid")
    "REFUND_PENDING" -> tr(lang, "রিফান্ড বাকি", "Refund Pending")
    "REFUNDED" -> tr(lang, "রিফান্ড সম্পন্ন", "Refunded")
    else -> status
}
