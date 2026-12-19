package com.example.smartsplit.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.smartsplit.R
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.ui.components.GroupListCard
import com.example.smartsplit.ui.components.SyncStatusBadge
import com.example.smartsplit.ui.viewmodel.AppUiState

private val SUPPORTED_CURRENCIES = listOf("INR", "USD", "EUR", "GBP", "AED")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(
    state: AppUiState,
    initialInviteCode: String? = null,
    onOpenGroup: (String) -> Unit,
    onCreateGroup: (name: String, currency: String, budgetText: String, selectedFriends: List<Friend>, extraNames: List<String>) -> Unit,
    onJoinByCode: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var prefillCode by remember { mutableStateOf("") }

    LaunchedEffect(initialInviteCode) {
        if (!initialInviteCode.isNullOrBlank()) {
            prefillCode = initialInviteCode.uppercase()
            showJoinDialog = true
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Text(
                        text = stringResource(R.string.nav_groups),
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                actions = {
                    TextButton(onClick = { prefillCode = ""; showJoinDialog = true }) {
                        Icon(Icons.Outlined.Key, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.join_with_code_cta))
                    }
                    SyncStatusBadge(pendingCount = state.pendingSyncCount)
                    Spacer(modifier = Modifier.width(8.dp))
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_trip_cta)) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        if (state.groupCards.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.app_banner),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(MaterialTheme.shapes.large)
                )
                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = stringResource(R.string.empty_groups_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.empty_groups_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showCreateDialog = true }) {
                        Text(stringResource(R.string.empty_groups_cta))
                    }
                    OutlinedButton(onClick = { prefillCode = ""; showJoinDialog = true }) {
                        Text(stringResource(R.string.join_with_code_cta))
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.groupCards, key = { it.group.id }) { card ->
                    GroupListCard(
                        group = card.group,
                        memberCount = card.memberCount,
                        yourNetMinor = card.yourNetMinor,
                        totalSpentMinor = card.totalSpentMinor,
                        onClick = { onOpenGroup(card.group.id) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateGroupDialog(
            friends = state.friends,
            defaultCurrency = state.currentUser.defaultCurrency,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, currency, budget, selectedFriends, extraNames ->
                showCreateDialog = false
                onCreateGroup(name, currency, budget, selectedFriends, extraNames)
            }
        )
    }

    if (showJoinDialog) {
        JoinGroupCodeDialog(
            initialCode = prefillCode,
            onDismiss = { showJoinDialog = false },
            onJoin = { code ->
                showJoinDialog = false
                onJoinByCode(code)
            }
        )
    }
}

@Composable
private fun JoinGroupCodeDialog(
    initialCode: String,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var code by remember(initialCode) { mutableStateOf(initialCode) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.join_group_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.join_code_helper),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(stringResource(R.string.join_code_label)) },
                    placeholder = { Text(stringResource(R.string.join_code_hint)) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) code = pasted
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_paste))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onJoin(code) },
                enabled = code.trim().length >= 4
            ) {
                Text(stringResource(R.string.action_join))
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
private fun CreateGroupDialog(
    friends: List<Friend>,
    defaultCurrency: String,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, List<Friend>, List<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf(defaultCurrency.ifBlank { "INR" }) }
    var budgetText by remember { mutableStateOf("") }
    var quickMemberName by remember { mutableStateOf("") }
    val selectedFriendIds = remember { mutableStateListOf<String>() }
    val extraMembers = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.create_group_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.group_name_label)) },
                    placeholder = { Text(stringResource(R.string.group_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.group_currency_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SUPPORTED_CURRENCIES.forEach { code ->
                        FilterChip(
                            selected = currency == code,
                            onClick = { currency = code },
                            label = { Text(code) }
                        )
                    }
                }

                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { budgetText = it.filter { c -> c.isDigit() || c == '.' }.take(10) },
                    label = { Text(stringResource(R.string.group_budget_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.group_members_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (friends.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        friends.forEach { friend ->
                            val selected = friend.id in selectedFriendIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (selected) selectedFriendIds.remove(friend.id)
                                    else selectedFriendIds.add(friend.id)
                                },
                                label = { Text(friend.displayName) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.group_no_friends_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = quickMemberName,
                        onValueChange = { quickMemberName = it },
                        placeholder = { Text(stringResource(R.string.group_quick_member_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = {
                            val trimmed = quickMemberName.trim()
                            if (trimmed.isNotEmpty()) {
                                extraMembers.add(trimmed)
                                quickMemberName = ""
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_add))
                    }
                }

                if (extraMembers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        extraMembers.forEachIndexed { idx, memberName ->
                            InputChip(
                                selected = true,
                                onClick = { extraMembers.removeAt(idx) },
                                label = { Text(memberName) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { extraMembers.removeAt(idx) },
                                        modifier = Modifier.height(18.dp).width(18.dp)
                                    ) {
                                        Icon(Icons.Outlined.Close, contentDescription = null)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val pickedFriends = friends.filter { it.id in selectedFriendIds }
                    onCreate(name, currency, budgetText, pickedFriends, extraMembers.toList())
                },
                enabled = name.trim().isNotEmpty()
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
