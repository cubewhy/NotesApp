package dev.cubewhy.notesapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.DrawableCompat
import dev.cubewhy.notesapp.R
import dev.cubewhy.notesapp.core.DateUtils
import dev.cubewhy.notesapp.ui.components.DaysBadgeStyle
import dev.cubewhy.notesapp.ui.components.resolveDaysBadgePresentation
import dev.cubewhy.notesapp.ui.editor.EditorBlockKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import dev.cubewhy.notesapp.core.AppPreferences
import androidx.core.graphics.withTranslation
import androidx.core.graphics.withClip

data class NoteExportPalette(
    val background: Int,
    val surface: Int,
    val surfaceContainerLow: Int,
    val surfaceContainerHigh: Int,
    val primary: Int,
    val onPrimary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outline: Int,
    val error: Int,
    val errorContainer: Int,
    val onErrorContainer: Int
) {
    companion object {
        fun fromColorScheme(scheme: ColorScheme): NoteExportPalette = NoteExportPalette(
            background = scheme.background.toArgb(),
            surface = scheme.surface.toArgb(),
            surfaceContainerLow = scheme.surfaceContainerLow.toArgb(),
            surfaceContainerHigh = scheme.surfaceContainerHigh.toArgb(),
            primary = scheme.primary.toArgb(),
            onPrimary = scheme.onPrimary.toArgb(),
            secondaryContainer = scheme.secondaryContainer.toArgb(),
            onSecondaryContainer = scheme.onSecondaryContainer.toArgb(),
            onSurface = scheme.onSurface.toArgb(),
            onSurfaceVariant = scheme.onSurfaceVariant.toArgb(),
            outline = scheme.outline.toArgb(),
            error = scheme.error.toArgb(),
            errorContainer = scheme.errorContainer.toArgb(),
            onErrorContainer = scheme.onErrorContainer.toArgb()
        )
    }
}

object NoteImageExporter {
    private const val EXPORT_WIDTH_PX = 1440
    private const val SCALE = 3f // 480dp * 3 = 1440px
    private const val MAX_EXPORT_HEIGHT_PX = 24_000
    private const val FULLSCREEN_MIN_HEIGHT_PX = 1080

    fun buildExportFileName(note: NoteDetail): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val rawTitle = note.title.trim()
            .ifBlank { note.daysEntries.firstOrNull()?.label?.trim().orEmpty() }
            .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            .trim('_')
            .take(32)
        return if (rawTitle.isNotEmpty()) "${rawTitle}_$stamp.png" else "note_$stamp.png"
    }

    suspend fun exportToUri(
        context: Context,
        targetUri: Uri,
        note: NoteDetail,
        attachmentStore: AttachmentStore,
        palette: NoteExportPalette,
        editorFontSizeSp: Int,
        fullscreenDaysMaxHeightPx: Int = AppPreferences.DEFAULT_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
        watermarkText: String = AppPreferences.DEFAULT_EXPORT_WATERMARK
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val bitmap = renderNoteBitmap(
                context = context,
                note = note,
                attachmentStore = attachmentStore,
                palette = palette,
                editorFontSizeSp = editorFontSizeSp,
                fullscreenDaysMaxHeightPx = fullscreenDaysMaxHeightPx,
                watermarkText = watermarkText
            )
            try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(targetUri)?.use { out ->
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            "Failed to encode PNG"
                        }
                    } ?: error("Cannot open output stream")
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun renderNoteBitmap(
        context: Context,
        note: NoteDetail,
        attachmentStore: AttachmentStore,
        palette: NoteExportPalette,
        editorFontSizeSp: Int,
        fullscreenDaysMaxHeightPx: Int,
        watermarkText: String
    ): Bitmap {
        val images = note.attachments.filter { it.kind == AttachmentKind.IMAGE }
        val audios = note.attachments.filter { it.kind == AttachmentKind.AUDIO }
        val nonBlankTodos = note.todoItems.filter { it.text.isNotBlank() }

        val isFullscreenDays = note.daysEntries.size == 1 &&
            images.size <= 1 && // 0 or 1
            nonBlankTodos.isEmpty() &&
            audios.isEmpty() &&
            note.references.isEmpty() &&
            note.body.isBlank()

        if (isFullscreenDays) {
            return renderFullscreenDaysBitmap(
                context = context,
                note = note,
                daysEntry = note.daysEntries.first(),
                imageFile = if (images.isNotEmpty()) attachmentStore.fileFor(images.first()) else null,
                palette = palette,
                maxHeightPx = fullscreenDaysMaxHeightPx,
                watermarkText = watermarkText
            )
        }

        return renderStandardNoteBitmap(
            context = context,
            note = note,
            images = images,
            audios = audios,
            attachmentStore = attachmentStore,
            palette = palette,
            editorFontSizeSp = editorFontSizeSp,
            watermarkText = watermarkText
        )
    }

    private fun renderFullscreenDaysBitmap(
        context: Context,
        note: NoteDetail,
        daysEntry: DaysEntry,
        imageFile: File?,
        palette: NoteExportPalette,
        maxHeightPx: Int,
        watermarkText: String
    ): Bitmap {
        val display = DateUtils.resolveDaysDisplay(context.resources, daysEntry.targetEpochDay)
        val titleText = daysEntry.label.trim().ifBlank { note.title.trim() }

        val width = EXPORT_WIDTH_PX
        val clampedMaxHeight = maxHeightPx.coerceIn(
            AppPreferences.MIN_FULLSCREEN_DAYS_MAX_HEIGHT_PX,
            AppPreferences.MAX_FULLSCREEN_DAYS_MAX_HEIGHT_PX
        )
        val minHeight = min(FULLSCREEN_MIN_HEIGHT_PX, clampedMaxHeight)
        val sourceBitmap = imageFile?.let { file ->
            decodeHighResBitmap(file, width, clampedMaxHeight)
        }
        val hasImage = sourceBitmap != null && sourceBitmap.width > 0 && sourceBitmap.height > 0
        val height = if (hasImage) {
            val scaledH = (width.toFloat() * sourceBitmap.height / sourceBitmap.width).roundToInt()
            scaledH.coerceIn(minHeight, clampedMaxHeight)
        } else {
            1800.coerceAtMost(clampedMaxHeight)
        }

        val out = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(palette.surfaceContainerHigh)

        if (sourceBitmap != null) {
            drawBitmapCenterCrop(canvas, sourceBitmap, RectF(0f, 0f, width.toFloat(), height.toFloat()))
            sourceBitmap.recycle()
        }

        val padH = dp(24f)
        val padV = dp(20f)
        val maxTextWidth = (width - padH * 2).toInt().coerceAtLeast(1)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = sp(18f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val primaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = sp(34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val secondaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = sp(15f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val titleLayout = if (titleText.isNotEmpty()) {
            buildLayout(titleText, titlePaint, maxTextWidth, Layout.Alignment.ALIGN_CENTER)
        } else {
            null
        }
        val primaryLayout = buildLayout(display.primaryText, primaryPaint, maxTextWidth, Layout.Alignment.ALIGN_CENTER)
        val secondaryText = "${display.secondaryText} · ${formatTodayLabel(context)}"
        val secondaryLayout = buildLayout(
            secondaryText,
            secondaryPaint,
            maxTextWidth,
            Layout.Alignment.ALIGN_CENTER
        )

        val lineGap = dp(4f)
        var contentHeight = primaryLayout.height + lineGap + secondaryLayout.height
        if (titleLayout != null) {
            contentHeight += titleLayout.height + lineGap
        }

        var y = if (hasImage) {
            val overlayHeight = contentHeight + padV * 2f
            val overlayTop = height - overlayHeight
            val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x99000000.toInt()
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, overlayTop, width.toFloat(), height.toFloat(), scrimPaint)
            overlayTop + padV
        } else {
            (height - contentHeight) / 2f
        }

        if (titleLayout != null) {
            drawLayout(canvas, titleLayout, padH, y)
            y += titleLayout.height + lineGap
        }
        drawLayout(canvas, primaryLayout, padH, y)
        y += primaryLayout.height + lineGap
        drawLayout(canvas, secondaryLayout, padH, y)

        val trimmedWatermark = watermarkText.trim()
        if (trimmedWatermark.isNotEmpty()) {
            val wmPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x80FFFFFF.toInt()
                textSize = sp(11f)
                setShadowLayer(dp(2f), 0f, dp(1f), 0x66000000)
            }
            val wmWidth = wmPaint.measureText(trimmedWatermark)
            val wmMarginX = dp(16f)
            val wmMarginY = dp(10f)
            val fm = wmPaint.fontMetrics
            val wmX = (width - wmMarginX - wmWidth).coerceAtLeast(wmMarginX)
            val wmY = height - wmMarginY - fm.descent
            canvas.drawText(trimmedWatermark, wmX, wmY, wmPaint)
        }

        return out
    }

    private interface RenderBlock {
        val height: Float
        fun draw(canvas: Canvas, top: Float)
    }

    private fun renderStandardNoteBitmap(
        context: Context,
        note: NoteDetail,
        images: List<NoteAttachment>,
        audios: List<NoteAttachment>,
        attachmentStore: AttachmentStore,
        palette: NoteExportPalette,
        editorFontSizeSp: Int,
        watermarkText: String
    ): Bitmap {
        val pagePadH = dp(24f)
        val pagePadTop = dp(28f)
        val pagePadBottom = dp(28f)
        val blockGap = dp(14f)
        val contentWidth = (EXPORT_WIDTH_PX - pagePadH * 2f).roundToInt()

        val blocks = mutableListOf<RenderBlock>()
        val loadedBitmaps = mutableListOf<Bitmap>()

        try {
            // 1. Header: title + timestamps
            blocks += buildHeaderBlock(context, note, contentWidth, palette)

            // 2. Ordered blocks (Todo list + Days entries) respecting EditorBlockKeys.resolveOrder
            val orderedKeys = EditorBlockKeys.resolveOrder(note)
            val daysByKey = note.daysEntries.associateBy { EditorBlockKeys.daysKey(it.id) }
            val nonBlankTodos = note.todoItems.filter { it.text.isNotBlank() }

            for (key in orderedKeys) {
                if (key == EditorBlockKeys.TODO_LIST) {
                    if (nonBlankTodos.isNotEmpty()) {
                        blocks += buildTodoBlock(nonBlankTodos, contentWidth, palette, editorFontSizeSp)
                    }
                } else {
                    daysByKey[key]?.let { entry ->
                        blocks += buildDaysBlock(context, entry, contentWidth, palette)
                    }
                }
            }

            // 3. Images (high-res, preserving order and aspect ratio)
            images.forEach { attachment ->
                val file = attachmentStore.fileFor(attachment)
                val bmp = decodeHighResBitmap(file, contentWidth, contentWidth * 2)
                if (bmp != null) {
                    loadedBitmaps += bmp
                    blocks += buildImageBlock(bmp, contentWidth)
                }
            }

            // 4. Audio attachments
            audios.forEach { attachment ->
                blocks += buildAudioBlock(context, attachment, contentWidth, palette)
            }

            // 5. Note references
            note.references.forEach { ref ->
                blocks += buildReferenceBlock(context, ref, contentWidth, palette)
            }

            // 6. Body text
            val trimmedBody = note.body.trimEnd()
            if (trimmedBody.isNotBlank()) {
                blocks += buildBodyBlock(trimmedBody, contentWidth, palette, editorFontSizeSp)
            }

            val trimmedWatermark = watermarkText.trim()
            val wmPaint = if (trimmedWatermark.isNotEmpty()) {
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = (palette.onSurfaceVariant and 0x00FFFFFF) or (0x73 shl 24)
                    textSize = sp(11f)
                }
            } else {
                null
            }
            val wmExtraHeight = if (wmPaint != null) {
                val fm = wmPaint.fontMetrics
                dp(16f) + (fm.descent - fm.ascent)
            } else {
                0f
            }

            val totalBlocksHeight = blocks.sumOf { it.height.toDouble() }.toFloat() +
                max(0, blocks.size - 1) * blockGap
            val rawHeight = ceil((pagePadTop + totalBlocksHeight + wmExtraHeight + pagePadBottom).toDouble()).toInt()
            val finalHeight = rawHeight.coerceIn(dp(240f).roundToInt(), MAX_EXPORT_HEIGHT_PX)

            val out = createBitmap(EXPORT_WIDTH_PX, finalHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(palette.background)

            var y = pagePadTop
            blocks.forEachIndexed { index, block ->
                if (y >= finalHeight) return@forEachIndexed
                canvas.withTranslation(pagePadH, 0f) {
                    block.draw(this, y)
                }
                y += block.height
                if (index < blocks.lastIndex) {
                    y += blockGap
                }
            }

            if (wmPaint != null) {
                val wmWidth = wmPaint.measureText(trimmedWatermark)
                val wmX = (EXPORT_WIDTH_PX - pagePadH - wmWidth).coerceAtLeast(pagePadH)
                val wmY = finalHeight - pagePadBottom - wmPaint.fontMetrics.descent
                canvas.drawText(trimmedWatermark, wmX, wmY, wmPaint)
            }
            return out
        } finally {
            loadedBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun buildHeaderBlock(
        context: Context,
        note: NoteDetail,
        contentWidth: Int,
        palette: NoteExportPalette
    ): RenderBlock {
        val titleText = note.title.trim()
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = sp(24f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = sp(11.5f)
        }

        val titleLayout = if (titleText.isNotEmpty()) {
            buildLayout(titleText, titlePaint, contentWidth)
        } else {
            null
        }
        val editedStr = context.getString(R.string.editor_saved_at, DateUtils.formatDateTime(note.updatedAt))
        val createdStr = context.getString(R.string.editor_created_at, DateUtils.formatDateTime(note.createdAt))
        val metaText = buildString {
            append(editedStr)
            append(" · ")
            append(createdStr)
            if (note.daysEntries.isNotEmpty()) {
                append(" · ")
                append(formatTodayLabel(context))
            }
        }
        val metaLayout = buildLayout(metaText, metaPaint, contentWidth)

        val gap = dp(6f)
        val totalHeight = (titleLayout?.height?.toFloat()?.plus(gap) ?: 0f) + metaLayout.height.toFloat()

        return object : RenderBlock {
            override val height: Float = totalHeight
            override fun draw(canvas: Canvas, top: Float) {
                var y = top
                if (titleLayout != null) {
                    drawLayout(canvas, titleLayout, 0f, y)
                    y += titleLayout.height + gap
                }
                drawLayout(canvas, metaLayout, 0f, y)
            }
        }
    }

    private fun formatTodayLabel(context: Context): String {
        val today = DateUtils.formatTodayDate()
        return context.getString(R.string.export_today_date, today)
    }

    private fun buildDaysBlock(
        context: Context,
        entry: DaysEntry,
        contentWidth: Int,
        palette: NoteExportPalette
    ): RenderBlock {
        val todayColor = androidx.compose.ui.graphics.Color(palette.primary)
        val presentation = resolveDaysBadgePresentation(context.resources, entry, todayColor)
        val accentArgb = presentation.accentColor.toArgb()
        val containerArgb = presentation.containerColor.toArgb()

        val cardPadH = dp(16f)
        val cardPadV = dp(14f)
        val pillPadH = dp(DaysBadgeStyle.HorizontalPadding.value)
        val pillPadV = dp(DaysBadgeStyle.VerticalPadding.value)
        val pillRadius = dp(DaysBadgeStyle.CornerRadius.value)
        val iconSize = dp(DaysBadgeStyle.IconSize.value)
        val iconGap = dp(DaysBadgeStyle.IconSpacing.value)
        val innerWidth = (contentWidth - cardPadH * 2f).roundToInt().coerceAtLeast(1)

        val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = sp(DaysBadgeStyle.FontSize.value + 1f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val secondaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = sp(13f)
        }

        val maxPillTextWidth = (innerWidth - pillPadH * 2f - iconSize - iconGap).roundToInt().coerceAtLeast(1)
        val pillLayout = buildLayout(presentation.text, pillTextPaint, maxPillTextWidth)
        val pillTextActualWidth = (0 until pillLayout.lineCount)
            .maxOfOrNull { pillLayout.getLineWidth(it) } ?: 0f
        val pillWidth = min(
            innerWidth.toFloat(),
            pillPadH * 2f + iconSize + iconGap + pillTextActualWidth
        )
        val pillHeight = max(iconSize, pillLayout.height.toFloat()) + pillPadV * 2f

        val secondaryLayout = buildLayout(presentation.display.secondaryText, secondaryPaint, innerWidth)
        val rowGap = dp(8f)
        val cardHeight = cardPadV * 2f + pillHeight + rowGap + secondaryLayout.height.toFloat()

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.surfaceContainerLow
            style = Paint.Style.FILL
        }
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = containerArgb
            style = Paint.Style.FILL
        }

        return object : RenderBlock {
            override val height: Float = cardHeight
            override fun draw(canvas: Canvas, top: Float) {
                val cardRect = RectF(0f, top, contentWidth.toFloat(), top + cardHeight)
                canvas.drawRoundRect(cardRect, dp(16f), dp(16f), cardPaint)

                val pillTop = top + cardPadV
                val pillRect = RectF(cardPadH, pillTop, cardPadH + pillWidth, pillTop + pillHeight)
                canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBgPaint)

                val iconLeft = cardPadH + pillPadH
                val iconTop = pillTop + (pillHeight - iconSize) / 2f
                drawTintedDrawable(
                    context = context,
                    canvas = canvas,
                    drawableRes = R.drawable.ic_stat_days,
                    tintColor = accentArgb,
                    left = iconLeft.roundToInt(),
                    top = iconTop.roundToInt(),
                    size = iconSize.roundToInt()
                )

                val textLeft = iconLeft + iconSize + iconGap
                val textTop = pillTop + (pillHeight - pillLayout.height) / 2f
                drawLayout(canvas, pillLayout, textLeft, textTop)

                drawLayout(canvas, secondaryLayout, cardPadH, pillTop + pillHeight + rowGap)
            }
        }
    }

    private fun buildTodoBlock(
        items: List<TodoItem>,
        contentWidth: Int,
        palette: NoteExportPalette,
        editorFontSizeSp: Int
    ): RenderBlock {
        val cardPadH = dp(14f)
        val cardPadV = dp(12f)
        val itemGap = dp(10f)
        val boxSize = dp(18f)
        val boxGap = dp(10f)
        val textWidth = (contentWidth - cardPadH * 2f - boxSize - boxGap).roundToInt().coerceAtLeast(1)

        val activePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = sp(editorFontSizeSp.toFloat())
        }
        val donePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = sp(editorFontSizeSp.toFloat())
            isStrikeThruText = true
        }

        val layouts = items.map { item ->
            val paint = if (item.isDone) donePaint else activePaint
            item to buildLayout(item.text.trim(), paint, textWidth)
        }

        val rowsHeight = layouts.sumOf { [_, layout] -> max(boxSize, layout.height.toFloat()).toDouble() }.toFloat() +
            max(0, layouts.size - 1) * itemGap
        val cardHeight = cardPadV * 2f + rowsHeight

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.surfaceContainerLow
            style = Paint.Style.FILL
        }
        val checkFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.primary
            style = Paint.Style.FILL
        }
        val checkStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.outline
            style = Paint.Style.STROKE
            strokeWidth = dp(1.8f)
        }
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onPrimary
            style = Paint.Style.STROKE
            strokeWidth = dp(2.2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        return object : RenderBlock {
            override val height: Float = cardHeight
            override fun draw(canvas: Canvas, top: Float) {
                val cardRect = RectF(0f, top, contentWidth.toFloat(), top + cardHeight)
                canvas.drawRoundRect(cardRect, dp(16f), dp(16f), cardPaint)

                var y = top + cardPadV
                layouts.forEachIndexed { idx, [item, layout] ->
                    val rowHeight = max(boxSize, layout.height.toFloat())
                    val boxTop = y + (min(layout.getLineBottom(0).toFloat(), rowHeight) - boxSize) / 2f
                    val boxRect = RectF(cardPadH, boxTop, cardPadH + boxSize, boxTop + boxSize)
                    val boxRadius = dp(4f)
                    if (item.isDone) {
                        canvas.drawRoundRect(boxRect, boxRadius, boxRadius, checkFillPaint)
                        val tickPath = Path().apply {
                            moveTo(boxRect.left + boxSize * 0.24f, boxRect.top + boxSize * 0.52f)
                            lineTo(boxRect.left + boxSize * 0.44f, boxRect.top + boxSize * 0.72f)
                            lineTo(boxRect.left + boxSize * 0.78f, boxRect.top + boxSize * 0.30f)
                        }
                        canvas.drawPath(tickPath, tickPaint)
                    } else {
                        canvas.drawRoundRect(boxRect, boxRadius, boxRadius, checkStrokePaint)
                    }

                    drawLayout(canvas, layout, cardPadH + boxSize + boxGap, y)
                    y += rowHeight
                    if (idx < layouts.lastIndex) {
                        y += itemGap
                    }
                }
            }
        }
    }

    private fun buildImageBlock(
        bitmap: Bitmap,
        contentWidth: Int
    ): RenderBlock {
        val ratio = if (bitmap.width > 0) bitmap.height.toFloat() / bitmap.width.toFloat() else 0.75f
        val drawHeight = (contentWidth * ratio).coerceIn(dp(120f), contentWidth * 2f)
        val radius = dp(14f)

        return object : RenderBlock {
            override val height: Float = drawHeight
            override fun draw(canvas: Canvas, top: Float) {
                val rect = RectF(0f, top, contentWidth.toFloat(), top + drawHeight)
                val clipPath = Path().apply {
                    addRoundRect(rect, radius, radius, Path.Direction.CW)
                }
                canvas.withClip(clipPath) {
                    drawBitmapCenterCrop(this, bitmap, rect)
                }
            }
        }
    }

    private fun buildAudioBlock(
        context: Context,
        attachment: NoteAttachment,
        contentWidth: Int,
        palette: NoteExportPalette
    ): RenderBlock {
        val padH = dp(14f)
        val padV = dp(12f)
        val iconSize = dp(20f)
        val gap = dp(10f)
        val title = attachment.displayName.ifBlank { context.getString(R.string.audio_default_title) }
        val durationText = if (attachment.durationMs > 0L) DateUtils.formatDuration(attachment.durationMs) else ""

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSecondaryContainer
            textSize = sp(14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val durationPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSecondaryContainer
            textSize = sp(12.5f)
        }
        val durationWidth = if (durationText.isNotEmpty()) durationPaint.measureText(durationText) + gap else 0f
        val titleWidth = (contentWidth - padH * 2f - iconSize - gap - durationWidth).roundToInt().coerceAtLeast(1)
        val titleLayout = buildLayout(title, titlePaint, titleWidth)
        val cardHeight = max(iconSize, titleLayout.height.toFloat()) + padV * 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondaryContainer
            style = Paint.Style.FILL
        }

        return object : RenderBlock {
            override val height: Float = cardHeight
            override fun draw(canvas: Canvas, top: Float) {
                val rect = RectF(0f, top, contentWidth.toFloat(), top + cardHeight)
                canvas.drawRoundRect(rect, dp(14f), dp(14f), bgPaint)

                val iconTop = top + (cardHeight - iconSize) / 2f
                drawTintedDrawable(
                    context = context,
                    canvas = canvas,
                    drawableRes = R.drawable.ic_stat_audio,
                    tintColor = palette.onSecondaryContainer,
                    left = padH.roundToInt(),
                    top = iconTop.roundToInt(),
                    size = iconSize.roundToInt()
                )

                val textTop = top + (cardHeight - titleLayout.height) / 2f
                drawLayout(canvas, titleLayout, padH + iconSize + gap, textTop)

                if (durationText.isNotEmpty()) {
                    val fm = durationPaint.fontMetrics
                    val baseline = top + cardHeight / 2f - (fm.ascent + fm.descent) / 2f
                    val x = contentWidth - padH - durationPaint.measureText(durationText)
                    canvas.drawText(durationText, x, baseline, durationPaint)
                }
            }
        }
    }

    private fun buildReferenceBlock(
        context: Context,
        ref: NoteReference,
        contentWidth: Int,
        palette: NoteExportPalette
    ): RenderBlock {
        val padH = dp(14f)
        val padV = dp(12f)
        val innerWidth = (contentWidth - padH * 2f).roundToInt().coerceAtLeast(1)
        val isMissing = ref.isTargetMissing
        val isInTrash = ref.isTargetInTrash

        val titleText = when {
            isMissing -> context.getString(R.string.editor_ref_missing)
            ref.targetTitle.isNotBlank() -> ref.targetTitle.trim()
            else -> context.getString(R.string.editor_ref_untitled)
        }
        val subtitleText = when {
            isMissing -> null
            isInTrash && ref.targetPreview.isNotBlank() ->
                "${context.getString(R.string.editor_ref_in_trash)} · ${ref.targetPreview.trim()}"
            isInTrash -> context.getString(R.string.editor_ref_in_trash)
            ref.targetPreview.isNotBlank() -> ref.targetPreview.trim()
            else -> null
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isMissing) palette.onErrorContainer else palette.onSurface
            textSize = sp(14f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurfaceVariant
            textSize = sp(12.5f)
        }

        val titleLayout = buildLayout(titleText, titlePaint, innerWidth)
        val subtitleLayout = subtitleText?.let { buildLayout(it, subtitlePaint, innerWidth) }
        val lineGap = dp(4f)
        val bodyH = titleLayout.height.toFloat() + (subtitleLayout?.let { lineGap + it.height } ?: 0f)
        val cardHeight = padV * 2f + bodyH

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isMissing) palette.errorContainer else palette.surfaceContainerHigh
            style = Paint.Style.FILL
        }

        return object : RenderBlock {
            override val height: Float = cardHeight
            override fun draw(canvas: Canvas, top: Float) {
                val rect = RectF(0f, top, contentWidth.toFloat(), top + cardHeight)
                canvas.drawRoundRect(rect, dp(14f), dp(14f), bgPaint)
                var y = top + padV
                drawLayout(canvas, titleLayout, padH, y)
                if (subtitleLayout != null) {
                    y += titleLayout.height + lineGap
                    drawLayout(canvas, subtitleLayout, padH, y)
                }
            }
        }
    }

    private fun buildBodyBlock(
        body: String,
        contentWidth: Int,
        palette: NoteExportPalette,
        editorFontSizeSp: Int
    ): RenderBlock {
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onSurface
            textSize = sp(editorFontSizeSp.toFloat())
        }
        val layout = buildLayout(body, bodyPaint, contentWidth, lineSpacingMult = 1.45f)
        return object : RenderBlock {
            override val height: Float = layout.height.toFloat()
            override fun draw(canvas: Canvas, top: Float) {
                drawLayout(canvas, layout, 0f, top)
            }
        }
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
        lineSpacingMult: Float = 1.2f
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
        .setAlignment(alignment)
        .setLineSpacing(0f, lineSpacingMult)
        .setIncludePad(false)
        .build()

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.withTranslation(x, y) {
            layout.draw(this)
        }
    }

    private fun drawBitmapCenterCrop(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val scale = max(dst.width() / bw, dst.height() / bh)
        val dx = dst.left + (dst.width() - bw * scale) / 2f
        val dy = dst.top + (dst.height() - bh * scale) / 2f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.withClip(dst) {
            drawBitmap(bitmap, matrix, paint)
        }
    }

    private fun drawTintedDrawable(
        context: Context,
        canvas: Canvas,
        drawableRes: Int,
        tintColor: Int,
        left: Int,
        top: Int,
        size: Int
    ) {
        val raw = ContextCompat.getDrawable(context, drawableRes) ?: return
        val wrapped = DrawableCompat.wrap(raw.mutate())
        DrawableCompat.setTint(wrapped, tintColor)
        wrapped.bounds = Rect(left, top, left + size, top + size)
        wrapped.draw(canvas)
    }

    private fun decodeHighResBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var inSampleSize = 1
            if (bounds.outHeight > reqHeight || bounds.outWidth > reqWidth) {
                val halfHeight = bounds.outHeight / 2
                val halfWidth = bounds.outWidth / 2
                while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                    inSampleSize *= 2
                }
            }
            val options = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, options)
        }.getOrNull()
    }

    private fun dp(value: Float): Float = value * SCALE
    private fun sp(value: Float): Float = value * SCALE
}
