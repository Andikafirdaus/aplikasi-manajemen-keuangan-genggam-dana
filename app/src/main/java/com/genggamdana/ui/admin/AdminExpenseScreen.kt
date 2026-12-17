package com.genggamdana.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.data.admin.*
import com.genggamdana.data.transactions.TransactionMath
import kotlinx.coroutines.CancellationException
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AdminExpenseScreen(repository: AdminExpenseRepository, onPersonal: () -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now(TransactionMath.jakarta)) }
    var retry by remember { mutableStateOf(0) }
    var summary by remember { mutableStateOf<AdminSummary?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(repository, month, retry) {
        summary = null; error = null; loading = true
        try { summary = repository.load(month) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            error = when ((e as? AdminLoadFailure)?.code) {
                "PARTNER_NOT_LINKED" -> "Pasangan belum dihubungkan."
                "NOT_SHARED" -> "Pasangan belum membagikan ringkasan bulan ini."
                "PERMISSION_INACTIVE" -> "Izin akses pasangan tidak aktif."
                "ACCESS_DENIED", "UNAUTHENTICATED" -> "Akses ditolak. Periksa sesi dan role akun."
                else -> when ((e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code) {
                    com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Izin akses pasangan tidak aktif atau ditolak."
                    else -> "Pengeluaran gagal dimuat. Periksa koneksi dan coba lagi."
                }
            }
        } finally { loading = false }
    }
    val locale = Locale.forLanguageTag("id-ID")
    val money = NumberFormat.getIntegerInstance(locale)
    LazyColumn(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Mode Admin", style = MaterialTheme.typography.headlineMedium)
            OutlinedButton(onClick = onPersonal, modifier = Modifier.testTag("admin_exit_button")) {
                Text("Kembali ke Mode Pribadi")
            }
            Text("Pengeluaran pasangan")
            Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)))
            TextButton(onClick = { summary = null; month = month.minusMonths(1) }, enabled = !loading && month > YearMonth.of(1, 1)) { Text("Bulan sebelumnya") }
            TextButton(onClick = { summary = null; month = month.plusMonths(1) }, enabled = !loading && month < YearMonth.of(9999, 12)) { Text("Bulan berikutnya") }
            if (loading) CircularProgressIndicator()
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OutlinedButton(onClick = { summary = null; retry++ }, enabled = !loading) { Text("Muat ulang") }
        }
        summary?.let { data ->
            item {
                data.publishedAt?.let {
                    val fmt = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", locale).withZone(TransactionMath.jakarta)
                    Text("Dibagikan: ${fmt.format(it.toInstant())} WIB")
                }
                Text("Total: Rp ${money.format(data.total)}")
                Text("Jumlah: ${data.items.size} pengeluaran")
                if (data.items.isEmpty()) Text("Belum ada pengeluaran pada bulan ini.")
            }
            items(data.items) { row ->
                Text("${row.date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", locale))} • ${row.category} • Rp ${money.format(row.amount)}")
            }
        }
    }
}
