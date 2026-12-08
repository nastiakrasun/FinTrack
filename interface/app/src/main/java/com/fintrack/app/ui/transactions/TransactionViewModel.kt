package com.fintrack.app.ui.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fintrack.app.domain.model.Category
import com.fintrack.app.domain.model.CategoryType
import com.fintrack.app.domain.model.Transaction
import com.fintrack.app.domain.model.TransactionType
import com.fintrack.app.domain.model.TransactionFilter
import com.fintrack.app.domain.model.newestFirst
import com.fintrack.app.domain.repository.FinanceRepository
import com.fintrack.app.ui.form.TransactionFormErrors
import com.fintrack.app.ui.form.TransactionFormInput
import com.fintrack.app.ui.form.TransactionFormResult
import com.fintrack.app.ui.form.toTransaction
import com.fintrack.app.ui.form.validateTransactionForm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import java.math.BigDecimal
import com.fintrack.app.data.remote.ApiFailure

data class TransactionFormState(
    val id: String? = null,
    val description: String = "",
    val amount: String = "",
    val type: TransactionType = TransactionType.EXPENSE,
    val categoryId: String? = null,
    val date: LocalDate? = null,
    val errors: TransactionFormErrors = TransactionFormErrors(),
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val formError: String? = null
)

data class TransactionUiState(
    val transactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val form: TransactionFormState = TransactionFormState(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val filter: TransactionFilter = TransactionFilter(),
    val page: Int = 0,
    val totalCount: Int = 0,
    val isLoadingMore: Boolean = false
) {
    // Only categories matching the selected transaction type can be chosen.
    val availableCategories: List<Category>
        get() = categories.filter { it.type == form.type.toCategoryType() }
}

class TransactionViewModel(
    private val financeRepository: FinanceRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
    private val newId: () -> String = { UUID.randomUUID().toString() }
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TransactionUiState(form = TransactionFormState(date = today()))
    )
    val uiState: StateFlow<TransactionUiState> = _uiState.asStateFlow()

    init {
        financeRepository.observeTransactions()
            .onEach { transactions ->
                _uiState.update { it.copy(transactions = transactions.newestFirst()) }
            }
            .launchIn(viewModelScope)
        financeRepository.observeCategories()
            .onEach { categories -> _uiState.update { it.copy(categories = categories) } }
            .launchIn(viewModelScope)
        viewModelScope.launch {
            try {
                financeRepository.refreshCategories()
            } catch (failure: ApiFailure) {
                _uiState.update { it.copy(error = failure.message) }
            }
        }
        loadTransactions()
    }

    fun loadTransactions(reset: Boolean = true) {
        val state = _uiState.value
        if (state.isLoadingMore || (state.isLoading && !reset)) return
        val nextPage = if (reset) 1 else state.page + 1
        _uiState.update {
            it.copy(
                isLoading = reset,
                isLoadingMore = !reset,
                error = null,
                transactions = if (reset) emptyList() else it.transactions
            )
        }
        viewModelScope.launch {
            try {
                val result = financeRepository.getTransactions(state.filter, nextPage, PAGE_SIZE)
                _uiState.update {
                    val loaded = if (reset) result.items else it.transactions + result.items
                    it.copy(
                        transactions = loaded.newestFirst(),
                        page = result.page,
                        totalCount = result.totalCount,
                        isLoading = false,
                        isLoadingMore = false,
                        error = null
                    )
                }
            } catch (failure: ApiFailure) {
                _uiState.update {
                    it.copy(isLoading = false, isLoadingMore = false, error = failure.message)
                }
            }
        }
    }

    fun updateFilter(filter: TransactionFilter) {
        _uiState.update { it.copy(filter = filter) }
        loadTransactions()
    }

    fun beginEdit(id: String) {
        val transaction = _uiState.value.transactions.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(
                form = TransactionFormState(
                    id = transaction.id,
                    description = transaction.description,
                    amount = BigDecimal.valueOf(transaction.amountMinorUnits, 2).toPlainString(),
                    type = transaction.type,
                    categoryId = transaction.categoryId,
                    date = transaction.date
                )
            )
        }
    }

    fun onDescriptionChange(value: String) = updateForm {
        it.copy(description = value, errors = it.errors.copy(description = null), formError = null)
    }

    fun onAmountChange(value: String) = updateForm {
        it.copy(amount = value, errors = it.errors.copy(amount = null), formError = null)
    }

    fun onTypeChange(type: TransactionType) = updateForm {
        if (it.type == type) it else it.copy(type = type, categoryId = null, errors = it.errors.copy(category = null))
    }

    fun onCategoryChange(categoryId: String) = updateForm {
        it.copy(categoryId = categoryId, errors = it.errors.copy(category = null))
    }

    fun onDateChange(date: LocalDate) = updateForm {
        it.copy(date = date, errors = it.errors.copy(date = null))
    }

    fun beginAdd() {
        updateForm { TransactionFormState(date = today()) }
    }

    fun resetForm() {
        updateForm { TransactionFormState(date = today()) }
    }

    fun saveTransaction() {
        val form = _uiState.value.form
        if (form.isSaved || form.isSaving) return

        val result = validateTransactionForm(
            TransactionFormInput(
                description = form.description,
                amount = form.amount,
                type = form.type,
                categoryId = form.categoryId,
                date = form.date
            )
        )
        when (result) {
            is TransactionFormResult.Valid -> {
                updateForm { it.copy(errors = TransactionFormErrors(), isSaving = true, formError = null) }
                viewModelScope.launch {
                    try {
                        val transaction = result.toTransaction(form.id ?: newId())
                        if (form.id == null) financeRepository.addTransaction(transaction)
                        else financeRepository.updateTransaction(transaction)
                        updateForm { it.copy(isSaving = false, isSaved = true) }
                    } catch (failure: ApiFailure) {
                        updateForm { it.copy(isSaving = false, formError = failure.message) }
                    }
                }
            }

            is TransactionFormResult.Invalid -> updateForm { it.copy(errors = result.errors) }
        }
    }

    private fun updateForm(transform: (TransactionFormState) -> TransactionFormState) {
        _uiState.update { it.copy(form = transform(it.form)) }
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(error = null) }
            try {
                financeRepository.deleteTransaction(id)
                loadTransactions()
            } catch (failure: ApiFailure) {
                _uiState.update { it.copy(error = failure.message) }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}

private fun TransactionType.toCategoryType(): CategoryType = when (this) {
    TransactionType.INCOME -> CategoryType.INCOME
    TransactionType.EXPENSE -> CategoryType.EXPENSE
}
