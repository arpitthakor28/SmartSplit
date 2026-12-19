package com.example.smartsplit.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.smartsplit.R
import com.example.smartsplit.domain.model.AppResult
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.TRIP_POOL_USER_ID
import com.example.smartsplit.domain.split.LineItemInput
import com.example.smartsplit.domain.split.SplitInput
import com.example.smartsplit.domain.usecase.AddExpenseUseCase
import com.example.smartsplit.ui.components.ParticipantAvatar
import com.example.smartsplit.ui.components.splitTypeLabel
import com.example.smartsplit.ui.theme.LocalMoneyColors
import com.example.smartsplit.ui.theme.MoneyNumericStyle
import com.example.smartsplit.ui.viewmodel.AppUiState
import com.example.smartsplit.ui.viewmodel.SmartSplitViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

private data class EditableItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val amountText: String = "",
    val assignees: Set<String> = emptySet()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(
    groupId: String,
    initialPayFromPool: Boolean = false,
    state: AppUiState,
    viewModel: SmartSplitViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val group = state.groups.firstOrNull { it.id == groupId }
    if (group == null) {
        onBack()
        return
    }
    val activeMembers = state.membersFor(groupId).filter { it.isActive && !it.isDeleted }
    val memberNames = activeMembers.associate { it.userId to it.displayName }
    val poolSummary = viewModel.groupPoolSummary(groupId)
    val moneyColors = LocalMoneyColors.current

    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.FOOD) }
    var splitType by remember { mutableStateOf(SplitType.EQUAL) }
    var payFromPool by remember { mutableStateOf(initialPayFromPool) }
    var multiPayer by remember { mutableStateOf(false) }
    var singlePayerId by remember {
        mutableStateOf(
            activeMembers.firstOrNull { it.userId == state.currentUser.id }?.userId
                ?: activeMembers.firstOrNull()?.userId.orEmpty()
        )
    }

    val selectedParticipantIds = remember(groupId) {
        mutableStateListOf<String>().apply { addAll(activeMembers.map { it.userId }) }
    }
    val payerInputs = remember { mutableStateMapOf<String, String>() }
    val exactInputs = remember { mutableStateMapOf<String, String>() }
    val percentInputs = remember { mutableStateMapOf<String, String>() }
    val shareInputs = remember {
        mutableStateMapOf<String, String>().apply {
            activeMembers.forEach { put(it.userId, "1") }
        }
    }
    val itemsList = remember {
        mutableStateListOf(
            EditableItem(
                name = "",
                amountText = "",
                assignees = activeMembers.map { it.userId }.toSet()
            )
        )
    }
    var taxText by remember { mutableStateOf("") }
    var tipText by remember { mutableStateOf("") }
    var serviceText by remember { mutableStateOf("") }
    var submitError by remember { mutableStateOf<String?>(null) }

    val participants = activeMembers.map { it.userId }.filter { it in selectedParticipantIds }

    val taxMinor = MoneyFormatter.parseMajorToMinor(taxText) ?: 0L
    val tipMinor = MoneyFormatter.parseMajorToMinor(tipText) ?: 0L
    val serviceMinor = MoneyFormatter.parseMajorToMinor(serviceText) ?: 0L

    val lineItemInputs = itemsList.map { item ->
        LineItemInput(
            id = item.id,
            name = item.name.trim().ifEmpty { "Item" },
            amountMinor = MoneyFormatter.parseMajorToMinor(item.amountText) ?: 0L,
            assigneeUserIds = item.assignees.filter { it in participants }
        )
    }

    val effectiveTotalMinor = if (splitType == SplitType.ITEMIZED) {
        lineItemInputs.sumOf { it.amountMinor } + taxMinor + tipMinor + serviceMinor
    } else {
        MoneyFormatter.parseMajorToMinor(amountText) ?: 0L
    }

    val payers = when {
        payFromPool -> listOf(ExpensePayer(userId = TRIP_POOL_USER_ID, paidMinor = effectiveTotalMinor))
        multiPayer -> activeMembers.mapNotNull { member ->
            val paid = MoneyFormatter.parseMajorToMinor(payerInputs[member.userId].orEmpty()) ?: 0L
            if (paid > 0L) ExpensePayer(userId = member.userId, paidMinor = paid) else null
        }
        else -> {
            if (singlePayerId.isNotEmpty() && effectiveTotalMinor >= 0L) {
                listOf(ExpensePayer(userId = singlePayerId, paidMinor = effectiveTotalMinor))
            } else emptyList()
        }
    }

    val payerRemainingMinor = effectiveTotalMinor - payers.sumOf { it.paidMinor }

    val exactMap = participants.associateWith { id ->
        MoneyFormatter.parseMajorToMinor(exactInputs[id].orEmpty()) ?: 0L
    }
    val exactRemainingMinor = effectiveTotalMinor - exactMap.values.sum()

    val percentMap = participants.associateWith { id ->
        runCatching { BigDecimal(percentInputs[id].orEmpty().ifBlank { "0" }) }.getOrDefault(BigDecimal.ZERO)
    }
    val percentRemaining = BigDecimal("100").subtract(
        percentMap.values.fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }
    )

    val sharesMap = participants.associateWith { id ->
        runCatching { BigDecimal(shareInputs[id].orEmpty().ifBlank { "0" }) }.getOrDefault(BigDecimal.ZERO)
    }
    val totalShares = sharesMap.values.fold(BigDecimal.ZERO) { acc, v -> acc.add(v) }

    val splitInput = SplitInput(
        totalMinor = effectiveTotalMinor,
        participants = participants,
        payers = payers,
        exactAmountsMinor = exactMap,
        percentages = percentMap,
        shares = sharesMap,
        items = lineItemInputs,
        taxMinor = taxMinor,
        tipMinor = tipMinor,
        serviceChargeMinor = serviceMinor
    )

    val livePreviewResult = viewModel.calculateSplitUseCase(splitType, splitInput)
    val previewSharesMap = (livePreviewResult as? AppResult.Success)?.data
        ?.associate { it.userId to it.owedMinor }
        .orEmpty()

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
                title = { Text(stringResource(R.string.add_expense_title)) }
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
            // Title & Amount
            item {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; submitError = null },
                    label = { Text(stringResource(R.string.expense_title_label)) },
                    placeholder = { Text(stringResource(R.string.expense_title_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (splitType != SplitType.ITEMIZED) {
                item {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = sanitizeDecimal(it); submitError = null },
                        label = { Text("${stringResource(R.string.expense_amount_label)} (${MoneyFormatter.symbolFor(group.baseCurrency)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Category
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.expense_category_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExpenseCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }
            }

            // Paid By (Single / Multiple payers)
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                stringResource(R.string.expense_payer_label),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                stringResource(R.string.multiple_payers_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Switch(
                                checked = multiPayer,
                                onCheckedChange = {
                                    multiPayer = it
                                    if (it) payFromPool = false
                                }
                            )
                        }

                        // Dedicated "Pay from Trip Pool" button (no bracketed text)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilterChip(
                                selected = payFromPool,
                                onClick = {
                                    payFromPool = !payFromPool
                                    if (payFromPool) multiPayer = false
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Outlined.AccountBalanceWallet,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text(stringResource(R.string.trip_pool_use_button)) }
                            )
                            Text(
                                text = stringResource(
                                    R.string.trip_pool_available_hint,
                                    MoneyFormatter.format(poolSummary.remainingMinor, group.baseCurrency)
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (payFromPool) {
                            if (effectiveTotalMinor > poolSummary.remainingMinor) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = moneyColors.negativeContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = moneyColors.negative,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(
                                                R.string.trip_pool_insufficient_warn,
                                                MoneyFormatter.format(poolSummary.remainingMinor, group.baseCurrency),
                                                MoneyFormatter.format(effectiveTotalMinor - poolSummary.remainingMinor, group.baseCurrency)
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = moneyColors.negative
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.direct_payment_note),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (payFromPool) {
                            Text(
                                text = "Paid entirely from Trip Pool. No individual payer input needed.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (!multiPayer) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeMembers.forEach { member ->
                                    FilterChip(
                                        selected = singlePayerId == member.userId,
                                        onClick = { singlePayerId = member.userId },
                                        label = { Text(member.displayName) }
                                    )
                                }
                            }
                        } else {
                            activeMembers.forEach { member ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(member.displayName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                    OutlinedTextField(
                                        value = payerInputs[member.userId].orEmpty(),
                                        onValueChange = { payerInputs[member.userId] = sanitizeDecimal(it) },
                                        label = { Text(MoneyFormatter.symbolFor(group.baseCurrency)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                            }
                            if (payerRemainingMinor != 0L) {
                                Text(
                                    text = stringResource(
                                        R.string.payer_remaining_label,
                                        MoneyFormatter.format(payerRemainingMinor, group.baseCurrency)
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = moneyColors.negative
                                )
                            }
                        }
                    }
                }
            }

            // Participants
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.participants_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeMembers.forEach { member ->
                            val selected = member.userId in selectedParticipantIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (selected && selectedParticipantIds.size > 1) {
                                        selectedParticipantIds.remove(member.userId)
                                    } else if (!selected) {
                                        selectedParticipantIds.add(member.userId)
                                        if (shareInputs[member.userId].isNullOrBlank()) {
                                            shareInputs[member.userId] = "1"
                                        }
                                    }
                                },
                                label = { Text(member.displayName) }
                            )
                        }
                    }
                }
            }

            // Split Type Selector (5 useful types)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.split_type_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SplitType.entries.forEach { type ->
                            FilterChip(
                                selected = splitType == type,
                                onClick = { splitType = type; submitError = null },
                                label = { Text(splitTypeLabel(type)) }
                            )
                        }
                    }
                }
            }

            // Dynamic Editable Split Editor
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (splitType) {
                            SplitType.EQUAL -> {
                                Text(
                                    stringResource(R.string.split_even_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                participants.forEach { userId ->
                                    val name = memberNames[userId] ?: userId
                                    val owed = previewSharesMap[userId] ?: 0L
                                    SplitPreviewRow(name = name, value = MoneyFormatter.format(owed, group.baseCurrency))
                                }
                            }

                            SplitType.EXACT -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (exactRemainingMinor == 0L) {
                                            stringResource(R.string.exact_match_ok)
                                        } else {
                                            stringResource(
                                                R.string.remaining_amount_label,
                                                MoneyFormatter.format(exactRemainingMinor, group.baseCurrency)
                                            )
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (exactRemainingMinor == 0L) moneyColors.positive else moneyColors.negative
                                    )
                                    if (exactRemainingMinor > 0L && participants.isNotEmpty()) {
                                        TextButton(onClick = {
                                            val targetId = participants.firstOrNull {
                                                (MoneyFormatter.parseMajorToMinor(exactInputs[it].orEmpty()) ?: 0L) == 0L
                                            } ?: participants.last()
                                            val current = MoneyFormatter.parseMajorToMinor(exactInputs[targetId].orEmpty()) ?: 0L
                                            exactInputs[targetId] = MoneyFormatter.minorToMajor(current + exactRemainingMinor).toPlainString()
                                        }) {
                                            Text(stringResource(R.string.split_auto_balance))
                                        }
                                    }
                                }
                                participants.forEach { userId ->
                                    val name = memberNames[userId] ?: userId
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ParticipantAvatar(name)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                        OutlinedTextField(
                                            value = exactInputs[userId].orEmpty(),
                                            onValueChange = { exactInputs[userId] = sanitizeDecimal(it) },
                                            label = { Text(stringResource(R.string.exact_input_label)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.width(125.dp)
                                        )
                                    }
                                }
                            }

                            SplitType.PERCENTAGE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val matched = percentRemaining.abs() <= BigDecimal("0.001")
                                    Text(
                                        text = if (matched) {
                                            stringResource(R.string.percent_match_ok)
                                        } else {
                                            stringResource(
                                                R.string.remaining_percent_label,
                                                percentRemaining.stripTrailingZeros().toPlainString()
                                            )
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (matched) moneyColors.positive else moneyColors.negative
                                    )
                                    if (percentRemaining.signum() > 0 && participants.isNotEmpty()) {
                                        TextButton(onClick = {
                                            val targetId = participants.firstOrNull {
                                                percentInputs[it].isNullOrBlank()
                                            } ?: participants.last()
                                            val current = runCatching {
                                                BigDecimal(percentInputs[targetId].orEmpty().ifBlank { "0" })
                                            }.getOrDefault(BigDecimal.ZERO)
                                            percentInputs[targetId] = current.add(percentRemaining)
                                                .setScale(2, RoundingMode.HALF_UP)
                                                .stripTrailingZeros()
                                                .toPlainString()
                                        }) {
                                            Text(stringResource(R.string.split_auto_balance))
                                        }
                                    }
                                }
                                participants.forEach { userId ->
                                    val name = memberNames[userId] ?: userId
                                    val preview = previewSharesMap[userId]
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ParticipantAvatar(name)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(name, style = MaterialTheme.typography.bodyLarge)
                                            if (preview != null) {
                                                Text(
                                                    MoneyFormatter.format(preview, group.baseCurrency),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = percentInputs[userId].orEmpty(),
                                            onValueChange = { percentInputs[userId] = sanitizeDecimal(it, maxLen = 6) },
                                            label = { Text(stringResource(R.string.percent_input_label)) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.width(100.dp)
                                        )
                                    }
                                }
                            }

                            SplitType.SHARES -> {
                                Text(
                                    text = stringResource(
                                        R.string.shares_total_label,
                                        totalShares.stripTrailingZeros().toPlainString()
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                participants.forEach { userId ->
                                    val name = memberNames[userId] ?: userId
                                    val preview = previewSharesMap[userId] ?: 0L
                                    val currentWeight = runCatching {
                                        BigDecimal(shareInputs[userId].orEmpty().ifBlank { "0" })
                                    }.getOrDefault(BigDecimal.ZERO)

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ParticipantAvatar(name)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(name, style = MaterialTheme.typography.bodyLarge)
                                            Text(
                                                MoneyFormatter.format(preview, group.baseCurrency),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(onClick = {
                                            val next = currentWeight.subtract(BigDecimal.ONE).max(BigDecimal.ZERO)
                                            shareInputs[userId] = next.stripTrailingZeros().toPlainString()
                                        }) {
                                            Icon(Icons.Outlined.Remove, contentDescription = null)
                                        }
                                        OutlinedTextField(
                                            value = shareInputs[userId].orEmpty(),
                                            onValueChange = { shareInputs[userId] = sanitizeDecimal(it, maxLen = 5) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.width(64.dp)
                                        )
                                        IconButton(onClick = {
                                            val next = currentWeight.add(BigDecimal.ONE)
                                            shareInputs[userId] = next.stripTrailingZeros().toPlainString()
                                        }) {
                                            Icon(Icons.Outlined.Add, contentDescription = null)
                                        }
                                    }
                                }
                            }

                            SplitType.ITEMIZED -> {
                                itemsList.forEachIndexed { idx, item ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedTextField(
                                                    value = item.name,
                                                    onValueChange = { itemsList[idx] = item.copy(name = it) },
                                                    placeholder = { Text(stringResource(R.string.item_name_hint)) },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                OutlinedTextField(
                                                    value = item.amountText,
                                                    onValueChange = { itemsList[idx] = item.copy(amountText = sanitizeDecimal(it)) },
                                                    placeholder = { Text(stringResource(R.string.item_amount_hint)) },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    singleLine = true,
                                                    modifier = Modifier.width(100.dp)
                                                )
                                                if (itemsList.size > 1) {
                                                    IconButton(onClick = { itemsList.removeAt(idx) }) {
                                                        Icon(
                                                            Icons.Outlined.Close,
                                                            contentDescription = stringResource(R.string.cd_remove_item)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                stringResource(R.string.items_assigned_to),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                participants.forEach { userId ->
                                                    val assigned = userId in item.assignees
                                                    FilterChip(
                                                        selected = assigned,
                                                        onClick = {
                                                            val next = item.assignees.toMutableSet()
                                                            if (assigned) next.remove(userId) else next.add(userId)
                                                            itemsList[idx] = item.copy(assignees = next)
                                                        },
                                                        label = { Text(memberNames[userId] ?: userId) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        itemsList.add(EditableItem(assignees = participants.toSet()))
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.item_add_cta))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = taxText,
                                        onValueChange = { taxText = sanitizeDecimal(it) },
                                        label = { Text(stringResource(R.string.tax_label)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = tipText,
                                        onValueChange = { tipText = sanitizeDecimal(it) },
                                        label = { Text(stringResource(R.string.tip_label)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = serviceText,
                                        onValueChange = { serviceText = sanitizeDecimal(it) },
                                        label = { Text(stringResource(R.string.service_charge_label)) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (previewSharesMap.isNotEmpty()) {
                                    HorizontalDivider()
                                    participants.forEach { userId ->
                                        SplitPreviewRow(
                                            name = memberNames[userId] ?: userId,
                                            value = MoneyFormatter.format(previewSharesMap[userId] ?: 0L, group.baseCurrency)
                                        )
                                    }
                                }
                            }
                        }

                        // Live Conservation Banner
                        when (livePreviewResult) {
                            is AppResult.Success -> Surface(
                                shape = MaterialTheme.shapes.small,
                                color = moneyColors.positiveContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = moneyColors.positive, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.conservation_ok,
                                            MoneyFormatter.format(livePreviewResult.data.sumOf { it.owedMinor }, group.baseCurrency)
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = moneyColors.positive
                                    )
                                }
                            }
                            is AppResult.Failure -> Surface(
                                shape = MaterialTheme.shapes.small,
                                color = moneyColors.negativeContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = moneyColors.negative, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = livePreviewResult.error.message,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = moneyColors.negative
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Notes
            item {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.expense_notes_label)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (submitError != null) {
                item {
                    Text(submitError.orEmpty(), color = moneyColors.negative, style = MaterialTheme.typography.bodyMedium)
                }
            }

            item {
                Button(
                    onClick = {
                        viewModel.saveExpense(
                            params = AddExpenseUseCase.Params(
                                groupId = groupId,
                                title = title,
                                amountMinor = effectiveTotalMinor,
                                currency = group.baseCurrency,
                                category = category,
                                splitType = splitType,
                                notes = notes,
                                createdBy = state.currentUser.id,
                                splitInput = splitInput
                            ),
                            onSuccess = onSaved,
                            onError = { submitError = it }
                        )
                    },
                    enabled = !state.isBusy && title.trim().isNotEmpty() && livePreviewResult is AppResult.Success && payerRemainingMinor == 0L,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(stringResource(R.string.save_expense_cta))
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SplitPreviewRow(name: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ParticipantAvatar(name)
        Spacer(modifier = Modifier.width(10.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private fun sanitizeDecimal(input: String, maxLen: Int = 10): String {
    var seenDot = false
    return buildString {
        for (c in input) {
            if (length >= maxLen) break
            if (c.isDigit()) append(c)
            else if (c == '.' && !seenDot) {
                seenDot = true
                append(c)
            }
        }
    }
}
