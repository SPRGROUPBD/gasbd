package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.InvoiceData
import com.example.core.InvoiceHelper
import com.example.core.LocalAppLanguage
import com.example.core.ThermalPrinterHelper
import com.example.core.formatBdt
import com.example.core.formatDateTime
import com.example.core.paymentStatusLabel
import com.example.core.tr
import com.example.data.ShopSettingsEntity
import kotlinx.coroutines.launch

@Composable
fun InvoicePreviewDialog(
    invoice: InvoiceData,
    settings: ShopSettingsEntity,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "${tr(lang, "ইনভয়েস", "Invoice")} #${invoice.invoiceNumber}",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (lang.code == "bn") settings.shopName else settings.shopNameEn,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${settings.address} • ${settings.phone}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatDateTime(invoice.dateMillis),
                    style = MaterialTheme.typography.bodySmall,
                )
                HorizontalDivider()
                Text(
                    text = "${tr(lang, "গ্রাহক", "Customer")}: ${invoice.customerName} (${invoice.customerPhone})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = invoice.deliveryAddress,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider()
                invoice.lines.forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(line.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("${line.qty} x ${formatBdt(line.unitPrice)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatBdt(line.lineTotal), fontWeight = FontWeight.SemiBold)
                    }
                }
                HorizontalDivider()
                InvoiceSumRow(tr(lang, "উপমোট", "Subtotal"), formatBdt(invoice.subtotal))
                if (invoice.depositAmount > 0) {
                    InvoiceSumRow(tr(lang, "সিলিন্ডার ডিপোজিট", "Deposit"), formatBdt(invoice.depositAmount))
                }
                if (invoice.deliveryCharge > 0) {
                    InvoiceSumRow(tr(lang, "ডেলিভারি চার্জ", "Delivery"), formatBdt(invoice.deliveryCharge))
                }
                if (invoice.discount > 0) {
                    InvoiceSumRow(tr(lang, "ছাড়", "Discount"), "-${formatBdt(invoice.discount)}")
                }
                InvoiceSumRow(tr(lang, "সর্বমোট", "TOTAL"), formatBdt(invoice.totalAmount), bold = true)
                InvoiceSumRow(tr(lang, "পরিশোধিত", "Paid"), formatBdt(invoice.paidAmount))
                InvoiceSumRow(tr(lang, "বাকি", "Due"), formatBdt(invoice.dueAmount))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${tr(lang, "খালি সিলিন্ডার ফেরত", "Empty Return")}: ${tr(lang, "প্রত্যাশিত", "Exp")} ${invoice.expectedEmptyReturn} / ${tr(lang, "প্রাপ্ত", "Rcv")} ${invoice.actualEmptyReceived}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (invoice.emptyReturnBreakdown.isNotBlank()) {
                            Text(
                                text = tr(lang, "একই ব্র্যান্ডের খালি: ${invoice.emptyReturnBreakdown}", "Same-brand empty: ${invoice.emptyReturnBreakdown}"),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Text(
                            text = "${invoice.paymentMethod} • ${paymentStatusLabel(invoice.paymentStatus, lang)}",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                // Compact thermal receipt preview block
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = InvoiceHelper.formatThermalReceipt(settings, invoice, settings.printerWidthMm),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        modifier = Modifier.padding(8.dp),
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val pdf = InvoiceHelper.generatePdf(context, settings, invoice)
                                InvoiceHelper.sharePdf(context, pdf, whatsappOnly = false)
                            }.onFailure { onMessage(it.message ?: "PDF error") }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val pdf = InvoiceHelper.generatePdf(context, settings, invoice)
                                InvoiceHelper.sharePdf(context, pdf, whatsappOnly = true)
                            }.onFailure { onMessage(it.message ?: "Share error") }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("WA", maxLines = 1)
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            val text = InvoiceHelper.formatThermalReceipt(settings, invoice, settings.printerWidthMm)
                            ThermalPrinterHelper.printTextEscPos(context, settings.printerAddress, text)
                                .onSuccess { onMessage(tr(lang, "রশিদ প্রিন্ট হয়েছে", "Receipt printed")) }
                                .onFailure { onMessage(it.message ?: "Printer not connected") }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("${tr(lang, "থার্মাল প্রিন্ট", "Thermal Print")} (${settings.printerWidthMm}mm)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(lang, "বন্ধ করুন", "Close"))
            }
        },
    )
}

@Composable
private fun InvoiceSumRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}
