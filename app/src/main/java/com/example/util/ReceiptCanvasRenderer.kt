package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.example.data.model.ReceiptCanvasElement
import com.example.data.model.ReceiptDesignConfig
import com.example.data.model.ReceiptDesignPreset
import com.example.data.model.ReceiptElementAlign
import com.example.data.model.ReceiptElementType
import com.example.data.model.ReceiptFooterStyle
import com.example.data.model.ReceiptHeaderStyle
import com.example.data.model.ReceiptSectionZone
import com.example.domain.Formatters
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class RenderedReceiptResult(
    val bitmap: Bitmap,
    val elementBounds: Map<String, RectF>,
    val headerBoundaryY: Float,
    val footerBoundaryY: Float,
    val totalHeightPx: Float,
    val widthPx: Float = ReceiptDesignConfig.REFERENCE_WIDTH_PX,
    val renderScale: Float = 1f
)

/**
 * Unified WYSIWYG 3-zone free-form X/Y receipt renderer:
 * 1. HEADER: Fixed top band (business identity, logo, title) whose height is configurable.
 * 2. MIDDLE: Elastic auto-expanding body that grows downward indefinitely to fit any number of
 *    Hasil Bumi weighing cells (30–300+) or Store line items (10–200+) without truncation.
 * 3. FOOTER: Automatically pushed downward below MIDDLE so totals, payment history, balance,
 *    notes, and footer stamp/QR never overlap long item lists.
 */
object ReceiptCanvasRenderer {

    private const val CANVAS_WIDTH = 920
    private const val MAX_BITMAP_PIXEL_HEIGHT = 12000f

    fun render(
        payload: ReceiptDocumentPayload,
        preset: ReceiptDesignPreset,
        showEmptyImagePlaceholders: Boolean = false
    ): RenderedReceiptResult {
        val cfg = preset.config
        val headerLogoBmp = ReceiptImageHelper.decodeBase64Cached(preset.headerLogoBase64)
        val footerImgBmp = ReceiptImageHelper.decodeBase64Cached(preset.footerImageBase64)

        val visibleElements = cfg.elements.filter { it.visible }

        // Pass 1: Measure every visible element
        val measuredHeights = mutableMapOf<String, Float>()
        visibleElements.forEach { el ->
            val widthPx = (el.widthPercent.coerceIn(0.10f, 1.0f) * CANVAS_WIDTH).coerceAtLeast(92f)
            measuredHeights[el.id] = measureElementHeight(
                el = el,
                widthPx = widthPx,
                payload = payload,
                cfg = cfg,
                headerLogo = headerLogoBmp,
                footerImg = footerImgBmp,
                showEmptyImagePlaceholders = showEmptyImagePlaceholders
            )
        }

        val resolvedRects = linkedMapOf<String, RectF>()

        fun layoutZoneElements(
            zoneElements: List<ReceiptCanvasElement>,
            zoneOriginY: Float,
            clampMaxLocalY: Float? = null
        ): Float {
            var deltaY = 0f
            var lastDynamicBottomRef = -1f
            var maxBottom = zoneOriginY
            val sorted = zoneElements.sortedWith(compareBy<ReceiptCanvasElement> { it.yUnits }.thenBy { it.zOrder })
            for (el in sorted) {
                val measuredH = measuredHeights[el.id] ?: 0f
                if (measuredH <= 0.5f) continue

                val left = (el.xPercent.coerceIn(0f, 0.94f) * CANVAS_WIDTH)
                val widthPx = (el.widthPercent.coerceIn(0.10f, 1.0f) * CANVAS_WIDTH)
                    .coerceAtMost(CANVAS_WIDTH - left)
                    .coerceAtLeast(80f)

                val localY = if (clampMaxLocalY != null) {
                    el.yUnits.coerceIn(0f, clampMaxLocalY)
                } else {
                    el.yUnits.coerceAtLeast(0f)
                }
                val top = (zoneOriginY + localY + deltaY).coerceAtLeast(zoneOriginY)
                val bottom = top + measuredH
                resolvedRects[el.id] = RectF(left, top, left + widthPx, bottom)
                if (bottom > maxBottom) maxBottom = bottom

                val refBaseline = baselineHeightFor(el.type)
                if (el.type.isDynamicHeight && measuredH > refBaseline) {
                    val extra = measuredH - refBaseline
                    if (localY >= lastDynamicBottomRef) {
                        deltaY += extra
                        lastDynamicBottomRef = localY + 40f
                    }
                }
            }
            return maxBottom
        }

        // === ZONE 1: HEADER ===
        val headerElements = visibleElements.filter { it.zone == ReceiptSectionZone.HEADER }
        val configuredHeaderH = cfg.headerHeightUnits.coerceIn(130f, 340f)
        val headerContentBottom = layoutZoneElements(
            zoneElements = headerElements,
            zoneOriginY = 0f,
            clampMaxLocalY = (configuredHeaderH - 28f).coerceAtLeast(20f)
        )
        val headerBoundaryY = max(configuredHeaderH, headerContentBottom + 10f)

        // === ZONE 2: MIDDLE (Elastic Auto-Expand ↓) ===
        val middleElements = visibleElements.filter { it.zone == ReceiptSectionZone.MIDDLE }
        val middleStartY = headerBoundaryY + 12f
        val middleContentBottom = layoutZoneElements(
            zoneElements = middleElements,
            zoneOriginY = middleStartY
        )
        val footerBoundaryY = max(middleContentBottom + 24f, middleStartY + 110f)

        // === ZONE 3: FOOTER (Automatically pushed below Middle ↓) ===
        val footerElements = visibleElements.filter { it.zone == ReceiptSectionZone.FOOTER }
        val footerStartY = footerBoundaryY + 12f
        val footerContentBottom = layoutZoneElements(
            zoneElements = footerElements,
            zoneOriginY = footerStartY
        )

        val totalLogicalHeight = max(footerContentBottom + 44f, footerBoundaryY + 140f)
            .coerceAtLeast(720f)

        // Safe memory scaling for extra-long receipts (e.g. 300 weighing cells or 150+ store items)
        val renderScale = if (totalLogicalHeight > MAX_BITMAP_PIXEL_HEIGHT) {
            (MAX_BITMAP_PIXEL_HEIGHT / totalLogicalHeight).coerceIn(0.42f, 1.0f)
        } else {
            1f
        }
        val bmpW = (CANVAS_WIDTH * renderScale).roundToInt().coerceAtLeast(420)
        val bmpH = (totalLogicalHeight * renderScale).roundToInt().coerceAtLeast(400)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (renderScale < 0.999f) {
            canvas.scale(renderScale, renderScale)
        }

        // 1. Paper Background
        canvas.drawColor(parseColorSafe(cfg.paperBgHex, Color.parseColor("#FAFAF7")))

        // 2. Header Background Styling
        drawHeaderBackdrop(canvas, cfg, headerBoundaryY)

        // 3. Footer Background Styling
        val footerBackdropTop = computeFooterBandTop(visibleElements, resolvedRects, footerBoundaryY, totalLogicalHeight)
        drawFooterBackdrop(canvas, cfg, footerBackdropTop, totalLogicalHeight)

        // 4. Draw all elements in zOrder so overlapping stamps/logos respect layering
        val drawOrder = visibleElements.sortedWith(compareBy<ReceiptCanvasElement> { it.zOrder }.thenBy { it.yUnits })
        for (el in drawOrder) {
            val rect = resolvedRects[el.id] ?: continue
            drawElement(
                canvas = canvas,
                el = el,
                rect = rect,
                payload = payload,
                cfg = cfg,
                headerLogo = headerLogoBmp,
                footerImg = footerImgBmp,
                showEmptyImagePlaceholders = showEmptyImagePlaceholders
            )
        }

        return RenderedReceiptResult(
            bitmap = bitmap,
            elementBounds = resolvedRects,
            headerBoundaryY = headerBoundaryY,
            footerBoundaryY = footerBoundaryY,
            totalHeightPx = totalLogicalHeight,
            widthPx = CANVAS_WIDTH.toFloat(),
            renderScale = renderScale
        )
    }

    private fun baselineHeightFor(type: ReceiptElementType): Float = when (type) {
        ReceiptElementType.ITEMS_GRID -> 230f
        ReceiptElementType.SUMMARY_SUBTOTAL -> 178f
        ReceiptElementType.PAYMENT_HISTORY -> 135f
        else -> 64f
    }

    private fun computeFooterBandTop(
        elements: List<ReceiptCanvasElement>,
        rects: Map<String, RectF>,
        footerBoundaryY: Float,
        totalHeight: Float
    ): Float {
        val noteOrStampTop = elements
            .filter { it.zone == ReceiptSectionZone.FOOTER && (it.type == ReceiptElementType.FOOTER_NOTE || it.type == ReceiptElementType.FOOTER_IMAGE) }
            .mapNotNull { rects[it.id]?.top }
            .minOrNull()
        return if (noteOrStampTop != null) {
            (noteOrStampTop - 20f).coerceAtLeast(footerBoundaryY)
        } else {
            footerBoundaryY.coerceAtMost((totalHeight - 80f).coerceAtLeast(footerBoundaryY))
        }
    }

    private fun drawHeaderBackdrop(canvas: Canvas, cfg: ReceiptDesignConfig, headerHeight: Float) {
        val w = CANVAS_WIDTH.toFloat()
        val h = headerHeight.coerceIn(130f, 440f)
        val bgStart = parseColorSafe(cfg.headerBgHex, Color.parseColor("#0F3D2E"))
        val bgEnd = parseColorSafe(cfg.headerBgEndHex, Color.parseColor("#1B5E48"))
        val accent = parseColorSafe(cfg.accentStripHex, Color.parseColor("#F4B840"))

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }

        when (cfg.headerStyle) {
            ReceiptHeaderStyle.SOLID_BANNER -> {
                fillPaint.color = bgStart
                canvas.drawRect(0f, 0f, w, h, fillPaint)
                canvas.drawRect(0f, h, w, h + 10f, accentPaint)
            }

            ReceiptHeaderStyle.GRADIENT_MODERN -> {
                fillPaint.shader = LinearGradient(0f, 0f, w, h, bgStart, bgEnd, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w, h, fillPaint)
                canvas.drawRect(0f, h - 6f, w, h + 4f, accentPaint)
            }

            ReceiptHeaderStyle.CURVED_WAVE -> {
                fillPaint.shader = LinearGradient(0f, 0f, w, h, bgStart, bgEnd, Shader.TileMode.CLAMP)
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h - 26f)
                    quadTo(w * 0.5f, h + 32f, 0f, h - 26f)
                    close()
                }
                canvas.drawPath(path, fillPaint)
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    style = Paint.Style.STROKE
                    strokeWidth = 7f
                }
                val waveLine = Path().apply {
                    moveTo(0f, h - 24f)
                    quadTo(w * 0.5f, h + 34f, w, h - 24f)
                }
                canvas.drawPath(waveLine, strokePaint)
            }

            ReceiptHeaderStyle.MINIMAL_LINE -> {
                fillPaint.color = bgStart
                canvas.drawRect(0f, 0f, w, h, fillPaint)
                canvas.drawRect(36f, h - 4f, w - 36f, h + 2f, accentPaint)
            }

            ReceiptHeaderStyle.SPLIT_BRAND -> {
                fillPaint.color = bgStart
                canvas.drawRect(0f, 0f, w, h, fillPaint)
                val leftBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
                canvas.drawRect(0f, 0f, 18f, h, leftBar)
                canvas.drawRect(0f, h, w, h + 6f, leftBar)
            }

            ReceiptHeaderStyle.FRAMED_CARD -> {
                fillPaint.color = bgStart
                val cardRect = RectF(24f, 18f, w - 24f, h - 6f)
                canvas.drawRoundRect(cardRect, 20f, 20f, fillPaint)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    style = Paint.Style.STROKE
                    strokeWidth = 5f
                }
                canvas.drawRoundRect(cardRect, 20f, 20f, borderPaint)
            }
        }
    }

    private fun drawFooterBackdrop(
        canvas: Canvas,
        cfg: ReceiptDesignConfig,
        footerTopY: Float,
        totalHeight: Float
    ) {
        val w = CANVAS_WIDTH.toFloat()
        val footerBg = parseColorSafe(cfg.footerBgHex, Color.parseColor("#F1F5F3"))
        val dividerCol = parseColorSafe(cfg.dividerHex, Color.parseColor("#9CA3AF"))
        val accentCol = parseColorSafe(cfg.accentStripHex, Color.parseColor("#F4B840"))

        when (cfg.footerStyle) {
            ReceiptFooterStyle.PLAIN -> Unit
            ReceiptFooterStyle.TINTED_BAND -> {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = footerBg }
                canvas.drawRect(0f, footerTopY, w, totalHeight, bgPaint)
                val topLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentCol }
                canvas.drawRect(0f, footerTopY, w, footerTopY + 5f, topLine)
            }

            ReceiptFooterStyle.TOP_DIVIDER -> {
                val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = dividerCol
                    strokeWidth = 2.5f
                    style = Paint.Style.STROKE
                    pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                }
                canvas.drawLine(36f, footerTopY, w - 36f, footerTopY, dashPaint)
            }

            ReceiptFooterStyle.FRAMED_BOX -> {
                val boxRect = RectF(28f, footerTopY, w - 28f, totalHeight - 20f)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = footerBg }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentCol
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRoundRect(boxRect, 16f, 16f, bgPaint)
                canvas.drawRoundRect(boxRect, 16f, 16f, borderPaint)
            }
        }
    }

    private fun measureElementHeight(
        el: ReceiptCanvasElement,
        widthPx: Float,
        payload: ReceiptDocumentPayload,
        cfg: ReceiptDesignConfig,
        headerLogo: Bitmap?,
        footerImg: Bitmap?,
        showEmptyImagePlaceholders: Boolean
    ): Float {
        val s = el.scale.coerceIn(0.6f, 2.2f)
        return when (el.type) {
            ReceiptElementType.HEADER_LOGO -> {
                if (headerLogo == null && !showEmptyImagePlaceholders) 0f
                else (widthPx * 0.85f * s).coerceIn(64f, 260f)
            }

            ReceiptElementType.BUSINESS_NAME -> (54f * s).coerceAtLeast(42f)

            ReceiptElementType.BUSINESS_CONTACT -> {
                val lines = listOfNotNull(
                    payload.businessAddress.takeIf { it.isNotBlank() },
                    payload.businessPhone.takeIf { it.isNotBlank() }?.let { "Telp / WA: $it" }
                )
                if (lines.isEmpty()) 0f else (lines.size * 34f * s + 10f)
            }

            ReceiptElementType.RECEIPT_TITLE -> (46f * s).coerceAtLeast(36f)

            ReceiptElementType.PARTY_NAME,
            ReceiptElementType.DATE_TIME,
            ReceiptElementType.COMMODITY_INFO -> (58f * s).coerceAtLeast(46f)

            ReceiptElementType.ITEMS_GRID -> {
                if (payload.weightCells.isEmpty() && payload.lineItems.isEmpty()) return 0f
                val titleH = if (payload.itemsSectionTitle.isNotBlank()) 44f * s else 8f
                if (payload.weightCells.isNotEmpty()) {
                    val cols = if (widthPx >= 500f) 2 else 1
                    val rows = ceil(payload.weightCells.size / cols.toDouble()).toInt().coerceAtLeast(1)
                    titleH + rows * (56f * s) + 24f
                } else {
                    var total = titleH + 16f
                    payload.lineItems.forEach { item ->
                        total += 36f * s
                        total += item.detailLines.size * 28f * s
                        if (item.leftFormula.isNotBlank() || item.rightAmount.isNotBlank()) {
                            total += 34f * s
                        }
                        total += 16f
                    }
                    total
                }
            }

            ReceiptElementType.SUMMARY_SUBTOTAL -> {
                if (payload.summaryRows.isEmpty()) 0f
                else 24f + payload.summaryRows.size * (44f * s)
            }

            ReceiptElementType.GRAND_TOTAL -> {
                if (payload.grandTotalValue.isBlank()) 0f else (86f * s).coerceAtLeast(70f)
            }

            ReceiptElementType.PAYMENT_HISTORY -> {
                val hasHist = payload.paymentHistory.isNotEmpty()
                val hasExtra = payload.extraPaymentLines.isNotEmpty()
                val hasUnpaid = payload.unpaidValue.isNotBlank()
                if (!hasHist && !hasExtra && !hasUnpaid) return 0f
                var h = 44f * s
                if (hasHist) {
                    payload.paymentHistory.forEach { item ->
                        h += 66f * s
                        if (item.detail.isNotBlank()) h += 34f * s
                        if (item.note.isNotBlank()) h += 30f * s
                    }
                } else {
                    h += payload.extraPaymentLines.size * (40f * s)
                }
                if (hasUnpaid) h += 46f * s
                h + 18f
            }

            ReceiptElementType.PARTY_BALANCE -> {
                if (payload.partyBalance == null) 0f else (72f * s).coerceAtLeast(58f)
            }

            ReceiptElementType.FOOTER_NOTE -> {
                val text = buildFooterNoteText(el, payload, cfg)
                if (text.isBlank()) return 0f
                val paint = makeTextPaint(25f * s, el.bold, Color.BLACK)
                val lines = wrapText(text, paint, (widthPx - 20f).coerceAtLeast(80f))
                (lines.size * 34f * s + 18f).coerceAtLeast(42f)
            }

            ReceiptElementType.FOOTER_IMAGE -> {
                if (footerImg == null && !showEmptyImagePlaceholders) 0f
                else (widthPx * 0.85f * s).coerceIn(68f, 280f)
            }

            ReceiptElementType.CUSTOM_TEXT -> {
                val txt = el.customLabel.ifBlank { "Teks Kustom" }
                val paint = makeTextPaint(26f * s, el.bold, Color.BLACK)
                val lines = wrapText(txt, paint, (widthPx - 20f).coerceAtLeast(80f))
                (lines.size * 36f * s + 18f).coerceAtLeast(44f)
            }
        }
    }

    private fun drawElement(
        canvas: Canvas,
        el: ReceiptCanvasElement,
        rect: RectF,
        payload: ReceiptDocumentPayload,
        cfg: ReceiptDesignConfig,
        headerLogo: Bitmap?,
        footerImg: Bitmap?,
        showEmptyImagePlaceholders: Boolean
    ) {
        val s = el.scale.coerceIn(0.6f, 2.2f)
        val inHeaderZone = el.zone == ReceiptSectionZone.HEADER
        val defaultTextColor = when {
            el.textColorHex.isNotBlank() -> parseColorSafe(el.textColorHex, Color.BLACK)
            inHeaderZone && el.type == ReceiptElementType.BUSINESS_CONTACT ->
                parseColorSafe(cfg.headerSubtextHex, Color.parseColor("#E5E7EB"))
            inHeaderZone -> parseColorSafe(cfg.headerTextHex, Color.WHITE)
            el.type == ReceiptElementType.FOOTER_NOTE ->
                parseColorSafe(cfg.footerTextHex, Color.parseColor("#374151"))
            else -> parseColorSafe(cfg.textPrimaryHex, Color.parseColor("#111827"))
        }
        val secondaryColor = if (inHeaderZone) {
            parseColorSafe(cfg.headerSubtextHex, Color.parseColor("#E5E7EB"))
        } else {
            parseColorSafe(cfg.textSecondaryHex, Color.parseColor("#4B5563"))
        }
        val primaryColor = parseColorSafe(cfg.primaryHex, Color.parseColor("#0F3D2E"))
        val accentColor = parseColorSafe(cfg.accentHex, Color.parseColor("#F4B840"))
        val tableBg = parseColorSafe(cfg.tableBgHex, Color.parseColor("#F1F5F3"))
        val tableBorder = parseColorSafe(cfg.tableBorderHex, Color.parseColor("#C2D0C8"))

        // Optional element background pill/card
        if (el.bgColorHex.isNotBlank()) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = parseColorSafe(el.bgColorHex, tableBg)
            }
            canvas.drawRoundRect(rect, 12f, 12f, bgPaint)
        }
        if (el.showBorder && el.type !in setOf(ReceiptElementType.ITEMS_GRID, ReceiptElementType.GRAND_TOTAL, ReceiptElementType.PARTY_BALANCE)) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tableBorder
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            canvas.drawRoundRect(rect, 12f, 12f, borderPaint)
        }

        when (el.type) {
            ReceiptElementType.HEADER_LOGO -> {
                if (headerLogo != null) {
                    drawBitmapFit(canvas, headerLogo, rect, el.alignment, alpha = 255)
                } else if (showEmptyImagePlaceholders) {
                    drawImagePlaceholder(canvas, rect, "LOGO\nHEADER", accentColor)
                }
            }

            ReceiptElementType.BUSINESS_NAME -> {
                val paint = makeTextPaint(42f * s, bold = true, color = defaultTextColor)
                val title = (el.customLabel.ifBlank { payload.businessName }).uppercase()
                drawAlignedSingleLine(canvas, title, rect, el.alignment, paint, minTextSize = 24f)
            }

            ReceiptElementType.BUSINESS_CONTACT -> {
                val lines = listOfNotNull(
                    payload.businessAddress.takeIf { it.isNotBlank() },
                    payload.businessPhone.takeIf { it.isNotBlank() }?.let { "Telp / WA: $it" }
                )
                val paint = makeTextPaint(25f * s, bold = el.bold, color = defaultTextColor)
                var y = rect.top + 28f * s
                lines.forEach { line ->
                    drawAlignedSingleLine(canvas, line, RectF(rect.left, y - 24f * s, rect.right, y + 8f), el.alignment, paint, minTextSize = 18f)
                    y += 34f * s
                }
            }

            ReceiptElementType.RECEIPT_TITLE -> {
                val titleText = (el.customLabel.ifBlank { payload.receiptTitle }).uppercase()
                val pillRect = RectF(rect.left, rect.top + 4f, rect.right, rect.bottom - 4f)
                if (inHeaderZone && cfg.headerStyle != ReceiptHeaderStyle.MINIMAL_LINE) {
                    val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(46, 255, 255, 255)
                    }
                    canvas.drawRoundRect(pillRect, 20f, 20f, badgeBg)
                }
                val paint = makeTextPaint(27f * s, bold = true, color = defaultTextColor)
                drawAlignedSingleLine(canvas, titleText, pillRect, el.alignment, paint, minTextSize = 18f)
            }

            ReceiptElementType.PARTY_NAME -> {
                val lbl = el.customLabel.ifBlank { payload.partyLabel }
                drawMetaBlock(canvas, lbl, payload.partyValue, rect, el.alignment, s, el.bold, secondaryColor, defaultTextColor)
            }

            ReceiptElementType.DATE_TIME -> {
                val lbl = el.customLabel.ifBlank { "Tanggal & Waktu" }
                drawMetaBlock(canvas, lbl, payload.dateTimeText, rect, el.alignment, s, el.bold, secondaryColor, defaultTextColor)
            }

            ReceiptElementType.COMMODITY_INFO -> {
                val lbl = el.customLabel.ifBlank { payload.commodityLabel }
                drawMetaBlock(canvas, lbl, payload.commodityValue, rect, el.alignment, s, el.bold, secondaryColor, defaultTextColor)
            }

            ReceiptElementType.ITEMS_GRID -> {
                drawItemsSection(canvas, el, rect, payload, s, primaryColor, defaultTextColor, secondaryColor, tableBg, tableBorder)
            }

            ReceiptElementType.SUMMARY_SUBTOTAL -> {
                drawSummarySection(canvas, rect, payload, s, defaultTextColor, secondaryColor, tableBorder)
            }

            ReceiptElementType.GRAND_TOTAL -> {
                val boxBg = if (el.bgColorHex.isNotBlank()) parseColorSafe(el.bgColorHex, primaryColor) else primaryColor
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = boxBg }
                canvas.drawRoundRect(rect, 16f, 16f, fill)
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accentColor
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                }
                canvas.drawRoundRect(rect, 16f, 16f, border)

                val textCol = if (el.textColorHex.isNotBlank()) {
                    parseColorSafe(el.textColorHex, Color.WHITE)
                } else {
                    contrastTextColor(boxBg)
                }
                val lblPaint = makeTextPaint(26f * s, bold = true, color = textCol)
                val valPaint = makeTextPaint(36f * s, bold = true, color = textCol, mono = true)
                val labelStr = el.customLabel.ifBlank { payload.grandTotalLabel }

                val pad = 20f
                val baseline = rect.centerY() + 11f * s
                val availW = (rect.width() - pad * 2f).coerceAtLeast(80f)
                drawAutoFitTextLeft(canvas, labelStr, rect.left + pad, baseline - 2f, lblPaint, (availW * 0.42f).coerceAtLeast(56f), 14f)
                valPaint.textAlign = Paint.Align.RIGHT
                drawAutoFitTextRight(canvas, payload.grandTotalValue, rect.right - pad, baseline, valPaint, (availW * 0.54f).coerceAtLeast(72f), 16f)
            }

            ReceiptElementType.PAYMENT_HISTORY -> {
                drawPaymentHistorySection(canvas, el, rect, payload, s, primaryColor, defaultTextColor, secondaryColor, tableBg, tableBorder)
            }

            ReceiptElementType.PARTY_BALANCE -> {
                val bal = payload.partyBalance ?: return
                val bgCol = if (bal.isCustomerDebt) Color.parseColor("#FEF2F2") else Color.parseColor("#ECFDF5")
                val strokeCol = if (bal.isCustomerDebt) Color.parseColor("#DC2626") else Color.parseColor("#059669")
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgCol }
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = strokeCol
                    style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRoundRect(rect, 14f, 14f, fill)
                canvas.drawRoundRect(rect, 14f, 14f, stroke)

                val lblPaint = makeTextPaint(27f * s, bold = true, color = strokeCol)
                val valPaint = makeTextPaint(30f * s, bold = true, color = strokeCol, mono = true).apply {
                    textAlign = Paint.Align.RIGHT
                }
                val baseline = rect.centerY() + 10f * s
                val availW = (rect.width() - 40f).coerceAtLeast(80f)
                drawAutoFitTextLeft(canvas, el.customLabel.ifBlank { bal.label }, rect.left + 20f, baseline, lblPaint, (availW * 0.44f).coerceAtLeast(56f), 14f)
                drawAutoFitTextRight(canvas, Formatters.formatRupiah(bal.amount), rect.right - 20f, baseline, valPaint, (availW * 0.52f).coerceAtLeast(64f), 15f)
            }

            ReceiptElementType.FOOTER_NOTE -> {
                val text = buildFooterNoteText(el, payload, cfg)
                val paint = makeTextPaint(25f * s, bold = el.bold, color = defaultTextColor)
                val lines = wrapText(text, paint, (rect.width() - 16f).coerceAtLeast(80f))
                var y = rect.top + 30f * s
                lines.forEach { line ->
                    drawAlignedSingleLine(canvas, line, RectF(rect.left + 8f, y - 24f * s, rect.right - 8f, y + 6f), el.alignment, paint, minTextSize = 18f)
                    y += 34f * s
                }
            }

            ReceiptElementType.FOOTER_IMAGE -> {
                val alpha = (cfg.footerImageOpacity.coerceIn(0.15f, 1.0f) * 255).roundToInt()
                if (footerImg != null) {
                    drawBitmapFit(canvas, footerImg, rect, el.alignment, alpha = alpha)
                } else if (showEmptyImagePlaceholders) {
                    drawImagePlaceholder(canvas, rect, "STEMPEL\n/ QR", accentColor)
                }
            }

            ReceiptElementType.CUSTOM_TEXT -> {
                val text = el.customLabel.ifBlank { "Teks Kustom" }
                val paint = makeTextPaint(26f * s, bold = el.bold, color = defaultTextColor)
                val lines = wrapText(text, paint, (rect.width() - 16f).coerceAtLeast(80f))
                var y = rect.top + 30f * s
                lines.forEach { line ->
                    drawAlignedSingleLine(canvas, line, RectF(rect.left + 8f, y - 24f * s, rect.right - 8f, y + 6f), el.alignment, paint, minTextSize = 18f)
                    y += 36f * s
                }
            }
        }
    }

    private fun drawMetaBlock(
        canvas: Canvas,
        label: String,
        value: String,
        rect: RectF,
        alignment: ReceiptElementAlign,
        scale: Float,
        boldValue: Boolean,
        labelColor: Int,
        valueColor: Int
    ) {
        val lblPaint = makeTextPaint(22f * scale, bold = false, color = labelColor)
        val valPaint = makeTextPaint(29f * scale, bold = boldValue, color = valueColor)
        val topHalf = RectF(rect.left + 6f, rect.top, rect.right - 6f, rect.top + 26f * scale)
        val botHalf = RectF(rect.left + 6f, rect.top + 24f * scale, rect.right - 6f, rect.bottom)
        drawAlignedSingleLine(canvas, label, topHalf, alignment, lblPaint, minTextSize = 16f)
        drawAlignedSingleLine(canvas, value.ifBlank { "-" }, botHalf, alignment, valPaint, minTextSize = 18f)
    }

    private fun drawItemsSection(
        canvas: Canvas,
        el: ReceiptCanvasElement,
        rect: RectF,
        payload: ReceiptDocumentPayload,
        s: Float,
        primaryColor: Int,
        textColor: Int,
        secondaryColor: Int,
        tableBg: Int,
        tableBorder: Int
    ) {
        var y = rect.top
        if (payload.itemsSectionTitle.isNotBlank()) {
            val secPaint = makeTextPaint(26f * s, bold = true, color = primaryColor)
            drawAutoFitTextLeft(canvas, el.customLabel.ifBlank { payload.itemsSectionTitle }, rect.left + 4f, y + 30f * s, secPaint, (rect.width() - 8f).coerceAtLeast(64f), 14f)
            y += 44f * s
        }

        val cellFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tableBg }
        val cellStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tableBorder
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        if (payload.weightCells.isNotEmpty()) {
            val cols = if (rect.width() >= 500f) 2 else 1
            val gap = 14f
            val colW = (rect.width() - gap * (cols - 1)) / cols
            val cellH = 48f * s
            val rowStep = 56f * s
            val idxPaint = makeTextPaint(24f * s, bold = true, color = secondaryColor, mono = true)
            val valPaint = makeTextPaint(29f * s, bold = true, color = textColor, mono = true).apply {
                textAlign = Paint.Align.RIGHT
            }
            payload.weightCells.forEachIndexed { i, item ->
                val r = i / cols
                val c = i % cols
                val cellLeft = rect.left + c * (colW + gap)
                val cellTop = y + r * rowStep
                val cellRect = RectF(cellLeft, cellTop, cellLeft + colW, cellTop + cellH)
                canvas.drawRoundRect(cellRect, 10f, 10f, cellFill)
                if (el.showBorder) canvas.drawRoundRect(cellRect, 10f, 10f, cellStroke)
                val baseY = cellRect.centerY() + 9f * s
                val innerW = (cellRect.width() - 28f).coerceAtLeast(48f)
                drawAutoFitTextLeft(canvas, item.indexLabel, cellRect.left + 14f, baseY, idxPaint, innerW * 0.34f, 13f)
                drawAutoFitTextRight(canvas, item.weightText, cellRect.right - 14f, baseY, valPaint, innerW * 0.64f, 14f)
            }
        } else {
            val titlePaint = makeTextPaint(27f * s, bold = true, color = textColor)
            val detailPaint = makeTextPaint(23f * s, bold = false, color = secondaryColor)
            val formulaPaint = makeTextPaint(25f * s, bold = false, color = textColor, mono = true)
            val amtPaint = makeTextPaint(27f * s, bold = true, color = textColor, mono = true).apply {
                textAlign = Paint.Align.RIGHT
            }
            payload.lineItems.forEach { item ->
                val itemH = 36f * s + item.detailLines.size * 28f * s +
                    (if (item.leftFormula.isNotBlank() || item.rightAmount.isNotBlank()) 34f * s else 0f) + 8f
                val cardRect = RectF(rect.left, y, rect.right, y + itemH)
                canvas.drawRoundRect(cardRect, 10f, 10f, cellFill)
                if (el.showBorder) canvas.drawRoundRect(cardRect, 10f, 10f, cellStroke)
                var cy = y + 30f * s
                drawAutoFitTextLeft(canvas, item.title, rect.left + 14f, cy, titlePaint, rect.width() - 28f, 18f)
                cy += 28f * s
                item.detailLines.forEach { dLine ->
                    drawAutoFitTextLeft(canvas, dLine, rect.left + 18f, cy, detailPaint, rect.width() - 32f, 16f)
                    cy += 28f * s
                }
                if (item.leftFormula.isNotBlank() || item.rightAmount.isNotBlank()) {
                    drawAutoFitTextLeft(canvas, item.leftFormula, rect.left + 18f, cy, formulaPaint, rect.width() * 0.56f, 17f)
                    drawAutoFitTextRight(canvas, item.rightAmount, rect.right - 14f, cy, amtPaint, rect.width() * 0.40f, 18f)
                }
                y += itemH + 8f
            }
        }
    }

    private fun drawSummarySection(
        canvas: Canvas,
        rect: RectF,
        payload: ReceiptDocumentPayload,
        s: Float,
        textColor: Int,
        secondaryColor: Int,
        dividerColor: Int
    ) {
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawLine(rect.left, rect.top + 6f, rect.right, rect.top + 6f, dashPaint)

        var y = rect.top + 42f * s
        payload.summaryRows.forEach { row ->
            val lblPaint = makeTextPaint(27f * s, bold = row.emphasized, color = if (row.emphasized) textColor else secondaryColor)
            val valPaint = makeTextPaint(28f * s, bold = true, color = textColor, mono = true).apply {
                textAlign = Paint.Align.RIGHT
            }
            drawAutoFitTextLeft(canvas, row.label, rect.left + 6f, y, lblPaint, rect.width() * 0.52f, 18f)
            drawAutoFitTextRight(canvas, row.value, rect.right - 6f, y, valPaint, rect.width() * 0.45f, 18f)
            y += 44f * s
        }
    }

    private fun drawPaymentHistorySection(
        canvas: Canvas,
        el: ReceiptCanvasElement,
        rect: RectF,
        payload: ReceiptDocumentPayload,
        s: Float,
        primaryColor: Int,
        textColor: Int,
        secondaryColor: Int,
        tableBg: Int,
        tableBorder: Int
    ) {
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tableBg }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tableBorder
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(rect, 12f, 12f, boxPaint)
        canvas.drawRoundRect(rect, 12f, 12f, strokePaint)

        val headPaint = makeTextPaint(25f * s, bold = true, color = primaryColor)
        var y = rect.top + 34f * s
        drawAutoFitTextLeft(canvas, el.customLabel.ifBlank { "Riwayat Pembayaran" }, rect.left + 16f, y, headPaint, (rect.width() - 32f).coerceAtLeast(64f), 14f)
        y += 34f * s

        val datePaint = makeTextPaint(21f * s, bold = false, color = secondaryColor, mono = true)
        val lblPaint = makeTextPaint(25f * s, bold = true, color = textColor)
        val amtPaint = makeTextPaint(26f * s, bold = true, color = textColor, mono = true).apply {
            textAlign = Paint.Align.RIGHT
        }

        if (payload.paymentHistory.isNotEmpty()) {
            payload.paymentHistory.forEach { item ->
                canvas.drawText(Formatters.formatDateTime(item.dateMillis), rect.left + 16f, y, datePaint)
                y += 30f * s
                drawAutoFitTextLeft(canvas, item.label, rect.left + 16f, y, lblPaint, rect.width() * 0.56f, 18f)
                drawAutoFitTextRight(canvas, Formatters.formatRupiah(item.amount), rect.right - 16f, y, amtPaint, rect.width() * 0.40f, 18f)
                y += 32f * s
                if (item.detail.isNotBlank()) {
                    drawAutoFitTextLeft(canvas, "Transfer: ${item.detail}", rect.left + 22f, y, datePaint, rect.width() - 38f, 16f)
                    y += 32f * s
                }
                if (item.note.isNotBlank()) {
                    drawAutoFitTextLeft(canvas, "Catatan: ${item.note}", rect.left + 22f, y, datePaint, rect.width() - 38f, 16f)
                    y += 28f * s
                }
            }
        } else {
            payload.extraPaymentLines.forEach { row ->
                drawAutoFitTextLeft(canvas, row.label, rect.left + 16f, y, lblPaint, rect.width() * 0.56f, 18f)
                drawAutoFitTextRight(canvas, row.value, rect.right - 16f, y, amtPaint, rect.width() * 0.40f, 18f)
                y += 40f * s
            }
        }

        if (payload.unpaidValue.isNotBlank()) {
            val warnPaint = makeTextPaint(26f * s, bold = true, color = Color.parseColor("#B91C1C"))
            val warnAmt = makeTextPaint(27f * s, bold = true, color = Color.parseColor("#B91C1C"), mono = true).apply {
                textAlign = Paint.Align.RIGHT
            }
            drawAutoFitTextLeft(canvas, payload.unpaidLabel, rect.left + 16f, y + 6f, warnPaint, rect.width() * 0.54f, 18f)
            drawAutoFitTextRight(canvas, payload.unpaidValue, rect.right - 16f, y + 6f, warnAmt, rect.width() * 0.42f, 18f)
        }
    }

    private fun buildFooterNoteText(
        el: ReceiptCanvasElement,
        payload: ReceiptDocumentPayload,
        cfg: ReceiptDesignConfig
    ): String {
        val base = el.customLabel.ifBlank { cfg.footerNoteText }
        return listOf(base.trim(), payload.extraFooterNote.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("\n")
    }

    private fun drawBitmapFit(
        canvas: Canvas,
        bmp: Bitmap,
        dest: RectF,
        alignment: ReceiptElementAlign,
        alpha: Int
    ) {
        if (bmp.width <= 0 || bmp.height <= 0 || dest.width() <= 4f || dest.height() <= 4f) return
        val ratio = minOf(dest.width() / bmp.width.toFloat(), dest.height() / bmp.height.toFloat())
        val drawW = bmp.width * ratio
        val drawH = bmp.height * ratio
        val left = when (alignment) {
            ReceiptElementAlign.LEFT -> dest.left
            ReceiptElementAlign.CENTER -> dest.left + (dest.width() - drawW) / 2f
            ReceiptElementAlign.RIGHT -> dest.right - drawW
        }
        val top = dest.top + (dest.height() - drawH) / 2f
        val dstRect = RectF(left, top, left + drawW, top + drawH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha.coerceIn(0, 255)
        }
        canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), dstRect, paint)
    }

    private fun drawImagePlaceholder(canvas: Canvas, rect: RectF, label: String, accentColor: Int) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawRoundRect(rect, 14f, 14f, fill)
        canvas.drawRoundRect(rect, 14f, 14f, border)
        val fittedSize = (minOf(rect.width(), rect.height()) * 0.16f).coerceIn(13f, 22f)
        val txtPaint = makeTextPaint(fittedSize, bold = true, color = accentColor).apply {
            textAlign = Paint.Align.CENTER
        }
        val lineStep = fittedSize * 1.25f
        val lines = label.split("\n")
        val startY = rect.centerY() - ((lines.size - 1) * lineStep / 2f) + fittedSize * 0.35f
        lines.forEachIndexed { idx, line ->
            canvas.drawText(line, rect.centerX(), startY + idx * lineStep, txtPaint)
        }
    }

    private fun drawAlignedSingleLine(
        canvas: Canvas,
        text: String,
        rect: RectF,
        alignment: ReceiptElementAlign,
        basePaint: Paint,
        minTextSize: Float
    ) {
        val p = Paint(basePaint)
        val maxW = (rect.width() - 8f).coerceAtLeast(48f)
        while (p.measureText(text) > maxW && p.textSize > minTextSize) {
            p.textSize -= 1.5f
        }
        val baseline = rect.centerY() - (p.descent() + p.ascent()) / 2f
        when (alignment) {
            ReceiptElementAlign.LEFT -> {
                p.textAlign = Paint.Align.LEFT
                canvas.drawText(text, rect.left + 4f, baseline, p)
            }
            ReceiptElementAlign.CENTER -> {
                p.textAlign = Paint.Align.CENTER
                canvas.drawText(text, rect.centerX(), baseline, p)
            }
            ReceiptElementAlign.RIGHT -> {
                p.textAlign = Paint.Align.RIGHT
                canvas.drawText(text, rect.right - 4f, baseline, p)
            }
        }
    }

    private fun drawAutoFitTextLeft(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        basePaint: Paint,
        maxWidth: Float,
        minSize: Float
    ) {
        val p = Paint(basePaint).apply { textAlign = Paint.Align.LEFT }
        while (p.measureText(text) > maxWidth && p.textSize > minSize) {
            p.textSize -= 1.5f
        }
        canvas.drawText(text, x, y, p)
    }

    private fun drawAutoFitTextRight(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        basePaint: Paint,
        maxWidth: Float,
        minSize: Float
    ) {
        val p = Paint(basePaint).apply { textAlign = Paint.Align.RIGHT }
        while (p.measureText(text) > maxWidth && p.textSize > minSize) {
            p.textSize -= 1.5f
        }
        canvas.drawText(text, x, y, p)
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val out = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                out.add("")
                return@forEach
            }
            var line = words.first()
            for (i in 1 until words.size) {
                val candidate = "$line ${words[i]}"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = candidate
                } else {
                    out.add(line)
                    line = words[i]
                }
            }
            out.add(line)
        }
        return out
    }

    private fun makeTextPaint(sizePx: Float, bold: Boolean, color: Int, mono: Boolean = false): Paint {
        val family = if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF
        val style = if (bold) Typeface.BOLD else Typeface.NORMAL
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = sizePx
            typeface = Typeface.create(family, style)
        }
    }

    fun parseColorSafe(hex: String?, fallback: Int): Int {
        if (hex.isNullOrBlank()) return fallback
        return try {
            Color.parseColor(hex.trim())
        } catch (_: Exception) {
            fallback
        }
    }

    private fun contrastTextColor(bgColor: Int): Int {
        val r = Color.red(bgColor)
        val g = Color.green(bgColor)
        val b = Color.blue(bgColor)
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return if (luminance > 0.62) Color.parseColor("#111827") else Color.WHITE
    }
}
