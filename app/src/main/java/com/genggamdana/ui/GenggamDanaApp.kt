package com.genggamdana.ui

import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genggamdana.ui.components.FloatingPillNavigationBar
import com.genggamdana.ui.navigation.MainDestination
import com.genggamdana.ui.screens.FoundationScreen
import com.genggamdana.ui.screens.ProfilePage
import androidx.compose.runtime.LaunchedEffect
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

    val resetVm = com.genggamdana.ui.screens.LocalFinancialResetViewModel.current
    val resetState = resetVm?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.screens.FinancialResetState.Idle
    val resetLocked = resetState.locked
    var adminMode by androidx.compose.runtime.remember(uid, role) { mutableStateOf(false) }
    val pushRequest = com.genggamdana.notification.LocalPartnerPushOpen.current
    val pushRegistration = com.genggamdana.notification.LocalPartnerPush.current
    androidx.compose.runtime.LaunchedEffect(pushRequest, uid, role, pushRegistration, resetLocked) {
        if (pushRequest != null && !resetLocked) {
            if (role == com.genggamdana.data.auth.AccountRole.Admin && uid == pushRequest.target.uid &&
                pushRegistration?.canOpen(pushRequest.target) == true) adminMode = true
            pushRequest.consume()
        }
    }
    // Keep the personal tab in composition while the admin screen is open.
    var selectedName by rememberSaveable { mutableStateOf(MainDestination.Home.name) }
    var profilePage by rememberSaveable(uid) { mutableStateOf(ProfilePage.Profile) }
    LaunchedEffect(resetState) {
        if (resetState == com.genggamdana.ui.screens.FinancialResetState.Verifying ||
            resetState is com.genggamdana.ui.screens.FinancialResetState.Unknown) {
            selectedName = MainDestination.Profile.name
            profilePage = ProfilePage.ManageData
        }
    }
    var recapMonth by rememberSaveable(uid) { mutableStateOf<String?>(null) }
    val recap = LocalRecapOpen.current
    LaunchedEffect(recap, uid, resetLocked) {
        if (recap != null && recap.uid == uid && !resetLocked) {
            adminMode = false; selectedName = MainDestination.Statistics.name; recapMonth = recap.month.toString(); recap.consume()
        }
    }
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
    var selectedTransactionId by rememberSaveable(uid) { mutableStateOf<String?>(null) }
    val historyListState = androidx.compose.runtime.key(uid) { androidx.compose.foundation.lazy.rememberLazyListState() }
    val historySnapshot = dashboardState.snapshot?.takeIf { uid.isNotBlank() && it.uid == uid && !dashboardState.accessDenied }
    val historyDashboard = dashboardState.copy(snapshot = historySnapshot)
    androidx.compose.runtime.LaunchedEffect(openExpenseRequest, transactionViewModel, resetLocked) {
        if (openExpenseRequest && transactionViewModel != null && !resetLocked) {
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
    val detailOpen = selectedDestination == MainDestination.Transactions && selectedTransactionId != null
    val transactionDialogOpen = detailOpen && form.deleting && !form.confirmed
    val editingFromDetail = transactionFormOpen && form.original?.transactionId == selectedTransactionId && form.original != null
    val currentEdited = if (editingFromDetail) historySnapshot?.transactions?.firstOrNull { it.transactionId == selectedTransactionId } else null
    val canReturnToEditedDetail = editingFromDetail && form.confirmed && form.refreshed &&
        (historySnapshot != null || historyDashboard.accessDenied) &&
        (currentEdited != form.original || form.pending == form.original)
    val returnToEditedDetail: () -> Unit = {
        transactionViewModel?.reset()
        selectedName = MainDestination.Transactions.name
    }
    LaunchedEffect(canReturnToEditedDetail) { if (canReturnToEditedDetail) returnToEditedDetail() }
    val backEnabled = when {
        resetLocked -> false
        managingBudget -> !budgets.busy
        editingFromDetail && form.confirmed -> canReturnToEditedDetail
        transactionFormOpen -> !form.busy && (!form.confirmed || form.refreshed) &&
            (form.pending == null || form.original != null || form.refreshed)
        transactionDialogOpen -> !form.busy
        detailOpen -> !form.busy && !(form.deleting && form.confirmed && !form.refreshed)
        selectedDestination == MainDestination.Profile && managingWallets -> !wallets.busy && wallets.pending == null
        selectedDestination == MainDestination.Profile && managingCategories ->
            !categories.busy && !categories.loading && categories.pending == null && !categories.confirmed
        else -> !form.busy && !categories.busy && !wallets.busy
    }
    val navigateBack: () -> Unit = back@{
        if (resetVm?.state?.value?.locked == true) return@back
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
            detailOpen -> if (backEnabled) { selectedTransactionId = null }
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
            selectedDestination == MainDestination.Profile && profilePage != ProfilePage.Profile -> {
                profilePage = when (profilePage) { ProfilePage.Notifications, ProfilePage.Updates, ProfilePage.About, ProfilePage.ManageData -> ProfilePage.Settings; else -> ProfilePage.Profile }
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
                (selectedDestination == MainDestination.Profile && (managingWallets || managingCategories || profilePage != ProfilePage.Profile))) {
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().statusBarsPadding()
                ) {
                    com.genggamdana.ui.components.DanaBackButton(navigateBack, enabled = backEnabled)
                    if (selectedDestination == MainDestination.Profile && profilePage == ProfilePage.ManageData) {
                        androidx.compose.material3.Text("Kelola data", Modifier.align(androidx.compose.ui.Alignment.CenterVertically)
                            .testTag("screen_title"),
                            style = com.genggamdana.ui.dashboard.homeStyle(20, 26, com.genggamdana.ui.dashboard.HomeWeight.Emphasis))
                    }
                }
            }
        },
        bottomBar = {
            if (!detailOpen && !resetLocked) Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                FloatingPillNavigationBar(
                    selectedDestination = selectedDestination,
                    onDestinationSelected = {
                        if (resetVm?.state?.value?.locked != true && !form.busy && !categories.busy && !wallets.busy && wallets.pending == null && !budgets.busy &&
                            !(editingFromDetail && form.confirmed && !canReturnToEditedDetail)) {
                            managingBudget = false
                            budgetViewModel?.cancel()
                            managingWallets = false
                            walletViewModel?.cancel()
                            managingCategories = false
                            if (form.original != null && !form.confirmed) transactionViewModel?.reset()
                            selectedTransactionId = null
                            profilePage = ProfilePage.Profile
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
                { selectedName = MainDestination.Transactions.name }, Modifier.padding(innerPadding).consumeWindowInsets(innerPadding), categories,
                onBack = navigateBack)
        } else if (selectedDestination == MainDestination.Transactions && selectedTransactionId != null) {
            com.genggamdana.ui.transactions.TransactionDetail(selectedTransactionId.orEmpty(), historyDashboard, categories,
                form, transactionViewModel, onBack = navigateBack, onDeleted = { selectedTransactionId = null },
                onEdit = { if (transactionViewModel?.manage(it) == true) selectedName = MainDestination.Add.name },
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding))
        } else if (selectedDestination == MainDestination.Transactions) {
            com.genggamdana.ui.transactions.TransactionHistory(historyDashboard, historyListState, refreshAll,
                onOpen = { selectedTransactionId = it },
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding), categories = categories)
        } else if (selectedDestination == MainDestination.Home) {
            com.genggamdana.ui.dashboard.DashboardScreen(dashboardState, refreshAll, Modifier.padding(innerPadding).consumeWindowInsets(innerPadding), categories,
                budgets = budgets, onBudget = {
                    budgetViewModel?.select(java.time.YearMonth.now(com.genggamdana.data.transactions.TransactionMath.jakarta))
                    managingBudget = true
                }, onHistory = { selectedName = MainDestination.Transactions.name })
        } else if (selectedDestination == MainDestination.Statistics) {
            com.genggamdana.ui.statistics.MonthlyStatisticsScreen(dashboardState, categories, refreshAll, Modifier.padding(innerPadding), budgets,
                recapMonth?.let(java.time.YearMonth::parse), { recapMonth = null })
        } else if (selectedDestination == MainDestination.Profile && profilePage == ProfilePage.ManageData) {
            com.genggamdana.ui.screens.ManageDataScreen(resetState, resetVm, Modifier.padding(innerPadding))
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
                onAdminMode = { adminMode = true }, updateState = updateState, onCheckUpdate = onCheckUpdate,
                page = profilePage, onPage = { profilePage = it }
            )
        }
    }
}

internal data class RecapOpen(val uid: String, val month: java.time.YearMonth, val consume: () -> Unit)
internal val LocalRecapOpen = androidx.compose.runtime.compositionLocalOf<RecapOpen?> { null }
