package com.fintrack.app.ui.transactions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fintrack.app.R
import com.fintrack.app.domain.model.Category
import com.fintrack.app.domain.model.Transaction
import com.fintrack.app.domain.model.TransactionFilter
import com.fintrack.app.domain.model.TransactionType
import com.fintrack.app.ui.form.formatUah
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun TransactionsScreen(
    state: TransactionUiState,
    onAddTransaction: () -> Unit,
    onEditTransaction: (String) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onFilterChange: (TransactionFilter) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit
) {
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text(stringResource(R.string.transactions_title), style = MaterialTheme.typography.headlineMedium) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.filter.type == null,
                            onClick = { onFilterChange(state.filter.copy(type = null)) },
                            label = { Text(stringResource(R.string.common_all)) }
                        )
                        FilterChip(
                            selected = state.filter.type == TransactionType.EXPENSE,
                            onClick = { onFilterChange(state.filter.copy(type = TransactionType.EXPENSE)) },
                            label = { Text(stringResource(R.string.transaction_expense)) }
                        )
                        FilterChip(
                            selected = state.filter.type == TransactionType.INCOME,
                            onClick = { onFilterChange(state.filter.copy(type = TransactionType.INCOME)) },
                            label = { Text(stringResource(R.string.transaction_income)) }
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.filter.categoryId == null,
                            onClick = { onFilterChange(state.filter.copy(categoryId = null)) },
                            label = { Text(stringResource(R.string.common_all_categories)) }
                        )
                        state.categories
                            .filter { state.filter.type == null || it.type == state.filter.type.toCategoryType() }
                            .forEach { category ->
                                FilterChip(
                                    selected = state.filter.categoryId == category.id,
                                    onClick = {
                                        onFilterChange(
                                            state.filter.copy(
                                                categoryId = if (state.filter.categoryId == category.id) null else category.id
                                            )
                                        )
                                    },
                                    label = { Text(category.name) }
                                )
                            }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateFilterButton(R.string.common_from, state.filter.from) { date ->
                            onFilterChange(state.filter.copy(from = date))
                        }
                        DateFilterButton(R.string.common_to, state.filter.to) { date ->
                            onFilterChange(state.filter.copy(to = date))
                        }
                        if (state.filter.from != null || state.filter.to != null) {
                            TextButton(onClick = { onFilterChange(state.filter.copy(from = null, to = null)) }) {
                                Text(stringResource(R.string.common_clear_dates))
                            }
                        }
                    }
                }
            }
            if (state.error != null) {
                item {
                    Column {
                        Text(state.error, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.common_retry)) }
                    }
                }
            }
            if (state.isLoading) item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.common_loading))
                }
            } else if (state.transactions.isEmpty() && state.error == null) {
                item { Text(stringResource(R.string.transactions_empty)) }
            }
            items(state.transactions, key = Transaction::id) { transaction ->
                val categoryName = state.categories.firstOrNull { it.id == transaction.categoryId }?.name
                Card(modifier = Modifier.fillMaxWidth(), onClick = { onEditTransaction(transaction.id) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(transaction.description, fontWeight = FontWeight.Medium)
                            Text(
                                listOfNotNull(transaction.date.toString(), categoryName).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        val sign = if (transaction.type == TransactionType.EXPENSE) "−" else "+"
                        Column(horizontalAlignment = Alignment.End) {
                            Text("$sign${formatUah(transaction.amountMinorUnits)}")
                            TextButton(onClick = { pendingDelete = transaction }) {
                                Text(stringResource(R.string.common_delete))
                            }
                        }
                    }
                }
            }
            if (state.transactions.size < state.totalCount && !state.isLoading) {
                item {
                    TextButton(onClick = onLoadMore, enabled = !state.isLoadingMore) {
                        Text(if (state.isLoadingMore) stringResource(R.string.common_loading) else stringResource(R.string.common_load_more))
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAddTransaction,
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.transactions_add)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }

    pendingDelete?.let { transaction ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.transactions_delete)) },
            text = { Text(stringResource(R.string.transactions_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTransaction(transaction.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

@Composable
private fun DateFilterButton(labelResource: Int, date: LocalDate?, onDateSelected: (LocalDate?) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val label = stringResource(labelResource)
    TextButton(onClick = { showPicker = true }) {
        Text(stringResource(R.string.filter_date_format, label, date?.toString() ?: "—"))
    }
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onDateSelected(
                        pickerState.selectedDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                    )
                    showPicker = false
                }) { Text(stringResource(R.string.common_done)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        ) { DatePicker(state = pickerState) }
    }
}

private fun TransactionType.toCategoryType() = when (this) {
    TransactionType.INCOME -> com.fintrack.app.domain.model.CategoryType.INCOME
    TransactionType.EXPENSE -> com.fintrack.app.domain.model.CategoryType.EXPENSE
}
