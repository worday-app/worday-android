package com.wordayapp.worday.data.local.database.migration

import androidx.room.migration.Migration

/**
 * Uygulamanın bildiği tüm migration'lar; DatabaseModule ve testler aynı listeyi kullanır.
 * Yeni bir şema sürümünde buraya ekle; eksik migration uygulamanın açılışta hata vermesine yol açar
 * (bilerek: kullanıcı verisini sessizce silmek yerine).
 */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
