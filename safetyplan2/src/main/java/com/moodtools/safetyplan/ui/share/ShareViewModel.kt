package com.moodtools.safetyplan.ui.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.core.plan.ReplacedPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** The two files the share screen makes. */
enum class PlanCopy(val mime: String) { FILE(PlanFile.EXPORT_MIME), PDF(PlanPdf.MIME) }

/** The share screen. Files are made when asked for, from the plan as it is then. */
class ShareViewModel(private val store: PlanStore, private val files: SharedFiles, private val ready: suspend () -> Unit) : ViewModel() {
    /** Something to tell the person, once. */
    enum class Message { SAVED, RESTORED, SAVE_FAILED, PDF_FAILED, RESTORE_FAILED }

    var message by mutableStateOf<Message?>(null)
        private set

    /** The plans that another one replaced, newest first. All of them: after a second import the person's own is no longer the newest. */
    var previous by mutableStateOf<List<ReplacedPlan>>(emptyList())
        private set

    init {
        viewModelScope.launch {
            ready()
            files.deleteOld()
        }
    }

    /** After every change of the plan: importing makes a backup, bringing it back makes another. */
    suspend fun findPrevious() {
        previous = store.replacedPlans()
    }

    fun bringBack(replaced: ReplacedPlan) {
        viewModelScope.launch { message = if (store.restore(replaced).isSaved) Message.RESTORED else Message.RESTORE_FAILED }
    }

    /** Gives [open] the share sheet for a copy. */
    fun share(copy: PlanCopy, name: String, pdf: () -> PlanPdf, open: (Intent) -> Unit) {
        viewModelScope.launch {
            val intent = bytes(copy, pdf)?.let { files.share(name, copy.mime, it) }
            if (intent != null) open(intent) else message = failure(copy)
        }
    }

    fun save(copy: PlanCopy, to: Uri, pdf: () -> PlanPdf) {
        viewModelScope.launch {
            val bytes = bytes(copy, pdf)
            message = if (bytes != null && files.save(to, bytes)) Message.SAVED else failure(copy)
        }
    }

    fun shown() {
        message = null
    }

    private fun failure(copy: PlanCopy) = if (copy == PlanCopy.PDF) Message.PDF_FAILED else Message.SAVE_FAILED

    private suspend fun bytes(copy: PlanCopy, pdf: () -> PlanPdf): ByteArray? {
        ready()
        return when (copy) {
            PlanCopy.FILE -> store.export()
            PlanCopy.PDF -> withContext(Dispatchers.Default) {
                try {
                    ByteArrayOutputStream().also { pdf().writeTo(it) }.toByteArray()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { // Drawing must never close the app.
                    null
                }
            }
        }
    }

    companion object {
        fun files(context: Context) = SharedFiles(context.applicationContext)
    }
}
