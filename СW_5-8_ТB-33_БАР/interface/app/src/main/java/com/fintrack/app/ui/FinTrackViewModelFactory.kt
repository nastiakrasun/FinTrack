package com.fintrack.app.ui

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fintrack.app.AppContainer
import com.fintrack.app.ui.auth.AuthViewModel
import com.fintrack.app.ui.home.HomeViewModel
import com.fintrack.app.ui.management.BudgetManagementViewModel
import com.fintrack.app.ui.management.CategoryManagementViewModel
import com.fintrack.app.ui.management.RecurringTransactionsViewModel
import com.fintrack.app.ui.management.StatisticsViewModel
import com.fintrack.app.ui.transactions.TransactionViewModel

// Plain factory instead of a DI framework: each ViewModel receives its repositories explicitly.
fun finTrackViewModelFactory(container: AppContainer) = viewModelFactory {
    initializer {
        AuthViewModel(
            authRepository = container.authRepository,
            financeRepository = container.financeRepository
        )
    }
    initializer { HomeViewModel(container.financeRepository) }
    initializer { TransactionViewModel(container.financeRepository) }
    initializer { CategoryManagementViewModel(container.financeRepository) }
    initializer { BudgetManagementViewModel(container.financeRepository) }
    initializer { StatisticsViewModel(container.financeRepository) }
    initializer { RecurringTransactionsViewModel(container.financeRepository) }
}
