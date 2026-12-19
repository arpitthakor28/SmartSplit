package com.example.smartsplit.di

import android.content.Context
import androidx.room.Room
import com.example.smartsplit.data.local.SmartSplitDatabase
import com.example.smartsplit.data.repository.SmartSplitRepositoryImpl
import com.example.smartsplit.domain.repository.SmartSplitRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SmartSplitDatabase =
        Room.databaseBuilder(
            context,
            SmartSplitDatabase::class.java,
            SmartSplitDatabase.DATABASE_NAME
        )
            .addMigrations(SmartSplitDatabase.MIGRATION_1_2)
            // No allowMainThreadQueries() and no fallbackToDestructiveMigration().
            .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSmartSplitRepository(impl: SmartSplitRepositoryImpl): SmartSplitRepository
}
