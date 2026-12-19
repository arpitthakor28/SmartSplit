package com.example.smartsplit.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.smartsplit.data.local.dao.ActivityDao
import com.example.smartsplit.data.local.dao.ExpenseDao
import com.example.smartsplit.data.local.dao.FriendDao
import com.example.smartsplit.data.local.dao.GroupDao
import com.example.smartsplit.data.local.dao.PoolContributionDao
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
import com.example.smartsplit.data.local.entity.PoolContributionEntity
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
        PoolContributionEntity::class,
        ActivityLogEntity::class,
        CommentEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class SmartSplitDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun friendDao(): FriendDao
    abstract fun groupDao(): GroupDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun settlementDao(): SettlementDao
    abstract fun poolContributionDao(): PoolContributionDao
    abstract fun activityDao(): ActivityDao

    companion object {
        const val DATABASE_NAME = "smartsplit_app.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pool_contributions` (
                        `id` TEXT NOT NULL,
                        `groupId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `amountMinor` INTEGER NOT NULL,
                        `currency` TEXT NOT NULL,
                        `note` TEXT,
                        `dateMillis` INTEGER NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pool_contributions_groupId` ON `pool_contributions` (`groupId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pool_contributions_userId` ON `pool_contributions` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pool_contributions_syncStatus` ON `pool_contributions` (`syncStatus`)")
            }
        }
    }
}
