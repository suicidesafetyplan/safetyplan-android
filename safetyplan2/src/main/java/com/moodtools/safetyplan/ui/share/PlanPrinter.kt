package com.moodtools.safetyplan.ui.share

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileOutputStream
import java.io.IOException

/** Prints the plan, laid out again for the paper chosen in the print dialog. */
internal class PlanPrinter(private val context: Context, private val name: String, private val document: PlanDocument) : PrintDocumentAdapter() {
    private var pdf: PlanPdf? = null
    private var paper: Paper? = null

    override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal, callback: LayoutResultCallback, extras: Bundle?) {
        if (cancel.isCanceled) return callback.onLayoutCancelled()
        // Thousandths of an inch to points.
        val size = new.mediaSize?.let { Paper(it.widthMils * 72 / 1000, it.heightMils * 72 / 1000) } ?: Paper.A4
        val hasChanged = size != paper
        val laidOut = pdf?.takeIf { !hasChanged } ?: PlanPdf(context, document, size)
        pdf = laidOut
        paper = size
        val info = PrintDocumentInfo.Builder(name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(laidOut.pageCount).build()
        callback.onLayoutFinished(info, hasChanged)
    }

    override fun onWrite(pages: Array<out PageRange>, to: ParcelFileDescriptor, cancel: CancellationSignal, callback: WriteResultCallback) {
        try {
            FileOutputStream(to.fileDescriptor).use { checkNotNull(pdf).writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (_: IOException) {
            callback.onWriteFailed(null)
        }
    }

    /** @param activity printing needs the activity itself, not the app. */
    fun print(activity: Context) {
        activity.getSystemService(PrintManager::class.java)?.print(name, this, null)
    }
}
