package com.fintrack.app.domain.model

import java.time.LocalDate

data class ExpenseByCategory(
    val categoryId: String,
    val categoryName: String,
    val amountMinorUnits: Long
)

data class FinanceStatistics(
    val from: LocalDate,
    val to: LocalDate,
    val incomeMinorUnits: Long,
    val expensesMinorUnits: Long,
    val balanceMinorUnits: Long,
    val expensesByCategory: List<ExpenseByCategory>
)

data class TransactionFilter(
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val type: TransactionType? = null,
    val categoryId: String? = null
)

data class TransactionPage(
    val items: List<Transaction>,
    val page: Int,
    val pageSize: Int,
    val totalCount: Int
)
