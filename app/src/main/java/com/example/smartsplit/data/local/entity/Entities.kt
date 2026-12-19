package com.example.smartsplit.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ActivityLog
import com.example.smartsplit.domain.model.Comment
import com.example.smartsplit.domain.model.Expense
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.ExpenseItem
import com.example.smartsplit.domain.model.ExpensePayer
import com.example.smartsplit.domain.model.ExpenseSplit
import com.example.smartsplit.domain.model.Friend
import com.example.smartsplit.domain.model.Group
import com.example.smartsplit.domain.model.GroupMember
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.PoolContribution
import com.example.smartsplit.domain.model.Settlement
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SyncStatus
import com.example.smartsplit.domain.model.User
import java.math.BigDecimal

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val email: String?,
    val phone: String?,
    val photoUrl: String?,
    val upiId: String?,
    val defaultCurrency: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false
) {
    fun toDomain() = User(id, name, email, phone, photoUrl, upiId, defaultCurrency, updatedAt, isDeleted)

    companion object {
        fun fromDomain(u: User) = UserEntity(
            u.id, u.name, u.email, u.phone, u.photoUrl, u.upiId, u.defaultCurrency, u.updatedAt, u.isDeleted
        )
    }
}

@Entity(
    tableName = "friends",
    indices = [Index("ownerUserId"), Index(value = ["ownerUserId", "friendUserId"], unique = true)]
)
data class FriendEntity(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val friendUserId: String,
    val displayName: String,
    val phone: String?,
    val email: String?,
    val upiId: String?,
    val netBalanceMinor: Long,
    val currency: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = Friend(
        id, ownerUserId, friendUserId, displayName, phone, email, upiId,
        netBalanceMinor, currency, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(f: Friend) = FriendEntity(
            f.id, f.ownerUserId, f.friendUserId, f.displayName, f.phone, f.email, f.upiId,
            f.netBalanceMinor, f.currency, f.updatedAt, f.isDeleted, f.syncStatus
        )
    }
}

@Entity(
    tableName = "groups",
    indices = [Index("inviteCode", unique = true)]
)
data class GroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverImageUrl: String?,
    val baseCurrency: String,
    val startDateMillis: Long?,
    val endDateMillis: Long?,
    val budgetMinor: Long?,
    val inviteCode: String,
    val createdBy: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = Group(
        id, name, coverImageUrl, baseCurrency, startDateMillis, endDateMillis,
        budgetMinor, inviteCode, createdBy, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(g: Group) = GroupEntity(
            g.id, g.name, g.coverImageUrl, g.baseCurrency, g.startDateMillis, g.endDateMillis,
            g.budgetMinor, g.inviteCode, g.createdBy, g.updatedAt, g.isDeleted, g.syncStatus
        )
    }
}

@Entity(
    tableName = "group_members",
    primaryKeys = ["groupId", "userId"],
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId"), Index("userId")]
)
data class GroupMemberEntity(
    val groupId: String,
    val userId: String,
    val displayName: String,
    val role: MemberRole,
    val upiId: String?,
    val photoUrl: String?,
    val isActive: Boolean,
    val joinedAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = GroupMember(
        groupId, userId, displayName, role, upiId, photoUrl, isActive,
        joinedAt, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(m: GroupMember) = GroupMemberEntity(
            m.groupId, m.userId, m.displayName, m.role, m.upiId, m.photoUrl, m.isActive,
            m.joinedAt, m.updatedAt, m.isDeleted, m.syncStatus
        )
    }
}

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId"), Index("dateMillis"), Index("syncStatus")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val title: String,
    val amountMinor: Long,
    val currency: String,
    val exchangeRateToBase: String,
    val dateMillis: Long,
    val category: ExpenseCategory,
    val splitType: SplitType,
    val notes: String?,
    val receiptPhotoUri: String?,
    val taxMinor: Long,
    val tipMinor: Long,
    val serviceChargeMinor: Long,
    val createdBy: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    companion object {
        fun fromDomain(e: Expense) = ExpenseEntity(
            id = e.id,
            groupId = e.groupId,
            title = e.title,
            amountMinor = e.amountMinor,
            currency = e.currency,
            exchangeRateToBase = e.exchangeRateToBase,
            dateMillis = e.dateMillis,
            category = e.category,
            splitType = e.splitType,
            notes = e.notes,
            receiptPhotoUri = e.receiptPhotoUri,
            taxMinor = e.taxMinor,
            tipMinor = e.tipMinor,
            serviceChargeMinor = e.serviceChargeMinor,
            createdBy = e.createdBy,
            updatedAt = e.updatedAt,
            isDeleted = e.isDeleted,
            syncStatus = e.syncStatus
        )
    }
}

@Entity(
    tableName = "expense_payers",
    primaryKeys = ["expenseId", "userId"],
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("expenseId"), Index("userId")]
)
data class ExpensePayerEntity(
    val expenseId: String,
    val userId: String,
    val paidMinor: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false
) {
    fun toDomain() = ExpensePayer(expenseId, userId, paidMinor)

    companion object {
        fun fromDomain(expenseId: String, p: ExpensePayer, updatedAt: Long) =
            ExpensePayerEntity(expenseId, p.userId, p.paidMinor, updatedAt, false)
    }
}

@Entity(
    tableName = "expense_splits",
    primaryKeys = ["expenseId", "userId"],
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("expenseId"), Index("userId")]
)
data class ExpenseSplitEntity(
    val expenseId: String,
    val userId: String,
    val owedMinor: Long,
    val shareValue: String?,
    val updatedAt: Long,
    val isDeleted: Boolean = false
) {
    fun toDomain() = ExpenseSplit(
        expenseId = expenseId,
        userId = userId,
        owedMinor = owedMinor,
        shareValue = shareValue?.let { runCatching { BigDecimal(it) }.getOrNull() }
    )

    companion object {
        fun fromDomain(expenseId: String, s: ExpenseSplit, updatedAt: Long) = ExpenseSplitEntity(
            expenseId = expenseId,
            userId = s.userId,
            owedMinor = s.owedMinor,
            shareValue = s.shareValue?.stripTrailingZeros()?.toPlainString(),
            updatedAt = updatedAt,
            isDeleted = false
        )
    }
}

@Entity(
    tableName = "expense_items",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("expenseId")]
)
data class ExpenseItemEntity(
    @PrimaryKey val id: String,
    val expenseId: String,
    val name: String,
    val amountMinor: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "expense_item_assignees",
    primaryKeys = ["itemId", "userId"],
    foreignKeys = [
        ForeignKey(
            entity = ExpenseItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["itemId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("itemId"), Index("userId")]
)
data class ExpenseItemAssigneeEntity(
    val itemId: String,
    val userId: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "settlements",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId"), Index("syncStatus")]
)
data class SettlementEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val fromUserId: String,
    val toUserId: String,
    val amountMinor: Long,
    val currency: String,
    val method: PaymentMethod,
    val referenceNote: String?,
    val dateMillis: Long,
    val createdBy: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = Settlement(
        id, groupId, fromUserId, toUserId, amountMinor, currency, method,
        referenceNote, dateMillis, createdBy, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(s: Settlement) = SettlementEntity(
            s.id, s.groupId, s.fromUserId, s.toUserId, s.amountMinor, s.currency, s.method,
            s.referenceNote, s.dateMillis, s.createdBy, s.updatedAt, s.isDeleted, s.syncStatus
        )
    }
}

@Entity(
    tableName = "activity_logs",
    indices = [Index("groupId"), Index("entityId"), Index("timestampMillis")]
)
data class ActivityLogEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val entityId: String,
    val actorUserId: String,
    val action: ActivityAction,
    val summary: String,
    val previousSnapshotJson: String?,
    val timestampMillis: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = ActivityLog(
        id, groupId, entityId, actorUserId, action, summary, previousSnapshotJson,
        timestampMillis, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(a: ActivityLog) = ActivityLogEntity(
            a.id, a.groupId, a.entityId, a.actorUserId, a.action, a.summary, a.previousSnapshotJson,
            a.timestampMillis, a.updatedAt, a.isDeleted, a.syncStatus
        )
    }
}

@Entity(
    tableName = "comments",
    foreignKeys = [
        ForeignKey(
            entity = ExpenseEntity::class,
            parentColumns = ["id"],
            childColumns = ["expenseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("expenseId"), Index("groupId")]
)
data class CommentEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val expenseId: String,
    val authorUserId: String,
    val body: String,
    val reactionEmoji: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = Comment(
        id, groupId, expenseId, authorUserId, body, reactionEmoji,
        createdAt, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(c: Comment) = CommentEntity(
            c.id, c.groupId, c.expenseId, c.authorUserId, c.body, c.reactionEmoji,
            c.createdAt, c.updatedAt, c.isDeleted, c.syncStatus
        )
    }
}

@Entity(
    tableName = "pool_contributions",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId"), Index("userId"), Index("syncStatus")]
)
data class PoolContributionEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val userId: String,
    val amountMinor: Long,
    val currency: String,
    val note: String?,
    val dateMillis: Long,
    val createdBy: String,
    val updatedAt: Long,
    val isDeleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.PENDING_CREATE
) {
    fun toDomain() = PoolContribution(
        id, groupId, userId, amountMinor, currency, note, dateMillis,
        createdBy, updatedAt, isDeleted, syncStatus
    )

    companion object {
        fun fromDomain(p: PoolContribution) = PoolContributionEntity(
            p.id, p.groupId, p.userId, p.amountMinor, p.currency, p.note, p.dateMillis,
            p.createdBy, p.updatedAt, p.isDeleted, p.syncStatus
        )
    }
}
