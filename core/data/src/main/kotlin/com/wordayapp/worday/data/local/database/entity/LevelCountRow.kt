package com.wordayapp.worday.data.local.database.entity

/** [com.wordayapp.worday.data.local.database.dao.WordDao.observeLevelCounts] satırı; tablo değil, sorgu sonucu. */
data class LevelCountRow(
    val level: String,
    val total: Int,
    val learned: Int,
    val learning: Int,
)
