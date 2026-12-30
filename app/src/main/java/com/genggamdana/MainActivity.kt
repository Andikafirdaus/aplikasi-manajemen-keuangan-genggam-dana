package com.genggamdana

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.genggamdana.updates.UpdateDialog
import com.genggamdana.updates.UpdateViewModel
import com.genggamdana.data.auth.DefaultAuthRepository
import com.genggamdana.data.auth.FirebaseAuthBackend
import com.genggamdana.data.auth.GoogleSignInClient
import com.genggamdana.data.onboarding.FirestoreOnboardingRepository
import com.genggamdana.ui.auth.AuthRoot
import com.genggamdana.ui.auth.AuthViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.genggamdana.notification.*
import com.genggamdana.ui.auth.AuthUiState
import androidx.compose.ui.tooling.preview.Preview
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.LocalRecapOpen
import com.genggamdana.ui.RecapOpen
import com.genggamdana.ui.screens.AccountInfo
import com.genggamdana.ui.screens.LocalAccountInfo
import com.genggamdana.data.reminders.MonthlyRecapReminder
import java.time.YearMonth
import com.genggamdana.ui.theme.GenggamDanaTheme

class MainActivity : ComponentActivity() {
    private var partnerPushOpen by mutableStateOf<PartnerPushOpenRequest?>(null)
    private var recapOpen by mutableStateOf<RecapOpen?>(null)
    private var authorizedUid: String? = null
    private var openExpenseRequest by mutableStateOf(false)
    private lateinit var updateViewModel: UpdateViewModel

    private val installPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (packageManager.canRequestPackageInstalls()) {
            updateViewModel.clearError()
            updateViewModel.download()
        } else {
            updateViewModel.permissionDenied()
        }
    }

    private fun requestUpdateInstall() {
        if (packageManager.canRequestPackageInstalls()) {
            updateViewModel.clearError()
            updateViewModel.download()
        } else {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            installPermissionLauncher.launch(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        PartnerPushRegistration.get(applicationContext).resume()
        authorizedUid?.let { MonthlyRecapReminder.schedule(applicationContext, it) }
    }

    private fun readPartnerPush(intent: Intent?) {
        if (intent?.action != PartnerPushContract.OPEN) return
        val target = PartnerPushContract.target(intent.getStringExtra(PartnerPushContract.UID),
            intent.getStringExtra(PartnerPushContract.REGISTRATION))
        intent.action = null
        intent.removeExtra(PartnerPushContract.UID)
        intent.removeExtra(PartnerPushContract.REGISTRATION)
        partnerPushOpen = target?.let { PartnerPushOpenRequest(it) { partnerPushOpen = null } }
    }

    private fun readRecap(intent: Intent?) {
        if (intent?.action != MonthlyRecapReminder.ACTION) return
        val uid = intent.getStringExtra(MonthlyRecapReminder.UID)
        val month = runCatching { YearMonth.parse(intent.getStringExtra(MonthlyRecapReminder.MONTH)) }.getOrNull()
        intent.action = null
        intent.removeExtra(MonthlyRecapReminder.UID)
        intent.removeExtra(MonthlyRecapReminder.MONTH)
        if (!uid.isNullOrBlank() && month != null && month.year in 1..9999 && month < YearMonth.now(com.genggamdana.data.transactions.TransactionMath.jakarta)) {
            recapOpen = RecapOpen(uid, month) { recapOpen = null }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readPartnerPush(intent)
        readRecap(intent)
        if (intent.getBooleanExtra(com.genggamdana.data.reminders.ReminderScheduler.EXTRA_OPEN_EXPENSE, false)) {
            openExpenseRequest = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readPartnerPush(intent)
        readRecap(intent)
        openExpenseRequest = intent?.getBooleanExtra(
            com.genggamdana.data.reminders.ReminderScheduler.EXTRA_OPEN_EXPENSE, false
        ) == true

        val googleSignIn = GoogleSignInClient(applicationContext)
        val pushRegistration = PartnerPushRegistration.get(applicationContext)
        val repository = DefaultAuthRepository(
            FirebaseAuthBackend(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance()),
            beforeSignOut = {
                FirebaseAuth.getInstance().currentUser?.uid?.let { MonthlyRecapReminder.cancel(applicationContext, it) }
                pushRegistration.beforeSignOut()
            },
            onAuthorized = pushRegistration::bind,
            credentialState = googleSignIn::clearCredentialState
        )
        val authViewModel = ViewModelProvider(this, AuthViewModel.Factory(repository))[AuthViewModel::class.java]
        updateViewModel = ViewModelProvider(this)[UpdateViewModel::class.java]

        val onboardingRepository = FirestoreOnboardingRepository(FirebaseFirestore.getInstance())
        val dashboardRepository = com.genggamdana.data.dashboard.CachedDashboardRepository(
            com.genggamdana.data.dashboard.DashboardDatabase.getInstance(applicationContext).dashboardDao(),
            com.genggamdana.data.dashboard.FirestoreDashboardSource(FirebaseFirestore.getInstance()),
            com.genggamdana.data.transactions.FirestoreTransactions(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance())::save,
            com.genggamdana.data.transactions.FirestoreTransactions(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance())::mutate,
            com.genggamdana.data.categories.FirestoreCategories(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance()),
            com.genggamdana.data.wallets.FirestoreWallets(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance()),
            com.genggamdana.data.budgets.FirestoreBudgets(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance())
        )
        val financialResetRepository = com.genggamdana.data.dashboard.FirestoreFinancialResetRepository(
            FirebaseFirestore.getInstance(), FirebaseAuth.getInstance())
        setContent {
            val state by authViewModel.state.collectAsStateWithLifecycle()
            val updateState by updateViewModel.state.collectAsStateWithLifecycle()
            LaunchedEffect(updateState.ready) {
                val apkFile = updateState.ready ?: return@LaunchedEffect
                try {
                    updateViewModel.verifyForInstaller(apkFile)
                    val uri = FileProvider.getUriForFile(
                        this@MainActivity,
                        "$packageName.receipt-files",
                        apkFile
                    )
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(installIntent)
                    updateViewModel.installerOpened()
                } catch (_: Exception) {
                    updateViewModel.installerFailed()
                }
            }
            LaunchedEffect(state, partnerPushOpen) {
                val request = partnerPushOpen ?: return@LaunchedEffect
                when (val authState = state) {
                    AuthUiState.CheckingSession -> Unit
                    is AuthUiState.Authorized -> if (authState.session.uid != request.target.uid) request.consume()
                    else -> request.consume()
                }
            }
            val sessionUid = (state as? AuthUiState.Authorized)?.session?.uid
            LaunchedEffect(state, recapOpen) {
                val request = recapOpen
                if (request != null && state != AuthUiState.CheckingSession && sessionUid != request.uid) request.consume()
            }
            LaunchedEffect(sessionUid) {
                authorizedUid = sessionUid
                if (sessionUid != null) MonthlyRecapReminder.schedule(applicationContext, sessionUid)
            }
            val account = FirebaseAuth.getInstance().currentUser?.takeIf { it.uid == sessionUid }?.let {
                AccountInfo(it.displayName, it.email, it.photoUrl?.toString())
            }
            GenggamDanaTheme {
                CompositionLocalProvider(LocalPartnerPush provides pushRegistration, LocalPartnerPushOpen provides partnerPushOpen,
                    LocalAccountInfo provides account, LocalRecapOpen provides recapOpen,
                    com.genggamdana.ui.screens.LocalFinancialResetRepository provides financialResetRepository) {
                    AuthRoot(
                        state = state,
                        onGoogleSignIn = {
                            authViewModel.signIn { googleSignIn.getIdToken(this@MainActivity) }
                        },
                        onSignOut = authViewModel::signOut,
                        onboardingRepository = onboardingRepository,
                        dashboardRepository = dashboardRepository,
                        openExpenseRequest = openExpenseRequest,
                        onConsumeOpenExpense = { openExpenseRequest = false },
                        updateState = updateState, onCheckUpdate = updateViewModel::checkForUpdate
                    )
                }
                UpdateDialog(
                    state = updateState,
                    onDismiss = updateViewModel::dismiss,
                    onDownloadAndInstall = ::requestUpdateInstall,
                    onCancelDownload = updateViewModel::cancelDownload
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
fun GenggamDanaPreview() {
    GenggamDanaTheme(darkTheme = false) {
        GenggamDanaApp()
    }
}
