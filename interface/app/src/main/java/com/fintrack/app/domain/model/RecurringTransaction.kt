package com.fintrack.app.domain.model

import java.time.LocalDate

enum class RecurrenceFrequency { DAILY, WEEKLY, MONTHLY, YEARLY }

data class RecurringTransaction(
    val id: String,
    val description: String,
    val amountMinorUnits: Long,
    val type: TransactionType,
    val categoryId: String,
    val frequency: RecurrenceFrequency,
    val interval: Int,
    val startDate: LocalDate,
    val endDate: LocalDate?,
    val nextOccurrenceDate: LocalDate?,
    val isActive: Boolean
)
