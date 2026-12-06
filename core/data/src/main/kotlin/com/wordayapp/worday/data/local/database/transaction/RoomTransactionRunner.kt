package com.wordayapp.worday.data.local.database.transaction

import androidx.room.withTransaction
import com.wordayapp.worday.data.local.database.WordayDatabase
import com.wordayapp.worday.domain.repository.TransactionRunner
import javax.inject.Inject

class RoomTransactionRunner @Inject constructor(
    private val database: WordayDatabase,
) : TransactionRunner {
    override suspend fun <T> invoke(block: suspend () -> T): T = database.withTransaction { block() }
}
