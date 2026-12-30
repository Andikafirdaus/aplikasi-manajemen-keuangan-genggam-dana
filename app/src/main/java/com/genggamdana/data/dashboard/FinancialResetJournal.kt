package com.genggamdana.data.dashboard

import android.content.Context
import android.util.AtomicFile
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

/** Verification only: this receipt contains no transaction contents or write plan. */
internal data class FinancialResetReceipt(val uid: String, val transactionIds: Set<String>,
    val budgetIds: Set<String>, val walletIds: Set<String>) {
    init {
        require(uid.isNotBlank() && "cash" in walletIds)
        require(transactionIds.size + budgetIds.size <= MAX_RESET_WRITES)
        val ids = transactionIds + budgetIds + walletIds
        require(transactionIds.size + budgetIds.size + walletIds.size <= MAX_RESET_DOCUMENTS)
        require(ids.all { it.isNotEmpty() && '/' !in it && it.toByteArray(Charsets.UTF_8).size <= 256 })
    }
}

internal interface FinancialResetJournal {
    suspend fun read(uid: String): FinancialResetReceipt?
    suspend fun write(receipt: FinancialResetReceipt)
    suspend fun clear(uid: String)
}

internal class LocalFinancialResetJournal(context: Context) : FinancialResetJournal {
    private val root = File(context.noBackupFilesDir, "financial-reset-journal")

    private fun file(uid: String): AtomicFile {
        require(uid.isNotBlank())
        val key = Base64.encodeToString(uid.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        return AtomicFile(File(root, "$key.json"))
    }

    override suspend fun read(uid: String): FinancialResetReceipt? = withContext(Dispatchers.IO) {
        val entry = file(uid)
        val bytes = try { entry.readFully() } catch (failure: FileNotFoundException) {
            if (entry.baseFile.exists() || File(entry.baseFile.path + ".bak").exists()) throw failure
            return@withContext null
        }
        val json = JSONObject(bytes.toString(Charsets.UTF_8))
        check(json.getInt("version") == 1 && json.getString("uid") == uid)
        if (json.optBoolean("cleared")) return@withContext null
        fun ids(key: String): Set<String> {
            val array = json.getJSONArray(key)
            check(array.length() <= MAX_RESET_DOCUMENTS)
            return (0 until array.length()).map { array.getString(it) }.toSet()
        }
        FinancialResetReceipt(uid, ids("transactions"), ids("budgets"), ids("wallets"))
    }

    override suspend fun write(receipt: FinancialResetReceipt) = persist(receipt.uid, json(receipt.uid)
        .put("transactions", JSONArray(receipt.transactionIds.toList()))
        .put("budgets", JSONArray(receipt.budgetIds.toList()))
        .put("wallets", JSONArray(receipt.walletIds.toList())))

    override suspend fun clear(uid: String) = persist(uid, json(uid).put("cleared", true))

    private fun json(uid: String) = JSONObject().put("version", 1).put("uid", uid)

    private suspend fun persist(uid: String, json: JSONObject) = withContext(Dispatchers.IO) {
        val entry = file(uid)
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        val stream = entry.startWrite()
        try {
            stream.write(bytes)
            stream.fd.sync()
            entry.finishWrite(stream)
        } catch (failure: Exception) {
            entry.failWrite(stream)
            throw failure
        }
        // AtomicFile can log a failed rename without throwing; do not submit without a readable receipt.
        check(entry.readFully().contentEquals(bytes))
    }
}
