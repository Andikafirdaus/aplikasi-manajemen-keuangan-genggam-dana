package com.genggamdana.data.transactions

import android.content.Context
import org.json.JSONObject
import java.io.File
import android.util.AtomicFile
import java.time.Instant
import java.util.UUID

internal data class TransactionDraft(val amount: String, val wallet: String, val category: String,
    val time: Instant, val note: String, val submissionId: String? = null, val dateSelectedManually: Boolean = false)

internal interface TransactionDraftStore {
    fun read(uid: String, type: String): TransactionDraft?
    fun write(uid: String, type: String, draft: TransactionDraft?)
}

/** Separate atomic files in noBackupFilesDir: drafts never participate in cloud/device backup. */
internal class LocalTransactionDraftStore(context: Context) : TransactionDraftStore {
    private val root = File(context.noBackupFilesDir, "transaction-drafts")

    private fun file(uid: String, type: String): AtomicFile {
        require(uid.isNotBlank() && type in setOf("income", "expense"))
        val key = android.util.Base64.encodeToString(uid.toByteArray(),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        return AtomicFile(File(root, "${key}_$type.json"))
    }

    override fun read(uid: String, type: String): TransactionDraft? {
        val file = file(uid, type)
        val raw = try { file.readFully() } catch (_: java.io.FileNotFoundException) { return null }
        val json = JSONObject(raw.toString(Charsets.UTF_8))
        if (json.optBoolean("cleared")) return null
        return TransactionDraft(json.getString("amount"), json.getString("wallet"), json.getString("category"),
            Instant.parse(json.getString("time")), json.getString("note"),
            json.optString("submissionId").takeIf { it.isNotBlank() }?.let { UUID.fromString(it).toString() },
            dateSelectedManually = json.optBoolean("dateSelectedManually"))
    }

    fun hasPendingSubmission(uid: String) = listOf("income", "expense").any { read(uid, it)?.submissionId != null }

    fun clear(uid: String) {
        write(uid, "income", null)
        write(uid, "expense", null)
    }

    override fun write(uid: String, type: String, draft: TransactionDraft?) {
        val file = file(uid, type)
        val json = if (draft == null) JSONObject().put("cleared", true) else JSONObject()
            .put("amount", draft.amount).put("wallet", draft.wallet).put("category", draft.category)
            .put("time", draft.time.toString()).put("note", draft.note).put("submissionId", draft.submissionId)
            .put("dateSelectedManually", draft.dateSelectedManually)
        val stream = file.startWrite()
        try { stream.write(json.toString().toByteArray(Charsets.UTF_8)); file.finishWrite(stream) }
        catch (failure: Exception) { file.failWrite(stream); throw failure }
    }
}
