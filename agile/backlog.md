# Worday — Çevik Ürün Backlog'u

| | |
|---|---|
| **Tarih** | 05.12.2026 |
| **Kaynak** | `:feature:learn`, `:feature:quiz`, `:feature:stats`, `:feature:wordbook` taraması + çapraz kesen bulgular |
| **Tahmin birimi** | Story Point (Fibonacci: 1, 2, 3, 5, 8, 13) |
| **Öncelik** | MoSCoW — **M**ust / **S**hould / **C**ould / **W**on't (v1) |

> **Tarama notu:** Feature modüllerinde `// TODO` yorumu bulunmamaktadır. Eksikler; tanımlanıp hiç çağrılmayan fonksiyonlar (`LearnViewModel.onSaveWord`, `GetExampleSentencesUseCase`), kullanılmayan parametreler (`onSwiped(knew)`, `QuizScreen.onNavigateBack`), stub implementasyonlar (`GeminiRepositoryImpl.getRemainingFreeRequests/consumeRequest` — "Faz 2"), sabit kodlu sahte veriler (`LevelDistributionCard`) ve tanımlı ama ekranı olmayan rotalar (`Screen.WordDetail`) incelenerek tespit edilmiştir.

---

## Epik Haritası

| Epik | Kapsam | Hikâyeler |
|---|---|---|
| **E1 — Stabilizasyon** | Uygulamayı bozan kritik hatalar | US-01 … US-06 |
| **E2 — Gerçek Aralıklı Tekrar** | SM-2'nin öğrenme akışına bağlanması | US-07 … US-11 |
| **E3 — Öğrenme Deneyimi (learn)** | Kart, kaydetme, AI cümleleri, TTS | US-12 … US-17 |
| **E4 — Quiz** | Quiz akışı, formatlar, dayanıklılık | US-18 … US-22 |
| **E5 — İstatistikler (stats)** | Gerçek veriye dayalı istatistik | US-23 … US-26 |
| **E6 — Kelime Defteri (wordbook)** | Detay, filtreler, boş durumlar | US-27 … US-30 |
| **E7 — Platform & Yayın** | Ayarlar, bildirim, i18n, Firebase, AdMob, release | US-31 … US-40 |
| **E8 — İçerik Kalitesi** | Kelime kataloğunun doğruluğu, seviye tespiti | US-41, US-42 |

---

## Sprint Önerisi

| Sprint | Hedef | Hikâyeler | Toplam SP |
|---|---|---|---|
| **Sprint 1** ✅ | "Bozuk hiçbir şey kalmasın" | US-01 – US-06, US-12, US-18 | 22 |
| **Sprint 2** | "Aralıklı tekrar gerçekten çalışsın" | US-07 – US-11, US-23 – US-25 | 34 |
| **Sprint 3** | "Özellik tamamlama" | US-13 – US-17, US-19 – US-22, US-26 – US-30 | 40 |
| **Sprint 4** | "Yayına hazır" | US-31 – US-40 | 49 |

---

## E1 — Stabilizasyon

### US-01 · Seri sıfırlama işinin çalıştırılması
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 3 · **Modül:** `:app`, `:core:data`

> **Bir** kullanıcı olarak, **bir günü kaçırdığımda serimin doğru şekilde sıfırlanmasını istiyorum**, **böylece** seri sayacı gerçek çalışma alışkanlığımı yansıtsın.

**Tespit:** `@HiltWorker StreakResetWorker` var; `WordayApplication` `Configuration.Provider`/`HiltWorkerFactory` sağlamıyor → worker hiç oluşturulamıyor.

**Kabul Kriterleri**
- [ ] `WordayApplication : Configuration.Provider` + `HiltWorkerFactory` enjekte edildi.
- [ ] Manifest'te `androidx.work.WorkManagerInitializer` `tools:node="remove"` ile kaldırıldı.
- [ ] `adb shell dumpsys jobscheduler` / WorkManager inspector'da iş `SUCCEEDED` görünüyor.
- [ ] `TestListenableWorkerBuilder` ile worker birim testi.

### US-02 · Seri mantığının tarih normalizasyonu ile düzeltilmesi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 5 · **Modül:** `:core:data`, `:feature:quiz`

> **Bir** kullanıcı olarak, **dün quizimi tamamladıysam serimin korunmasını istiyorum**, **böylece** emeğim boşa gitmesin.

**Tespit:** `DailySession.date = System.currentTimeMillis()`; worker `date == dün 00:00` eşitliği arıyor → hiç eşleşmez.

**Kabul Kriterleri**
- [ ] Seri, `lastQuizCompletedDate`'e göre okuma anında değerlendirilir: son tamamlama dünden eskiyse `currentStreak` 0 gösterilir/yazılır.
- [ ] Günlük oturum tarihi `LocalDate` (epochDay) olarak normalize edilir; aynı gün için tek kayıt (UPSERT) tutulur.
- [ ] Gün hesapları enjekte edilebilir `Clock` üzerinden; DST ve saat dilimi değişikliği testleri.
- [ ] `isSameDay` kopyaları tek bir `DateUtils`/`TimeProvider`'da birleştirildi.

### US-03 · C2 seviyesinde boş içerik sorununun giderilmesi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 2 · **Modül:** `:feature:onboarding`, `:core:data`

> **İleri seviye bir** kullanıcı olarak, **seviye testinde tüm seviyeleri geçtiğimde boş bir ana ekranla karşılaşmamak istiyorum.**

**Tespit:** DB'de C2 kelimesi 0; `detectLevel()` tüm seviyeleri geçene C2 atıyor, `LevelSelectionScreen` C2 sunuyor.

**Kabul Kriterleri**
- [ ] (Ürün kararına göre) Ya C2 seçeneği kaldırılır ve test en fazla C1 atar, ya da C2 içerik paketi eklenir.
- [ ] Seviye havuzunda kelime kalmadığında kullanıcıya "Bu seviyeyi bitirdin! Bir üst seviyeye geç?" ekranı gösterilir (bkz. US-11).

### US-04 · Wordbook'a kelime kaydetme girişi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 2 · **Modül:** `:feature:learn`

> **Bir** kullanıcı olarak, **zorlandığım kelimeleri kelime defterime kaydedebilmek istiyorum**, **böylece** sonra tekrar bakabileyim.

**Tespit:** `LearnViewModel.onSaveWord()` tanımlı ama hiçbir UI öğesi çağırmıyor; Wordbook daima boş.

**Kabul Kriterleri**
- [ ] `WordCard` ve Home flashcard'ında yer imi (🔖) butonu; durum `word.isSaved`'e göre dolu/boş.
- [ ] Tekrar dokunulunca kayıt kaldırılır (toggle — `SaveWordUseCase(id, save)`).
- [ ] Kaydedilen kelime Wordbook'ta anında görünür (Room Flow).
- [ ] `contentDescription` = "Kelime defterine kaydet / kaldır".

### US-05 · İstatistik sayaçlarının güncellenmesi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 3 · **Modül:** `:core:data`, `:feature:quiz`

> **Bir** kullanıcı olarak, **kaç kelime öğrendiğimi ve doğruluk oranımı doğru görmek istiyorum.**

**Tespit:** `totalWordsLearned`, `totalCorrectAnswers`, `totalAnswers` hiçbir yerde yazılmıyor → Home ve Stats'ta daima 0.

**Kabul Kriterleri**
- [ ] Her quiz sonunda `totalAnswers += n`, `totalCorrectAnswers += doğru` (tek transaction).
- [ ] `totalWordsLearned` saklanmak yerine `SELECT COUNT(*) FROM words WHERE isLearned = 1` Flow'undan türetilir (`WordDao.getLearnedWordCount` zaten var).
- [ ] Repository birim testi.

### US-06 · Debug çıktılarının temizlenmesi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 1 · **Modül:** `:feature:learn`, `:feature:quiz`, `:core:network`

**Kabul Kriterleri**
- [ ] `HomeScreen`'deki `"Kelime sayısı: …"` ve `"Index: …"` metinleri kaldırıldı.
- [ ] `QuizViewModel`'deki `android.util.Log.d/e("QUIZ_DEBUG")` çağrıları kaldırıldı veya Timber + release'de no-op.
- [ ] `HttpLoggingInterceptor` yalnızca `BuildConfig.DEBUG` iken `BODY`, aksi halde `NONE`.
- [ ] Kullanılmayan `shuffledBy` fonksiyonu ve `QuizResultScreen`'deki kullanılmayan importlar silindi.

---

## E2 — Gerçek Aralıklı Tekrar

### US-07 · Tekrar oturumu (Review Session)
**Durum:** ✅ Tamamlandı (26.12.2026, #28)  
**Öncelik:** M · **SP:** 8 · **Modül:** `:feature:quiz`, `:feature:learn`, `:core:domain` · **Tasarım:** `analysis/design/gunluk_ders_tasarimi.md` §12

> **Bir** kullanıcı olarak, **tekrar zamanı gelmiş kelimelerin bana sorulmasını istiyorum**, **böylece** öğrendiklerimi unutmayayım.

**Tespit:** Quiz yalnızca `repetitionCount = 0` kelimeleri soruyor; "Tekrar Zamanı" listesi (`reviewWords.take(5)`) yalnızca görüntüleniyor. SM-2 fiilen tek seferlik.

**Ürün kararları (kullanıcı, 26.12.2026):** Hatırla + Yaz aşamaları · geçme sınırı yok, SM-2 kelime bazında (yanlış varsa yarın) · her zaman açılır.

**Kabul Kriterleri**
- [x] Home'da "Tekrar Zamanı (N kelime)" kartı + "Tekrar et" butonu.
- [x] ~~`QuizViewModel` bir `QuizMode { DAILY, REVIEW }` navigasyon argümanı alır~~ → `LessonViewModel` `mode` argümanı alır (`LessonMode.REVIEW`); kelimeler `PrepareReviewUseCase` ile gelir.
- [x] Tekrar oturumu günlük quiz kilidinden (`lastQuizCompletedDate`) bağımsızdır, seriyi etkilemez (ürün kararı).
- [x] Oturum başına en fazla 20 tekrar; en çok gecikmiş olanlar önce. (Ayar ekranı yok: `ReviewRules.MAX_WORDS`.)
- [x] Due kelime sorgusu `now`'u sabit yakalamaz: `now` parametre, ana sayfa her 5 dakikada yeniden sorgular.

### US-08 · Kelime havuzu offset modelinin yeniden tasarımı
**Durum:** ✅ Tamamlandı (19.12.2026, Sprint 2)  
**Öncelik:** M · **SP:** 5 · **Modül:** `:core:data`, `:core:domain`, `:feature:learn`, `:feature:quiz`

> **Bir** kullanıcı olarak, **seviyemdeki hiçbir kelimenin atlanmamasını istiyorum.**

**Tespit:** Quizde doğru bilinen kelimeler `repetitionCount = 0` filtresinden düşüyor; üstüne `wordOffset += goal` uygulanıyor → her gün `goal` kadar görülmemiş kelime atlanıyor. (Sprint 1'de offset fiilen 0'a çekilmişti; ancak günün listesi hiçbir yerde saklanmadığı için quiz bitince bugünün kelimeleri kayboluyordu.)

**Kabul Kriterleri**
- [x] Offset kaldırılır; günün kelimeleri hiç çalışılmamış (`word_progress.nextReviewDate = 0` / satır yok) kelimelerden sabit sırayla `LIMIT goal` ile seçilir.
- [x] Gün başında seçilen kelime id'leri saklanır (`daily_words(day, wordId)`), böylece gün içinde liste değişmez.
- [x] Yanlış bilinen kelime tekrar havuzuna (SM-2, 1 gün) girer, yeni kelime havuzuna geri dönmez.
- [x] Mevcut kullanıcılar için Room migration (v2 → v3).

**Ek (kullanıcı geri bildirimi, 19.12.2026):** Günün quizi geçildikten sonra bugünün kelimeleri tekrar çalışılabilir:
- Home'da "Kelimelere tekrar bak" (Learn) ve "Pratik quiz" butonları.
- Pratik quiz SM-2'ye, seriye ve istatistiklere yazılmaz; sonuç ekranında "Pratik bitti" + "Tekrar pratik yap".
- Dün bitirilmemiş kelimeler ertesi günün listesine devreder (atlanmaz).
- Gün içinde seviye/hedef değişse de o günün listesi sabit kalır; yeni ayar ertesi gün geçerli olur.

**Doğrulama:** 70 birim, 32 veri katmanı (5 yeni), 3 UI testi (quiz akışı pratik adımıyla genişletildi).

**Kalan:** `user_progress.wordOffset` / `todayOffset` sütunları artık kullanılmıyor; bir sonraki şema değişikliğinde kaldırılabilir.

### US-09 · Kart kaydırma yönünün öğrenmeye yansıtılması
**Öncelik:** S · **SP:** 3 · **Modül:** `:feature:learn`

> **Bir** kullanıcı olarak, **"bilmiyorum" diye kaydırdığım kelimelerin quizde/tekrarda öncelikli olmasını istiyorum.**

**Tespit:** `FlashcardItem.onSwiped(knew)` değeri `viewModel.onCardSwiped()` tarafından yok sayılıyor.

**Kabul Kriterleri**
- [ ] `onCardSwiped(knew: Boolean)`; "bilmiyorum" kelimeleri quizde iki kez sorulur veya kalite 2 olarak işaretlenir (ürün kararı).
- [ ] Kaydırmaya erişilebilir alternatif: kartın altında "Bilmiyorum / Biliyorum" butonları.

### US-10 · Kullanıcı ilerlemesinin içerik tablosundan ayrılması
**Durum:** ✅ Tamamlandı (18.12.2026, Sprint 2)  
**Öncelik:** M · **SP:** 8 · **Modül:** `:core:data`

> **Bir** kullanıcı olarak, **uygulama güncellendiğinde ilerlememin kaybolmamasını istiyorum.**

**Kabul Kriterleri**
- [x] `word_progress` tablosu (bkz. ADR-004 "Uygulanan Revizyon"); `words` salt okunur.
- [x] `fallbackToDestructiveMigration()` kaldırıldı; v1 → v2 `Migration` mevcut SM-2 verisini taşır.
- [x] `room.schemaLocation` + şema JSON'ları VCS'de; `MigrationTestHelper` testi.
- [x] `level`, `nextReviewDate`, `isSaved` indeksleri.

**Doğrulama:** 28 veri katmanı testi (7'si yeni: migration ×3, asset ×2, kaydetme ×2), 3 UI testi, 68 birim testi. Emülatörde Sprint 1 sürümünün üstüne kurulum: 7 kelimenin ilerlemesi ve seri korundu. Sıfırdan kurulum: asset v2, 5604 kelime.

### US-11 · Seviye tamamlama ve otomatik seviye atlama
**Öncelik:** S · **SP:** 3 · **Modül:** `:feature:learn`

**Kabul Kriterleri**
- [ ] Havuzda yeni kelime kalmadığında kutlama ekranı + "B2'ye geç" önerisi.
- [ ] Seviye geçişi `user_progress.level` günceller; önceki seviye tekrarları devam eder.

---

## E3 — Öğrenme Deneyimi (`:feature:learn`)

### US-12 · Home ve Learn akışlarının birleştirilmesi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 3

> **Bir** kullanıcı olarak, **günün kelimelerini tek ve tutarlı bir akışta çalışmak istiyorum.**

**Tespit:** Home'daki swipe kartları (`todaySeenCount` ile kalıcı) ile `LearnScreen` (bellekte `currentIndex`) aynı kelimeleri birbirinden bağımsız iki ilerlemeyle gösteriyor. `LearnViewModel.onDontKnow()` doğrudan quize yönlendiriyor.

**Kabul Kriterleri**
- [ ] Tek bir "Günün Kelimeleri" akışı; Learn ekranı bir kartın **detay görünümü** (tanım, örnekler, TTS, kaydet, AI) olarak konumlanır.
- [ ] İlerleme tek kaynaktan (`todaySeenCount`) okunur.
- [ ] Alt navigasyondaki "Learn" sekmesinin rolü netleştirilir (ör. "Tekrar" sekmesine dönüşür).

### US-13 · Yapay zekâ ile ek örnek cümleler
**Öncelik:** S · **SP:** 5 · **Modül:** `:feature:learn`, `:core:network`, `:core:data`

> **Bir** kullanıcı olarak, **bir kelimenin farklı bağlamlarda nasıl kullanıldığını görmek için yapay zekâdan yeni örnek cümleler isteyebilmek istiyorum.**

**Tespit:** `GetExampleSentencesUseCase` hiçbir ViewModel'de kullanılmıyor; `getRemainingFreeRequests()` sabit 2, `consumeRequest()` boş (Faz 2).

**Kabul Kriterleri**
- [ ] Kelime detayında "✨ Daha fazla örnek (kalan hak: N)" butonu.
- [ ] Kota `UserPreferencesDataStore.freeAiUsageCount/lastAiUsageDate` ile; gün değişince sıfırlanır.
- [ ] Durumlar: Yükleniyor, Başarılı (3 cümle), İnternet yok, Kota doldu, Hata (tekrar dene).
- [ ] Üretilen cümleler `ai_sentences` tablosunda önbelleklenir; ikinci açılışta ağ isteği yapılmaz ve kota düşmez.
- [ ] Model adı güncel bir Gemini modeliyle doğrulanır ve yapılandırılabilir hale getirilir; yanıt JSON modunda istenir.
- [ ] `GeminiRepositoryImpl` için MockWebServer testleri (200, 429, 500, timeout).

### US-14 · Home flashcard'ında telaffuz
**Öncelik:** S · **SP:** 1

**Kabul Kriterleri**
- [ ] Flashcard'da 🔊 butonu; ayarlarda ses kapalıysa (`isSoundEnabled`) gizlenir.
- [ ] TTS motoru yoksa/İngilizce dil paketi eksikse kullanıcı bilgilendirilir.
- [ ] `TtsHelper.shutdown()` uygulama yaşam döngüsüne bağlanır.

### US-15 · Kartta ikinci örnek cümle ve kelime türü çevirisi
**Öncelik:** C · **SP:** 1

**Kabul Kriterleri**
- [ ] `exampleSentence2` boş değilse gösterilir (şu an yalnızca ilki gösteriliyor).
- [ ] Tür etiketleri Türkçe (isim, fiil, sıfat…).

### US-16 · Dinamik selamlama ve günlük motivasyon
**Öncelik:** C · **SP:** 1

**Kabul Kriterleri**
- [ ] "Good morning 👋" sabit metni saate göre "Günaydın / İyi günler / İyi akşamlar" olur.

### US-17 · Boş/hata durumlarının ele alınması (Home & Learn)
**Öncelik:** S · **SP:** 2

**Kabul Kriterleri**
- [ ] Kelime listesi boşsa sonsuz yükleme yerine açıklayıcı boş durum.
- [ ] `UiState.Error` için "Tekrar dene" butonu.

---

## E4 — Quiz (`:feature:quiz`)

### US-18 · "Tekrar dene" davranışının düzeltilmesi
**Durum:** ✅ Tamamlandı (06.12.2026, Sprint 1)  
**Öncelik:** M · **SP:** 3

> **Quizde başarısız olan bir** kullanıcı olarak, **aynı kelimelerle tekrar denemek istiyorum.**

**Tespit:** SM-2 her cevapta anında uygulanıyor; doğru bilinenler havuzdan çıktığı için tekrar denemede farklı kelimeler geliyor ve kelimelere SM-2 iki kez uygulanıyor.

**Kabul Kriterleri**
- [ ] Günün kelime id'leri sabitlenir (US-08 ile birlikte); retry aynı seti getirir.
- [ ] SM-2 güncellemeleri quiz sonunda **toplu** (`UpdateWordAfterQuizUseCase(List)`) ve yalnızca ilk deneme için uygulanır.
- [ ] Her deneme ayrı `daily_sessions` satırı yerine günün kaydını günceller.

### US-19 · Quiz ekranından çıkış ve süreç ölümüne dayanıklılık
**Durum:** ✅ Tamamlandı (21.12.2026, US-20 PR 3/3 ile)  
**Öncelik:** S · **SP:** 3

**Kabul Kriterleri**
- [x] Üst barda "✕" (ve geri tuşu) + "Dersten çıkılsın mı?" onayı.
- [x] Ders durumu (aşama, sıra, cevaplar) korunur. `SavedStateHandle` yerine veritabanı (`lesson_session`, v4): uygulama tamamen kapansa da ana sayfada "Derse devam et (Aşama x/5)" çıkar, aynı soru aynı şıklarla gelir.

### US-20 · Ek quiz formatları → 5 aşamalı günlük ders
**Durum:** ✅ Tamamlandı (21.12.2026 · PR 1/3 domain + veri #24 · PR 2/3 ekranlar #25 · PR 3/3 yarıda kalan derse devam + tek aşama pratik #26)  
**Öncelik:** M · **SP:** 21 (3 PR'a bölündü) · **Tasarım:** `analysis/design/gunluk_ders_tasarimi.md`

> README "4 quiz formatı" vaat ediyor; kodda yalnızca EN → TR çoktan seçmeli var.

**Kapsam genişletildi (kullanıcı kararı, 19–20.12.2026):** Quiz yerine 5 aşamalı günlük ders — Tanı (EN→TR), Hatırla (TR→EN), Eşleştir, Cümlede kullan, Yaz. Toplam %60 ile geçer; kalınca yalnız %60 altı aşamalar tekrarlanır; her aşama sonunda yanlışlar bir kez daha (puansız); yazmada 5+ harfli kelimelerde 1 harf hatası kabul; günlük hedef 5/10/15. Aşağıdaki ilk kabul kriterleri tasarımla güncellendi (dinle-seç bu kapsamda yok).

**Kabul Kriterleri**
- [x] TR → EN çoktan seçmeli (Hatırla).
- [ ] Dinle ve seç (TTS). → Bu kapsamda yok.
- [x] Boşluk doldurma (örnek cümleden kelime çıkarılır) (Cümlede kullan).
- [x] ~~Format seçimi soru bazında karışık~~ → Her aşama tek format; pratikte tek aşama seçilebilir.

### US-21 · Çeldirici kalitesi ve uç durumlar
**Öncelik:** S · **SP:** 2

**Kabul Kriterleri**
- [ ] Çeldiriciler yalnızca günün 10 kelimesinden değil, aynı seviye/tür havuzundan seçilir.
- [ ] Aynı Türkçe karşılığa sahip çeldiriciler elenir (şu an `indexOf` yanlış şıkkı doğru işaretleyebilir).
- [ ] Kelime sayısı < 4 ise eksik şık oluşmaz.
- [ ] `totalWords == 0` durumunda boş ekran yerine bilgi mesajı (şu an `currentWord == null → return`).

### US-22 · Sonuç ekranında yanlış kelimelerin listesi
**Öncelik:** C · **SP:** 2

**Kabul Kriterleri**
- [ ] Sonuç ekranında yanlış cevaplanan kelimeler + doğru karşılıkları; tek dokunuşla Wordbook'a ekleme.
- [ ] Başarılı ve başarısız durumda farklı butonlar (şu an iki dal aynı "Back to Home" butonunu gösteriyor).

---

## E5 — İstatistikler (`:feature:stats`)

### US-23 · Gerçek seviye dağılımı
**Durum:** ✅ Tamamlandı (31.12.2026)  
**Öncelik:** M · **SP:** 3 · **Modül:** `:core:data`, `:core:domain`, `:feature:stats`

**Tespit:** `LevelDistributionCard` sabit oranlar (0.9, 0.65, 0.42…) kullanıyor; koddaki yorum: *"gerçekte WordRepository'den level bazlı count gelecek"*.

**Ürün kararları (kullanıcı, 31.12.2026):** A1–C1 her zaman listelenir · çubukta öğrenilen (koyu) + öğreniliyor (açık), yanında "öğrenilen / toplam" · birim İngilizce kelime (türleri tek kelime) ve kelime katalogdaki en düşük seviyesinde sayılır (316 kelime birden fazla seviyede; toplamlar A1 801, A2 765, B1 681, B2 1265, C1 1238 = 4750), böylece her seviye %100'e ulaşabilir.

**Kabul Kriterleri**
- [x] `WordDao.observeLevelCounts()`: kelimeleri İngilizceye göre birleştirir, en düşük seviyesini alır; seviye başına toplam, öğrenilen (`isLearned`) ve öğreniliyor (çalışılmış, öğrenilmemiş).
- [x] Yeni `GetLevelDistributionUseCase`; kart gerçek "öğrenilen / toplam" değerlerini ve öğreniliyor kısmını gösterir, kelime çalışıldıkça güncellenir.

### US-24 · Doğru "tekrar bekleyen" sayısı
**Durum:** ✅ Tamamlandı (28.12.2026)  
**Öncelik:** M · **SP:** 1 · **Modül:** `:core:domain`, `:feature:stats`

**Tespit:** `dueCount = sessions.count { !it.isCompleted }` — başarısız oturum sayısı, tekrar bekleyen kelime değil.

**Kabul Kriterleri**
- [x] Stats'taki "due for review" `GetWordsDueForReviewUseCase().map { it.size }` ile hesaplanır; 5 dakikada bir ve kelimeler değişince güncellenir.
- [x] Home'daki "Tekrar Zamanı" kartıyla aynı sayım: aynı İngilizce kelimenin farklı türdeki kayıtları tek kelime sayılır (kural use case'te, iki ekran da onu kullanır).

### US-25 · Takvim bazlı haftalık grafik
**Durum:** ✅ Tamamlandı (01.01.2027)  
**Öncelik:** M · **SP:** 3 · **Modül:** `:core:domain`, `:feature:stats`

**Tespit:** `sessions` DESC sıralı, `takeLast(7)` en eski kayıtları alıyor; gün etiketleri sabit "Mo…Su" ve verilerle hizalı değil; aynı güne ait birden fazla oturum ayrı çubuk.

**Kabul Kriterleri**
- [x] Son 7 takvim günü (bugün dahil, en sağda), oturumlar yerel güne göre gruplanıp toplanır, eksik günler 0. Uygulama gece yarısı açık kalırsa grafik yeni güne kayar (5 dakikada bir).
- [x] Etiketler gerçek günlerden üretilir (cihaz dilinde kısa gün adları); bugün vurgulanır, çalışılan günün çubuğunda kelime sayısı yazar. Başlık "This week" yerine "Last 7 days".
- [x] Birim test: hesap `GetWeeklyActivityUseCase.lastDays` içinde (saf Kotlin), `GetWeeklyActivityUseCaseTest`; UI: `StatsFlowTest`.

### US-26 · Stats hata durumu ve ek metrikler
**Öncelik:** C · **SP:** 3

**Kabul Kriterleri**
- [ ] `UiState.Error` için boş ekran yerine hata + "Tekrar dene".
- [ ] Ek kartlar: toplam çalışma günü, en zor 5 kelime (en düşük EF), aylık ısı haritası (opsiyonel).

---

## E6 — Kelime Defteri (`:feature:wordbook`)

### US-27 · Kelime detay ekranı
**Öncelik:** S · **SP:** 5

**Tespit:** `Screen.WordDetail("word_detail/{wordId}")` rotası tanımlı; composable ve ekran yok.

**Kabul Kriterleri**
- [ ] Wordbook öğesine dokununca detay: kelime, IPA, TTS, tanım, iki örnek, AI örnekleri (US-13), SM-2 durumu (sonraki tekrar tarihi, tekrar sayısı).
- [ ] Learn/Quiz sonucu ve Home tekrar listesi aynı ekranı kullanır.

### US-28 · Seviye ve tür filtreleri
**Öncelik:** S · **SP:** 2

**Kabul Kriterleri**
- [ ] Mevcut sekmelere ek olarak seviye (A1–C1) ve tür çipleri; çoklu seçim.
- [ ] Sıralama: eklenme tarihi, alfabetik, sonraki tekrar.

### US-29 · Boş durum yönlendirmesi ve geri alma
**Öncelik:** C · **SP:** 2

**Kabul Kriterleri**
- [ ] "Henüz kayıtlı kelime yok" ekranında nasıl kaydedileceğini anlatan illüstrasyon + "Kelimelere git" butonu.
- [ ] Silme sonrası Snackbar ile "Geri al".
- [ ] Silme ikonu için 48dp dokunma alanı (şu an 32dp).

### US-30 · Kelime defterinden pratik
**Öncelik:** C · **SP:** 3

**Kabul Kriterleri**
- [ ] "Kayıtlı kelimelerle quiz" butonu → `QuizMode.SAVED`.

---

## E7 — Platform & Yayın (çapraz kesen)

| ID | Hikâye | Öncelik | SP |
|---|---|---|---|
| **US-31** | **Ayarlar ekranı:** günlük hedef ve seviye değiştirme, ses, bildirim saati, tema, gizlilik politikası bağlantısı, "ilerlemeyi sıfırla". DataStore/Room çift kaynağı tekilleştirilir (ADR-007). | M | 5 |
| **US-32** | **Günlük hatırlatma bildirimi:** WorkManager + `POST_NOTIFICATIONS` (API 33+) izni, kullanıcı saatinde; "serin tehlikede" bildirimi. (`:core:notification`) | S | 5 |
| **US-33** | **Yerelleştirme:** tüm metinler `strings.xml`; `values` (TR) + `values-en`; sabit kodlu TR/EN karışıklığı giderilir. | M | 5 |
| **US-34** | **Firebase Analytics + Crashlytics** (`:core:analytics` arayüzü); temel olaylar: onboarding_complete, quiz_complete, streak_milestone, ai_request. | S | 5 |
| **US-35** | **AdMob + UMP onayı** (`:core:ads`): quiz sonucu sonrası interstitial (frekans sınırlı), AI hakkı için ödüllü reklam; AB için onay formu. | S | 8 |
| **US-36** | **Gemini anahtar güvenliği:** başlıkta gönderim, Cloud Console paket+SHA-1 kısıtı; orta vadede Firebase Functions/Vertex AI in Firebase + App Check. | M | 5 |
| **US-37** | **Release yapılandırması:** R8 + `shrinkResources`, ProGuard kuralları, imzalama (CI secrets), `versionCode` otomasyonu, `words.json`/`DatabaseSeeder` kaldırma. → `analysis/go_live.md` | M | 5 |
| **US-38** | **CI/CD:** ktlint/detekt yeniden etkinleştirme, test raporları, tag ile Play internal track'e otomatik dağıtım. | S | 3 |
| **US-39** | **Test kapsamı:** ViewModel testleri (Turbine), repository testleri (Room in-memory), Compose UI duman testleri; domain kapsamı ≥ %80. | S | 5 |
| **US-40** | **Erişilebilirlik:** emoji butonlara `contentDescription`, TalkBack turu, büyük yazı tipinde taşma kontrolü, kontrast. | S | 3 |


---

## E8 — İçerik Kalitesi

### US-41 · Türkçe karşılıkların anlama göre düzeltilmesi
**Durum:** ✅ Tamamlandı (27.12.2026, #29 A1–A2, #30 B1–C1)  
**Öncelik:** M · **SP:** 5 · **Modül:** `core/data/content`, `core/data/tools`, `:core:data`

> **Bir** kullanıcı olarak, **kelimenin o kullanımdaki doğru Türkçe karşılığını öğrenmek istiyorum**, **böylece** yanlış anlam ezberlemeyeyim.

**Tespit (20.12.2026):** Katalogda aynı İngilizce kelime farklı türlerde ayrı kayıtlar olarak var (795 kelime, 511'i aynı seviyede), ama Türkçe karşılık türe/anlama göre değil kelimeye göre verilmiş:
- `light` sıfat → "ışık" (doğrusu: hafif / açık), `break` isim → "kırmak" (doğrusu: mola / ara), `advance` sıfat/isim/fiil → hep "ilerlemek".
- Bazı karşılıklar büyük harfle başlıyor (`present` → "Sunmak").

**Tespit (27.12.2026, inceleme sırasında):** Sorun sadece tekrar eden kelimelerde değil; tek kayıtlı kelimelerde de yanlış karşılıklar var (`horse` → "atış", `keep` → "kale", `watch` fiil → "kol saati", `serve` → "sert"). Tanımlar da sık sık başka bir anlamı anlatıyor (`fine` isim: tanım "Fransız brendisi", örnek "parking fine"); örnek cümleler ise öğrenilen (CEFR) anlamı gösteriyor.

**Ürün kararları (kullanıcı, 27.12.2026):** Tüm kayıtlar seviye seviye gözden geçirilir (PR 1: araçlar + A1–A2, PR 2: B1–C1) · anlamı örnek cümle belirler; Türkçe ona göre verilir, çelişen tanım da yeniden yazılır · düzeltmeler mevcut kurulumlara şema migration'ı ile ulaşır (A1–A2 v5, B1–C1 v6), `word_progress` korunur.

**Kabul Kriterleri**
- [x] Her kayıt için türe ve örnek cümledeki anlama uygun Türkçe karşılık ve tanım — A1–A2: 1011 kayıt (824 Türkçe, 466 tanım); B1–C1: 1474 kayıt (1266 Türkçe, 622 tanım, kelimeyle ilgisiz 3 örnek cümle).
- [x] Türkçe karşılıklar küçük harfle başlar (özel isimler `content/proper_turkish.txt`).
- [x] Katalog metin dosyasında (`core/data/content/words.tsv`); asset `build_asset_db.py` ile ondan üretilir. Mevcut kurulumlara `CatalogRefreshMigration` (v4 → v5, v5 → v6) ile ulaşır; `word_progress`, günün listesi ve yarım ders etkilenmez (ADR-004 "İçerik güncelleme yolu").
- [x] Doğrulama betiği `check_content.py` (CI'da): asset ↔ TSV uyumu, büyük harf, boş alan ve aynı İngilizce + farklı tür + aynı Türkçe kayıtlar. Artık tüm seviyelerde hata verir; gerçekten aynı olanlar `content/same_turkish_ok.txt`.

**Not:** Ders motoru (US-20) bu düzeltmeden bağımsız çalışır; o güne kadar günün listesinde her İngilizce kelimeden tek kayıt seçilir ve aynı Türkçeyi taşıyan kelimeler aynı soruda çeldirici olmaz. Seviye testi (US-42) de aynı kurallarla çeldirici seçer.

### US-42 · Gerçekçi seviye testi (uyarlanabilir)
**Durum:** ✅ Tamamlandı (23.12.2026, #27)  
**Öncelik:** M · **SP:** 8 · **Modül:** `:core:domain`, `:feature:onboarding` · **Tasarım:** `analysis/design/seviye_testi_tasarimi.md`

> **Yeni bir** kullanıcı olarak, **seviye testinin beni gerçek seviyeme yerleştirmesini istiyorum**, **böylece** ne çok kolay ne çok zor kelimelerle başlayayım.

**Tespit (22.12.2026):** Eski test her seviyeden birkaç soru sorup "geçti/kaldı" diyordu; şans payını (4 şıkta %25) ve Türkçeye geçmiş kelimeleri (`hotel` → "otel") hesaba katmıyordu. Aynı kullanıcı modeliyle yapılan simülasyonda A2–B2 kullanıcılarının ~%80'ini olduğundan yükseğe yerleştirdi (bir kullanıcı C1 çıktı, değildi).

**Ürün kararları (kullanıcı, 22.12.2026):** Uyarlanabilir test (CAT) · sonuç ekranı + başka seviye seçebilme · "Bilmiyorum" seçeneği · yönler karışık (EN→TR / TR→EN) · çeldiriciler aynı seviye ve türden · soru seviyesi gösterilmez · Türkçeye geçmiş kelimeler sorulmaz.

**Kabul Kriterleri**
- [x] Test B1'den başlar; her cevaptan sonra sıradaki soru tahmini seviyeye göre seçilir (IRT, şans payı dahil).
- [x] Sonuç yeterince kesinleşince biter (en az 12, en çok 30 soru); hiç bilmeyen 12 soruda A1 alır.
- [x] "Bilmiyorum" butonu; doğru/yanlış geri bildirimi gösterilmez.
- [x] Sonuç ekranı: seviye, seviye bazında doğru sayısı, "Start with B1" ve "Choose another level".
- [x] Simülasyon (5 seviye × 300 sanal kullanıcı): tam isabet ≥ %70, ±1 seviye ≥ %97, olduğundan yüksek ≤ %15; rastgele cevaplayan A2'yi geçmez.
- [x] Gerçek katalogla test baştan sona çözülebilir (her soruda 4 farklı şık, Türkçeye geçmiş kelime yok).

---

## Tamamlanma Tanımı (Definition of Done)

- [ ] Kabul kriterlerinin tamamı karşılandı.
- [ ] Yeni/değişen iş mantığı için birim test yazıldı; `./gradlew testDebugUnitTest` yeşil.
- [ ] `./gradlew lint` yeni uyarı üretmiyor.
- [ ] UI metinleri `strings.xml`'de (TR + EN).
- [ ] Şema değişikliği varsa Room migration + migration testi.
- [ ] PR `develop`'a açıldı, 1 onay alındı, CI geçti (CONTRIBUTING.md).

## Hazır Tanımı (Definition of Ready)

- [ ] Hikâye "Bir … olarak, … istiyorum, böylece …" formatında.
- [ ] Kabul kriterleri test edilebilir.
- [ ] Tahmin verildi; 8 SP üzerindeyse bölündü.
- [ ] Bağımlılıklar ve açık ürün kararları (BRD §8) netleşti.
