package com.wordayapp.worday.domain.repository

/** Birden fazla repository yazımını tek atomik işlemde çalıştırır (veri katmanında Room transaction). */
interface TransactionRunner {
    suspend operator fun <T> invoke(block: suspend () -> T): T
}
