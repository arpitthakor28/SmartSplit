package com.example.smartsplit.data.local

import androidx.room.TypeConverter
import com.example.smartsplit.domain.model.ActivityAction
import com.example.smartsplit.domain.model.ExpenseCategory
import com.example.smartsplit.domain.model.MemberRole
import com.example.smartsplit.domain.model.PaymentMethod
import com.example.smartsplit.domain.model.SplitType
import com.example.smartsplit.domain.model.SyncStatus

class Converters {
    @TypeConverter fun fromSplitType(value: SplitType): String = value.name
    @TypeConverter fun toSplitType(value: String): SplitType = SplitType.valueOf(value)

    @TypeConverter fun fromMemberRole(value: MemberRole): String = value.name
    @TypeConverter fun toMemberRole(value: String): MemberRole = MemberRole.valueOf(value)

    @TypeConverter fun fromSyncStatus(value: SyncStatus): String = value.name
    @TypeConverter fun toSyncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)

    @TypeConverter fun fromCategory(value: ExpenseCategory): String = value.name
    @TypeConverter fun toCategory(value: String): ExpenseCategory = ExpenseCategory.valueOf(value)

    @TypeConverter fun fromPaymentMethod(value: PaymentMethod): String = value.name
    @TypeConverter fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter fun fromActivityAction(value: ActivityAction): String = value.name
    @TypeConverter fun toActivityAction(value: String): ActivityAction = ActivityAction.valueOf(value)
}
