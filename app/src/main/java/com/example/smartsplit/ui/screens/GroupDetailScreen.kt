package com.example.smartsplit.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.smartsplit.R
import com.example.smartsplit.domain.model.DebtTransfer
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.PoolSummary
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.ui.components.BalanceHeroCard
import com.example.smartsplit.ui.components.EmptyStateView
import com.example.smartsplit.ui.components.ExpenseRowCard
import com.example.smartsplit.ui.components.GroupBudgetCard
import com.example.smartsplit.ui.components.ParticipantAvatar
import com.example.smartsplit.ui.components.TripPoolCard
import com.example.smartsplit.ui.components.splitTypeLabel
import com.example.smartsplit.ui.theme.LocalMoneyColors
import com.example.smartsplit.ui.theme.MoneyNumericStyle
import com.example.smartsplit.ui.viewmodel.AppUiState
import com.example.smartsplit.ui.viewmodel.SmartSplitViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    groupId: String,
    state: AppUiState,
    viewModel: SmartSplitViewModel,
    onBack: () -> Unit,
    onAddExpense: (groupId: String, fromPool: Boolean) -> Unit,
    onOpenExpense: (expenseId: String) -> Unit,
    onGroupDeleted: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val group = state.groups.firstOrNull { it.id == groupId }
    if (group == null) {
        onBack()
        return
    }

    val members = state.membersFor(groupId)
    val expenses = state.expensesFor(groupId)
    val contributions = state.contributionsFor(groupId)
    val summary = viewModel.groupSummary(groupId)
    val poolSummary = viewModel.groupPoolSummary(groupId)
    val directBalances = viewModel.groupDirectBalances(groupId)
    val directTransfers = viewModel.groupDirectTransfers(groupId, state.simplifyDebts, group.baseCurrency)
    val poolBalances = viewModel.groupPoolBalances(groupId)
    val poolTransfers = viewModel.groupPoolTransfers(groupId, group.baseCurrency)
    val memberNames = members.associate { it.userId to it.displayName }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var splitFilter by remember { mutableStateOf<SplitType?>(null) }
    var sourceFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Trip Pool, 2=Other Payments
    var settleTarget by remember { mutableStateOf<DebtTransfer?>(null) }
    var showAddMember by remember { mutableStateOf(false) }
    var showAddContribution by remember { mutableStateOf(false) }
    var showShareInvite by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val clipboard = LocalClipboardManager.current
    val inviteShareMessage = remember(group, members) {
        viewModel.buildInviteShareMessage(group, members)
    }
    val copiedMsg = stringResource(R.string.invite_copied_msg)

    val filteredExpenses = remember(expenses, searchQuery, splitFilter, sourceFilter) {
        expenses.filter { e ->
            val matchQuery = searchQuery.isBlank() || e.title.contains(searchQuery.trim(), ignoreCase = true)
            val matchType = splitFilter == null || e.splitType == splitFilter
            val isPool = viewModel.isPoolExpense(e)
            val matchSource = when (sourceFilter) {
                1 -> isPool
                2 -> !isPool
                else -> true
            }
            matchQuery && matchType && matchSource
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                title = {
                    Column {
                        Text(text = group.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = stringResource(R.string.group_invite_code, group.inviteCode),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showShareInvite = true }) {
                        Icon(Icons.Outlined.Share, contentDescription = stringResource(R.string.action_share))
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 0) {
                ExtendedFloatingActionButton(
                    onClick = { onAddExpense(groupId, false) },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_expense_title)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            } else if (selectedTab == 2) {
                ExtendedFloatingActionButton(
                    onClick = { showAddMember = true },
                    icon = { Icon(Icons.Outlined.PersonAdd, contentDescription = null) },
                    text = { Text(stringResource(R.string.group_add_member)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.group_tab_expenses)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.group_tab_balances)) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.group_tab_members)) }
                )
            }

            when (selectedTab) {
                0 -> GroupExpensesTab(
                    groupName = group.name,
                    currency = group.baseCurrency,
                    budgetGroup = group,
                    summary = summary,
                    poolSummary = poolSummary,
                    currentUserId = state.currentUser.id,
                    memberNames = memberNames,
                    expenses = filteredExpenses,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    sourceFilter = sourceFilter,
                    onSourceFilterChange = { sourceFilter = it },
                    splitFilter = splitFilter,
                    onFilterChange = { splitFilter = it },
                    onOpenExpense = onOpenExpense,
                    onAddExpense = { onAddExpense(groupId, false) },
                    onAddContribution = { showAddContribution = true },
                    onPayFromPool = { onAddExpense(groupId, true) }
                )
                1 -> GroupBalancesTab(
                    currency = group.baseCurrency,
                    simplifyEnabled = state.simplifyDebts,
                    onToggleSimplify = viewModel::toggleSimplifyDebts,
                    directTransfers = directTransfers,
                    directBalances = directBalances,
                    poolTransfers = poolTransfers,
                    poolBalances = poolBalances,
                    contributions = contributions,
                    memberNames = memberNames,
                    onSettleClick = { settleTarget = it },
                    onDeleteContribution = viewModel::deletePoolContribution
                )
                2 -> GroupMembersTab(
                    members = members,
                    currentUserId = state.currentUser.id,
                    onRemove = { userId -> viewModel.removeMemberFromGroup(groupId, userId) }
                )
            }
        }
    }

    settleTarget?.let { transfer ->
        val payeeUpi = members.firstOrNull { it.userId == transfer.toUserId }?.upiId
        val noUpiMsg = stringResource(R.string.no_upi_app_found)
        SettleUpDialog(
            transfer = transfer,
            payeeUpiId = payeeUpi,
            onDismiss = { settleTarget = null },
            onPayUpiApp = { amountMinor ->
                val amountStr = MoneyFormatter.minorToMajor(amountMinor).toPlainString()
                val uri = Uri.parse("upi://pay").buildUpon()
                    .appendQueryParameter("pa", payeeUpi.orEmpty())
                    .appendQueryParameter("pn", transfer.toName)
                    .appendQueryParameter("am", amountStr)
                    .appendQueryParameter("cu", transfer.currency)
                    .appendQueryParameter("tn", "SmartSplit settle: ${group.name}")
                    .build()
                val intent = Intent(Intent.ACTION_VIEW, uri)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                } else {
                    onMessage(noUpiMsg)
                }
            },
            onRecord = { amountMinor, method, note ->
                settleTarget = null
                viewModel.recordSettlement(
                    groupId = groupId,
                    fromUserId = transfer.fromUserId,
                    fromName = transfer.fromName,
                    toUserId = transfer.toUserId,
                    toName = transfer.toName,
                    amountMinor = amountMinor,
                    currency = transfer.currency,
                    method = method,
                    note = note
                )
            }
        )
    }

    if (showAddMember) {
        AddGroupMemberDialog(
            existingFriends = state.friends,
            alreadyMemberIds = members.map { it.userId }.toSet(),
            onDismiss = { showAddMember = false },
            onAddExisting = { friend ->
                showAddMember = false
                viewModel.addMemberToGroup(groupId, friend.displayName, friend.upiId, friend.friendUserId)
            },
            onAddNew = { name, upi ->
                showAddMember = false
                viewModel.addMemberToGroup(groupId, name, upi)
            }
        )
    }

    if (showAddContribution) {
        AddContributionDialog(
            members = members.filter { it.isActive && !it.isDeleted },
            currency = group.baseCurrency,
            onDismiss = { showAddContribution = false },
            onSave = { contributors, amountMinorEach, note ->
                showAddContribution = false
                viewModel.addPoolContribution(
                    groupId = groupId,
                    contributors = contributors,
                    amountMinorEach = amountMinorEach,
                    currency = group.baseCurrency,
                    note = note
                )
            }
        )
    }

    if (showShareInvite) {
        AlertDialog(
            onDismissRequest = { showShareInvite = false },
            title = { Text(stringResource(R.string.share_invite_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = group.inviteCode,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.share_invite_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(inviteShareMessage))
                                onMessage(copiedMsg)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.copy_invite_cta))
                        }
                        Button(
                            onClick = {
                                showShareInvite = false
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, inviteShareMessage)
                                }
                                context.startActivity(Intent.createChooser(intent, group.name))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.share_whatsapp_cta))
                        }
                    }
                    Button(
                        onClick = {
                            val syncMsg = viewModel.buildSyncShareMessage(groupId) ?: return@Button
                            showShareInvite = false
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, syncMsg)
                            }
                            context.startActivity(Intent.createChooser(intent, group.name))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.share_sync_cta))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showShareInvite = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.group_delete_confirm_title)) },
            text = { Text(stringResource(R.string.group_delete_confirm_body, group.name)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteGroup(groupId)
                    onGroupDeleted()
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
private fun GroupExpensesTab(
    groupName: String,
    currency: String,
    budgetGroup: com.example.smartsplit.domain.model.Group,
    summary: com.example.smartsplit.domain.model.GroupSummary,
    poolSummary: PoolSummary,
    currentUserId: String,
    memberNames: Map<String, String>,
    expenses: List<Expense>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    sourceFilter: Int,
    onSourceFilterChange: (Int) -> Unit,
    splitFilter: SplitType?,
    onFilterChange: (SplitType?) -> Unit,
    onOpenExpense: (String) -> Unit,
    onAddExpense: () -> Unit,
    onAddContribution: () -> Unit,
    onPayFromPool: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            BalanceHeroCard(summary = summary, currency = currency, title = groupName)
        }
        item {
            GroupBudgetCard(group = budgetGroup, spentMinor = summary.totalSpentMinor)
        }
        item {
            TripPoolCard(
                poolSummary = poolSummary,
                currency = currency,
                onAddContribution = onAddContribution,
                onPayFromPool = onPayFromPool
            )
        }
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.search_expenses_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = sourceFilter == 0,
                    onClick = { onSourceFilterChange(0) },
                    label = { Text(stringResource(R.string.filter_all)) }
                )
                FilterChip(
                    selected = sourceFilter == 1,
                    onClick = { onSourceFilterChange(1) },
                    label = { Text(stringResource(R.string.filter_pool)) }
                )
                FilterChip(
                    selected = sourceFilter == 2,
                    onClick = { onSourceFilterChange(2) },
                    label = { Text(stringResource(R.string.filter_personal)) }
                )
                SplitType.entries.forEach { type ->
                    FilterChip(
                        selected = splitFilter == type,
                        onClick = { onFilterChange(if (splitFilter == type) null else type) },
                        label = { Text(splitTypeLabel(type)) }
                    )
                }
            }
        }
        if (expenses.isEmpty()) {
            item {
                EmptyStateView(
                    title = stringResource(R.string.empty_expenses_title),
                    body = stringResource(R.string.empty_expenses_body),
                    ctaLabel = stringResource(R.string.add_expense_title),
                    onCtaClick = onAddExpense
                )
            }
        } else {
            items(expenses, key = { it.id }) { expense ->
                ExpenseRowCard(
                    expense = expense,
                    currentUserId = currentUserId,
                    memberNames = memberNames,
                    onClick = { onOpenExpense(expense.id) }
                )
            }
        }
    }
}

@Composable
private fun GroupBalancesTab(
    currency: String,
    simplifyEnabled: Boolean,
    onToggleSimplify: (Boolean) -> Unit,
    directTransfers: List<DebtTransfer>,
    directBalances: List<com.example.smartsplit.domain.model.BalanceEntry>,
    poolTransfers: List<DebtTransfer>,
    poolBalances: List<com.example.smartsplit.domain.model.BalanceEntry>,
    contributions: List<PoolContribution>,
    memberNames: Map<String, String>,
    onSettleClick: (DebtTransfer) -> Unit,
    onDeleteContribution: (String) -> Unit
) {
    val moneyColors = LocalMoneyColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ---- SECTION 1: OTHER PAYMENTS (DIRECT MEMBER-TO-MEMBER, SEPARATE FROM TRIP POOL) ----
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.direct_section_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.direct_section_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.simplify_debts_label), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.simplify_debts_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = simplifyEnabled, onCheckedChange = onToggleSimplify)
                }
            }
        }
        if (directTransfers.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = moneyColors.positive)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(stringResource(R.string.empty_direct_balances), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(directTransfers, key = { "direct_${it.fromUserId}_${it.toUserId}_${it.amountMinor}_$simplifyEnabled" }) { transfer ->
                TransferCard(transfer = transfer, onSettleClick = { onSettleClick(transfer) })
            }
        }
        if (directBalances.any { it.netBalanceMinor != 0L }) {
            items(directBalances, key = { "db_${it.userId}" }) { entry ->
                BalanceMemberRow(entry = entry, currency = currency)
            }
        }

        // ---- SECTION 2: TRIP POOL ONLY (SEPARATE FROM OTHER PAYMENTS) ----
        item {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(stringResource(R.string.pool_section_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.pool_section_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (poolTransfers.isEmpty() && poolBalances.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = moneyColors.positive)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(stringResource(R.string.empty_balances_body), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(poolTransfers, key = { "pool_${it.fromUserId}_${it.toUserId}_${it.amountMinor}" }) { transfer ->
                TransferCard(transfer = transfer, onSettleClick = { onSettleClick(transfer) })
            }
            items(poolBalances, key = { "pb_${it.userId}" }) { entry ->
                BalanceMemberRow(entry = entry, currency = currency)
            }
        }

        if (contributions.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.trip_pool_contributions_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(contributions, key = { it.id }) { contribution ->
                val contributorName = memberNames[contribution.userId] ?: contribution.userId
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        ParticipantAvatar(contributorName)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contributorName, style = MaterialTheme.typography.titleMedium)
                            if (!contribution.note.isNullOrBlank()) {
                                Text(
                                    contribution.note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = MoneyFormatter.format(contribution.amountMinor, contribution.currency),
                            style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                            color = moneyColors.positive
                        )
                        IconButton(onClick = { onDeleteContribution(contribution.id) }) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_contribution),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferCard(transfer: DebtTransfer, onSettleClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(transfer.fromName, style = MaterialTheme.typography.titleMedium)
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp).size(16.dp)
                    )
                    Text(transfer.toName, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = MoneyFormatter.format(transfer.amountMinor, transfer.currency),
                    style = MoneyNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleLarge.fontSize,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Button(onClick = onSettleClick) {
                Text(stringResource(R.string.settle_up_cta))
            }
        }
    }
}

@Composable
private fun BalanceMemberRow(entry: com.example.smartsplit.domain.model.BalanceEntry, currency: String) {
    val moneyColors = LocalMoneyColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            ParticipantAvatar(entry.displayName)
            Spacer(modifier = Modifier.width(12.dp))
            Text(entry.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                text = MoneyFormatter.format(entry.netBalanceMinor, currency, showSign = true),
                style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                color = when {
                    entry.netBalanceMinor > 0L -> moneyColors.positive
                    entry.netBalanceMinor < 0L -> moneyColors.negative
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun GroupMembersTab(
    members: List<GroupMember>,
    currentUserId: String,
    onRemove: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(members, key = { it.userId }) { member ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ParticipantAvatar(member.displayName)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                        val roleText = if (member.role == MemberRole.ADMIN) {
                            stringResource(R.string.role_admin)
                        } else {
                            stringResource(R.string.role_member)
                        }
                        val status = if (!member.isActive) " · ${stringResource(R.string.member_removed_badge)}" else ""
                        Text(
                            text = "$roleText$status",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (member.isActive && member.userId != currentUserId) {
                        IconButton(onClick = { onRemove(member.userId) }) {
                            Icon(
                                Icons.Outlined.PersonRemove,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettleUpDialog(
    transfer: DebtTransfer,
    payeeUpiId: String?,
    onDismiss: () -> Unit,
    onPayUpiApp: (Long) -> Unit,
    onRecord: (Long, PaymentMethod, String?) -> Unit
) {
    var amountText by remember { mutableStateOf(MoneyFormatter.minorToMajor(transfer.amountMinor).toPlainString()) }
    var note by remember { mutableStateOf("") }
    val amountMinor = MoneyFormatter.parseMajorToMinor(amountText) ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${transfer.fromName} → ${transfer.toName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }.take(10) },
                    label = { Text(stringResource(R.string.settle_amount_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.settle_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!payeeUpiId.isNullOrBlank() && amountMinor > 0L) {
                    OutlinedButton(
                        onClick = { onPayUpiApp(amountMinor) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.action_pay_upi))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRecord(amountMinor, PaymentMethod.CASH, note) },
                        enabled = amountMinor > 0L,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_record_cash))
                    }
                    Button(
                        onClick = { onRecord(amountMinor, PaymentMethod.UPI, note) },
                        enabled = amountMinor > 0L,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.action_record_upi))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun AddContributionDialog(
    members: List<GroupMember>,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (contributors: List<GroupMember>, amountMinorEach: Long, note: String?) -> Unit
) {
    var allMembersSelected by remember { mutableStateOf(false) }
    var selectedUserId by remember { mutableStateOf(members.firstOrNull()?.userId.orEmpty()) }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val amountMinorEach = MoneyFormatter.parseMajorToMinor(amountText) ?: 0L
    val targetContributors = if (allMembersSelected) members else members.filter { it.userId == selectedUserId }
    val totalAdded = amountMinorEach * targetContributors.size

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.trip_pool_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.trip_pool_who_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = allMembersSelected,
                        onClick = { allMembersSelected = true },
                        label = { Text(stringResource(R.string.trip_pool_all_members)) }
                    )
                    members.forEach { member ->
                        FilterChip(
                            selected = !allMembersSelected && selectedUserId == member.userId,
                            onClick = {
                                allMembersSelected = false
                                selectedUserId = member.userId
                            },
                            label = { Text(member.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }.take(10) },
                    label = {
                        Text(
                            if (allMembersSelected) {
                                "${stringResource(R.string.trip_pool_amount_each_label)} (${MoneyFormatter.symbolFor(currency)})"
                            } else {
                                "${stringResource(R.string.trip_pool_amount_label)} (${MoneyFormatter.symbolFor(currency)})"
                            }
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (allMembersSelected && amountMinorEach > 0L && members.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.trip_pool_total_preview,
                            MoneyFormatter.format(totalAdded, currency)
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.trip_pool_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(targetContributors, amountMinorEach, note) },
                enabled = amountMinorEach > 0L && targetContributors.isNotEmpty()
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun AddGroupMemberDialog(
    existingFriends: List<Friend>,
    alreadyMemberIds: Set<String>,
    onDismiss: () -> Unit,
    onAddExisting: (Friend) -> Unit,
    onAddNew: (String, String?) -> Unit
) {
    val availableFriends = existingFriends.filter { it.friendUserId !in alreadyMemberIds }
    var name by remember { mutableStateOf("") }
    var upi by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.group_add_member)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (availableFriends.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableFriends.forEach { friend ->
                            FilterChip(
                                selected = false,
                                onClick = { onAddExisting(friend) },
                                label = { Text("+ ${friend.displayName}") }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.friend_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = upi,
                    onValueChange = { upi = it },
                    label = { Text(stringResource(R.string.friend_upi_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAddNew(name, upi) },
                enabled = name.trim().isNotEmpty()
            ) {
                Text(stringResource(R.string.action_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
