package com.wordayapp.worday.data.di

import com.wordayapp.worday.data.local.database.transaction.RoomTransactionRunner
import com.wordayapp.worday.domain.repository.TransactionRunner
import com.wordayapp.worday.domain.time.SystemTimeProvider
import com.wordayapp.worday.domain.time.TimeProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreBindingsModule {

    @Binds
    @Singleton
    abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider

    @Binds
    abstract fun bindTransactionRunner(impl: RoomTransactionRunner): TransactionRunner
}
