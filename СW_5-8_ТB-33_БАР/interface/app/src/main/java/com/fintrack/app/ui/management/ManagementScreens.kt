package com.fintrack.app.ui.management

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fintrack.app.R
import com.fintrack.app.domain.model.Budget
import com.fintrack.app.domain.model.Category
import com.fintrack.app.domain.model.CategoryType
import com.fintrack.app.domain.model.RecurringTransaction
import com.fintrack.app.domain.model.RecurrenceFrequency
import com.fintrack.app.domain.model.TransactionType
import com.fintrack.app.ui.form.formatUah
import com.fintrack.app.ui.form.parseAmountToMinorUnits
import com.fintrack.app.ui.form.AmountParseResult
import java.time.LocalDate
import java.time.YearMonth

@Composable
private fun ManagementScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    Scaffold(
        topBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
            }
        }
    ) { padding -> content(Modifier.fillMaxSize().padding(padding)) }
}

@Composable
fun CategoryManagementScreen(
    state: CategoryManagementState,
    onBack: () -> Unit,
    onSave: (Category) -> Unit,
    onDelete: (String) -> Unit,
    onRetry: () -> Unit
) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    ManagementScaffold(stringResource(R.string.categories_title), onBack) { modifier ->
        BoxWithFab(
            modifier = modifier,
            onAdd = { creating = true }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.error != null) item { ErrorLine(state.error, onRetry) }
                if (state.isLoading) item { CircularProgressIndicator() }
                if (!state.isLoading && state.categories.isEmpty()) {
                    item { Text(stringResource(R.string.categories_empty)) }
                }
                items(state.categories, key = Category::id) { category ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(category.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${category.type.localizedName()}${if (category.isSystem) " · ${stringResource(R.string.categories_system)}" else ""}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (!category.isSystem) {
                                IconButton(onClick = { editing = category }) {
                                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_edit))
                                }
                                IconButton(onClick = { deleting = category }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.common_delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        CategoryEditorDialog(
            initial = editing,
            isSaving = state.isSaving,
            error = state.error,
            onDismiss = { creating = false; editing = null },
            onSave = {
                onSave(it)
                creating = false
                editing = null
            }
        )
    }
    deleting?.let { category ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.categories_delete_title)) },
            text = { Text(stringResource(R.string.categories_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = { onDelete(category.id); deleting = null }) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

@Composable
private fun CategoryEditorDialog(
    initial: Category?,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (Category) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember(initial) { mutableStateOf(initial?.type ?: CategoryType.EXPENSE) }
    var validation by remember { mutableStateOf<String?>(null) }
    val nameRequiredMessage = stringResource(R.string.category_error_name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) stringResource(R.string.categories_add) else stringResource(R.string.common_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validation = null },
                    label = { Text(stringResource(R.string.categories_name)) },
                    singleLine = true,
                    enabled = !isSaving
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryType.values().forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(option.localizedName()) }
                        )
                    }
                }
                (validation ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving,
                onClick = {
                    val clean = name.trim()
                    if (clean.isBlank()) validation = nameRequiredMessage
                    else onSave(Category(initial?.id.orEmpty(), clean, type, isSystem = false))
                }
            ) { Text(if (isSaving) stringResource(R.string.common_loading) else stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
fun BudgetManagementScreen(
    state: BudgetManagementState,
    onBack: () -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onRetry: () -> Unit
) {
    var editing by remember { mutableStateOf<Budget?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Budget?>(null) }
    ManagementScaffold(stringResource(R.string.budgets_title), onBack) { modifier ->
        BoxWithFab(modifier, onAdd = { creating = true }) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { onMonthChange(state.month.minusMonths(1)) }) { Text("‹") }
                        Text(state.month.toString(), style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { onMonthChange(state.month.plusMonths(1)) }) { Text("›") }
                    }
                }
                if (state.error != null) item { ErrorLine(state.error, onRetry) }
                if (state.isLoading) item { CircularProgressIndicator() }
                if (!state.isLoading && state.budgets.isEmpty()) {
                    item { Text(stringResource(R.string.budgets_empty)) }
                }
                items(state.budgets, key = Budget::id) { budget ->
                    val category = state.categories.firstOrNull { it.id == budget.categoryId }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(category?.name ?: stringResource(R.string.budgets_default_category), style = MaterialTheme.typography.titleMedium)
                                Row {
                                    IconButton(onClick = { editing = budget }) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_edit))
                                    }
                                    IconButton(onClick = { deleting = budget }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.common_delete))
                                    }
                                }
                            }
                            Text("${stringResource(R.string.budgets_limit)}: ${formatUah(budget.limitMinorUnits)}")
                            Text("${stringResource(R.string.budgets_spent)}: ${formatUah(budget.spentMinorUnits)}")
                            Text("${stringResource(R.string.budgets_remaining)}: ${formatUah(budget.remainingMinorUnits)}")
                            if (budget.remainingMinorUnits < 0) {
                                Text(stringResource(R.string.budgets_exceeded), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating || editing != null) {
        BudgetEditorDialog(
            categories = state.categories.filter { it.type == CategoryType.EXPENSE },
            existingBudgets = state.budgets,
            initial = editing,
            isSaving = state.isSaving,
            error = state.error,
            onDismiss = { creating = false; editing = null },
            onSave = { categoryId, amount -> onSave(categoryId, amount); creating = false; editing = null }
        )
    }
    deleting?.let { item ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.budgets_delete_title),
            text = stringResource(R.string.budgets_delete_confirm),
            onDismiss = { deleting = null },
            onConfirm = { onDelete(item.id); deleting = null }
        )
    }
}

@Composable
private fun BudgetEditorDialog(
    categories: List<Category>,
    existingBudgets: List<Budget>,
    initial: Budget?,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var selected by remember(initial, categories) {
        mutableStateOf(initial?.categoryId ?: categories.firstOrNull { candidate ->
            existingBudgets.none { it.categoryId == candidate.id }
        }?.id.orEmpty())
    }
    var amount by remember(initial) {
        mutableStateOf(initial?.let { java.math.BigDecimal.valueOf(it.limitMinorUnits, 2).toPlainString() }.orEmpty())
    }
    var menu by remember { mutableStateOf(false) }
    var validation by remember { mutableStateOf<String?>(null) }
    val chooseCategoryMessage = stringResource(R.string.budget_choose_category)
    val amountErrorMessage = stringResource(R.string.budget_amount_error)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) stringResource(R.string.budgets_create) else stringResource(R.string.common_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { menu = true }) {
                    Text(categories.firstOrNull { it.id == selected }?.name ?: stringResource(R.string.common_select_category))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    categories.filter { candidate ->
                        candidate.id == initial?.categoryId || existingBudgets.none { it.categoryId == candidate.id }
                    }.forEach { category ->
                        DropdownMenuItem(
                            text = { Text(category.name) },
                            onClick = { selected = category.id; menu = false }
                        )
                    }
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it; validation = null },
                    label = { Text(stringResource(R.string.budgets_limit)) },
                    singleLine = true,
                    enabled = !isSaving
                )
                (validation ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !isSaving, onClick = {
                when {
                    selected.isBlank() -> validation = chooseCategoryMessage
                    parseAmountToMinorUnits(amount) !is AmountParseResult.Success ->
                        validation = amountErrorMessage
                    else -> onSave(selected, amount)
                }
            }) { Text(if (isSaving) stringResource(R.string.common_loading) else stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
fun StatisticsScreen(
    state: StatisticsState,
    onBack: () -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onRetry: () -> Unit
) {
    ManagementScaffold(stringResource(R.string.statistics_title), onBack) { modifier ->
        LazyColumn(
            modifier = modifier,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onMonthChange(state.month.minusMonths(1)) }) { Text("‹") }
                    Text(state.month.toString(), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { onMonthChange(state.month.plusMonths(1)) }) { Text("›") }
                }
            }
            if (state.error != null) item { ErrorLine(state.error, onRetry) }
            if (state.isLoading) item { CircularProgressIndicator() }
            state.statistics?.let { statistics ->
                item { SummaryMetric(stringResource(R.string.statistics_income), formatUah(statistics.incomeMinorUnits)) }
                item { SummaryMetric(stringResource(R.string.statistics_expenses), formatUah(statistics.expensesMinorUnits)) }
                item { SummaryMetric(stringResource(R.string.statistics_balance), formatUah(statistics.balanceMinorUnits)) }
                item { Text(stringResource(R.string.statistics_categories), style = MaterialTheme.typography.titleMedium) }
                if (statistics.expensesByCategory.isEmpty()) item {
                    Text(stringResource(R.string.common_empty))
                }
                items(statistics.expensesByCategory, key = { it.categoryId }) { expense ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(expense.categoryName)
                        Text(formatUah(expense.amountMinorUnits))
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, amount: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(amount, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
fun RecurringTransactionsScreen(
    state: RecurringState,
    onBack: () -> Unit,
    onSave: (RecurringTransaction) -> Unit,
    onDelete: (String) -> Unit,
    onRetry: () -> Unit
) {
    var editing by remember { mutableStateOf<RecurringTransaction?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<RecurringTransaction?>(null) }
    ManagementScaffold(stringResource(R.string.recurring_title), onBack) { modifier ->
        BoxWithFab(modifier, onAdd = { creating = true }) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(stringResource(R.string.recurring_help), style = MaterialTheme.typography.bodySmall)
                }
                if (state.error != null) item { ErrorLine(state.error, onRetry) }
                if (state.isLoading) item { CircularProgressIndicator() }
                if (!state.isLoading && state.schedules.isEmpty()) item {
                    Text(stringResource(R.string.common_empty))
                }
                items(state.schedules, key = RecurringTransaction::id) { schedule ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(schedule.description, style = MaterialTheme.typography.titleMedium)
                                    Text("${schedule.frequency.localizedName(schedule.interval)} · ${formatUah(schedule.amountMinorUnits)}")
                                }
                                Row {
                                    IconButton(onClick = { editing = schedule }) {
                                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_edit))
                                    }
                                    IconButton(onClick = { deleting = schedule }) {
                                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.common_delete))
                                    }
                                }
                            }
                            Text("${stringResource(R.string.recurring_next)}: ${schedule.nextOccurrenceDate ?: "—"}")
                            Text(if (schedule.isActive) stringResource(R.string.recurring_active) else stringResource(R.string.recurring_inactive))
                        }
                    }
                }
            }
        }
    }
    if (creating || editing != null) {
        RecurringEditorDialog(
            initial = editing,
            categories = state.categories,
            isSaving = state.isSaving,
            error = state.error,
            onDismiss = { creating = false; editing = null },
            onSave = { onSave(it); creating = false; editing = null }
        )
    }
    deleting?.let { schedule ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.recurring_delete_title),
            text = stringResource(R.string.recurring_help),
            onDismiss = { deleting = null },
            onConfirm = { onDelete(schedule.id); deleting = null }
        )
    }
}

@Composable
private fun RecurringEditorDialog(
    initial: RecurringTransaction?,
    categories: List<Category>,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (RecurringTransaction) -> Unit
) {
    var description by remember(initial) { mutableStateOf(initial?.description.orEmpty()) }
    var amount by remember(initial) {
        mutableStateOf(initial?.let { java.math.BigDecimal.valueOf(it.amountMinorUnits, 2).toPlainString() }.orEmpty())
    }
    var type by remember(initial) { mutableStateOf(initial?.type ?: TransactionType.EXPENSE) }
    var categoryId by remember(initial) { mutableStateOf(initial?.categoryId.orEmpty()) }
    var frequency by remember(initial) { mutableStateOf(initial?.frequency ?: RecurrenceFrequency.MONTHLY) }
    var interval by remember(initial) { mutableStateOf(initial?.interval?.toString() ?: "1") }
    var start by remember(initial) { mutableStateOf(initial?.startDate?.toString() ?: LocalDate.now().toString()) }
    var end by remember(initial) { mutableStateOf(initial?.endDate?.toString().orEmpty()) }
    var categoryMenu by remember { mutableStateOf(false) }
    var frequencyMenu by remember { mutableStateOf(false) }
    var validation by remember { mutableStateOf<String?>(null) }
    val recurringValidationMessages = listOf(
        stringResource(R.string.recurring_error_description),
        stringResource(R.string.recurring_error_amount),
        stringResource(R.string.recurring_error_category),
        stringResource(R.string.recurring_error_interval),
        stringResource(R.string.recurring_error_start),
        stringResource(R.string.recurring_error_end),
        stringResource(R.string.recurring_error_date_order)
    )
    val relevantCategories = categories.filter {
        it.type == if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) stringResource(R.string.recurring_add) else stringResource(R.string.common_edit)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    OutlinedTextField(description, { description = it }, label = { Text(stringResource(R.string.transaction_description)) }, singleLine = true)
                    OutlinedTextField(amount, { amount = it }, label = { Text(stringResource(R.string.transaction_amount)) }, singleLine = true)
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(type == TransactionType.EXPENSE, { type = TransactionType.EXPENSE; categoryId = "" }, { Text(stringResource(R.string.transaction_expense)) })
                        FilterChip(type == TransactionType.INCOME, { type = TransactionType.INCOME; categoryId = "" }, { Text(stringResource(R.string.transaction_income)) })
                    }
                }
                item {
                    TextButton(onClick = { categoryMenu = true }) {
                        Text(relevantCategories.firstOrNull { it.id == categoryId }?.name ?: stringResource(R.string.transaction_category))
                    }
                    DropdownMenu(categoryMenu, { categoryMenu = false }) {
                        relevantCategories.forEach { category ->
                            DropdownMenuItem({ Text(category.name) }, onClick = { categoryId = category.id; categoryMenu = false })
                        }
                    }
                }
                item {
                    TextButton(onClick = { frequencyMenu = true }) {
                        Text("${stringResource(R.string.recurring_frequency)}: ${frequency.localizedName()}")
                    }
                    DropdownMenu(frequencyMenu, { frequencyMenu = false }) {
                        RecurrenceFrequency.values().forEach { option ->
                            DropdownMenuItem({ Text(option.localizedName()) }, onClick = { frequency = option; frequencyMenu = false })
                        }
                    }
                }
                item {
                    OutlinedTextField(interval, { interval = it }, label = { Text(stringResource(R.string.recurring_interval)) }, singleLine = true)
                    OutlinedTextField(start, { start = it }, label = { Text(stringResource(R.string.recurring_start)) }, singleLine = true)
                    OutlinedTextField(end, { end = it }, label = { Text(stringResource(R.string.recurring_end)) }, singleLine = true)
                    (validation ?: error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !isSaving, onClick = {
                val parsedAmount = parseAmountToMinorUnits(amount)
                val parsedStart = runCatching { LocalDate.parse(start) }.getOrNull()
                val parsedEnd = if (end.isBlank()) null else runCatching { LocalDate.parse(end) }.getOrNull()
                val parsedInterval = interval.toIntOrNull()
                validation = when {
                    description.isBlank() -> recurringValidationMessages[0]
                    parsedAmount !is AmountParseResult.Success -> recurringValidationMessages[1]
                    categoryId.isBlank() -> recurringValidationMessages[2]
                    parsedInterval == null || parsedInterval !in 1..365 -> recurringValidationMessages[3]
                    parsedStart == null -> recurringValidationMessages[4]
                    end.isNotBlank() && parsedEnd == null -> recurringValidationMessages[5]
                    parsedEnd != null && parsedEnd.isBefore(parsedStart) -> recurringValidationMessages[6]
                    else -> null
                }
                if (validation == null && parsedAmount is AmountParseResult.Success) {
                    onSave(
                        RecurringTransaction(
                            id = initial?.id.orEmpty(),
                            description = description.trim(),
                            amountMinorUnits = parsedAmount.minorUnits,
                            type = type,
                            categoryId = categoryId,
                            frequency = frequency,
                            interval = requireNotNull(parsedInterval),
                            startDate = requireNotNull(parsedStart),
                            endDate = parsedEnd,
                            nextOccurrenceDate = initial?.nextOccurrenceDate,
                            isActive = initial?.isActive ?: true
                        )
                    )
                }
            }) { Text(if (isSaving) stringResource(R.string.common_loading) else stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
private fun BoxWithFab(modifier: Modifier, onAdd: () -> Unit, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier = modifier) {
        content()
        FloatingActionButton(
            onClick = onAdd,
            modifier = Modifier.padding(16.dp).align(androidx.compose.ui.Alignment.BottomEnd)
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.common_add))
        }
    }
}

@Composable
private fun ErrorLine(message: String, onRetry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onRetry) { Text(stringResource(R.string.common_retry)) }
    }
}

@Composable
private fun ConfirmDeleteDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
private fun CategoryType.localizedName() = when (this) {
    CategoryType.INCOME -> stringResource(R.string.transaction_income)
    CategoryType.EXPENSE -> stringResource(R.string.transaction_expense)
}

@Composable
private fun RecurrenceFrequency.localizedName(interval: Int = 1): String {
    val unit = when (this) {
        RecurrenceFrequency.DAILY -> stringResource(R.string.recurring_frequency_daily)
        RecurrenceFrequency.WEEKLY -> stringResource(R.string.recurring_frequency_weekly)
        RecurrenceFrequency.MONTHLY -> stringResource(R.string.recurring_frequency_monthly)
        RecurrenceFrequency.YEARLY -> stringResource(R.string.recurring_frequency_yearly)
    }
    return if (interval == 1) unit else stringResource(R.string.recurring_frequency_interval, unit, interval)
}
