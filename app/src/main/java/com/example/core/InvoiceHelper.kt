package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.DeliveryOptions
import com.example.data.OnlineOrderEntity
import com.example.data.OrderItemEntity
import com.example.data.SaleEntity
import com.example.data.ShopSettingsEntity
import com.example.data.formatBrandEmptyBreakdownFromItems
import java.io.File
import java.io.FileOutputStream

data class InvoiceData(
    val invoiceNumber: String,
    val dateMillis: Long,
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val lines: List<InvoiceLine>,
    val subtotal: Double,
    val depositAmount: Double,
    val deliveryCharge: Double,
    val discount: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val expectedEmptyReturn: Int,
    val actualEmptyReceived: Int,
    val emptyReturnBreakdown: String = "",
    val paymentMethod: String,
    val paymentStatus: String,
)

data class InvoiceLine(
    val title: String,
    val qty: Int,
    val unitPrice: Double,
    val lineTotal: Double,
)

object InvoiceHelper {
    fun fromOrder(order: OnlineOrderEntity, items: List<OrderItemEntity>): InvoiceData = InvoiceData(
        invoiceNumber = order.orderNumber,
        dateMillis = order.createdAt,
        customerName = order.customerName,
        customerPhone = order.phone,
        deliveryAddress = "${DeliveryOptions.label(order.deliveryOption, false)}" +
            (if (order.distanceKm >= 0) " (${LocationHelper.formatKm(order.distanceKm)})" else "") +
            " — ${order.deliveryAddress}, ${order.area}, ${order.district}",
        lines = items.map {
            val tag = if (it.isNewCylinder) " (New)" else " (Exchange)"
            InvoiceLine("${it.brandName} ${it.weightKg}KG$tag", it.qty, it.unitPrice, it.lineTotal)
        },
        subtotal = order.subtotal,
        depositAmount = order.depositAmount,
        deliveryCharge = order.deliveryCharge,
        discount = order.discount,
        totalAmount = order.totalAmount,
        paidAmount = order.codCollected,
        dueAmount = (order.codAmount - order.codCollected).coerceAtLeast(0.0),
        expectedEmptyReturn = order.expectedEmptyReturn,
        actualEmptyReceived = order.actualEmptyReceived,
        emptyReturnBreakdown = order.emptyReturnBreakdown.ifBlank { formatBrandEmptyBreakdownFromItems(items) },
        paymentMethod = "CASH ON DELIVERY (COD)",
        paymentStatus = order.paymentStatus,
    )

    fun fromSale(sale: SaleEntity): InvoiceData = InvoiceData(
        invoiceNumber = sale.invoiceNumber,
        dateMillis = sale.createdAt,
        customerName = sale.customerName,
        customerPhone = sale.customerPhone,
        deliveryAddress = "Counter / ${sale.saleType}",
        lines = listOf(InvoiceLine("${sale.brandName} ${sale.weightKg}KG", sale.qty, sale.unitPrice, sale.qty * sale.unitPrice)),
        subtotal = sale.qty * sale.unitPrice,
        depositAmount = sale.depositAmount,
        deliveryCharge = sale.deliveryCharge,
        discount = sale.discount,
        totalAmount = sale.totalAmount,
        paidAmount = sale.paidAmount,
        dueAmount = sale.dueAmount,
        expectedEmptyReturn = if (sale.saleType == "NEW_CYLINDER") 0 else sale.qty,
        actualEmptyReceived = sale.emptyReceived,
        emptyReturnBreakdown = if (sale.saleType == "NEW_CYLINDER") "" else "${sale.brandName} ${sale.weightKg}KG: ${sale.qty}",
        paymentMethod = sale.paymentMode,
        paymentStatus = if (sale.dueAmount <= 0) "PAID" else if (sale.paidAmount > 0) "PARTIALLY_PAID" else "UNPAID",
    )

    fun generatePdf(context: Context, settings: ShopSettingsEntity, invoice: InvoiceData): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val c: Canvas = page.canvas

        val teal = Color.rgb(13, 148, 136)
        val emerald = Color.rgb(6, 78, 59)
        val ink = Color.rgb(15, 23, 42)
        val muted = Color.rgb(100, 116, 139)

        val headerPaint = Paint().apply { color = emerald; style = Paint.Style.FILL }
        c.drawRect(0f, 0f, 595f, 112f, headerPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val whiteBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11f }
        c.drawText(settings.shopNameEn, 36f, 46f, titlePaint)
        c.drawText(settings.address, 36f, 68f, whiteBody)
        c.drawText("Phone: ${settings.phone}", 36f, 86f, whiteBody)

        val invLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        c.drawText("INVOICE", 559f, 46f, invLabel)
        val whiteRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 11f; textAlign = Paint.Align.RIGHT
        }
        c.drawText("#${invoice.invoiceNumber}", 559f, 68f, whiteRight)
        c.drawText(formatDateTime(invoice.dateMillis), 559f, 86f, whiteRight)

        val boldInk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink; textSize = 12f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; textSize = 11f }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = 10f }
        val linePaint = Paint().apply { color = Color.rgb(220, 230, 230); strokeWidth = 1f }

        var y = 148f
        c.drawText("BILL TO:", 36f, y, mutedPaint); y += 18f
        c.drawText(invoice.customerName, 36f, y, boldInk); y += 16f
        if (invoice.customerPhone.isNotBlank()) { c.drawText("Phone: ${invoice.customerPhone}", 36f, y, bodyInk); y += 16f }
        c.drawText(invoice.deliveryAddress, 36f, y, bodyInk); y += 26f

        val barPaint = Paint().apply { color = Color.rgb(236, 243, 243) }
        c.drawRect(36f, y, 559f, y + 26f, barPaint)
        c.drawText("ITEM DESCRIPTION", 46f, y + 17f, boldInk)
        c.drawText("QTY", 340f, y + 17f, boldInk)
        c.drawText("RATE", 405f, y + 17f, boldInk)
        c.drawText("AMOUNT", 495f, y + 17f, boldInk)
        y += 44f

        invoice.lines.forEach { line ->
            c.drawText(line.title, 46f, y, bodyInk)
            c.drawText("${line.qty}", 344f, y, bodyInk)
            c.drawText(formatBdt(line.unitPrice), 405f, y, bodyInk)
            c.drawText(formatBdt(line.lineTotal), 495f, y, bodyInk)
            y += 12f
            c.drawLine(36f, y, 559f, y, linePaint)
            y += 20f
        }

        y += 10f
        fun drawRow(label: String, value: String, bold: Boolean = false) {
            val p = if (bold) boldInk else bodyInk
            c.drawText(label, 350f, y, p)
            c.drawText(value, 495f, y, p)
            y += 19f
        }
        drawRow("Subtotal", formatBdt(invoice.subtotal))
        if (invoice.depositAmount > 0) drawRow("Cylinder Deposit", formatBdt(invoice.depositAmount))
        if (invoice.deliveryCharge > 0) drawRow("Delivery Charge", formatBdt(invoice.deliveryCharge))
        if (invoice.discount > 0) drawRow("Discount", "-${formatBdt(invoice.discount)}")
        c.drawLine(350f, y - 6f, 559f, y - 6f, Paint().apply { color = teal; strokeWidth = 1.5f })
        y += 6f
        drawRow("TOTAL PAYABLE", formatBdt(invoice.totalAmount), bold = true)
        drawRow("Paid", formatBdt(invoice.paidAmount))
        drawRow("Due", formatBdt(invoice.dueAmount))

        y += 20f
        val boxHeight = if (invoice.emptyReturnBreakdown.isNotBlank()) 84f else 66f
        val infoBox = Paint().apply { color = Color.rgb(240, 253, 250) }
        c.drawRect(36f, y, 559f, y + boxHeight, infoBox)
        c.drawText("Empty Cylinder Return: Expected ${invoice.expectedEmptyReturn} | Actually Received ${invoice.actualEmptyReceived}", 48f, y + 24f, boldInk)
        if (invoice.emptyReturnBreakdown.isNotBlank()) {
            c.drawText("Same-Brand Required: ${invoice.emptyReturnBreakdown}", 48f, y + 44f, bodyInk)
            c.drawText("Payment Method: ${invoice.paymentMethod}   |   Status: ${invoice.paymentStatus}", 48f, y + 64f, bodyInk)
        } else {
            c.drawText("Payment Method: ${invoice.paymentMethod}   |   Status: ${invoice.paymentStatus}", 48f, y + 46f, bodyInk)
        }

        c.drawText("Policy: Exchange requires same-brand empty cylinder. No money is refunded for cylinders.", 36f, 782f, mutedPaint)
        c.drawText("Thank you for choosing ${settings.shopNameEn} — Safe LPG Energy!", 36f, 800f, mutedPaint)

        doc.finishPage(page)
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val file = File(dir, "${invoice.invoiceNumber}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun formatThermalReceipt(settings: ShopSettingsEntity, invoice: InvoiceData, widthMm: Int): String {
        val cols = if (widthMm >= 80) 44 else 32
        val sep = "-".repeat(cols)
        return buildString {
            appendLine(settings.shopNameEn.center(cols))
            appendLine(settings.address.take(cols).center(cols))
            appendLine("Tel: ${settings.phone}".center(cols))
            appendLine(sep)
            appendLine("Inv: ${invoice.invoiceNumber}")
            appendLine("Date: ${formatDateTime(invoice.dateMillis)}")
            appendLine("Cust: ${invoice.customerName}")
            if (invoice.customerPhone.isNotBlank()) appendLine("Ph: ${invoice.customerPhone}")
            appendLine(sep)
            invoice.lines.forEach {
                appendLine(it.title)
                appendLine("  ${it.qty} x ${formatBdt(it.unitPrice)} = ${formatBdt(it.lineTotal)}")
            }
            appendLine(sep)
            appendLine("Subtotal: ${formatBdt(invoice.subtotal)}")
            if (invoice.depositAmount > 0) appendLine("Deposit : ${formatBdt(invoice.depositAmount)}")
            if (invoice.deliveryCharge > 0) appendLine("Delivery: ${formatBdt(invoice.deliveryCharge)}")
            if (invoice.discount > 0) appendLine("Discount: -${formatBdt(invoice.discount)}")
            appendLine("TOTAL   : ${formatBdt(invoice.totalAmount)}")
            appendLine("PAID    : ${formatBdt(invoice.paidAmount)}")
            appendLine("DUE     : ${formatBdt(invoice.dueAmount)}")
            appendLine(sep)
            appendLine("Empty Exp/Rcv: ${invoice.expectedEmptyReturn}/${invoice.actualEmptyReceived}")
            if (invoice.emptyReturnBreakdown.isNotBlank()) {
                appendLine("Same Brand: ${invoice.emptyReturnBreakdown}")
            }
            appendLine("Method: ${invoice.paymentMethod}")
            appendLine("Status: ${invoice.paymentStatus}")
            appendLine(sep)
            appendLine("No cylinder money refund.")
            appendLine("Safe Cooking. Thank You!".center(cols))
            appendLine("\n\n")
        }
    }

    private fun String.center(width: Int): String {
        if (length >= width) return this
        val pad = (width - length) / 2
        return " ".repeat(pad) + this
    }

    fun sharePdf(context: Context, pdfFile: File, whatsappOnly: Boolean = false) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (whatsappOnly) setPackage("com.whatsapp")
        }
        try {
            context.startActivity(Intent.createChooser(intent, "Share Invoice PDF"))
        } catch (_: Exception) {
            intent.setPackage(null)
            context.startActivity(Intent.createChooser(intent, "Share Invoice PDF"))
        }
    }
}
