package com.genggamdana.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genggamdana.ui.components.FloatingPillNavigationBar
import com.genggamdana.ui.navigation.MainDestination
import com.genggamdana.ui.screens.FoundationScreen
import com.genggamdana.ui.screens.login.LoginScreen

@Composable
fun GenggamDanaApp(
    modifier: Modifier = Modifier,
    onGoogleSignIn: () -> Unit = {},
    isAuthenticated: Boolean = false,
    onSignOut: () -> Unit = {},
    dashboardState: com.genggamdana.ui.dashboard.DashboardUiState = com.genggamdana.ui.dashboard.DashboardUiState(),
    onRefreshDashboard: () -> Unit = {},
    transactionViewModel: com.genggamdana.ui.transactions.TransactionViewModel? = null,
    categoryViewModel: com.genggamdana.ui.categories.CategoryViewModel? = null,
    walletViewModel: com.genggamdana.ui.wallets.WalletViewModel? = null,
    budgetViewModel: com.genggamdana.ui.budgets.BudgetViewModel? = null,
    uid: String = "",
    role: com.genggamdana.data.auth.AccountRole = com.genggamdana.data.auth.AccountRole.User,
    adminPartnerRepository: com.genggamdana.data.admin.AdminPartnerRepository? = null,
    openExpenseRequest: Boolean = false,
    onConsumeOpenExpense: () -> Unit = {},
    updateState: com.genggamdana.updates.UpdateUiState = com.genggamdana.updates.UpdateUiState(),
    onCheckUpdate: () -> Unit = {}
) {
    // AuthRoot only opens this shell after server-side account authorization.
    if (!isAuthenticated) {
        LoginScreen(
            onGoogleSignIn = onGoogleSignIn,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    var adminMode by androidx.compose.runtime.remember(uid, role) { mutableStateOf(false) }
    // Keep the personal tab in composition while the admin screen is open.
    var selectedName by rememberSaveable { mutableStateOf(MainDestination.Home.name) }
    if (adminMode && role == com.genggamdana.data.auth.AccountRole.Admin) {
        val adminRepository = androidx.compose.runtime.remember(uid, adminPartnerRepository) {
            adminPartnerRepository ?: com.genggamdana.data.admin.FirebaseAdminPartnerRepository(uid)
        }
        androidx.activity.compose.BackHandler { adminMode = false }
        com.genggamdana.ui.admin.AdminModeScreen(adminRepository) { adminMode = false }
        return
    }
    val selectedDestination = MainDestination.valueOf(selectedName)
    val form = transactionViewModel?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.transactions.TransactionFormState()

    val categories = categoryViewModel?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.categories.CategoryUiState()
    val wallets = walletViewModel?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.wallets.WalletUiState()
    var managingWallets by rememberSaveable { mutableStateOf(false) }
    var managingCategories by rememberSaveable { mutableStateOf(false) }
    val budgets = budgetViewModel?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.budgets.BudgetUiState()
    var managingBudget by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(openExpenseRequest, transactionViewModel) {
        if (openExpenseRequest && transactionViewModel != null) {
            if (!form.busy && form.pending == null && (!form.confirmed || form.refreshed) &&
                !categories.busy && !wallets.busy && wallets.pending == null && !budgets.busy) {
                managingBudget = false
                budgetViewModel?.cancel()
                managingWallets = false
                walletViewModel?.cancel()
                managingCategories = false
                transactionViewModel.start("expense")
                selectedName = MainDestination.Add.name
            }
            onConsumeOpenExpense()
        }
    }
    val refreshAll = { onRefreshDashboard(); categoryViewModel?.refresh(); budgetViewModel?.refresh(); Unit }
    val transactionFormOpen = selectedDestination == MainDestination.Add && form.type != null
    val transactionDialogOpen = selectedDestination == MainDestination.Transactions && form.deleting && !form.confirmed
    val backEnabled = when {
        managingBudget -> !budgets.busy
        transactionFormOpen -> !form.busy && (!form.confirmed || form.refreshed) &&
            (form.pending == null || form.original != null || form.refreshed)
        transactionDialogOpen -> !form.busy
        selectedDestination == MainDestination.Profile && managingWallets -> !wallets.busy && wallets.pending == null
        selectedDestination == MainDestination.Profile && managingCategories ->
            !categories.busy && !categories.loading && categories.pending == null && !categories.confirmed
        else -> !form.busy && !categories.busy && !wallets.busy
    }
    val navigateBack: () -> Unit = {
        when {
            managingBudget -> if (backEnabled) {
                if (!budgets.pending && (budgets.editing || budgets.deleting)) budgetViewModel?.cancel()
                else managingBudget = false
            }
            transactionFormOpen && form.warning -> transactionViewModel?.dismissWarning()
            transactionFormOpen -> {
                if (backEnabled) {
                    val editing = form.original != null
                    transactionViewModel?.reset()
                    selectedName = if (editing) MainDestination.Transactions.name else MainDestination.Add.name
                }
            }
            transactionDialogOpen -> if (backEnabled) transactionViewModel?.reset()
            selectedDestination == MainDestination.Profile && managingWallets -> {
                if (!wallets.busy && wallets.pending == null) {
                    if (wallets.adding || wallets.archiveTarget != null) walletViewModel?.cancel()
                    else managingWallets = false
                }
            }
            selectedDestination == MainDestination.Profile && managingCategories -> {
                if (!categories.busy && !categories.loading && categories.pending == null && !categories.confirmed) {
                    if (categories.editing || categories.archiveTarget != null) categoryViewModel?.cancel()
                    else managingCategories = false
                }
            }
            selectedDestination != MainDestination.Home && backEnabled -> selectedName = MainDestination.Home.name
        }
    }
    androidx.activity.compose.BackHandler(
        enabled = managingBudget || selectedDestination != MainDestination.Home,
        onBack = navigateBack
    )
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (managingBudget || transactionFormOpen ||
                (selectedDestination == MainDestination.Profile && (managingWallets || managingCategories))) {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                ) {
                    com.genggamdana.ui.components.DanaBackButton(navigateBack, enabled = backEnabled)
                }
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                FloatingPillNavigationBar(
                    selectedDestination = selectedDestination,
                    onDestinationSelected = {
                        if (!form.busy && !categories.busy && !wallets.busy && wallets.pending == null && !budgets.busy) {
                            managingBudget = false
                            budgetViewModel?.cancel()
                            managingWallets = false
                            walletViewModel?.cancel()
                            managingCategories = false
                            if (form.original != null && !form.confirmed) transactionViewModel?.reset()
                            selectedName = it.name
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        if (managingBudget) {
            com.genggamdana.ui.budgets.BudgetScreen(budgets, dashboardState, budgetViewModel,
                navigateBack, onRefreshDashboard, Modifier.padding(innerPadding))
        } else if (selectedDestination == MainDestination.Add) {
            com.genggamdana.ui.transactions.TransactionEntry(form, dashboardState, transactionViewModel,
                { selectedName = MainDestination.Transactions.name }, Modifier.padding(innerPadding), categories,
                onBack = navigateBack)
        } else if (selectedDestination == MainDestination.Transactions) {
            com.genggamdana.ui.transactions.TransactionHistory(dashboardState, refreshAll, Modifier.padding(innerPadding),
                form, transactionViewModel, categories = categories, onEdit = {
                    if (transactionViewModel?.manage(it) == true) selectedName = MainDestination.Add.name
                })
        } else if (selectedDestination == MainDestination.Home) {
            com.genggamdana.ui.dashboard.DashboardScreen(dashboardState, refreshAll, Modifier.padding(innerPadding), categories,
                budgets = budgets, onBudget = {
                    budgetViewModel?.select(java.time.YearMonth.now(com.genggamdana.data.transactions.TransactionMath.jakarta))
                    managingBudget = true
                })
        } else if (selectedDestination == MainDestination.Statistics) {
            com.genggamdana.ui.statistics.MonthlyStatisticsScreen(dashboardState, categories, refreshAll, Modifier.padding(innerPadding))
        } else if (selectedDestination == MainDestination.Profile && managingWallets) {
            com.genggamdana.ui.wallets.WalletScreen(wallets, dashboardState, walletViewModel,
                navigateBack, onRefreshDashboard, Modifier.padding(innerPadding))
        } else if (selectedDestination == MainDestination.Profile && managingCategories) {
            com.genggamdana.ui.categories.CategoryScreen(categories, categoryViewModel, navigateBack, Modifier.padding(innerPadding))
        } else {
            FoundationScreen(
                destination = selectedDestination,
                modifier = Modifier.padding(innerPadding),
                onSignOut = onSignOut,
                onManageCategories = { managingCategories = true; categoryViewModel?.refresh() },
                onManageWallets = { managingWallets = true; onRefreshDashboard() },
                uid = uid,
                isAdmin = role == com.genggamdana.data.auth.AccountRole.Admin,
                onAdminMode = { adminMode = true }, updateState = updateState, onCheckUpdate = onCheckUpdate
            )
        }
    }
}
