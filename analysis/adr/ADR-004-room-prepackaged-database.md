# ADR-004: Room + Önceden Paketlenmiş Veritabanı

- **Durum:** Kabul edildi — **revizyon önerildi** (bkz. "Önerilen Revizyon")
- **Tarih:** 01.05.2026; `createFromAsset` geçişi 19.05.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
Uygulama 5.604 kelimelik (Oxford 5000 tabanlı) bir içerikle gelir ve tamamen çevrimdışı çalışmalıdır. Her kelime için kullanıcıya özgü SM-2 durumu saklanmalı, UI reaktif olarak güncellenmelidir. Geçmişte içerik ilk açılışta `words.json`'dan (2,2 MB) Gson ile okunup eklenmekteydi (`DatabaseSeeder`).

## Karar
- Kalıcılık katmanı **Room**'dur (SQLite üzerinde derleme zamanı doğrulanmış SQL, `Flow` desteği, KSP).
- İçerik, Room şemasıyla birebir uyumlu **önceden doldurulmuş `assets/worday.db`** dosyası olarak paketlenir ve `Room.databaseBuilder(...).createFromAsset("worday.db")` ile ilk açılışta kopyalanır.
- Şema (sürüm 1):
  | Tablo | Amaç | Not |
  |---|---|---|
  | `words` | İçerik **+** kullanıcı SM-2 durumu + `isSaved` | 5.604 satır |
  | `user_progress` | Tek satırlık kullanıcı profili/ilerleme (`userId = 1`) | |
  | `daily_sessions` | Quiz denemeleri | `autoGenerate` PK |
- Enum'lar (`WordLevel`, `WordType`) `TypeConverter` ile String olarak saklanır; entity'ler domain modellerine repository içinde eşlenir.
- Şema değişikliğinde `fallbackToDestructiveMigration()` kullanılır.

## Sonuçlar
### Olumlu
- **Anında ilk açılış:** JSON ayrıştırma + 5.604 INSERT yerine dosya kopyalama; `SeedState`/yarış durumu sorunları ortadan kalktı.
- Derleme zamanı SQL doğrulaması; reaktif `Flow` ile UI otomatik güncellenir (ör. kelime kaydedilince Wordbook anında yenilenir).
- İçerik ekibi DB'yi SQLite araçlarıyla bağımsız hazırlayabilir.

### Olumsuz / Riskler
- **Kullanıcı ilerlemesi içerik tablosunda:** Yeni bir içerik sürümü (`worday.db` v2) dağıtmak, kullanıcı SM-2 verisini ezmeden mümkün değil.
- **`fallbackToDestructiveMigration()`:** İlk şema değişikliğinde tüm kullanıcıların seri, ilerleme ve kayıtlı kelimeleri **silinir** — yayın sonrası kabul edilemez.
- `exportSchema = true` ama `room.schemaLocation` tanımlı değil → şema geçmişi ve otomatik migration testleri yok.
- Sık sorgulanan `level`, `repetitionCount`, `nextReviewDate`, `isSaved` sütunlarında indeks yok.
- `DatabaseSeeder` ve `words.json` artık ölü kod/varlık; APK'yı ~2,2 MB büyütüyor.
- İçerikte C2 seviyesi yok (uygulama C2'yi sunuyor).

## Önerilen Revizyon (ADR-004a olarak kabul edilmesi önerilir)
1. **İçerik/ilerleme ayrımı:**
   - `words` → salt okunur içerik (id, english, turkish, definition, ipa, örnekler, level, type).
   - `word_progress(wordId PK/FK, easeFactor, intervalDays, repetitionCount, nextReviewDate, isLearned, isSaved, lastReviewedAt)` → kullanıcı durumu.
   - DAO'lar `@Relation` veya JOIN ile birleştirir.
2. İçerik güncellemeleri için: içerik ayrı bir salt okunur DB'de (`content.db`, `createFromAsset` + sürüm) tutulur veya `Migration` içinde `ATTACH` ile `words` tablosu yenilenir; `word_progress` korunur.
3. `fallbackToDestructiveMigration()` kaldırılır; v1→v2 için açık `Migration` + `MigrationTestHelper` testleri yazılır.
4. `ksp { arg("room.schemaLocation", "$projectDir/schemas") }` ve şemalar VCS'ye eklenir.
5. İndeksler: `words(level)`, `word_progress(nextReviewDate)`, `word_progress(isSaved)`.

## Gelecekteki Avantajlar
- Revizyon sonrası içerik (yeni kelimeler, ses dosyası yolları, C2 seviyesi) uygulama güncellemesiyle **ilerleme kaybı olmadan** dağıtılabilir.
- `word_progress` tablosu ileride bulut senkronizasyonu (Firestore) için doğal bir senkronizasyon birimi olur.
- Room KMP desteği (2.7+) sayesinde veri katmanı iOS'a taşınabilir.
