package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.webkit.WebView
import android.webkit.WebViewClient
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
    val customerFlat: String = "",
    val customerFloor: String = "",
    val lines: List<InvoiceLine>,
    val subtotal: Double,
    val depositAmount: Double,
    val deliveryCharge: Double,
    val discount: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val previousDue: Double = 0.0,
    val dueAmount: Double,
    val expectedEmptyReturn: Int,
    val actualEmptyReceived: Int,
    val emptyReturnBreakdown: String = "",
    val paymentMethod: String,
    val paymentStatus: String,
) {
    /**
     * Current Due = Previous Due + Total - Paid Amount (clamped >= 0).
     */
    val currentDue: Double
        get() = (previousDue + totalAmount - paidAmount).coerceAtLeast(0.0)

    /**
     * Returns actual empties received once recorded, or expected return quantity prior to delivery.
     */
    val emptyReturnRowQty: Int
        get() = if (actualEmptyReceived > 0) actualEmptyReceived else expectedEmptyReturn
}

data class InvoiceLine(
    val title: String,
    val qty: Int,
    val unitPrice: Double,
    val lineTotal: Double,
)

object InvoiceHelper {

    // Hold active offscreen WebView until print spooler grabs the PrintDocumentAdapter
    @Volatile
    private var activePrintWebView: WebView? = null

    fun fromOrder(
        order: OnlineOrderEntity,
        items: List<OrderItemEntity>,
        previousDue: Double = 0.0,
    ): InvoiceData {
        val cleanAddr = if (order.deliveryOption == DeliveryOptions.STORE_PICKUP) {
            "Store Pickup"
        } else {
            listOf(order.deliveryAddress, order.area, order.district)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .joinToString(", ")
        }
        val orderDue = (order.codAmount - order.codCollected).coerceAtLeast(0.0)
        return InvoiceData(
            invoiceNumber = order.orderNumber,
            dateMillis = order.createdAt,
            customerName = order.customerName,
            customerPhone = order.phone,
            deliveryAddress = cleanAddr,
            customerFlat = order.customerFlat,
            customerFloor = order.customerFloor,
            lines = items.map {
                val tag = if (it.isNewCylinder) " (New)" else ""
                InvoiceLine("${it.productName.ifBlank { "${it.brandName} LPG" }} ${it.weightKg}kg$tag", it.qty, it.unitPrice, it.lineTotal)
            },
            subtotal = order.subtotal,
            depositAmount = order.depositAmount,
            deliveryCharge = order.deliveryCharge,
            discount = order.discount,
            totalAmount = order.totalAmount,
            paidAmount = order.codCollected,
            previousDue = previousDue.coerceAtLeast(0.0),
            dueAmount = orderDue,
            expectedEmptyReturn = order.expectedEmptyReturn,
            actualEmptyReceived = order.actualEmptyReceived,
            emptyReturnBreakdown = order.emptyReturnBreakdown.ifBlank { formatBrandEmptyBreakdownFromItems(items) },
            paymentMethod = if (order.paymentMethod == "CASH_ON_DELIVERY") "Cash on Delivery" else order.paymentMethod,
            paymentStatus = order.paymentStatus,
        )
    }

    fun fromSale(
        sale: SaleEntity,
        previousDue: Double = 0.0,
        customerAddress: String = "",
    ): InvoiceData {
        val addr = customerAddress.trim().ifBlank { "Counter / ${sale.saleType.replace("_", " ")}" }
        val tag = if (sale.saleType == "NEW_CYLINDER") " (New)" else ""
        return InvoiceData(
            invoiceNumber = sale.invoiceNumber,
            dateMillis = sale.createdAt,
            customerName = sale.customerName,
            customerPhone = sale.customerPhone,
            deliveryAddress = addr,
            customerFlat = sale.customerFlat,
            customerFloor = sale.customerFloor,
            lines = listOf(
                InvoiceLine(
                    title = "${sale.productName.ifBlank { "${sale.brandName} LPG" }} ${sale.weightKg}kg$tag",
                    qty = sale.qty,
                    unitPrice = sale.unitPrice,
                    lineTotal = sale.qty * sale.unitPrice,
                )
            ),
            subtotal = sale.qty * sale.unitPrice,
            depositAmount = sale.depositAmount,
            deliveryCharge = sale.deliveryCharge,
            discount = sale.discount,
            totalAmount = sale.totalAmount,
            paidAmount = sale.paidAmount,
            previousDue = previousDue.coerceAtLeast(0.0),
            dueAmount = sale.dueAmount,
            expectedEmptyReturn = if (sale.saleType == "NEW_CYLINDER") 0 else sale.qty,
            actualEmptyReceived = sale.emptyReceived,
            emptyReturnBreakdown = if (sale.saleType == "NEW_CYLINDER") "" else "${sale.brandName} ${sale.weightKg}KG: ${sale.qty}",
            paymentMethod = if (sale.paymentMode == "CASH") "Cash" else "Credit",
            paymentStatus = if (sale.dueAmount <= 0) "PAID" else if (sale.paidAmount > 0) "PARTIALLY_PAID" else "UNPAID",
        )
    }

    private fun shopDisplayName(settings: ShopSettingsEntity): String =
        settings.shopNameEn.ifBlank { settings.shopName }.ifBlank { "GAS CYLINDER SHOP" }

    /**
     * Generates a compact, print-ready 58mm Thermal POS HTML5 Invoice.
     * Black & white only, zero background colors, Bangla + English font support,
     * @page { size: 58mm auto; margin: 0; }, and @media print hiding all app controls.
     */
    fun generateThermalHtml58mm(settings: ShopSettingsEntity, invoice: InvoiceData): String {
        val shopName = escapeHtml(shopDisplayName(settings))
        val shopAddress = escapeHtml(settings.address.ifBlank { "বাংলাদেশ" })
        val shopPhone = escapeHtml(settings.phone.ifBlank { "-" })
        val invNum = escapeHtml(invoice.invoiceNumber)
        val invDate = escapeHtml(formatInvoiceDateTime(invoice.dateMillis))
        val custName = escapeHtml(invoice.customerName.ifBlank { "-" })
        val custPhone = escapeHtml(invoice.customerPhone.ifBlank { "-" })
        val custAddr = escapeHtml(invoice.deliveryAddress.ifBlank { "-" })
        val custFlat = escapeHtml(invoice.customerFlat.ifBlank { "-" })
        val custFloor = escapeHtml(invoice.customerFloor.ifBlank { "-" })
        val payMethod = escapeHtml(invoice.paymentMethod.ifBlank { "Cash" })

        val productRows = buildString {
            invoice.lines.forEach { line ->
                append(
                    """
                    <tr>
                        <td class="col-desc">${escapeHtml(line.title)}</td>
                        <td class="col-qty">${line.qty}</td>
                        <td class="col-amt">${escapeHtml(formatBdt(line.lineTotal))}</td>
                    </tr>
                    """.trimIndent()
                )
            }
            if (invoice.emptyReturnRowQty > 0) {
                append(
                    """
                    <tr>
                        <td class="col-desc">Empty Cylinder Return</td>
                        <td class="col-qty">${invoice.emptyReturnRowQty}</td>
                        <td class="col-amt">&#2547;0</td>
                    </tr>
                    """.trimIndent()
                )
            }
        }

        val deliveryRow = if (invoice.deliveryCharge > 0) {
            """<div class="sum-row"><span>Delivery Charge</span><span>${escapeHtml(formatBdt(invoice.deliveryCharge))}</span></div>"""
        } else ""

        return """
            <!DOCTYPE html>
            <html lang="bn">
            <head>
            <meta charset="UTF-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0" />
            <title>Invoice $invNum</title>
            <style>
                @page {
                    size: 58mm auto;
                    margin: 0;
                }
                * {
                    box-sizing: border-box;
                    margin: 0;
                    padding: 0;
                    color: #000000;
                    background: #ffffff;
                }
                html, body {
                    width: 58mm;
                    max-width: 58mm;
                    font-family: "Noto Sans Bengali", "Hind Siliguri", "SolaimanLipi", "Arial", sans-serif;
                    font-size: 9px;
                    line-height: 1.35;
                    background: #ffffff;
                    color: #000000;
                }
                .invoice-container {
                    width: 100%;
                    max-width: 52mm;
                    margin: 0 auto;
                    padding: 2mm 1mm 4mm 1mm;
                }
                .center { text-align: center; }
                .bold { font-weight: 700; }
                .shop-name {
                    font-size: 13px;
                    font-weight: 700;
                    letter-spacing: 0.2px;
                }
                .shop-meta {
                    font-size: 9px;
                    margin-top: 1px;
                    word-wrap: break-word;
                }
                .invoice-title {
                    font-size: 10.5px;
                    font-weight: 700;
                    margin-top: 3px;
                    letter-spacing: 0.5px;
                }
                .sep-dashed {
                    border-top: 1px dashed #000000;
                    margin: 4px 0;
                }
                .sep-solid {
                    border-top: 1px solid #000000;
                    margin: 4px 0;
                }
                .two-col {
                    display: flex;
                    justify-content: space-between;
                    gap: 4px;
                    font-size: 8.5px;
                    word-wrap: break-word;
                }
                .two-col .left { text-align: left; }
                .two-col .right { text-align: right; }
                .cust-line {
                    font-size: 8.5px;
                    margin-top: 1.5px;
                    word-wrap: break-word;
                    overflow-wrap: anywhere;
                }
                table.items {
                    width: 100%;
                    border-collapse: collapse;
                    font-size: 8.5px;
                    table-layout: fixed;
                }
                table.items th {
                    font-weight: 700;
                    border-top: 1px dashed #000000;
                    border-bottom: 1px dashed #000000;
                    padding: 3px 0;
                }
                table.items td {
                    padding: 2.5px 0;
                    vertical-align: top;
                    word-wrap: break-word;
                    overflow-wrap: anywhere;
                }
                .col-desc { width: 56%; text-align: left; padding-right: 2px; }
                .col-qty { width: 16%; text-align: right; padding-right: 3px; }
                .col-amt { width: 28%; text-align: right; }
                .sum-row {
                    display: flex;
                    justify-content: space-between;
                    font-size: 9px;
                    margin: 1.5px 0;
                }
                .sum-row.total {
                    font-size: 10px;
                    font-weight: 700;
                    border-top: 1px solid #000000;
                    border-bottom: 1px solid #000000;
                    padding: 2px 0;
                    margin: 3px 0;
                }
                .sum-row.current-due {
                    font-size: 9.5px;
                    font-weight: 700;
                }
                .footer {
                    margin-top: 6px;
                    font-size: 8.5px;
                    line-height: 1.4;
                }
                .powered {
                    margin-top: 3px;
                    font-size: 7.5px;
                }
                .no-print {
                    margin-top: 8px;
                    text-align: center;
                }
                .no-print button {
                    border: 1px solid #000000;
                    background: #ffffff;
                    color: #000000;
                    padding: 4px 10px;
                    font-size: 10px;
                    cursor: pointer;
                }
                @media print {
                    html, body {
                        width: 58mm;
                        margin: 0;
                        padding: 0;
                    }
                    .no-print { display: none !important; }
                }
            </style>
            </head>
            <body>
            <div class="invoice-container" id="invoice-root">
                <div class="center">
                    <div class="shop-name">$shopName</div>
                    <div class="shop-meta">$shopAddress</div>
                    <div class="shop-meta">Mobile: $shopPhone</div>
                    <div class="invoice-title">SALES INVOICE</div>
                </div>
                <div class="sep-solid"></div>
                <div class="two-col">
                    <span class="left">Invoice: <b>$invNum</b></span>
                    <span class="right">Date: $invDate</span>
                </div>
                <div class="sep-dashed"></div>
                <div class="two-col">
                    <span class="left">Name: $custName</span>
                    <span class="right">Mobile: $custPhone</span>
                </div>
                <div class="cust-line">Address: $custAddr</div>
                <div class="two-col cust-line">
                    <span class="left">Flat: $custFlat</span>
                    <span class="right">Floor: $custFloor</span>
                </div>
                <div style="height:3px;"></div>
                <table class="items">
                    <thead>
                        <tr>
                            <th class="col-desc">Description</th>
                            <th class="col-qty">Qty</th>
                            <th class="col-amt">Amount</th>
                        </tr>
                    </thead>
                    <tbody>
                        $productRows
                    </tbody>
                </table>
                <div class="sep-dashed"></div>
                <div class="sum-row"><span>Subtotal</span><span>${escapeHtml(formatBdt(invoice.subtotal))}</span></div>
                $deliveryRow
                <div class="sum-row"><span>Discount</span><span>${escapeHtml(formatBdt(invoice.discount))}</span></div>
                <div class="sum-row total"><span>TOTAL</span><span>${escapeHtml(formatBdt(invoice.totalAmount))}</span></div>
                <div class="sum-row"><span>Paid Amount</span><span>${escapeHtml(formatBdt(invoice.paidAmount))}</span></div>
                <div class="sum-row"><span>Previous Due</span><span>${escapeHtml(formatBdt(invoice.previousDue))}</span></div>
                <div class="sum-row current-due"><span>CURRENT DUE</span><span>${escapeHtml(formatBdt(invoice.currentDue))}</span></div>
                <div class="sum-row"><span>Payment Method</span><span>$payMethod</span></div>
                <div class="sep-dashed"></div>
                <div class="center footer">
                    <div class="bold">Thank You!</div>
                    <div>আপনার কেনাকাটার জন্য ধন্যবাদ।</div>
                    <div>Please visit again.</div>
                    <div class="powered">Powered by Gas Cylinder Management System</div>
                </div>
                <div class="no-print">
                    <button type="button" onclick="window.print()">Print Invoice</button>
                </div>
            </div>
            </body>
            </html>
        """.trimIndent()
    }

    /**
     * Prints the 58mm thermal HTML5 invoice via Android WebView + PrintManager.
     * Supports thermal printers, Save as PDF, and Wi-Fi/system printers.
     */
    fun printHtml58mm(
        context: Context,
        settings: ShopSettingsEntity,
        invoice: InvoiceData,
        onError: ((String) -> Unit)? = null,
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            runCatching {
                val html = generateThermalHtml58mm(settings, invoice)
                val webView = WebView(context)
                webView.settings.javaScriptEnabled = false
                webView.settings.defaultTextEncodingName = "UTF-8"
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        runCatching {
                            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                                ?: error("Print service unavailable")
                            val jobName = "Invoice_${invoice.invoiceNumber}"
                            val adapter = view.createPrintDocumentAdapter(jobName)
                            val media58mm = PrintAttributes.MediaSize("THERMAL_58MM", "58mm Thermal", 2283, 11811)
                            val attrs = PrintAttributes.Builder()
                                .setMediaSize(media58mm)
                                .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                                .build()
                            printManager.print(jobName, adapter, attrs)
                        }.onFailure { err ->
                            onError?.invoke(err.message ?: "Print failed")
                        }
                    }
                }
                activePrintWebView = webView
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }.onFailure { err ->
                onError?.invoke(err.message ?: "Print error")
            }
        }
    }

    /**
     * Generates a compact black-and-white 58mm thermal receipt PDF (164pt wide, auto height).
     */
    fun generatePdf(context: Context, settings: ShopSettingsEntity, invoice: InvoiceData): File {
        val pageWidth = 164 // 58mm in PostScript points (58 / 25.4 * 72 ≈ 164.4pt)
        val padX = 8f
        val contentWidth = (pageWidth - padX * 2).toInt()

        val shopName = shopDisplayName(settings)
        val invDate = formatInvoiceDateTime(invoice.dateMillis)
        val extraLineCount = invoice.lines.size + (if (invoice.emptyReturnRowQty > 0) 1 else 0)
        val deliveryExtra = if (invoice.deliveryCharge > 0) 14 else 0
        val estimatedHeight = (360 + extraLineCount * 22 + deliveryExtra).coerceAtLeast(360)

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, estimatedHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val c: Canvas = page.canvas
        c.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 9.5f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val centerSmall = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 6.8f; textAlign = Paint.Align.CENTER
        }
        val centerBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 7.8f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val leftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 6.6f; textAlign = Paint.Align.LEFT
        }
        val leftBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 7.0f; textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 6.6f; textAlign = Paint.Align.RIGHT
        }
        val rightBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 7.0f; textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val solidLine = Paint().apply {
            color = Color.BLACK; strokeWidth = 0.7f
        }
        val dashedLine = Paint().apply {
            color = Color.BLACK; strokeWidth = 0.6f
            pathEffect = DashPathEffect(floatArrayOf(2.5f, 2f), 0f)
        }

        var y = 14f
        c.drawText(shopName, pageWidth / 2f, y, titlePaint); y += 10f
        y = drawWrappedCentered(c, settings.address, pageWidth / 2f, y, contentWidth, centerSmall)
        c.drawText("Mobile: ${settings.phone}", pageWidth / 2f, y, centerSmall); y += 10f
        c.drawText("SALES INVOICE", pageWidth / 2f, y, centerBold); y += 6f
        c.drawLine(padX, y, pageWidth - padX, y, solidLine); y += 9f

        // Two-column Invoice & Date
        c.drawText("Inv: ${invoice.invoiceNumber}", padX, y, leftBold)
        c.drawText(invDate, pageWidth - padX, y, rightPaint); y += 6f
        c.drawLine(padX, y, pageWidth - padX, y, dashedLine); y += 9f

        // Customer info (no heading)
        c.drawText("Name: ${invoice.customerName}", padX, y, leftPaint)
        c.drawText("Mob: ${invoice.customerPhone.ifBlank { "-" }}", pageWidth - padX, y, rightPaint); y += 9f
        y = drawWrappedLeft(c, "Address: ${invoice.deliveryAddress.ifBlank { "-" }}", padX, y, contentWidth, leftPaint)
        c.drawText("Flat: ${invoice.customerFlat.ifBlank { "-" }}", padX, y, leftPaint)
        c.drawText("Floor: ${invoice.customerFloor.ifBlank { "-" }}", pageWidth - padX, y, rightPaint); y += 6f

        // Product Table (no heading)
        c.drawLine(padX, y, pageWidth - padX, y, dashedLine); y += 9f
        val qtyX = pageWidth - padX - 42f
        c.drawText("Description", padX, y, leftBold)
        c.drawText("Qty", qtyX, y, rightBold)
        c.drawText("Amount", pageWidth - padX, y, rightBold); y += 4f
        c.drawLine(padX, y, pageWidth - padX, y, dashedLine); y += 9f

        invoice.lines.forEach { line ->
            c.drawText(line.title.take(22), padX, y, leftPaint)
            c.drawText("${line.qty}", qtyX, y, rightPaint)
            c.drawText(formatBdt(line.lineTotal), pageWidth - padX, y, rightPaint)
            y += 10f
        }
        if (invoice.emptyReturnRowQty > 0) {
            c.drawText("Empty Cylinder Return", padX, y, leftPaint)
            c.drawText("${invoice.emptyReturnRowQty}", qtyX, y, rightPaint)
            c.drawText("৳0", pageWidth - padX, y, rightPaint)
            y += 10f
        }

        c.drawLine(padX, y, pageWidth - padX, y, dashedLine); y += 9f

        fun sumRow(label: String, value: String, bold: Boolean = false) {
            c.drawText(label, padX, y, if (bold) leftBold else leftPaint)
            c.drawText(value, pageWidth - padX, y, if (bold) rightBold else rightPaint)
            y += 10f
        }
        sumRow("Subtotal", formatBdt(invoice.subtotal))
        if (invoice.deliveryCharge > 0) sumRow("Delivery Charge", formatBdt(invoice.deliveryCharge))
        sumRow("Discount", formatBdt(invoice.discount))
        c.drawLine(padX, y - 5f, pageWidth - padX, y - 5f, solidLine); y += 2f
        sumRow("TOTAL", formatBdt(invoice.totalAmount), bold = true)
        c.drawLine(padX, y - 5f, pageWidth - padX, y - 5f, solidLine); y += 2f
        sumRow("Paid Amount", formatBdt(invoice.paidAmount))
        sumRow("Previous Due", formatBdt(invoice.previousDue))
        sumRow("CURRENT DUE", formatBdt(invoice.currentDue), bold = true)
        sumRow("Payment Method", invoice.paymentMethod)

        c.drawLine(padX, y - 2f, pageWidth - padX, y - 2f, dashedLine); y += 9f
        c.drawText("Thank You!", pageWidth / 2f, y, centerBold); y += 10f
        c.drawText("আপনার কেনাকাটার জন্য ধন্যবাদ।", pageWidth / 2f, y, centerSmall); y += 9f
        c.drawText("Please visit again.", pageWidth / 2f, y, centerSmall); y += 9f
        c.drawText("Powered by Gas Cylinder Management System", pageWidth / 2f, y, Paint(centerSmall).apply { textSize = 5.6f })

        doc.finishPage(page)
        val dir = File(context.cacheDir, "invoices").apply { mkdirs() }
        val file = File(dir, "${invoice.invoiceNumber}.pdf")
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    private fun drawWrappedLeft(canvas: Canvas, text: String, x: Float, y: Float, width: Int, paint: TextPaint): Float {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(x, y - 6f)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height + 2f
    }

    private fun drawWrappedCentered(canvas: Canvas, text: String, centerX: Float, y: Float, width: Int, paint: Paint): Float {
        val tp = TextPaint(paint).apply { textAlign = Paint.Align.LEFT }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        canvas.save()
        canvas.translate(centerX - width / 2f, y - 6f)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height + 2f
    }

    /**
     * Plain-text ESC/POS receipt formatted strictly for 58mm (32-col) / 80mm (44-col) Bluetooth printers.
     */
    fun formatThermalReceipt(settings: ShopSettingsEntity, invoice: InvoiceData, widthMm: Int): String {
        val cols = if (widthMm >= 80) 44 else 32
        val dash = "-".repeat(cols)
        val solid = "=".repeat(cols)
        return buildString {
            appendLine(shopDisplayName(settings).center(cols))
            appendLine(settings.address.take(cols).center(cols))
            appendLine("Mobile: ${settings.phone}".center(cols))
            appendLine("SALES INVOICE".center(cols))
            appendLine(solid)
            appendLine(twoCol("Invoice: ${invoice.invoiceNumber}", formatInvoiceDateTime(invoice.dateMillis), cols))
            appendLine(dash)
            appendLine(twoCol("Name: ${invoice.customerName}", "Mob: ${invoice.customerPhone.ifBlank { "-" }}", cols))
            appendLine("Address: ${invoice.deliveryAddress.ifBlank { "-" }}")
            appendLine(twoCol("Flat: ${invoice.customerFlat.ifBlank { "-" }}", "Floor: ${invoice.customerFloor.ifBlank { "-" }}", cols))
            appendLine(dash)
            appendLine(tableRow("Description", "Qty", "Amount", cols))
            appendLine(dash)
            invoice.lines.forEach {
                appendLine(tableRow(it.title, "${it.qty}", formatBdt(it.lineTotal), cols))
            }
            if (invoice.emptyReturnRowQty > 0) {
                appendLine(tableRow("Empty Cylinder Return", "${invoice.emptyReturnRowQty}", "৳0", cols))
            }
            appendLine(dash)
            appendLine(twoCol("Subtotal", formatBdt(invoice.subtotal), cols))
            if (invoice.deliveryCharge > 0) {
                appendLine(twoCol("Delivery Charge", formatBdt(invoice.deliveryCharge), cols))
            }
            appendLine(twoCol("Discount", formatBdt(invoice.discount), cols))
            appendLine(solid)
            appendLine(twoCol("TOTAL", formatBdt(invoice.totalAmount), cols))
            appendLine(solid)
            appendLine(twoCol("Paid Amount", formatBdt(invoice.paidAmount), cols))
            appendLine(twoCol("Previous Due", formatBdt(invoice.previousDue), cols))
            appendLine(twoCol("CURRENT DUE", formatBdt(invoice.currentDue), cols))
            appendLine(twoCol("Payment Method", invoice.paymentMethod, cols))
            appendLine(dash)
            appendLine("Thank You!".center(cols))
            appendLine("আপনার কেনাকাটার জন্য ধন্যবাদ।".center(cols))
            appendLine("Please visit again.".center(cols))
            appendLine("Powered by Gas Cylinder".center(cols))
            appendLine("Management System".center(cols))
            appendLine("\n\n")
        }
    }

    private fun twoCol(left: String, right: String, width: Int): String {
        val totalLen = left.length + right.length
        return if (totalLen + 1 <= width) {
            left + " ".repeat(width - totalLen) + right
        } else {
            val leftTrim = left.take((width - right.length - 1).coerceAtLeast(1))
            val gap = (width - leftTrim.length - right.length).coerceAtLeast(1)
            leftTrim + " ".repeat(gap) + right
        }
    }

    private fun tableRow(desc: String, qty: String, amt: String, width: Int): String {
        val qtyW = 4
        val amtW = 9
        val descW = (width - qtyW - amtW).coerceAtLeast(10)
        val d = if (desc.length > descW) desc.take(descW) else desc.padEnd(descW)
        val q = qty.take(qtyW).padStart(qtyW)
        val a = amt.take(amtW).padStart(amtW)
        return "$d$q$a"
    }

    private fun String.center(width: Int): String {
        if (length >= width) return this
        val pad = (width - length) / 2
        return " ".repeat(pad) + this
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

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
