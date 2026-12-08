package com.fintrack.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fintrack.app.data.remote.ApiFailure
import com.fintrack.app.domain.model.Transaction
import com.fintrack.app.domain.model.TransactionFilter
import com.fintrack.app.domain.model.newestFirst
import com.fintrack.app.domain.repository.FinanceRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

data class HomeUiState(
    val balanceMinorUnits: Long = 0,
    val incomeMinorUnits: Long = 0,
    val expensesMinorUnits: Long = 0,
    val remainingBudgetMinorUnits: Long = 0,
    val transactions: List<Transaction> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null
)

class HomeViewModel(
    private val financeRepository: FinanceRepository,
    private val currentMonth: () -> YearMonth = { YearMonth.now() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState(isLoading = false))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        if (_uiState.value.isLoading) return
        val month = currentMonth()
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            try {
                val (statistics, budgets, recent) = coroutineScope {
                    val statistics = async {
                        financeRepository.getStatistics(month.atDay(1), month.atEndOfMonth())
                    }
                    val budgets = async { financeRepository.getBudgets(month) }
                    val recent = async {
                        financeRepository.getTransactions(TransactionFilter(), page = 1, pageSize = 5)
                    }
                    Triple(statistics.await(), budgets.await(), recent.await())
                }
                _uiState.update {
                    it.copy(
                        balanceMinorUnits = statistics.balanceMinorUnits,
                        incomeMinorUnits = statistics.incomeMinorUnits,
                        expensesMinorUnits = statistics.expensesMinorUnits,
                        remainingBudgetMinorUnits = budgets.sumOf { budget -> budget.remainingMinorUnits },
                        transactions = recent.items.newestFirst(),
                        isLoading = false,
                        error = null
                    )
                }
            } catch (failure: ApiFailure) {
                _uiState.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }
}
