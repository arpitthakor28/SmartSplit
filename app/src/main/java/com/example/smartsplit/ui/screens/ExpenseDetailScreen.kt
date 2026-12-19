package com.example.smartsplit.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartsplit.R
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.TRIP_POOL_USER_ID
import com.example.smartsplit.ui.components.ParticipantAvatar
import com.example.smartsplit.ui.components.SplitTypeBadge
import com.example.smartsplit.ui.components.categoryIcon
import com.example.smartsplit.ui.theme.LocalMoneyColors
import com.example.smartsplit.ui.theme.MoneyNumericStyle
import com.example.smartsplit.ui.viewmodel.AppUiState
import com.example.smartsplit.ui.viewmodel.SmartSplitViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseDetailScreen(
    expenseId: String,
    state: AppUiState,
    viewModel: SmartSplitViewModel,
    onBack: () -> Unit
) {
    val expense = state.allExpenses.firstOrNull { it.id == expenseId && !it.isDeleted }
    if (expense == null) {
        onBack()
        return
    }
    val members = state.membersFor(expense.groupId)
    val memberNames = members.associate { it.userId to it.displayName } + (TRIP_POOL_USER_ID to stringResource(R.string.paid_by_trip_pool_badge))
    val comments by viewModel.observeComments(expenseId).collectAsStateWithLifecycle(initialValue = emptyList())
    val moneyColors = LocalMoneyColors.current
    val isPool = expense.payers.any { it.userId == TRIP_POOL_USER_ID }

    val yourPaid = expense.payers.filter { it.userId == state.currentUser.id }.sumOf { it.paidMinor }
    val yourOwed = expense.splits.filter { it.userId == state.currentUser.id }.sumOf { it.owedMinor }
    val yourImpact = yourPaid - yourOwed

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var commentText by remember { mutableStateOf("") }
    val formattedDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(expense.dateMillis))

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                title = { Text(stringResource(R.string.expense_detail_title)) },
                actions = {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Summary Card
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(
                                        if (isPool) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.primaryContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    categoryIcon(expense.category),
                                    contentDescription = null,
                                    tint = if (isPool) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(expense.title, style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    formattedDate,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = MoneyFormatter.format(expense.amountMinor, expense.currency),
                            style = MaterialTheme.typography.displayMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SplitTypeBadge(expense.splitType)
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = if (isPool) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = stringResource(if (isPool) R.string.detail_source_pool else R.string.detail_source_direct),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPool) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.detail_your_impact), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = MoneyFormatter.format(yourImpact, expense.currency, showSign = true),
                                style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize, fontWeight = FontWeight.Bold),
                                color = when {
                                    yourImpact > 0L -> moneyColors.positive
                                    yourImpact < 0L -> moneyColors.negative
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            // Who Paid
            item {
                DetailSectionCard(title = stringResource(R.string.detail_paid_by_section)) {
                    expense.payers.forEachIndexed { idx, payer ->
                        val name = memberNames[payer.userId] ?: payer.userId
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (payer.userId == TRIP_POOL_USER_ID) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                            } else {
                                ParticipantAvatar(name)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(
                                MoneyFormatter.format(payer.paidMinor, expense.currency),
                                style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                                color = moneyColors.positive
                            )
                        }
                        if (idx < expense.payers.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    }
                }
            }

            // How It Was Split
            item {
                DetailSectionCard(title = stringResource(R.string.detail_split_section)) {
                    expense.splits.forEachIndexed { idx, split ->
                        val name = memberNames[split.userId] ?: split.userId
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ParticipantAvatar(name)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.bodyLarge)
                                split.shareValue?.let { factor ->
                                    Text(
                                        text = "Factor: ${factor.stripTrailingZeros().toPlainString()}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                stringResource(R.string.detail_owes_format, MoneyFormatter.format(split.owedMinor, expense.currency)),
                                style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                                color = moneyColors.negative
                            )
                        }
                        if (idx < expense.splits.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    }
                }
            }

            // Line Items (for Itemized expenses)
            if (expense.items.isNotEmpty() || expense.taxMinor > 0L || expense.tipMinor > 0L || expense.serviceChargeMinor > 0L) {
                item {
                    DetailSectionCard(title = stringResource(R.string.detail_items_section)) {
                        expense.items.forEach { item ->
                            val sharedNames = item.assigneeUserIds.joinToString(", ") { memberNames[it] ?: it }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        stringResource(R.string.detail_shared_by, sharedNames),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    MoneyFormatter.format(item.amountMinor, expense.currency),
                                    style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize)
                                )
                            }
                        }
                        if (expense.taxMinor > 0L) ExtraRow(stringResource(R.string.detail_tax_label), MoneyFormatter.format(expense.taxMinor, expense.currency))
                        if (expense.tipMinor > 0L) ExtraRow(stringResource(R.string.detail_tip_label), MoneyFormatter.format(expense.tipMinor, expense.currency))
                        if (expense.serviceChargeMinor > 0L) ExtraRow(stringResource(R.string.detail_service_label), MoneyFormatter.format(expense.serviceChargeMinor, expense.currency))
                    }
                }
            }

            // Notes
            if (!expense.notes.isNullOrBlank()) {
                item {
                    DetailSectionCard(title = stringResource(R.string.detail_notes_section)) {
                        Text(expense.notes, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            // Comments
            item {
                DetailSectionCard(title = stringResource(R.string.detail_comments_section)) {
                    if (comments.isEmpty()) {
                        Text(
                            stringResource(R.string.detail_no_comments),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        comments.forEach { c ->
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    memberNames[c.authorUserId] ?: c.authorUserId,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(c.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = commentText,
                            onValueChange = { commentText = it },
                            placeholder = { Text(stringResource(R.string.detail_comment_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                viewModel.addComment(expense.groupId, expense.id, commentText)
                                commentText = ""
                            },
                            enabled = commentText.trim().isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = stringResource(R.string.action_send))
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.expense_delete_confirm_title)) },
            text = { Text(stringResource(R.string.expense_delete_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteExpense(expense)
                    onBack()
                }) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DetailSectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(modifier = Modifier.height(2.dp))
            content()
        }
    }
}

@Composable
private fun ExtraRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize))
    }
}
