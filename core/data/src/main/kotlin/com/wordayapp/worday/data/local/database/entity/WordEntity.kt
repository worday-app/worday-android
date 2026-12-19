package com.wordayapp.worday.data.local.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Kelime **içeriği** (katalog). Uygulama ile birlikte gelir (`assets/worday.db`) ve uygulama
 * tarafından değiştirilmez. Kullanıcıya ait her şey [WordProgressEntity]'de durur; böylece
 * katalog güncellense bile kullanıcının ilerlemesi kaybolmaz.
 */
@Entity(
    tableName = "words",
    indices = [Index("level")],
)
data class WordEntity(
    @PrimaryKey val id: Int,
    val english: String,
    val turkish: String,
    val definition: String,
    val ipa: String,
    val exampleSentence1: String,
    val exampleSentence2: String,
    val level: String,
    val type: String,
)
