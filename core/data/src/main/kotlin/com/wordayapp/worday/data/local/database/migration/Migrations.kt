package com.wordayapp.worday.data.local.database.migration

import android.content.Context
import androidx.room.migration.Migration

/**
 * Uygulamanın bildiği tüm migration'lar; DatabaseModule ve testler aynı listeyi kullanır.
 * Yeni bir şema sürümünde buraya ekle; eksik migration uygulamanın açılışta hata vermesine yol açar
 * (bilerek: kullanıcı verisini sessizce silmek yerine).
 *
 * [context], katalog güncellemelerinin ([CatalogRefreshMigration]) asset'i okuyabilmesi için gerekir.
 */
fun allMigrations(context: Context): Array<Migration> = arrayOf(
    MIGRATION_1_2,
    MIGRATION_2_3,
    MIGRATION_3_4,
    CatalogRefreshMigration(context, 4, 5), // US-41: Türkçe karşılık ve tanım düzeltmeleri (A1–A2)
    CatalogRefreshMigration(context, 5, 6), // US-41: Türkçe karşılık ve tanım düzeltmeleri (B1–C1)
)
