package com.fintrack.app.ui.management

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fintrack.app.data.remote.ApiFailure
import com.fintrack.app.domain.model.Budget
import com.fintrack.app.domain.model.Category
import com.fintrack.app.domain.model.CategoryType
import com.fintrack.app.domain.model.FinanceStatistics
import com.fintrack.app.domain.model.RecurringTransaction
import com.fintrack.app.domain.model.TransactionType
import com.fintrack.app.domain.repository.FinanceRepository
import com.fintrack.app.ui.form.AmountParseResult
import com.fintrack.app.ui.form.parseAmountToMinorUnits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class CategoryManagementState(
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: String? = null
)

class CategoryManagementViewModel(private val repository: FinanceRepository) : ViewModel() {
    private val _state = MutableStateFlow(CategoryManagementState())
    val state: StateFlow<CategoryManagementState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCategories().collect { list -> _state.update { it.copy(categories = list) } }
        }
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                repository.refreshCategories()
                _state.update { it.copy(categories = repository.getCategories(), isLoading = false) }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }

    fun save(category: Category) {
        if (_state.value.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                repository.saveCategory(category)
                _state.update { it.copy(categories = repository.getCategories(), isSaving = false) }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isSaving = false, error = failure.message) }
            }
        }
    }

    fun delete(id: String) {
        if (_state.value.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                repository.deleteCategory(id)
                _state.update { it.copy(categories = repository.getCategories(), isSaving = false) }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isSaving = false, error = failure.message) }
            }
        }
    }
}

data class BudgetManagementState(
    val month: YearMonth = YearMonth.now(),
    val budgets: List<Budget> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: String? = null
)

class BudgetManagementViewModel(
    private val repository: FinanceRepository,
    private val currentMonth: () -> YearMonth = YearMonth::now
) : ViewModel() {
    private val _state = MutableStateFlow(BudgetManagementState(month = currentMonth()))
    val state: StateFlow<BudgetManagementState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCategories().collect { list -> _state.update { it.copy(categories = list) } }
        }
        load()
    }

    fun changeMonth(month: YearMonth) {
        _state.update { it.copy(month = month) }
        load()
    }

    fun load() {
        val month = _state.value.month
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                repository.refreshCategories()
                _state.update {
                    it.copy(
                        categories = repository.getCategories(),
                        budgets = repository.getBudgets(month),
                        isLoading = false
                    )
                }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }

    fun save(categoryId: String, amountText: String) {
        if (_state.value.isSaving) return
        val amount = parseAmountToMinorUnits(amountText)
        if (amount !is AmountParseResult.Success) {
            _state.update { it.copy(error = (amount as AmountParseResult.Error).message) }
            return
        }
        val month = _state.value.month
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                repository.saveMonthlyBudget(categoryId, month, amount.minorUnits)
                _state.update {
                    it.copy(budgets = repository.getBudgets(month), isSaving = false)
                }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isSaving = false, error = failure.message) }
            }
        }
    }

    fun delete(id: String) {
        if (_state.value.isSaving) return
        val month = _state.value.month
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                repository.deleteBudget(id)
                _state.update {
                    it.copy(budgets = repository.getBudgets(month), isSaving = false)
                }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isSaving = false, error = failure.message) }
            }
        }
    }
}

data class StatisticsState(
    val month: YearMonth = YearMonth.now(),
    val statistics: FinanceStatistics? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

class StatisticsViewModel(
    private val repository: FinanceRepository,
    private val currentMonth: () -> YearMonth = YearMonth::now
) : ViewModel() {
    private val _state = MutableStateFlow(StatisticsState(month = currentMonth()))
    val state: StateFlow<StatisticsState> = _state.asStateFlow()

    init { load() }

    fun changeMonth(month: YearMonth) {
        _state.update { it.copy(month = month) }
        load()
    }

    fun load() {
        val month = _state.value.month
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                val result = repository.getStatistics(month.atDay(1), month.atEndOfMonth())
                _state.update { it.copy(statistics = result, isLoading = false) }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }
}

data class RecurringState(
    val schedules: List<RecurringTransaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val error: String? = null
)

class RecurringTransactionsViewModel(private val repository: FinanceRepository) : ViewModel() {
    private val _state = MutableStateFlow(RecurringState())
    val state: StateFlow<RecurringState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeCategories().collect { list -> _state.update { it.copy(categories = list) } }
        }
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            try {
                repository.refreshCategories()
                _state.update {
                    it.copy(
                        schedules = repository.getRecurringTransactions(),
                        categories = repository.getCategories(),
                        isLoading = false
                    )
                }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isLoading = false, error = failure.message) }
            }
        }
    }

    fun save(schedule: RecurringTransaction) {
        if (_state.value.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                val saved = repository.saveRecurringTransaction(schedule)
                _state.update {
                    val remaining = it.schedules.filterNot { old -> old.id == saved.id }
                    it.copy(schedules = (remaining + saved).sortedBy { item -> item.nextOccurrenceDate }, isSaving = false)
                }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isSaving = false, error = failure.message) }
            }
        }
    }

    fun delete(id: String) {
        if (_state.value.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                repository.deleteRecurringTransaction(id)
                _state.update {
                    it.copy(schedules = it.schedules.filterNot { schedule -> schedule.id == id }, isSaving = false)
                }
            } catch (failure: ApiFailure) {
                _state.update { it.copy(isSaving = false, error = failure.message) }
            }
        }
    }
}
