package com.genggamdana.ui.admin

import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.genggamdana.data.admin.FirebaseAdminExpenses
import com.genggamdana.data.transactions.TransactionMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.YearMonth

@Composable
fun ShareExpenseSection(uid: String) {
    val repository = remember(uid) { FirebaseAdminExpenses(uid) }
    val scope = rememberCoroutineScope()
    var month by remember(uid) { mutableStateOf(YearMonth.now(TransactionMath.jakarta)) }
    var busy by remember { mutableStateOf(false) }
    var recipient by remember { mutableStateOf<String?>(null) }
    var revoke by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    fun perform(action: suspend () -> Unit) {
        busy = true; message = null
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = "Gagal. Periksa koneksi, relasi admin, dan izin akun. ${e.message.orEmpty()}" }
            finally { busy = false }
        }
    }
    Text("Bagikan ringkasan", style = MaterialTheme.typography.titleMedium)
    Text("Bulan: $month (Asia/Jakarta)")
    TextButton(onClick = { month = month.minusMonths(1); message = null }, enabled = !busy && month > YearMonth.of(1, 1)) { Text("Bulan sebelumnya") }
    TextButton(onClick = { month = month.plusMonths(1); message = null }, enabled = !busy && month < YearMonth.of(9999, 12)) { Text("Bulan berikutnya") }
    Text("Hanya total, jumlah transaksi, tanggal, kategori, dan nominal pengeluaran. Catatan, saldo, sumber dana, pemasukan, dan foto tidak dibagikan.")
    OutlinedButton(onClick = { perform { recipient = repository.recipient() } }, enabled = !busy) { Text("Bagikan ringkasan") }
    OutlinedButton(onClick = { revoke = true }, enabled = !busy) { Text("Cabut akses bulan ini") }
    if (busy) CircularProgressIndicator()
    message?.let { Text(it) }
    recipient?.let { email ->
        AlertDialog(onDismissRequest = { recipient = null }, title = { Text("Konfirmasi pembagian") },
            text = { Text("Bagikan pengeluaran $month ke admin terhubung $email? Publikasi mengganti ringkasan sebelumnya. Perubahan transaksi berikutnya tidak otomatis dibagikan.") },
            confirmButton = { TextButton(onClick = {
                recipient = null
                perform { repository.publish(month, email); message = "Ringkasan $month berhasil dibagikan." }
            }) { Text("Bagikan") } }, dismissButton = { TextButton(onClick = { recipient = null }) { Text("Batal") } })
    }
    if (revoke) AlertDialog(onDismissRequest = { revoke = false }, title = { Text("Cabut akses?") },
        text = { Text("Admin tidak lagi dapat membaca ringkasan $month dari server. Data yang sudah dilihat atau disalin tidak dapat ditarik kembali.") },
        confirmButton = { TextButton(onClick = {
            revoke = false
            perform { repository.revoke(month); message = "Akses $month dicabut. Admin perlu Muat ulang." }
        }) { Text("Cabut akses") } }, dismissButton = { TextButton(onClick = { revoke = false }) { Text("Batal") } })
}
