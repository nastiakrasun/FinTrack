package com.fintrack.app.ui.home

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fintrack.app.domain.model.TransactionType
import androidx.compose.ui.res.stringResource
import com.fintrack.app.R
import com.fintrack.app.ui.form.formatUah

@Composable
fun DashboardScreen(
    email: String,
    state: HomeUiState,
    onLogout: () -> Unit,
    onRetry: () -> Unit,
    onCategories: () -> Unit,
    onRecurring: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                    Text(email, style = MaterialTheme.typography.bodyMedium)
                }
                Button(onClick = onLogout) {
                    Text(stringResource(R.string.dashboard_logout))
                }
            }
        }
        if (state.error != null) {
            item {
                Column {
                    Text(state.error, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetry) {
                        Text(stringResource(R.string.common_retry))
                    }
                }
            }
        }
        if (state.isLoading && state.transactions.isEmpty() && state.error == null) {
            item { Text(stringResource(R.string.common_loading)) }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.dashboard_balance), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.dashboard_balance_help),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = formatUah(state.balanceMinorUnits),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryCard(
                    title = stringResource(R.string.dashboard_income),
                    amount = state.incomeMinorUnits,
                    modifier = Modifier.weight(1f)
                )
                SummaryCard(
                    title = stringResource(R.string.dashboard_expenses),
                    amount = state.expensesMinorUnits,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.dashboard_budget_left), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        formatUah(state.remainingBudgetMinorUnits),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
        }
        item {
            Text(
                text = stringResource(R.string.dashboard_recent),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        items(state.transactions, key = { it.id }) { transaction ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(transaction.description, fontWeight = FontWeight.Medium)
                        Text(
                            transaction.date.toString(),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    val sign = if (transaction.type == TransactionType.EXPENSE) "-" else "+"
                    Text(
                        "$sign${formatUah(transaction.amountMinorUnits)}"
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCategories) {
                    Text(stringResource(R.string.dashboard_categories))
                }
                TextButton(onClick = onRecurring) {
                    Text(stringResource(R.string.dashboard_recurring))
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    amount: Long,
    modifier: Modifier
) {
    Card(modifier = modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                formatUah(amount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
