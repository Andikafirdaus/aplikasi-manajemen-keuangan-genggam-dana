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
import androidx.compose.ui.tooling.preview.Preview
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.theme.GenggamDanaTheme

class MainActivity : ComponentActivity() {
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(com.genggamdana.data.reminders.ReminderScheduler.EXTRA_OPEN_EXPENSE, false)) {
            openExpenseRequest = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openExpenseRequest = intent?.getBooleanExtra(
            com.genggamdana.data.reminders.ReminderScheduler.EXTRA_OPEN_EXPENSE, false
        ) == true

        val googleSignIn = GoogleSignInClient(applicationContext)
        val repository = DefaultAuthRepository(
            FirebaseAuthBackend(FirebaseAuth.getInstance(), FirebaseFirestore.getInstance()),
            googleSignIn::clearCredentialState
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
            GenggamDanaTheme {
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
