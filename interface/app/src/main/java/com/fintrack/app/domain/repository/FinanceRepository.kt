package com.fintrack.app.domain.repository

import com.fintrack.app.domain.model.Budget
import com.fintrack.app.domain.model.Category
import com.fintrack.app.domain.model.Transaction
import com.fintrack.app.domain.model.FinanceStatistics
import com.fintrack.app.domain.model.RecurringTransaction
import com.fintrack.app.domain.model.TransactionFilter
import com.fintrack.app.domain.model.TransactionPage
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow

interface FinanceRepository {
    fun observeTransactions(): Flow<List<Transaction>>

    fun observeCategories(): Flow<List<Category>>

    fun observeBudgets(): Flow<List<Budget>>

    suspend fun getTransactions(): List<Transaction>

    suspend fun getTransaction(id: String): Transaction?

    suspend fun getCategories(): List<Category>

    suspend fun getBudgets(): List<Budget>

    suspend fun addTransaction(transaction: Transaction)

    suspend fun updateTransaction(transaction: Transaction)

    suspend fun deleteTransaction(id: String)

    suspend fun saveBudget(budget: Budget)

    suspend fun refresh() = Unit

    suspend fun refreshCategories() = Unit

    suspend fun getTransactions(
        filter: TransactionFilter,
        page: Int,
        pageSize: Int
    ): TransactionPage {
        val result = getTransactions().filter { transaction ->
            (filter.from == null || transaction.date >= filter.from) &&
                (filter.to == null || transaction.date <= filter.to) &&
                (filter.type == null || transaction.type == filter.type) &&
                (filter.categoryId == null || transaction.categoryId == filter.categoryId)
        }
        val start = (page - 1).coerceAtLeast(0) * pageSize
        return TransactionPage(result.drop(start).take(pageSize), page, pageSize, result.size)
    }

    suspend fun saveCategory(category: Category) {
        throw UnsupportedOperationException("Category management is not supported.")
    }

    suspend fun deleteCategory(id: String) {
        throw UnsupportedOperationException("Category management is not supported.")
    }

    suspend fun deleteBudget(id: String) {
        throw UnsupportedOperationException("Budget deletion is not supported.")
    }

    suspend fun getRecurringTransactions(): List<RecurringTransaction> = emptyList()

    suspend fun saveRecurringTransaction(transaction: RecurringTransaction): RecurringTransaction {
        throw UnsupportedOperationException("Recurring transactions are not supported.")
    }

    suspend fun deleteRecurringTransaction(id: String) {
        throw UnsupportedOperationException("Recurring transactions are not supported.")
    }

    suspend fun getStatistics(from: LocalDate, to: LocalDate): FinanceStatistics {
        throw UnsupportedOperationException("Statistics are not supported.")
    }

    suspend fun saveMonthlyBudget(
        categoryId: String,
        month: YearMonth,
        limitMinorUnits: Long
    ): Budget {
        throw UnsupportedOperationException("Budget management is not supported.")
    }

    suspend fun getBudgets(month: YearMonth): List<Budget> =
        getBudgets().filter { it.month == month }

    suspend fun clearUserData() = Unit
}
