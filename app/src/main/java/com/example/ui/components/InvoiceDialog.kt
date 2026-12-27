package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.InvoiceData
import com.example.core.InvoiceHelper
import com.example.core.LocalAppLanguage
import com.example.core.ThermalPrinterHelper
import com.example.core.formatBdt
import com.example.core.formatInvoiceDateTime
import com.example.core.tr
import com.example.data.ShopSettingsEntity
import kotlinx.coroutines.launch

/**
 * Visually identical black-and-white 58mm thermal POS invoice preview
 * with one-tap Android WebView 58mm printing, Bluetooth ESC/POS printing, and PDF/WhatsApp share.
 */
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
    val shopName = settings.shopNameEn.ifBlank { settings.shopName }.ifBlank { "GAS CYLINDER SHOP" }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = tr(lang, "৫৮মিমি থার্মাল ইনভয়েস", "58mm Thermal Invoice"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Pure B&W 58mm thermal paper preview (identical to print HTML output)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.Black, RoundedCornerShape(4.dp))
                        .background(Color.White, RoundedCornerShape(4.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Header (centered, dynamic from Admin Settings)
                    Text(
                        text = shopName,
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = settings.address.ifBlank { "বাংলাদেশ" },
                        color = Color.Black,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Mobile: ${settings.phone.ifBlank { "-" }}",
                        color = Color.Black,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "SALES INVOICE",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    SolidThermalDivider()

                    // Invoice Number & Date (two columns)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Invoice: ${invoice.invoiceNumber}",
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Date: ${formatInvoiceDateTime(invoice.dateMillis)}",
                            color = Color.Black,
                            fontSize = 9.sp,
                            textAlign = TextAlign.End,
                        )
                    }

                    DashedThermalDivider()

                    // Customer Info (NO heading)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Name: ${invoice.customerName.ifBlank { "-" }}",
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Mobile: ${invoice.customerPhone.ifBlank { "-" }}",
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            textAlign = TextAlign.End,
                        )
                    }
                    Text(
                        text = "Address: ${invoice.deliveryAddress.ifBlank { "-" }}",
                        color = Color.Black,
                        fontSize = 9.5.sp,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Flat: ${invoice.customerFlat.ifBlank { "-" }}",
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Floor: ${invoice.customerFloor.ifBlank { "-" }}",
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            textAlign = TextAlign.End,
                        )
                    }

                    DashedThermalDivider()

                    // Product Details Table (NO heading)
                    Row(Modifier.fillMaxWidth()) {
                        Text("Description", color = Color.Black, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.56f))
                        Text("Qty", color = Color.Black, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.16f))
                        Text("Amount", color = Color.Black, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.28f))
                    }
                    DashedThermalDivider()

                    invoice.lines.forEach { line ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                            Text(line.title, color = Color.Black, fontSize = 9.5.sp, modifier = Modifier.weight(0.56f))
                            Text("${line.qty}", color = Color.Black, fontSize = 9.5.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.16f))
                            Text(formatBdt(line.lineTotal), color = Color.Black, fontSize = 9.5.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.28f))
                        }
                    }
                    if (invoice.emptyReturnRowQty > 0) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                            Text("Empty Cylinder Return", color = Color.Black, fontSize = 9.5.sp, modifier = Modifier.weight(0.56f))
                            Text("${invoice.emptyReturnRowQty}", color = Color.Black, fontSize = 9.5.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.16f))
                            Text("৳0", color = Color.Black, fontSize = 9.5.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.28f))
                        }
                    }

                    DashedThermalDivider()

                    // Calculation
                    ThermalSumRow("Subtotal", formatBdt(invoice.subtotal))
                    if (invoice.deliveryCharge > 0) {
                        ThermalSumRow("Delivery Charge", formatBdt(invoice.deliveryCharge))
                    }
                    ThermalSumRow("Discount", formatBdt(invoice.discount))
                    SolidThermalDivider()
                    ThermalSumRow("TOTAL", formatBdt(invoice.totalAmount), bold = true, fontSize = 11f)
                    SolidThermalDivider()
                    ThermalSumRow("Paid Amount", formatBdt(invoice.paidAmount))
                    ThermalSumRow("Previous Due", formatBdt(invoice.previousDue))
                    ThermalSumRow("CURRENT DUE", formatBdt(invoice.currentDue), bold = true, fontSize = 10f)
                    ThermalSumRow("Payment Method", invoice.paymentMethod)

                    DashedThermalDivider()

                    // Footer (centered)
                    Spacer(Modifier.height(2.dp))
                    Text("Thank You!", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text("আপনার কেনাকাটার জন্য ধন্যবাদ।", color = Color.Black, fontSize = 9.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text("Please visit again.", color = Color.Black, fontSize = 9.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Text("Powered by Gas Cylinder Management System", color = Color.Black, fontSize = 8.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }

                // Print Actions
                Button(
                    onClick = {
                        InvoiceHelper.printHtml58mm(context, settings, invoice) { err ->
                            onMessage(err)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("print_invoice_58mm_btn"),
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(tr(lang, "প্রিন্ট ইনভয়েস (58mm)", "Print Invoice (58mm)"), fontWeight = FontWeight.Bold)
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val text = InvoiceHelper.formatThermalReceipt(settings, invoice, settings.printerWidthMm)
                                ThermalPrinterHelper.printTextEscPos(context, settings.printerAddress, text)
                                    .onSuccess { onMessage(tr(lang, "ব্লুটুথ রশিদ প্রিন্ট হয়েছে", "BT receipt printed")) }
                                    .onFailure { onMessage(it.message ?: "Printer not connected") }
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("print_bt_thermal_btn"),
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("BT", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val pdf = InvoiceHelper.generatePdf(context, settings, invoice)
                                InvoiceHelper.sharePdf(context, pdf, whatsappOnly = false)
                            }.onFailure { onMessage(it.message ?: "PDF error") }
                        },
                        modifier = Modifier.weight(1f).testTag("share_pdf_btn"),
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
                        modifier = Modifier.weight(1f).testTag("share_wa_btn"),
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("WA", maxLines = 1)
                    }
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
private fun ThermalSumRow(label: String, value: String, bold: Boolean = false, fontSize: Float = 9.5f) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 0.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = Color.Black,
            fontSize = fontSize.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        )
        Text(
            text = value,
            color = Color.Black,
            fontSize = fontSize.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun DashedThermalDivider() {
    Canvas(modifier = Modifier.fillMaxWidth().height(8.dp)) {
        drawLine(
            color = Color.Black,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
        )
    }
}

@Composable
private fun SolidThermalDivider() {
    Canvas(modifier = Modifier.fillMaxWidth().height(6.dp)) {
        drawLine(
            color = Color.Black,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 2f,
        )
    }
}
