package com.genggamdana.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
    categoryViewModel: com.genggamdana.ui.categories.CategoryViewModel? = null
) {
    // AuthRoot only opens this shell after server-side account authorization.
    if (!isAuthenticated) {
        LoginScreen(
            onGoogleSignIn = onGoogleSignIn,
            modifier = modifier.fillMaxSize()
        )
        return
    }

    var selectedName by rememberSaveable { mutableStateOf(MainDestination.Home.name) }
    val selectedDestination = MainDestination.valueOf(selectedName)
    val form = transactionViewModel?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.transactions.TransactionFormState()

    val categories = categoryViewModel?.state?.collectAsStateWithLifecycle()?.value
        ?: com.genggamdana.ui.categories.CategoryUiState()
    var managingCategories by rememberSaveable { mutableStateOf(false) }
    val refreshAll = { onRefreshDashboard(); categoryViewModel?.refresh(); Unit }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                FloatingPillNavigationBar(
                    selectedDestination = selectedDestination,
                    onDestinationSelected = {
                        if (!form.busy && !categories.busy) {
                            managingCategories = false
                            if (form.original != null && !form.confirmed) transactionViewModel?.reset()
                            selectedName = it.name
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        if (selectedDestination == MainDestination.Add) {
            com.genggamdana.ui.transactions.TransactionEntry(form, dashboardState, transactionViewModel,
                { selectedName = MainDestination.Transactions.name }, Modifier.padding(innerPadding), categories)
        } else if (selectedDestination == MainDestination.Transactions) {
            com.genggamdana.ui.transactions.TransactionHistory(dashboardState, refreshAll, Modifier.padding(innerPadding),
                form, transactionViewModel, categories = categories, onEdit = {
                    if (transactionViewModel?.manage(it) == true) selectedName = MainDestination.Add.name
                })
        } else if (selectedDestination == MainDestination.Home) {
            com.genggamdana.ui.dashboard.DashboardScreen(dashboardState, refreshAll, Modifier.padding(innerPadding), categories)
        } else if (selectedDestination == MainDestination.Statistics) {
            com.genggamdana.ui.statistics.MonthlyStatisticsScreen(dashboardState, categories, refreshAll, Modifier.padding(innerPadding))
        } else if (selectedDestination == MainDestination.Profile && managingCategories) {
            com.genggamdana.ui.categories.CategoryScreen(categories, categoryViewModel, { managingCategories = false }, Modifier.padding(innerPadding))
        } else {
            FoundationScreen(
                destination = selectedDestination,
                modifier = Modifier.padding(innerPadding),
                onSignOut = onSignOut,
                onManageCategories = { managingCategories = true; categoryViewModel?.refresh() }
            )
        }
    }
}
