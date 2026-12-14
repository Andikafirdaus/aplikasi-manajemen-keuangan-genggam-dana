package com.genggamdana

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
                    onConsumeOpenExpense = { openExpenseRequest = false }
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
