package com.fintrack.app.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fintrack.app.ui.auth.AuthViewModel
import com.fintrack.app.ui.auth.LoginScreen
import com.fintrack.app.ui.auth.RegistrationScreen
import com.fintrack.app.ui.home.DashboardScreen
import com.fintrack.app.ui.home.HomeViewModel
import com.fintrack.app.ui.management.BudgetManagementViewModel
import com.fintrack.app.ui.management.CategoryManagementViewModel
import com.fintrack.app.ui.management.RecurringTransactionsViewModel
import com.fintrack.app.ui.management.StatisticsViewModel
import com.fintrack.app.ui.management.BudgetManagementScreen
import com.fintrack.app.ui.management.CategoryManagementScreen
import com.fintrack.app.ui.management.RecurringTransactionsScreen
import com.fintrack.app.ui.management.StatisticsScreen
import com.fintrack.app.ui.transactions.AddTransactionScreen
import com.fintrack.app.ui.transactions.TransactionViewModel
import com.fintrack.app.ui.transactions.TransactionsScreen

@Composable
fun FinTrackNavHost(viewModelFactory: ViewModelProvider.Factory) {
    val navController = rememberNavController()
    // Activity-scoped: login and registration share one form state that survives rotation.
    val authViewModel: AuthViewModel = viewModel(factory = viewModelFactory)
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val showNavigationBar = currentRoute?.let { it in AppRoutes.main } == true

    // Navigation stays in the UI: the ViewModel only exposes whether the user is signed in.
    LaunchedEffect(authState.signedInEmail, currentRoute) {
        val isSignedIn = authState.signedInEmail != null
        when {
            isSignedIn && currentRoute in AppRoutes.unauthenticated ->
                navController.navigate(AppRoutes.HOME) {
                    popUpTo(AppRoutes.LOGIN) { inclusive = true }
                    launchSingleTop = true
                }

            !isSignedIn && currentRoute in AppRoutes.authenticated ->
                navController.navigate(AppRoutes.LOGIN) {
                    popUpTo(navController.graph.id) { inclusive = true }
                    launchSingleTop = true
                }
        }
    }

    Scaffold(
        bottomBar = {
            if (showNavigationBar) {
                NavigationBar {
                    mainNavigationItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any {
                            it.route == item.route
                        } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(AppRoutes.HOME) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = stringResource(item.labelRes)) },
                            label = { Text(stringResource(item.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { contentPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoutes.LOGIN,
            modifier = Modifier
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding)
        ) {
            composable(AppRoutes.LOGIN) {
                LoginScreen(
                    email = authState.email,
                    password = authState.password,
                    emailError = authState.emailError,
                    passwordError = authState.passwordError,
                    formError = authState.formError,
                    isLoading = authState.isLoading,
                    isInitializing = authState.isInitializing,
                    isRestoreFailed = authState.isRestoreFailed,
                    onEmailChange = authViewModel::onEmailChange,
                    onPasswordChange = authViewModel::onPasswordChange,
                    onLogin = authViewModel::login,
                    onRetryRestore = authViewModel::retrySessionRestore,
                    onRegisterClick = {
                        authViewModel.onAuthScreenSwitched()
                        navController.navigate(AppRoutes.REGISTER)
                    }
                )
            }

            composable(AppRoutes.REGISTER) {
                RegistrationScreen(
                    email = authState.email,
                    password = authState.password,
                    confirmPassword = authState.confirmPassword,
                    emailError = authState.emailError,
                    passwordError = authState.passwordError,
                    confirmPasswordError = authState.confirmPasswordError,
                    formError = authState.formError,
                    isLoading = authState.isLoading,
                    onEmailChange = authViewModel::onEmailChange,
                    onPasswordChange = authViewModel::onPasswordChange,
                    onConfirmPasswordChange = authViewModel::onConfirmPasswordChange,
                    onRegister = authViewModel::register,
                    onLoginClick = {
                        authViewModel.onAuthScreenSwitched()
                        navController.popBackStack(
                            route = AppRoutes.REGISTER,
                            inclusive = true
                        )
                    }
                )
            }

            composable(AppRoutes.HOME) {
                val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory)
                val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
                LaunchedEffect(currentRoute) {
                    if (currentRoute == AppRoutes.HOME) homeViewModel.refresh()
                }
                DashboardScreen(
                    email = authState.signedInEmail.orEmpty(),
                    state = homeState,
                    onLogout = authViewModel::logout,
                    onRetry = homeViewModel::refresh,
                    onCategories = { navController.navigate(AppRoutes.CATEGORIES) },
                    onRecurring = { navController.navigate(AppRoutes.RECURRING) }
                )
            }

            composable(AppRoutes.TRANSACTIONS) {
                val transactionViewModel: TransactionViewModel = viewModel(factory = viewModelFactory)
                val state by transactionViewModel.uiState.collectAsStateWithLifecycle()
                TransactionsScreen(
                    state = state,
                    onAddTransaction = {
                        transactionViewModel.beginAdd()
                        navController.navigate(AppRoutes.ADD_TRANSACTION)
                    },
                    onEditTransaction = { id ->
                        transactionViewModel.beginEdit(id)
                        navController.navigate(AppRoutes.ADD_TRANSACTION)
                    },
                    onDeleteTransaction = transactionViewModel::deleteTransaction,
                    onFilterChange = transactionViewModel::updateFilter,
                    onLoadMore = { transactionViewModel.loadTransactions(reset = false) },
                    onRetry = { transactionViewModel.loadTransactions() }
                )
            }

            composable(AppRoutes.ADD_TRANSACTION) {
                val transactionOwner = navController.getBackStackEntry(AppRoutes.TRANSACTIONS)
                val transactionViewModel: TransactionViewModel = viewModel(
                    viewModelStoreOwner = transactionOwner,
                    factory = viewModelFactory
                )
                val state by transactionViewModel.uiState.collectAsStateWithLifecycle()
                val isSaved = state.form.isSaved
                LaunchedEffect(isSaved) {
                    if (isSaved) navController.popBackStack()
                }
                AddTransactionScreen(
                    form = state.form,
                    availableCategories = state.availableCategories,
                    onDescriptionChange = transactionViewModel::onDescriptionChange,
                    onAmountChange = transactionViewModel::onAmountChange,
                    onTypeChange = transactionViewModel::onTypeChange,
                    onCategoryChange = transactionViewModel::onCategoryChange,
                    onDateChange = transactionViewModel::onDateChange,
                    onSave = transactionViewModel::saveTransaction,
                    onBack = {
                        transactionViewModel.resetForm()
                        navController.popBackStack()
                    }
                )
            }

            composable(AppRoutes.BUDGET) {
                val budgetViewModel: BudgetManagementViewModel = viewModel(factory = viewModelFactory)
                val state by budgetViewModel.state.collectAsStateWithLifecycle()
                BudgetManagementScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onMonthChange = budgetViewModel::changeMonth,
                    onSave = budgetViewModel::save,
                    onDelete = budgetViewModel::delete,
                    onRetry = budgetViewModel::load
                )
            }

            composable(AppRoutes.STATISTICS) {
                val statisticsViewModel: StatisticsViewModel = viewModel(factory = viewModelFactory)
                val state by statisticsViewModel.state.collectAsStateWithLifecycle()
                StatisticsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onMonthChange = statisticsViewModel::changeMonth,
                    onRetry = statisticsViewModel::load
                )
            }

            composable(AppRoutes.CATEGORIES) {
                val categoryViewModel: CategoryManagementViewModel = viewModel(factory = viewModelFactory)
                val state by categoryViewModel.state.collectAsStateWithLifecycle()
                CategoryManagementScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSave = categoryViewModel::save,
                    onDelete = categoryViewModel::delete,
                    onRetry = categoryViewModel::reload
                )
            }

            composable(AppRoutes.RECURRING) {
                val recurringViewModel: RecurringTransactionsViewModel = viewModel(factory = viewModelFactory)
                val state by recurringViewModel.state.collectAsStateWithLifecycle()
                RecurringTransactionsScreen(
                    state = state,
                    onBack = { navController.popBackStack() },
                    onSave = recurringViewModel::save,
                    onDelete = recurringViewModel::delete,
                    onRetry = recurringViewModel::reload
                )
            }
        }
    }
}

private data class MainNavigationItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

private val mainNavigationItems = listOf(
    MainNavigationItem(AppRoutes.HOME, com.fintrack.app.R.string.nav_home, androidx.compose.material.icons.Icons.Filled.Home),
    MainNavigationItem(AppRoutes.TRANSACTIONS, com.fintrack.app.R.string.nav_transactions, Icons.AutoMirrored.Filled.ReceiptLong),
    MainNavigationItem(AppRoutes.BUDGET, com.fintrack.app.R.string.nav_budgets, androidx.compose.material.icons.Icons.Filled.AccountBalanceWallet),
    MainNavigationItem(AppRoutes.STATISTICS, com.fintrack.app.R.string.nav_statistics, androidx.compose.material.icons.Icons.Filled.BarChart)
)
