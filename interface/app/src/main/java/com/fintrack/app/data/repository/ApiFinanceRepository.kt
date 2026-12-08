package com.fintrack.app.data.repository

import com.fintrack.app.data.remote.BudgetDto
import com.fintrack.app.data.remote.BudgetRequestDto
import com.fintrack.app.data.remote.CategoryDto
import com.fintrack.app.data.remote.CategoryRequestDto
import com.fintrack.app.data.remote.ExpenseByCategoryDto
import com.fintrack.app.data.remote.FinTrackApiClient
import com.fintrack.app.data.remote.RecurringTransactionDto
import com.fintrack.app.data.remote.RecurringTransactionRequestDto
import com.fintrack.app.data.remote.StatisticsDto
import com.fintrack.app.data.remote.TransactionDto
import com.fintrack.app.data.remote.TransactionRequestDto
import com.fintrack.app.data.remote.apiCall
import com.fintrack.app.data.remote.requireBody
import com.fintrack.app.data.remote.requireSuccess
import com.fintrack.app.domain.model.Budget
import com.fintrack.app.domain.model.Category
import com.fintrack.app.domain.model.CategoryType
import com.fintrack.app.domain.model.ExpenseByCategory
import com.fintrack.app.domain.model.FinanceStatistics
import com.fintrack.app.domain.model.RecurringTransaction
import com.fintrack.app.domain.model.RecurrenceFrequency
import com.fintrack.app.domain.model.Transaction
import com.fintrack.app.domain.model.TransactionFilter
import com.fintrack.app.domain.model.TransactionPage
import com.fintrack.app.domain.model.TransactionType
import com.fintrack.app.domain.repository.FinanceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.YearMonth

class ApiFinanceRepository(private val apiClient: FinTrackApiClient) : FinanceRepository {
    private val api = apiClient.financeApi
    private val transactions = MutableStateFlow<List<Transaction>>(emptyList())
    private val categories = MutableStateFlow<List<Category>>(emptyList())
    private val budgets = MutableStateFlow<List<Budget>>(emptyList())
    private val pageSize = 100
    @Volatile
    private var userGeneration = 0

    override fun observeTransactions(): Flow<List<Transaction>> = transactions.asStateFlow()
    override fun observeCategories(): Flow<List<Category>> = categories.asStateFlow()
    override fun observeBudgets(): Flow<List<Budget>> = budgets.asStateFlow()

    override suspend fun refresh() = apiCall {
        val generation = userGeneration
        val categoryList = api.categories().requireBody(apiClient.gson).map(CategoryDto::toDomain)
        val recentPage = api.transactions(page = 1, pageSize = pageSize).requireBody(apiClient.gson)
        val month = YearMonth.now()
        val budgetList = api.budgets(month.year, month.monthValue)
            .requireBody(apiClient.gson).map(BudgetDto::toDomain)
        if (generation == userGeneration) {
            categories.value = categoryList
            transactions.value = recentPage.items.map(TransactionDto::toDomain)
            budgets.value = budgetList
        }
    }

    override suspend fun refreshCategories() = apiCall {
        val generation = userGeneration
        val categoryList = api.categories().requireBody(apiClient.gson).map(CategoryDto::toDomain)
        if (generation == userGeneration) categories.value = categoryList
    }

    override suspend fun getTransactions(): List<Transaction> = transactions.value
    override suspend fun getTransaction(id: String): Transaction? =
        apiCall { api.transaction(id).requireBody(apiClient.gson).toDomain() }
    override suspend fun getCategories(): List<Category> = categories.value
    override suspend fun getBudgets(): List<Budget> = budgets.value
    override suspend fun getBudgets(month: YearMonth): List<Budget> = apiCall {
        api.budgets(month.year, month.monthValue)
            .requireBody(apiClient.gson).map(BudgetDto::toDomain)
    }

    override suspend fun getTransactions(
        filter: TransactionFilter,
        page: Int,
        pageSize: Int
    ): TransactionPage = apiCall {
        require(page >= 1) { "Page number must be positive." }
        require(pageSize in 1..100) { "Page size must be between 1 and 100." }
        val response = api.transactions(
            from = filter.from?.toString(),
            to = filter.to?.toString(),
            type = filter.type?.apiName(),
            categoryId = filter.categoryId,
            page = page,
            pageSize = pageSize
        ).requireBody(apiClient.gson)
        TransactionPage(
            items = response.items.map(TransactionDto::toDomain),
            page = response.page,
            pageSize = response.pageSize,
            totalCount = response.totalCount
        )
    }

    override suspend fun addTransaction(transaction: Transaction) = apiCall {
        api.createTransaction(transaction.toRequest()).requireBody(apiClient.gson)
        refresh()
    }

    override suspend fun updateTransaction(transaction: Transaction) = apiCall {
        api.updateTransaction(transaction.id, transaction.toRequest()).requireBody(apiClient.gson)
        refresh()
    }

    override suspend fun deleteTransaction(id: String) = apiCall {
        api.deleteTransaction(id).requireSuccess(apiClient.gson)
        refresh()
    }

    override suspend fun saveCategory(category: Category) = apiCall {
        val request = CategoryRequestDto(category.name.trim(), category.type.apiName())
        val response = if (category.id.isBlank()) {
            api.createCategory(request)
        } else {
            require(!category.isSystem) { "Системні категорії не можна редагувати." }
            api.updateCategory(category.id, request)
        }
        response.requireBody(apiClient.gson)
        categories.value = api.categories().requireBody(apiClient.gson).map(CategoryDto::toDomain)
    }

    override suspend fun deleteCategory(id: String) = apiCall {
        api.deleteCategory(id).requireSuccess(apiClient.gson)
        categories.value = api.categories().requireBody(apiClient.gson).map(CategoryDto::toDomain)
    }

    override suspend fun saveBudget(budget: Budget) {
        saveMonthlyBudget(budget.categoryId, budget.month, budget.limitMinorUnits)
    }

    override suspend fun saveMonthlyBudget(
        categoryId: String,
        month: YearMonth,
        limitMinorUnits: Long
    ): Budget = apiCall {
        require(limitMinorUnits > 0) { "Ліміт має бути більшим за нуль." }
        val result = api.saveBudget(
            categoryId,
            BudgetRequestDto(month.year, month.monthValue, limitMinorUnits)
        ).requireBody(apiClient.gson).toDomain()
        budgets.value = api.budgets(month.year, month.monthValue)
            .requireBody(apiClient.gson).map(BudgetDto::toDomain)
        result
    }

    override suspend fun deleteBudget(id: String) = apiCall {
        api.deleteBudget(id).requireSuccess(apiClient.gson)
        val month = YearMonth.now()
        budgets.value = api.budgets(month.year, month.monthValue)
            .requireBody(apiClient.gson).map(BudgetDto::toDomain)
    }

    override suspend fun getRecurringTransactions(): List<RecurringTransaction> = apiCall {
        api.recurringTransactions().requireBody(apiClient.gson).map(RecurringTransactionDto::toDomain)
    }

    override suspend fun saveRecurringTransaction(
        transaction: RecurringTransaction
    ): RecurringTransaction = apiCall {
        val request = transaction.toRequest()
        val response = if (transaction.id.isBlank()) {
            api.createRecurringTransaction(request)
        } else {
            api.updateRecurringTransaction(transaction.id, request)
        }
        response.requireBody(apiClient.gson).toDomain()
    }

    override suspend fun deleteRecurringTransaction(id: String) = apiCall {
        api.deleteRecurringTransaction(id).requireSuccess(apiClient.gson)
    }

    override suspend fun getStatistics(from: LocalDate, to: LocalDate): FinanceStatistics = apiCall {
        require(!to.isBefore(from)) { "Кінцева дата має бути не раніше початкової." }
        api.statistics(from.toString(), to.toString())
            .requireBody(apiClient.gson).toDomain()
    }

    override suspend fun clearUserData() {
        userGeneration++
        transactions.value = emptyList()
        categories.value = emptyList()
        budgets.value = emptyList()
    }
}

private fun CategoryDto.toDomain() = Category(
    id = id,
    name = name,
    type = type.toDomainCategoryType(),
    isSystem = isSystem
)

private fun TransactionDto.toDomain() = Transaction(
    id = id,
    description = description,
    amountMinorUnits = amountMinorUnits,
    type = type.toDomainTransactionType(),
    categoryId = categoryId,
    date = LocalDate.parse(date)
)

private fun Transaction.toRequest() = TransactionRequestDto(
    description = description,
    amountMinorUnits = amountMinorUnits,
    type = type.apiName(),
    categoryId = requireNotNull(categoryId),
    date = date.toString()
)

private fun BudgetDto.toDomain() = Budget(
    id = id,
    categoryId = categoryId,
    month = YearMonth.of(year, month),
    limitMinorUnits = limitMinorUnits,
    spentMinorUnits = spentMinorUnits,
    remainingMinorUnits = remainingMinorUnits
)

private fun RecurringTransactionDto.toDomain() = RecurringTransaction(
    id = id,
    description = description,
    amountMinorUnits = amountMinorUnits,
    type = type.toDomainTransactionType(),
    categoryId = categoryId,
    frequency = RecurrenceFrequency.valueOf(frequency.uppercase()),
    interval = interval,
    startDate = LocalDate.parse(startDate),
    endDate = endDate?.let(LocalDate::parse),
    nextOccurrenceDate = nextOccurrenceDate?.let(LocalDate::parse),
    isActive = isActive
)

private fun RecurringTransaction.toRequest() = RecurringTransactionRequestDto(
    description = description,
    amountMinorUnits = amountMinorUnits,
    type = type.apiName(),
    categoryId = categoryId,
    frequency = frequency.name.lowercase().replaceFirstChar(Char::uppercase),
    interval = interval,
    startDate = startDate.toString(),
    endDate = endDate?.toString()
)

private fun StatisticsDto.toDomain() = FinanceStatistics(
    from = LocalDate.parse(from),
    to = LocalDate.parse(to),
    incomeMinorUnits = incomeMinorUnits,
    expensesMinorUnits = expensesMinorUnits,
    balanceMinorUnits = balanceMinorUnits,
    expensesByCategory = expensesByCategory.map(ExpenseByCategoryDto::toDomain)
)

private fun ExpenseByCategoryDto.toDomain() =
    ExpenseByCategory(categoryId, categoryName, amountMinorUnits)

private fun String.toDomainCategoryType() = when (lowercase()) {
    "income" -> CategoryType.INCOME
    "expense" -> CategoryType.EXPENSE
    else -> error("Unknown category type '$this'.")
}

private fun String.toDomainTransactionType() = when (lowercase()) {
    "income" -> TransactionType.INCOME
    "expense" -> TransactionType.EXPENSE
    else -> error("Unknown transaction type '$this'.")
}

private fun TransactionType.apiName() = when (this) {
    TransactionType.INCOME -> "Income"
    TransactionType.EXPENSE -> "Expense"
}

private fun CategoryType.apiName() = when (this) {
    CategoryType.INCOME -> "Income"
    CategoryType.EXPENSE -> "Expense"
}
