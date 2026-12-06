# Worday — İş Gereksinimleri Dokümanı (BRD)

| | |
|---|---|
| **Doküman No** | WD-BRD-01 |
| **Sürüm** | 1.0 (tersine mühendislik ile oluşturuldu) |
| **Tarih** | 05.12.2026 |
| **Kaynak** | `:core:domain` (SM-2, use case'ler), `:core:data` (Room, DataStore), `:core:network` (Gemini), `:feature:*` |
| **Durum** | Taslak — ürün sahibi onayı bekliyor |

> Bu doküman mevcut kaynak koddan geriye doğru çıkarılmıştır. Her iş kuralının yanında kodda nerede uygulandığı (veya henüz uygulanmadığı) belirtilmiştir. **[MEVCUT]** = kodda uygulanmış, **[KISMİ]** = eksik/hatalı uygulanmış, **[PLANLI]** = kodda altyapısı var ama işlev yok.

---

## 1. Amaç ve Kapsam

### 1.1 İş Problemi
Türkçe konuşan İngilizce öğrenicileri, kelimeleri kısa süreli ezberleyip hızla unutmaktadır. Mevcut çözümlerin çoğu sürekli internet bağlantısı, abonelik veya yoğun reklam gerektirmektedir.

### 1.2 Ürün Vizyonu
"Her gün az ama kalıcı": Kullanıcıya her gün seviyesine uygun, hedeflediği sayıda yeni kelime sunan; bilimsel olarak kanıtlanmış aralıklı tekrar (SM-2) ile kelimeleri unutulmadan hemen önce yeniden soran; internet olmadan çalışan bir mobil kelime öğrenme uygulaması.

### 1.3 Hedef Kitle
- Birincil: A1–C1 seviyesinde, Türkçe ana dilli İngilizce öğrenicileri (öğrenciler, YDS/YÖKDİL/IELTS adayları, çalışanlar).
- İkincil (gelecek): Global açılım ile farklı ana dillerdeki öğreniciler.

### 1.4 Kapsam
| Kapsam İçi | Kapsam Dışı (v1) |
|---|---|
| Kelime öğrenme, quiz, aralıklı tekrar, seri, istatistik, kelime defteri, TTS, yapay zekâ örnek cümleleri, reklam | Kullanıcı hesabı / bulut senkronizasyonu, sosyal özellikler, dilbilgisi dersleri, konuşma pratiği, iOS |

---

## 2. Paydaşlar

| Paydaş | Rol | Beklenti |
|---|---|---|
| Son kullanıcı | Öğrenici | Hızlı, eğlenceli, kalıcı öğrenme; çevrimdışı kullanım |
| Ürün sahibi / Geliştirici ekip | Geliştirme, yayın | Sürdürülebilir mimari, düşük işletme maliyeti |
| Google (Play, Gemini, Firebase, AdMob) | Platform / servis sağlayıcı | Politika uyumu |
| Reklam verenler | Gelir kaynağı | Görünürlük |

---

## 3. Sözlük

| Terim | Tanım |
|---|---|
| **SM-2** | SuperMemo-2 aralıklı tekrar algoritması. Her kelime için bir sonraki tekrar tarihini hesaplar. |
| **Ease Factor (EF)** | Kelimenin kullanıcı için "kolaylık katsayısı". Başlangıç 2,5; alt sınır 1,3. |
| **Tekrar sayısı (repetitionCount)** | Kelimenin art arda doğru bilinme sayısı. Yanlış cevapta sıfırlanır. |
| **Aralık (intervalDays)** | İki tekrar arasındaki gün sayısı. |
| **Günlük hedef (dailyGoal)** | Kullanıcının günde öğrenmek istediği yeni kelime sayısı. |
| **Seri (streak)** | Art arda quizin başarıyla tamamlandığı gün sayısı. |
| **Offset** | Seviye havuzunda kullanıcının ilerlediği konum. |
| **Öğrenilmiş kelime** | `repetitionCount ≥ 3` olan kelime. |

---

## 4. İş Kuralları

### 4.1 Onboarding ve Seviye Belirleme

| No | Kural | Durum | Kaynak |
|---|---|---|---|
| BR-01 | Uygulama ilk açılışta onboarding akışını gösterir; tamamlandıktan sonra doğrudan ana ekran açılır. | [MEVCUT] | `MainActivity`, `UserPreferencesDataStore.isOnboardingCompleted` |
| BR-02 | Kullanıcı seviyesini **seviye testi** ile veya **manuel seçim** ile belirleyebilir; testi atlayabilir (varsayılan A1). | [MEVCUT] | `WelcomeScreen`, `LevelTestScreen`, `LevelSelectionScreen` |
| BR-03 | Seviye testi A1, A2, B1, B2, C1 seviyelerinin her birinden rastgele **3 kelime** içerir (toplam 15 soru). | [MEVCUT] | `LevelTestViewModel.QUESTIONS_PER_LEVEL` |
| BR-04 | Her soru 4 şıklıdır; yanlış şıklar test içindeki diğer kelimelerin Türkçe karşılıklarından seçilir. | [MEVCUT] | `prepareQuestion()` |
| BR-05 | Tespit edilen seviye, kullanıcının **doğruluk oranının %60'ın altına düştüğü ilk seviyedir.** Tüm seviyeler geçilirse sistem C2 atar. | [KISMİ] — İçerikte C2 kelimesi yok; C2 atanırsa öğrenme havuzu boş kalır. **Karar gerekli:** C1'de sınırla veya C2 içeriği ekle. | `detectLevel()` |
| BR-06 | Kullanıcı günlük hedef olarak 5, 10 (önerilen), 15 veya 20 kelime seçer. | [MEVCUT] | `GoalSelectionScreen` |
| BR-07 | Onboarding sonunda seviye ve hedef kalıcı olarak saklanır. | [MEVCUT] (iki yerde: DataStore + Room — tekilleştirilmeli) | `OnboardingViewModel.completeOnboarding` |

### 4.2 Günlük Öğrenme Döngüsü

| No | Kural | Durum | Kaynak |
|---|---|---|---|
| BR-10 | Her gün kullanıcıya kendi seviyesinden, daha önce hiç çalışılmamış (`repetitionCount = 0`) **dailyGoal** adet kelime sunulur. | [MEVCUT] | `WordDao.getDailyWords` |
| BR-11 | Kelime sırası tüm kullanıcılar için deterministik ama alfabetik olmayan bir karıştırma ile belirlenir. | [MEVCUT] | `ORDER BY (id * 2654435761) % 999999937` |
| BR-12 | Yeni gün, cihazın yerel takvim gününe göre belirlenir; gün değiştiğinde `todayOffset = wordOffset`, `todaySeenCount = 0` yapılır. | [MEVCUT] | `HomeViewModel.loadWords`, `UserProgressDao.startNewDay` |
| BR-13 | Kullanıcı günün kelimelerini kart kaydırarak görür; kaldığı kart konumu uygulama kapansa da korunur. | [MEVCUT] | `todaySeenCount` |
| BR-14 | Tüm kartlar görüldükten sonra quiz başlatılabilir. | [MEVCUT] | `HomeState.allWordsSeen` |
| BR-15 | Kullanıcı ertesi günün kelimelerini kilitli/bulanık olarak önizler (motivasyon). | [MEVCUT] | `HomeScreen` |
| BR-16 | Kart kaydırma yönü (sağ = biliyorum, sol = bilmiyorum) öğrenme kaydına yansımalıdır. | [KISMİ] — Yön UI'da var, iş mantığında yok sayılıyor. | `FlashcardItem.onSwiped` |
| BR-17 | Kullanıcı bir kelimeyi kelime defterine kaydedebilmelidir. | [KISMİ] — Use case var, UI girişi yok. | `LearnViewModel.onSaveWord` |
| BR-18 | Kelime İngilizce telaffuzu cihaz üzerindeki TTS ile, internet olmadan seslendirilir. | [MEVCUT] | `TtsHelper` |

### 4.3 Quiz ve Değerlendirme

| No | Kural | Durum | Kaynak |
|---|---|---|---|
| BR-20 | Quiz günün kelimelerinden oluşur; her soru İngilizce kelime için 4 Türkçe şık sunar. | [MEVCUT] | `QuizViewModel` |
| BR-21 | Soru sırası gün bazlı tohum (seed) ile karıştırılır; aynı gün aynı sıra gelir. | [MEVCUT] | `Random(seed = yyyyMMdd)` |
| BR-22 | Quiz **geçme eşiği %60** doğruluktur. | [MEVCUT] | `finishQuiz()` |
| BR-23 | Her cevaptan sonra ilgili kelimenin SM-2 parametreleri güncellenir (doğru = kalite 4, yanlış = kalite 1). | [MEVCUT] | `UpdateWordAfterQuizUseCase` |
| BR-24 | Quiz günde **bir kez** başarıyla tamamlanabilir; tamamlandıktan sonra aynı gün tekrar açılmaz. | [MEVCUT] | `lastQuizCompletedDate` |
| BR-25 | Başarılı quiz sonrası kullanıcının seviye havuzundaki konumu `dailyGoal` kadar ilerler. | [KISMİ] — Doğru bilinen kelimeler havuzdan zaten çıktığı için çift ilerleme (kelime atlama) oluşur. | `completeQuiz` |
| BR-26 | Başarısız quizde kullanıcı aynı kelimelerle tekrar deneyebilir. | [KISMİ] — Tekrar denemede farklı kelimeler gelir. | `QuizResultScreen.onRetry` |
| BR-27 | Her quiz denemesi tarih, çalışılan kelime, doğru ve toplam cevap sayısıyla günlük oturum olarak kaydedilir. | [MEVCUT] (tarih gün başına normalize edilmeli) | `RecordDailySessionUseCase` |

### 4.4 Aralıklı Tekrar Motoru (SM-2)

| No | Kural | Durum |
|---|---|---|
| BR-30 | Cevap kalitesi 0–5 aralığındadır; aralık dışı değer reddedilir. | [MEVCUT] |
| BR-31 | Yeni EF = EF + (0,1 − (5 − q) × (0,08 + (5 − q) × 0,02)); **EF hiçbir zaman 1,3'ün altına inmez.** | [MEVCUT] |
| BR-32 | Kalite < 3 (yanlış): tekrar sayısı 0'a, aralık 1 güne sıfırlanır; öğrenildi bayrağı kalkar. | [MEVCUT] |
| BR-33 | Kalite ≥ 3 (doğru): 1. doğru → 1 gün, 2. doğru → 6 gün, sonrası → önceki aralık × yeni EF (aşağı yuvarlanır). | [MEVCUT] |
| BR-34 | Bir sonraki tekrar tarihi = değerlendirme anı + aralık. Gecikmiş tekrarlarda gecikme süresi hesaba katılmaz. | [MEVCUT] |
| BR-35 | 3 ve üzeri art arda doğru cevaplanan kelime "öğrenilmiş" sayılır. | [MEVCUT] |
| BR-36 | Tekrar tarihi gelmiş kelimeler (`nextReviewDate ≤ şimdi`, `repetitionCount > 0`) kullanıcıya **tekrar oturumunda sorulmalıdır.** | [KISMİ] — Yalnızca listeleniyor (ilk 5), sorulmuyor. |
| BR-37 | Aralık için üst sınır tanımlanmalıdır (öneri: 365 gün). | [PLANLI/YOK] — Şu an Int.MAX_VALUE'ya kadar büyüyebilir. |

### 4.5 Seri (Streak) ve Motivasyon

| No | Kural | Durum |
|---|---|---|
| BR-40 | Quiz başarıyla tamamlandığında, aynı gün daha önce artırılmadıysa seri 1 artar. | [MEVCUT] |
| BR-41 | En uzun seri, mevcut seri onu geçtiğinde güncellenir. | [MEVCUT] (`MAX()` SQL) |
| BR-42 | Kullanıcı bir takvim gününü quiz tamamlamadan geçirirse ertesi gün seri **0'a** düşer; kontrol her gece 00:01'de arka planda yapılır. | [KISMİ] — Worker başlatılamıyor ve tarih eşlemesi hatalı. |
| BR-43 | Kullanıcı, belirlediği saatte günlük hatırlatma bildirimi alır (varsayılan 20:00). | [PLANLI] — DataStore anahtarları var, bildirim yok. |

### 4.6 Kelime Defteri (Wordbook)

| No | Kural | Durum |
|---|---|---|
| BR-50 | Kayıtlı kelimeler listelenir; İngilizce veya Türkçe metinle aranabilir (büyük/küçük harf duyarsız). | [MEVCUT] |
| BR-51 | Liste Tümü / Öğreniliyor / Öğrenildi olarak filtrelenebilir. | [MEVCUT] |
| BR-52 | Kelime defterden çıkarılırken onay istenir. | [MEVCUT] |
| BR-53 | Seviye ve kelime türüne göre filtreleme. | [PLANLI] (README'de vaat edilmiş) |
| BR-54 | Kelimeye dokunulduğunda detay ekranı açılır. | [PLANLI] (`Screen.WordDetail` rotası var) |

### 4.7 İstatistikler

| No | Kural | Durum |
|---|---|---|
| BR-60 | Mevcut ve en uzun seri gösterilir. | [MEVCUT] |
| BR-61 | Toplam öğrenilen kelime ve genel doğruluk oranı gösterilir. | [KISMİ] — Sayaçlar hiç güncellenmiyor (daima 0). |
| BR-62 | Tekrar bekleyen kelime sayısı gösterilir. | [KISMİ] — Yanlış metrikle hesaplanıyor. |
| BR-63 | Son 7 takvim gününde çalışılan kelime sayısı grafikle gösterilir. | [KISMİ] — Takvim günü değil son 7 kayıt kullanılıyor. |
| BR-64 | Öğrenilen kelimelerin seviyelere dağılımı gösterilir. | [KISMİ] — Sabit kodlu sahte oranlar. |

### 4.8 Yapay Zekâ Destekli Örnek Cümleler (Gemini)

| No | Kural | Durum | Kaynak |
|---|---|---|---|
| BR-70 | Her kelime için veritabanında 2 adet çevrimdışı örnek cümle bulunur. | [MEVCUT] | `exampleSentence1/2` |
| BR-71 | Kullanıcı isteğe bağlı olarak Gemini API'den **3 ek örnek cümle** talep edebilir. | [PLANLI] — Use case ve istemci var, UI yok. | `GetExampleSentencesUseCase` |
| BR-72 | Ücretsiz kullanıcıya günlük sınırlı sayıda (kodda varsayılan: **2**) yapay zekâ talebi hakkı verilir; yalnızca **başarılı** yanıt hak düşürür. | [KISMİ] — Kota sabit 2, düşürme işlemi stub. | `GeminiRepositoryImpl` |
| BR-73 | İnternet yoksa istek gönderilmez; kullanıcıya "çevrimdışı" durumu gösterilir. | [MEVCUT] (repository seviyesinde) | `NetworkObserver.isConnected` |
| BR-74 | Gemini'ye **yalnızca İngilizce kelimenin kendisi** gönderilir; kullanıcıya ait hiçbir kişisel veri gönderilmez. | [MEVCUT] | `buildPrompt()` |
| BR-75 | Kota aşımı (HTTP 429), sunucu hatası (5xx), zaman aşımı ve bağlantı hataları ayrı ayrı ele alınır. | [MEVCUT] | `GeminiRepositoryImpl` |
| BR-76 | Ödüllü reklam izleyerek ek yapay zekâ hakkı kazanılabilir. | [ÖNERİ] — Kodda yok; AdMob ile iş modeli önerisi. |

### 4.9 Gelir Modeli

| No | Kural | Durum |
|---|---|---|
| BR-80 | Uygulama ücretsizdir; gelir AdMob reklamlarından elde edilir. | [PLANLI] — Kodda AdMob entegrasyonu yok. |
| BR-81 | Reklamlar öğrenme akışını (kart, quiz sorusu) kesmemelidir; yalnızca doğal geçiş noktalarında (quiz sonucu) gösterilir. | [ÖNERİ] |
| BR-82 | AB/BK/İsviçre kullanıcılarından kişiselleştirilmiş reklam için onay (UMP/CMP) alınır. | [ÖNERİ — yasal zorunluluk] |

---

## 5. Veri Varlıkları (İş Perspektifi)

| Varlık | Açıklama | Saklama |
|---|---|---|
| **Kelime (Word)** | İngilizce, Türkçe, tanım, IPA, seviye, tür, 2 örnek cümle + kullanıcıya özgü SM-2 durumu ve "kaydedildi" bayrağı | Room `words` (5.604 kayıt, uygulamayla birlikte gelir) |
| **Kullanıcı İlerlemesi** | Seviye, hedef, seri, sayaçlar, offset'ler, son çalışma/quiz tarihleri | Room `user_progress` (tek satır, `userId = 1`) |
| **Günlük Oturum** | Tarih, çalışılan kelime, doğru/toplam cevap, tamamlandı mı | Room `daily_sessions` |
| **Tercihler** | Onboarding durumu, ses, bildirim, bildirim saati, AI kullanım sayacı | DataStore `user_preferences` |

**İçerik dağılımı:** A1 914 · A2 927 · B1 878 · B2 1.526 · C1 1.359 · **C2 0** · Toplam 5.604.  
**Tür dağılımı:** İsim 2.912 · Fiil 1.237 · Sıfat 1.047 · Zarf 364 · Diğer 44.

---

## 6. Temel Kullanıcı Senaryoları

1. **İlk kullanım:** Uygulamayı aç → "Başla" → 15 soruluk test → seviye B1 tespit edildi → günlük 10 kelime seç → Ana ekran.
2. **Günlük çalışma:** Ana ekran → 10 kartı kaydır → "Quiz'e Başla" → 8/10 doğru (%80, geçti) → seri +1 → "Bugünü tamamladın" → yarının kelimeleri açılır.
3. **Başarısız quiz:** 5/10 (%50) → "Tekrar dene" → aynı kelimelerle yeniden quiz *(hedeflenen davranış)*.
4. **Tekrar:** 6 gün sonra, önceden öğrenilen kelimeler "Tekrar Zamanı" oturumunda sorulur *(hedeflenen davranış — henüz yok)*.
5. **Yapay zekâ cümlesi:** Kelime kartında "✨ Daha fazla örnek" → çevrimiçiyse Gemini 3 cümle üretir, kalan hak 1'e düşer *(hedeflenen davranış — henüz UI yok)*.

---

## 7. Başarı Ölçütleri (KPI Önerileri)

| KPI | Hedef (ilk 3 ay) |
|---|---|
| Onboarding tamamlama oranı | ≥ %80 |
| D1 / D7 / D30 elde tutma | ≥ %40 / %20 / %10 |
| Günlük quiz tamamlama oranı (aktif kullanıcı) | ≥ %60 |
| Ortalama seri uzunluğu | ≥ 5 gün |
| Çökme içermeyen kullanıcı oranı | ≥ %99,5 |
| Play Store puanı | ≥ 4,4 |

---

## 8. Varsayımlar, Kısıtlar ve Açık Kararlar

**Varsayımlar:** Tek kullanıcı/tek cihaz; hesap yok. Cihazda İngilizce TTS motoru mevcut.  
**Kısıtlar:** minSdk 26 (Android 8.0); Gemini ücretsiz katman kotaları; Google Play politikaları.

**Ürün sahibinin karar vermesi gereken açık konular:**
1. C2 seviyesi: İçerik mi eklenecek, yoksa seviye C1'de mi sınırlandırılacak?
2. Kart kaydırmada "bilmiyorum" seçeneği SM-2'ye girdi olarak mı kullanılacak?
3. Tüm seviye havuzu bittiğinde otomatik bir üst seviyeye geçilecek mi?
4. Günlük ücretsiz yapay zekâ hakkı (2) ve ödüllü reklamla ek hak modeli onaylanıyor mu?
5. Uygulama arayüz dili: Tamamen Türkçe mi, cihaz diline göre TR/EN mi?
