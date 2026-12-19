package com.example.smartsplit.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.smartsplit.data.local.dao.ActivityDao
import com.example.smartsplit.data.local.dao.ExpenseDao
import com.example.smartsplit.data.local.dao.FriendDao
import com.example.smartsplit.data.local.dao.GroupDao
import com.example.smartsplit.data.local.dao.SettlementDao
import com.example.smartsplit.data.local.dao.UserDao
import com.example.smartsplit.data.local.entity.ActivityLogEntity
import com.example.smartsplit.data.local.entity.CommentEntity
import com.example.smartsplit.data.local.entity.ExpenseEntity
import com.example.smartsplit.data.local.entity.ExpenseItemAssigneeEntity
import com.example.smartsplit.data.local.entity.ExpenseItemEntity
import com.example.smartsplit.data.local.entity.ExpensePayerEntity
import com.example.smartsplit.data.local.entity.ExpenseSplitEntity
import com.example.smartsplit.data.local.entity.FriendEntity
import com.example.smartsplit.data.local.entity.GroupEntity
import com.example.smartsplit.data.local.entity.GroupMemberEntity
import com.example.smartsplit.data.local.entity.SettlementEntity
import com.example.smartsplit.data.local.entity.UserEntity

@Database(
    entities = [
        UserEntity::class,
        FriendEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class,
        ExpenseEntity::class,
        ExpensePayerEntity::class,
        ExpenseSplitEntity::class,
        ExpenseItemEntity::class,
        ExpenseItemAssigneeEntity::class,
        SettlementEntity::class,
        ActivityLogEntity::class,
        CommentEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class SmartSplitDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun friendDao(): FriendDao
    abstract fun groupDao(): GroupDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun settlementDao(): SettlementDao
    abstract fun activityDao(): ActivityDao

    companion object {
        const val DATABASE_NAME = "smartsplit_app.db"
    }
}
