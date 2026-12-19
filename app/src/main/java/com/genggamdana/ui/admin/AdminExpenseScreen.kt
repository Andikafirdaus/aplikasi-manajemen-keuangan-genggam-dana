package com.genggamdana.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.data.admin.*
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.theme.DanaSpacing
import com.genggamdana.ui.theme.FinanceColors
import com.genggamdana.data.transactions.TransactionMath
import kotlinx.coroutines.CancellationException
import java.math.BigInteger
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AdminExpenseScreen(repository: AdminExpenseRepository, onPersonal: () -> Unit) {
    if (repository is AdminLiveExpenseRepository) {
        AdminLiveExpenseScreen(repository, onPersonal)
        return
    }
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

@Composable
private fun AdminLiveExpenseScreen(repository: AdminLiveExpenseRepository, onPersonal: () -> Unit) {
    var month by remember { mutableStateOf(YearMonth.now(TransactionMath.jakarta)) }
    var summary by remember { mutableStateOf(AdminSummary(BigInteger.ZERO, emptyList())) }
    var permissionDenied by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var stopListener by remember { mutableStateOf<() -> Unit>({}) }
    DisposableEffect(repository, month) {
        stopListener()
        connecting = true
        message = null
        summary = AdminSummary(BigInteger.ZERO, emptyList())
        permissionDenied = false
        val stop = repository.listen(
            month,
            { data -> summary = data; connecting = false; permissionDenied = false },
            { error ->
                when ((error as? AdminLoadFailure)?.code) {
                    "PERMISSION_INACTIVE", "ACCESS_DENIED" -> permissionDenied = true
                    "PARTNER_NOT_LINKED" -> message = "Pasangan belum dihubungkan."
                    else -> {
                        val code = (error as? com.google.firebase.firestore.FirebaseFirestoreException)?.code
                        if (code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED)
                            permissionDenied = true
                        else message = "Gagal memantau transaksi pasangan. Periksa koneksi dan coba lagi."
                    }
                }
                connecting = false
                summary = AdminSummary(BigInteger.ZERO, emptyList())
            }
        )
        stopListener = stop
        onDispose { stop() }
    }
    val locale = Locale.forLanguageTag("id-ID")
    val money = NumberFormat.getIntegerInstance(locale)
    val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    val dayFormatter = DateTimeFormatter.ofPattern("dd MMMM yyyy", locale)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(DanaSpacing.ScreenHorizontal)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Mode Admin", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = onPersonal, modifier = Modifier.testTag("admin_exit_button")) { Text("Keluar") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { month = month.minusMonths(1) }, enabled = month > YearMonth.of(1, 1), modifier = Modifier.testTag("admin_previous_month")) { Text("‹") }
            Text(month.format(monthFormatter), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton(onClick = { month = month.plusMonths(1) }, enabled = month < YearMonth.of(9999, 12), modifier = Modifier.testTag("admin_next_month")) { Text("›") }
        }
        Text(if (connecting) "Menghubungkan sinkronisasi real-time…" else if (permissionDenied) "Sinkronisasi ditolak" else "● Tersinkron real-time",
            color = if (permissionDenied) MaterialTheme.colorScheme.error else FinanceColors.Income,
            style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("admin_sync_status"))
        if (permissionDenied) Text("Izin akses ditolak. Data pasangan tidak ditampilkan.", color = MaterialTheme.colorScheme.error)
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (!permissionDenied && message == null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DanaSpacing.Small)) {
                DanaCard(Modifier.weight(1f)) {
                    Text("Pemasukan", color = FinanceColors.Income, style = MaterialTheme.typography.labelLarge)
                    Text("Rp ${money.format(summary.incomeTotal)}", style = MaterialTheme.typography.titleMedium)
                }
                DanaCard(Modifier.weight(1f)) {
                    Text("Pengeluaran", color = FinanceColors.Expense, style = MaterialTheme.typography.labelLarge)
                    Text("Rp ${money.format(summary.expenseTotal)}", style = MaterialTheme.typography.titleMedium)
                }
            }
            Text("Riwayat transaksi", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = DanaSpacing.Medium))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(DanaSpacing.Small), modifier = Modifier.weight(1f)) {
                if (summary.items.isEmpty() && !connecting) item { Text("Belum ada transaksi pada bulan ini.") }
                items(summary.items) { row ->
                    val income = row.type == "income"
                    DanaCard(Modifier.fillMaxWidth().testTag("admin_transaction_row")) {
                        Text(row.date.format(dayFormatter), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(row.category, style = MaterialTheme.typography.titleMedium)
                        Text("${if (income) "+" else "−"} Rp ${money.format(row.amount)} • ${if (income) "Pemasukan" else "Pengeluaran"}",
                            color = if (income) FinanceColors.Income else FinanceColors.Expense)
                    }
                }
            }
        }
    }
}
