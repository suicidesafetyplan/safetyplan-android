package com.moodtools.safetyplan.ui.share

import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.moodtools.safetyplan.R
import java.io.OutputStream
import java.util.Locale

/** A page's size in points (1/72 inch). */
data class Paper(val width: Int, val height: Int) {
    companion object {
        val A4 = Paper(595, 842)
        val Letter = Paper(612, 792)

        /** What printers hold where the phone is from. */
        fun of(region: String?): Paper = if (region?.uppercase(Locale.ROOT) in LETTER) Letter else A4

        private val LETTER = setOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "CR", "GT", "SV", "NI", "PA", "HN", "DO", "PR", "BZ")
    }
}

/**
 * The plan as a PDF to print or give to someone: black on white, every section, then the country's numbers.
 * Android lays the text out, so every script and direction it can show works here too. Text that doesn't fit on
 * a page goes on to the next, line by line.
 */
class PlanPdf(context: Context, private val document: PlanDocument, private val paper: Paper) {
    private val pageNumber: (Int, Int) -> String = { page, total -> context.getString(R.string.pdf_pageOf, page.toString(), total.toString()) }
    private val serif: Typeface = try {
        ResourcesCompat.getFont(context, R.font.roboto_serif)
    } catch (_: Resources.NotFoundException) {
        null
    } ?: Typeface.SERIF

    /** Text in one style. Drawn a few lines at a time when it crosses pages. */
    private class Block(val layout: StaticLayout, val x: Float, val spaceBefore: Float, val staysWithNext: Boolean, val bulletX: Float? = null)

    /** Lines [from] until [until] of a block, with their top at [y]. */
    private class Piece(val block: Block, val from: Int, val until: Int, val y: Float)

    private val isRightToLeft = document.isRightToLeft
    private val width = paper.width - 2 * MARGIN
    private val bottom = paper.height - MARGIN - FOOTER

    private val pages: List<List<Piece>> by lazy { paginate(blocks()) }

    val pageCount: Int get() = pages.size

    fun writeTo(stream: OutputStream) {
        val pdf = PdfDocument()
        try {
            pages.forEachIndexed { index, pieces ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(paper.width, paper.height, index + 1).create())
                draw(page.canvas, index, pieces)
                pdf.finishPage(page)
            }
            pdf.writeTo(stream)
        } finally {
            pdf.close()
        }
    }

    private fun blocks(): List<Block> = buildList {
        add(block(document.title, paint(24f, BLACK, bold), 0f, staysWithNext = true))
        if (document.updated != null) add(block(document.updated, paint(10f, GREY), 3f))
        for (part in document.sections) {
            add(block(part.title, paint(13f, BLUE, bold), 16f, staysWithNext = true))
            if (part.lines.isEmpty()) add(block(document.emptyText, paint(11f, GREY), 4f))
            // The person's words in serif, with digits that all stand on the line.
            for (line in part.lines) addAll(paragraphs(line, paint(11.5f, BLACK, serif).apply { fontFeatureSettings = LINING_DIGITS }, part.isList))
        }
        // The numbers are never split over two pages.
        val crisis = document.crisis ?: return@buildList
        add(block(crisis.title, paint(13f, BLUE, bold), 16f, staysWithNext = true))
        crisis.lines.forEachIndexed { index, line -> add(block(line, paint(11.5f, BLACK), 4f, staysWithNext = index < crisis.lines.lastIndex, isItem = true)) }
    }

    /** What someone wrote, a block for each paragraph: each can run in its own direction. */
    private fun paragraphs(text: String, paint: TextPaint, isItem: Boolean): List<Block> = text.lines().mapIndexed { index, paragraph ->
        block(paragraph, paint, if (index == 0) 4f else 0f, isItem = isItem, hasBullet = isItem && index == 0)
    }

    private fun block(
        text: String, paint: TextPaint, spaceBefore: Float, staysWithNext: Boolean = false, isItem: Boolean = false, hasBullet: Boolean = isItem,
    ): Block {
        val indent = if (isItem) INDENT else 0f
        val direction = if (isRightToLeft) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR
        val layout = { alignment: Layout.Alignment ->
            StaticLayout.Builder.obtain(text, 0, text.length, paint, (width - indent).toInt()).setTextDirection(direction).setAlignment(alignment)
                .setLineSpacing(0f, 1.12f).setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY).setIncludePad(false).build()
        }
        // Everything lines up on the page's own side, whichever way its words run.
        val pageDirection = if (isRightToLeft) Layout.DIR_RIGHT_TO_LEFT else Layout.DIR_LEFT_TO_RIGHT
        val natural = layout(Layout.Alignment.ALIGN_NORMAL)
        val aligned = if (natural.getParagraphDirection(0) == pageDirection) natural else layout(Layout.Alignment.ALIGN_OPPOSITE)
        val bulletX = if (!hasBullet) null else if (isRightToLeft) MARGIN + width - 3f else MARGIN + 3f
        return Block(aligned, if (isRightToLeft) MARGIN else MARGIN + indent, spaceBefore, staysWithNext, bulletX)
    }

    private fun paginate(blocks: List<Block>): List<List<Piece>> {
        val pages = mutableListOf(mutableListOf<Piece>())
        var y = MARGIN
        fun newPage() {
            pages += mutableListOf<Piece>()
            y = MARGIN
        }
        blocks.forEachIndexed { index, block ->
            if (pages.last().isNotEmpty()) y += block.spaceBefore
            // A title never stands alone at the foot of a page.
            var needed = 0f
            var last = index
            while (blocks[last].staysWithNext && last < blocks.lastIndex) needed += blocks[last].layout.height + blocks[++last].spaceBefore
            needed += blocks[last].layout.getLineBottom(0)
            if (y + needed > bottom && pages.last().isNotEmpty()) newPage()
            var line = 0
            while (line < block.layout.lineCount) {
                val top = block.layout.getLineTop(line)
                var until = line + 1
                while (until < block.layout.lineCount && y + block.layout.getLineBottom(until) - top <= bottom) until++
                pages.last() += Piece(block, line, until, y)
                y += block.layout.getLineBottom(until - 1) - top
                line = until
                if (line < block.layout.lineCount) newPage()
            }
        }
        return pages
    }

    private fun draw(canvas: Canvas, index: Int, pieces: List<Piece>) {
        for (piece in pieces) {
            val layout = piece.block.layout
            val top = layout.getLineTop(piece.from).toFloat()
            canvas.save()
            canvas.translate(piece.block.x, piece.y - top)
            // Room at the sides for letters that reach past their line.
            canvas.clipRect(-INDENT, top, layout.width + INDENT, layout.getLineBottom(piece.until - 1).toFloat())
            layout.draw(canvas)
            canvas.restore()
            if (piece.from == 0 && piece.block.bulletX != null) {
                val middle = piece.y + layout.getLineBaseline(0) - top - layout.paint.textSize * 0.32f
                canvas.drawCircle(piece.block.bulletX, middle, 1.7f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GREY })
            }
        }
        val number = paint(9f, GREY).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(pageNumber(index + 1, pages.size), paper.width / 2f, paper.height - MARGIN + 9f, number)
    }

    private val bold: Typeface get() = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

    private fun paint(size: Float, ink: Int, face: Typeface = Typeface.DEFAULT) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = size
        color = ink
        typeface = face
        textLocale = document.locale
    }

    internal companion object {
        const val MARGIN = 50f
        const val FOOTER = 18f
        const val INDENT = 14f
        const val LINING_DIGITS = "lnum"
        const val BLACK = Color.BLACK
        const val GREY = 0xFF55616D.toInt()
        const val BLUE = 0xFF1C406F.toInt()
        const val MIME = "application/pdf"
    }
}
