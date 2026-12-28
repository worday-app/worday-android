# ADR-004: Room + Önceden Paketlenmiş Veritabanı

- **Durum:** Kabul edildi — **revize edildi** (18.12.2026, US-10; bkz. "Uygulanan Revizyon")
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

## Uygulanan Revizyon (18.12.2026, US-10, şema v2)
Önerilen revizyonun 1, 3, 4 ve 5. maddeleri uygulandı:

| Konu | Uygulama |
|---|---|
| İçerik/ilerleme ayrımı | `words` sadece içerik; `word_progress(wordId PK, easeFactor, intervalDays, repetitionCount, isLearned, isSaved, nextReviewDate)`. Satır yalnızca kullanıcı kelimeye dokununca açılır; DAO `LEFT JOIN` + `COALESCE` ile varsayılanları okur (`WordWithProgress`). Domain `Word` modeli değişmedi. |
| Migration | `MIGRATION_1_2`: ilerleme `word_progress`'e kopyalanır, `words` ilerleme sütunları olmadan yeniden kurulur (tek transaction). `fallbackToDestructiveMigration()` kaldırıldı. |
| Şema geçmişi | `room.schemaLocation` → `core/data/schemas/` (1.json, 2.json) Git'te. |
| Asset | `core/data/tools/build_asset_db.py` asset'i şema JSON'undan üretir (user_version = 2, identity hash dahil). |
| İndeksler | `words(level)`, `word_progress(nextReviewDate)`, `word_progress(isSaved)`. |
| Testler | `MigrationTest` (MigrationTestHelper; eski asset şemasıyla kurulmuş v1 dahil), `AssetDatabaseTest` (asset ↔ şema uyumu). |

**Öneriden bilinçli sapmalar:**
- `word_progress.wordId` için **foreign key yok**: katalog yeniden kurulurken (`words` tablosu silinip yeniden oluşturulurken) CASCADE kullanıcı verisini silebilir veya işlemi engelleyebilir.
- `lastReviewedAt` eklenmedi; şu an okuyan bir özellik yok (gerekince v3 migration'ı ile eklenir).
- Yazımlar `INSERT OR IGNORE` + `UPDATE` ile yapılıyor; minSdk 26'daki SQLite (3.18) `ON CONFLICT DO UPDATE` desteklemiyor.
- SM-2 yazımı `isSaved`'e dokunmaz (quiz sırasında yapılan kaydetme ezilmesin).

**Açık kalan (madde 2):** ~~Yeni bir kelime kataloğu dağıtma yolu henüz yok.~~ → Aşağıda, US-41 ile uygulandı.

## İçerik güncelleme yolu (27.12.2026, US-41, şema v5 ve v6)
Önerilen revizyonun 2. maddesi uygulandı:

| Konu | Uygulama |
|---|---|
| Kaynak | Katalog `core/data/content/words.tsv` (metin, PR'da satır satır incelenir). `build_asset_db.py` asset'i bundan üretir (bayt bayt tekrarlanabilir). |
| Mevcut kurulumlar | Room asset'i sadece ilk kurulumda kopyalar. `CatalogRefreshMigration(context, eski, yeni)` asset'in geçici kopyasını açar ve her kelimeyi `INSERT OR REPLACE` ile `words`'e yazar. Şema değişmese de içerik güncellemesi için sürüm artırılır (v4 → v5 A1–A2, v5 → v6 B1–C1; ikisi de yalnızca içerik). |
| Korunan veri | `word_progress`, `daily_words`, `lesson_session`, `user_progress` dokunulmaz. Kelime id'leri sabittir; asset'te olmayan eski kelimeler silinmez (günün listesi veya yarım ders onlara bakıyor olabilir). |
| Doğrulama | `check_content.py` (CI): asset ↔ TSV birebir aynı, içerik kuralları (US-41). `MigrationTest`: v4 → v5 ve v5 → v6'da içerik asset'ten gelir, ilerleme ve günün listesi korunur. |

**Neden `ATTACH` değil:** Room migration'ları bir transaction içinde çalıştırır; SQLite transaction içinde `ATTACH` kabul etmez. Asset'i ayrı bir salt okunur bağlantıyla okumak aynı sonucu verir.

**Bir sonraki içerik güncellemesi:** `words.tsv`'yi düzelt → `WordayDatabase.VERSION`'ı artır → `allMigrations`'a `CatalogRefreshMigration(context, N, N+1)` ekle → `kspDebugKotlin` + `build_asset_db.py` → `check_content.py`.

## Gelecekteki Avantajlar
- Revizyon sonrası içerik (yeni kelimeler, ses dosyası yolları, C2 seviyesi) uygulama güncellemesiyle **ilerleme kaybı olmadan** dağıtılabilir.
- `word_progress` tablosu ileride bulut senkronizasyonu (Firestore) için doğal bir senkronizasyon birimi olur.
- Room KMP desteği (2.7+) sayesinde veri katmanı iOS'a taşınabilir.
