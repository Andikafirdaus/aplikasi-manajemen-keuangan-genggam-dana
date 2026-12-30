package com.genggamdana.ui.onboarding

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genggamdana.data.onboarding.OnboardingRepository
import com.genggamdana.ui.GenggamDanaApp

/** A session-scoped store is disposed on logout or UID change, including its pending work. */
@Composable
fun OnboardingGate(uid: String, repository: OnboardingRepository, onLogout: () -> Unit,
    dashboardRepository: com.genggamdana.data.dashboard.DashboardRepository? = null,
    openExpenseRequest: Boolean = false,
    onConsumeOpenExpense: () -> Unit = {},
    role: com.genggamdana.data.auth.AccountRole = com.genggamdana.data.auth.AccountRole.User,
    updateState: com.genggamdana.updates.UpdateUiState = com.genggamdana.updates.UpdateUiState(),
    onCheckUpdate: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val logout = {
        com.genggamdana.data.reminders.ReminderScheduler.cancel(context, uid)
        onLogout()
    }
    val store = remember { ViewModelStore() }
    DisposableEffect(store) { onDispose { store.clear() } }
    val vm = remember(store, repository) {
        ViewModelProvider(store, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(OnboardingViewModel::class.java))
                @Suppress("UNCHECKED_CAST")
                return OnboardingViewModel(repository) as T
            }
        })[OnboardingViewModel::class.java]
    }
    LaunchedEffect(uid) { vm.bind(uid) }
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.uid == uid && state.phase == OnboardingPhase.Complete) {
        if (dashboardRepository == null) {
            GenggamDanaApp(isAuthenticated = true, onSignOut = logout, uid = uid, role = role,
                openExpenseRequest = openExpenseRequest, onConsumeOpenExpense = onConsumeOpenExpense, updateState = updateState, onCheckUpdate = onCheckUpdate)
        } else {
            val dashboardVm = remember(store, dashboardRepository) {
                ViewModelProvider(store, object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        require(modelClass.isAssignableFrom(com.genggamdana.ui.dashboard.DashboardViewModel::class.java))
                        @Suppress("UNCHECKED_CAST")
                        return com.genggamdana.ui.dashboard.DashboardViewModel(dashboardRepository) as T
                    }
                })[com.genggamdana.ui.dashboard.DashboardViewModel::class.java]
            }
            LaunchedEffect(uid) { dashboardVm.bind(uid) }
            val dashboard by dashboardVm.state.collectAsStateWithLifecycle()
            val drafts = remember(context.applicationContext) {
                com.genggamdana.data.transactions.LocalTransactionDraftStore(context.applicationContext)
            }
            val transactionVm = remember(store, dashboardRepository, uid) {
                ViewModelProvider(store, object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        require(modelClass.isAssignableFrom(com.genggamdana.ui.transactions.TransactionViewModel::class.java))
                        @Suppress("UNCHECKED_CAST")
                        return com.genggamdana.ui.transactions.TransactionViewModel(uid, dashboardRepository,
                            drafts) as T
                    }
                })[com.genggamdana.ui.transactions.TransactionViewModel::class.java]
            }
            val categoryVm = remember(store, dashboardRepository, uid) {
                ViewModelProvider(store, object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        require(modelClass.isAssignableFrom(com.genggamdana.ui.categories.CategoryViewModel::class.java))
                        @Suppress("UNCHECKED_CAST")
                        return com.genggamdana.ui.categories.CategoryViewModel(uid, dashboardRepository) as T
                    }
                })[com.genggamdana.ui.categories.CategoryViewModel::class.java]
            }
            val walletVm = remember(store, dashboardRepository, uid) {
                ViewModelProvider(store, object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        require(modelClass.isAssignableFrom(com.genggamdana.ui.wallets.WalletViewModel::class.java))
                        @Suppress("UNCHECKED_CAST")
                        return com.genggamdana.ui.wallets.WalletViewModel(uid, dashboardRepository) as T
                    }
                })[com.genggamdana.ui.wallets.WalletViewModel::class.java]
            }
            val budgetVm = remember(store, dashboardRepository, uid) {
                ViewModelProvider(store, object : ViewModelProvider.Factory {
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        require(modelClass.isAssignableFrom(com.genggamdana.ui.budgets.BudgetViewModel::class.java))
                        @Suppress("UNCHECKED_CAST")
                        return com.genggamdana.ui.budgets.BudgetViewModel(uid, dashboardRepository) as T
                    }
                })[com.genggamdana.ui.budgets.BudgetViewModel::class.java]
            }
            val resetRepository = com.genggamdana.ui.screens.LocalFinancialResetRepository.current
            val resetVm = resetRepository?.let { remote ->
                remember(store, remote, uid) {
                    ViewModelProvider(store, object : ViewModelProvider.Factory {
                        override fun <T : ViewModel> create(modelClass: Class<T>): T {
                            val reset = com.genggamdana.ui.screens.FinancialResetViewModel(uid, remote,
                                localWritePending = {
                                    transactionVm.state.value.let { it.busy || (it.pending != null && !it.refreshed) } ||
                                        walletVm.state.value.let { it.busy || it.pending != null } ||
                                        budgetVm.state.value.locked ||
                                        categoryVm.state.value.let { it.busy || it.pending != null } ||
                                        drafts.hasPendingSubmission(uid)
                                }, journal = com.genggamdana.data.dashboard.LocalFinancialResetJournal(context.applicationContext),
                                finishLocally = { owner ->
                                    check(owner == uid && remote.currentUid() == owner)
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        check(remote.currentUid() == owner)
                                        drafts.clear(owner)
                                    }
                                    dashboardRepository.refresh(owner)
                                    dashboardRepository.refreshBudgets(owner)
                                    check(remote.currentUid() == owner)
                                    transactionVm.reset()
                                    budgetVm.refresh()
                                })
                            return requireNotNull(modelClass.cast(reset))
                        }
                    })[com.genggamdana.ui.screens.FinancialResetViewModel::class.java]
                }
            }
            CompositionLocalProvider(com.genggamdana.ui.screens.LocalFinancialResetViewModel provides resetVm) {
                GenggamDanaApp(isAuthenticated = true, onSignOut = logout, role = role,
                    budgetViewModel = budgetVm,
                    walletViewModel = walletVm,
                    categoryViewModel = categoryVm,
                    transactionViewModel = transactionVm,
                    dashboardState = if (dashboard.uid == uid) dashboard else com.genggamdana.ui.dashboard.DashboardUiState(),
                    onRefreshDashboard = dashboardVm::retry,
                    uid = uid,
                    openExpenseRequest = openExpenseRequest,
                    onConsumeOpenExpense = onConsumeOpenExpense, updateState = updateState, onCheckUpdate = onCheckUpdate)
            }
        }
    } else {
        OnboardingScreen(state, vm::name, vm::toggle, vm::balance, vm::next, vm::back,
            vm::save, vm::retry, logout)
    }
}
