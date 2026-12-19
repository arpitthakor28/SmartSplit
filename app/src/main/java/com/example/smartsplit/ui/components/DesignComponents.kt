package com.example.smartsplit.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hotel
import androidx.compose.material.icons.outlined.LocalActivity
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smartsplit.R
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupSummary
import com.example.smartsplit.domain.model.MoneyFormatter
import com.example.smartsplit.domain.model.PoolSummary
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.model.TRIP_POOL_USER_ID
import com.example.smartsplit.ui.theme.LocalMoneyColors
import com.example.smartsplit.ui.theme.MoneyNumericStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BalanceHeroCard(
    summary: GroupSummary,
    currency: String,
    title: String,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val gradient = Brush.linearGradient(colors = listOf(primary, primary.copy(alpha = 0.84f)))
    val onHero = MaterialTheme.colorScheme.onPrimary

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .background(gradient)
                .padding(20.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = onHero.copy(alpha = 0.92f)
                    )
                    SyncStatusBadge(pendingCount = summary.pendingSyncCount, onDark = true)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when {
                        summary.yourNetBalanceMinor > 0L -> stringResource(R.string.others_owe_you)
                        summary.yourNetBalanceMinor < 0L -> stringResource(R.string.you_owe_others)
                        else -> stringResource(R.string.all_settled_up)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = onHero.copy(alpha = 0.82f)
                )
                Text(
                    text = MoneyFormatter.format(kotlin.math.abs(summary.yourNetBalanceMinor), currency),
                    style = MaterialTheme.typography.displayMedium,
                    color = onHero
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(onHero.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HeroMetric(stringResource(R.string.total_spent), MoneyFormatter.format(summary.totalSpentMinor, currency), onHero)
                    HeroMetric(stringResource(R.string.you_paid), MoneyFormatter.format(summary.yourPaidMinor, currency), onHero)
                    HeroMetric(stringResource(R.string.your_share), MoneyFormatter.format(summary.yourShareMinor, currency), onHero)
                }
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, color: Color) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = color.copy(alpha = 0.8f))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
            color = color
        )
    }
}

@Composable
fun SyncStatusBadge(pendingCount: Int, onDark: Boolean = false) {
    val label = if (pendingCount > 0) {
        stringResource(R.string.sync_pending_count, pendingCount)
    } else {
        stringResource(R.string.sync_offline_ready)
    }
    val icon = if (pendingCount > 0) Icons.Outlined.CloudUpload else Icons.Outlined.CloudDone
    val cd = stringResource(R.string.cd_sync_status)
    val bg = if (onDark) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (onDark) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = bg,
        modifier = Modifier.semantics { contentDescription = "$cd: $label" }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}

@Composable
fun GroupListCard(
    group: Group,
    memberCount: Int,
    yourNetMinor: Long,
    totalSpentMinor: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moneyColors = LocalMoneyColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.Group,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${stringResource(R.string.members_count, memberCount)} · ${group.baseCurrency} · ${MoneyFormatter.format(totalSpentMinor, group.baseCurrency)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = when {
                        yourNetMinor > 0L -> stringResource(R.string.others_owe_you)
                        yourNetMinor < 0L -> stringResource(R.string.you_owe_others)
                        else -> stringResource(R.string.all_settled_up)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = MoneyFormatter.format(kotlin.math.abs(yourNetMinor), group.baseCurrency),
                    style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = when {
                        yourNetMinor > 0L -> moneyColors.positive
                        yourNetMinor < 0L -> moneyColors.negative
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
fun TripPoolCard(
    poolSummary: PoolSummary,
    currency: String,
    onAddContribution: () -> Unit,
    onPayFromPool: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moneyColors = LocalMoneyColors.current
    val isOverdrawn = poolSummary.remainingMinor < 0L

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Outlined.AccountBalanceWallet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.trip_pool_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (isOverdrawn) {
                            stringResource(
                                R.string.trip_pool_overdrawn,
                                MoneyFormatter.format(-poolSummary.remainingMinor, currency)
                            )
                        } else {
                            stringResource(R.string.trip_pool_remaining)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isOverdrawn) moneyColors.negative else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = MoneyFormatter.format(poolSummary.remainingMinor, currency),
                    style = MoneyNumericStyle.copy(
                        fontSize = MaterialTheme.typography.titleLarge.fontSize,
                        fontWeight = FontWeight.Bold
                    ),
                    color = when {
                        isOverdrawn -> moneyColors.negative
                        poolSummary.remainingMinor > 0L -> moneyColors.positive
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (poolSummary.contributionCount > 0 || poolSummary.totalSpentFromPoolMinor > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${stringResource(R.string.trip_pool_contributed)}: ${MoneyFormatter.format(poolSummary.totalContributedMinor, currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${stringResource(R.string.trip_pool_spent)}: ${MoneyFormatter.format(poolSummary.totalSpentFromPoolMinor, currency)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.trip_pool_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAddContribution,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.trip_pool_add_cta), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onPayFromPool,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.trip_pool_spend_cta), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun GroupBudgetCard(
    group: Group,
    spentMinor: Long,
    modifier: Modifier = Modifier
) {
    val budget = group.budgetMinor ?: return
    if (budget <= 0L) return
    val moneyColors = LocalMoneyColors.current
    val ratio = (spentMinor.toFloat() / budget.toFloat()).coerceIn(0f, 1f)
    val isOver = spentMinor > budget

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.budget_progress,
                        MoneyFormatter.format(spentMinor, group.baseCurrency),
                        MoneyFormatter.format(budget, group.baseCurrency)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isOver) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = moneyColors.negative,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                R.string.budget_exceeded,
                                MoneyFormatter.format(spentMinor - budget, group.baseCurrency)
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = moneyColors.negative
                        )
                    }
                } else {
                    Text(
                        text = "${(ratio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.extraLarge),
                color = if (isOver) moneyColors.negative else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun ExpenseRowCard(
    expense: Expense,
    currentUserId: String,
    memberNames: Map<String, String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moneyColors = LocalMoneyColors.current
    val isPool = expense.payers.any { it.userId == TRIP_POOL_USER_ID }
    val yourPaid = expense.payers.filter { it.userId == currentUserId }.sumOf { it.paidMinor }
    val yourOwed = expense.splits.filter { it.userId == currentUserId }.sumOf { it.owedMinor }
    val yourImpact = yourPaid - yourOwed
    val dateText = SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(expense.dateMillis))
    val tripPoolLabel = stringResource(R.string.paid_by_trip_pool_badge)
    val payerLabel = when {
        expense.payers.size > 1 -> stringResource(R.string.paid_by_multiple, expense.payers.size)
        expense.payers.size == 1 -> {
            val payerId = expense.payers.first().userId
            val displayPayer = if (payerId == TRIP_POOL_USER_ID) tripPoolLabel else (memberNames[payerId] ?: payerId)
            stringResource(R.string.paid_by_format, displayPayer)
        }
        else -> ""
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(
                        if (isPool) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(expense.category),
                    contentDescription = null,
                    tint = if (isPool) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "$dateText · $payerLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SplitTypeBadge(type = expense.splitType)
                    if (isPool) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = tripPoolLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (expense.syncStatus != SyncStatus.SYNCED) {
                        Icon(
                            Icons.Outlined.CloudUpload,
                            contentDescription = stringResource(R.string.sync_offline_ready),
                            tint = moneyColors.warning,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = MoneyFormatter.format(expense.amountMinor, expense.currency),
                    style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = MoneyFormatter.format(yourImpact, expense.currency, showSign = true),
                    style = MoneyNumericStyle.copy(
                        fontSize = MaterialTheme.typography.labelLarge.fontSize,
                        fontWeight = FontWeight.Medium
                    ),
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

@Composable
fun FriendRowCard(
    friend: Friend,
    netBalanceMinor: Long,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val moneyColors = LocalMoneyColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ParticipantAvatar(name = friend.displayName)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = friend.displayName, style = MaterialTheme.typography.titleMedium)
                val meta = listOfNotNull(friend.phone, friend.upiId, friend.email).firstOrNull()
                if (!meta.isNullOrBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = when {
                        netBalanceMinor > 0L -> stringResource(R.string.others_owe_you)
                        netBalanceMinor < 0L -> stringResource(R.string.you_owe_others)
                        else -> stringResource(R.string.all_settled_up)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = MoneyFormatter.format(kotlin.math.abs(netBalanceMinor), friend.currency),
                    style = MoneyNumericStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = when {
                        netBalanceMinor > 0L -> moneyColors.positive
                        netBalanceMinor < 0L -> moneyColors.negative
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_friend),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SplitTypeBadge(type: SplitType) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = splitTypeLabel(type),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ParticipantAvatar(name: String, modifier: Modifier = Modifier) {
    val initials = name.trim().split(" ").filter { it.isNotBlank() }.take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
    val cd = stringResource(R.string.cd_member_avatar, name)
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .semantics { contentDescription = cd },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials.ifEmpty { "?" },
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
fun EmptyStateView(
    title: String,
    body: String,
    icon: ImageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
    ctaLabel: String? = null,
    onCtaClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (ctaLabel != null && onCtaClick != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(onClick = onCtaClick) {
                Text(ctaLabel)
            }
        }
    }
}

@Composable
fun splitTypeLabel(type: SplitType): String = when (type) {
    SplitType.EQUAL -> stringResource(R.string.split_equal)
    SplitType.EXACT -> stringResource(R.string.split_exact)
    SplitType.PERCENTAGE -> stringResource(R.string.split_percentage)
    SplitType.SHARES -> stringResource(R.string.split_shares)
    SplitType.ITEMIZED -> stringResource(R.string.split_itemized)
}

fun categoryIcon(category: ExpenseCategory): ImageVector = when (category) {
    ExpenseCategory.FOOD -> Icons.Outlined.Restaurant
    ExpenseCategory.TRAVEL -> Icons.Outlined.DirectionsCar
    ExpenseCategory.STAY -> Icons.Outlined.Hotel
    ExpenseCategory.ENTERTAINMENT -> Icons.Outlined.LocalActivity
    ExpenseCategory.SHOPPING -> Icons.Outlined.ShoppingBag
    ExpenseCategory.RENT, ExpenseCategory.UTILITIES -> Icons.Outlined.Home
    else -> Icons.AutoMirrored.Outlined.ReceiptLong
}
