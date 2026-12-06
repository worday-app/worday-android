# Worday — Proje Röntgeni (Teknik Durum Raporu)

> **Rapor tarihi:** 05.12.2026  
> **İncelenen dal:** `fix/build-setup` (son commit: `e3a9c00`, 17.05.2026)  
> **Kapsam:** `:app`, `:build-logic`, `:core:*` (5 modül), `:feature:*` (5 modül) — 99 Kotlin dosyası, paketlenmiş `worday.db`, CI iş akışı.

---

## 1. Yönetici Özeti

Worday; Türkçe konuşan kullanıcılara İngilizce kelime öğreten, **SM-2 aralıklı tekrar** algoritmasına dayalı, **offline-first** bir Android uygulamasıdır. Proje ~7 haftalık yoğun bir geliştirme döneminin (30.04 – 17.05.2026) ardından yaklaşık **6,5 aydır** dokunulmamıştır.

| Alan | Olgunluk | Yorum |
|---|---|---|
| Mimari iskelet (modüller, DI, convention plugin) | 🟢 %85 | Sağlam, genişletilebilir. Birkaç bağımlılık yönü hatası var. |
| Veri katmanı (Room + DataStore) | 🟡 %65 | Çalışıyor; ancak migration stratejisi yok, iki ayrı "doğruluk kaynağı" var. |
| Domain (SM-2, use case'ler) | 🟡 %60 | Algoritma doğru; **akışa yalnızca ilk quizde dahil oluyor** (tekrar oturumu yok). |
| Network (Gemini) | 🟠 %40 | İstemci hazır, **UI'a bağlanmamış**, kota mantığı stub. |
| Feature ekranları | 🟡 %55 | Tüm ana ekranlar mevcut; istatistikler kısmen sahte veri, Wordbook'a kelime eklenemiyor. |
| Arka plan işleri | 🔴 %20 | `StreakResetWorker` **hiç çalışamaz** (HiltWorkerFactory yok) ve tarih karşılaştırması hatalı. |
| Firebase / AdMob | 🔴 %0 | Yalnızca version catalog'da tanımlı; kodda hiç kullanılmıyor. |
| Test | 🔴 ~%2 | Bu çalışmaya kadar sıfır test vardı; şimdi `:core:domain` için 39 birim test eklendi. |
| Yayına hazırlık (release) | 🔴 %10 | R8 kapalı, imzalama yok, release logları açık, API anahtarı APK'ya gömülü. |

**Genel tahmin:** Ürün MVP'nin yaklaşık **%55–60**'ı seviyesinde. Temel öğrenme döngüsü (onboarding → günlük kelime → quiz → seri) uçtan uca çalışıyor; ancak uygulamanın vaat ettiği "aralıklı tekrar" deneyimi henüz gerçekleşmiyor.

---

## 2. Modül Haritası ve Bağımlılık Grafiği

```
                         ┌──────────┐
                         │   :app   │  MainActivity, NavGraph, WordayApplication
                         └────┬─────┘
     ┌──────────┬─────────────┼──────────────┬───────────────┐
     ▼          ▼             ▼              ▼               ▼
:feature:   :feature:     :feature:      :feature:       :feature:
onboarding   learn         quiz          wordbook          stats
     │          │             │              │               │
     └──────────┴──────┬──────┴──────────────┴───────────────┘
                       ▼
     :core:ui ── :core:common      :core:data ◄── :core:network (⚠ gereksiz)
                                       │               │
                                       └──► :core:domain ◄┘
```

| Modül | İçerik | Durum |
|---|---|---|
| `:build-logic:convention` | 5 convention plugin (`worday.android.library`, `.compose`, `.hilt`, `.feature`, `.application`) | ✅ Çalışıyor. `application` plugin'i boş; `:app` onu kullanmıyor. |
| `:core:domain` | Modeller, repository arayüzleri, 11 use case, `Sm2Algorithm` | ✅ Saf Kotlin mantığı. Android library olarak tanımlı (JVM modülü olabilirdi). |
| `:core:data` | Room (3 tablo), DAO'lar, DataStore, repository impl., `StreakResetWorker`, kullanılmayan `DatabaseSeeder` | 🟡 |
| `:core:network` | Retrofit + OkHttp, `GeminiApiService`, `GeminiRepositoryImpl`, `NetworkObserver` | 🟠 UI'a bağlı değil. |
| `:core:common` | `UiState`, `UiEvent`, `NetworkResult`, Flow uzantıları | ✅ |
| `:core:ui` | "Warm Paper" teması, ortak bileşenler, `TtsHelper` | ✅ |
| `:feature:onboarding` | Welcome, LevelTest, LevelSelection, GoalSelection | ✅ Çalışıyor. |
| `:feature:learn` | Home (swipe kartları), Learn (kelime kartı) | 🟡 |
| `:feature:quiz` | Quiz (çoktan seçmeli), QuizResult | 🟡 |
| `:feature:wordbook` | Kayıtlı kelimeler, filtre, arama | 🟠 Kelime kaydetme girişi yok. |
| `:feature:stats` | Seri, istatistik ızgarası, haftalık grafik, seviye dağılımı | 🟠 Kısmen sahte veri. |

**README'de vaat edilip hiç oluşturulmamış modüller:** `:core:analytics`, `:core:ads`, `:core:notification`, `:core:testing`.

---

## 3. Teknoloji Yığını (gerçekte kullanılan)

| Katman | Teknoloji | Sürüm |
|---|---|---|
| Build | AGP 8.10.0, Gradle 9.3.1, Kotlin 2.2.10, KSP | — |
| SDK | `compileSdk/targetSdk 36`, `minSdk 26`, JVM 11 | — |
| UI | Jetpack Compose (BOM 2024.09.00), Material 3, Navigation Compose 2.9.0 | ⚠ BOM eski |
| DI | Hilt 2.56 (+ hilt-work, hilt-navigation-compose) | — |
| Veri | Room 2.7.1 (prepackaged DB), DataStore Preferences 1.1.4 | — |
| Ağ | Retrofit 2.11 + Gson, OkHttp 4.12 | — |
| Arka plan | WorkManager 2.10.1 | ⚠ fabrika eksik |
| Ses | Android `TextToSpeech` (Locale.US) | — |
| Firebase / AdMob | Catalog'da tanımlı, **plugin ve bağımlılık uygulanmamış** | ❌ |
| Test | JUnit5 + MockK + coroutines-test (yeni eklendi, yalnızca `:core:domain`) | 🆕 |

---

## 4. Hazır Olan Kısımlar ✅

1. **Onboarding akışı:** Hoş geldin → 15 soruluk seviye testi (A1–C1 × 3 soru, %60 eşik) veya manuel seviye seçimi → günlük hedef (5/10/15/20) → DataStore + Room'a kayıt.
2. **Splash + yönlendirme:** `installSplashScreen()`; DataStore'dan onboarding durumu çözülene kadar splash ekranda kalıyor.
3. **İçerik veritabanı:** `assets/worday.db` — **5.604 kelime** (A1: 914, A2: 927, B1: 878, B2: 1.526, C1: 1.359). Türkçe karşılık, tanım, IPA, 2 örnek cümle.
4. **Günlük kelime seçimi:** Seviye bazlı, deterministik "karıştırılmış" sıralama (`(id * 2654435761) % 999999937`) + offset.
5. **Home ekranı:** Tinder tarzı sürükle-bırak kartlar, günlük ilerleme, "yarının kelimeleri" bulanık önizleme, tekrar listesi.
6. **Quiz:** Günün kelimeleriyle çoktan seçmeli quiz (4 şık), %60 geçme eşiği, sonuç ekranı, günde bir kez tamamlama kilidi, çift seri artışı düzeltilmiş.
7. **SM-2 algoritması:** Ease factor, tekrar sayısı, aralık hesabı; quiz cevaplarında kelimeye uygulanıyor.
8. **Wordbook:** Kayıtlı kelimeleri listeleme, arama, All/Learning/Learned filtresi, silme onayı.
9. **TTS telaffuz:** Learn ekranında çevrimdışı telaffuz.
10. **Gemini istemcisi:** İstek/yanıt modelleri, hata eşlemesi (429 → kota, 5xx, timeout, UnknownHost).
11. **CI:** GitHub Actions — lint, unit test, debug APK (PR ve push'ta).

---

## 5. Ucu Açık Bırakılmış Yerler ve Riskler

### 5.1 🔴 Kritik (uygulamayı bozan veya vaadi boşa çıkaran)

| # | Bulgu | Konum |
|---|---|---|
| K1 | **`StreakResetWorker` hiç örneklenemez.** `@HiltWorker` kullanılıyor ama `WordayApplication` `Configuration.Provider` + `HiltWorkerFactory` sağlamıyor; varsayılan başlatıcı da kaldırılmamış. Seri hiç sıfırlanmaz. | `WordayApplication.kt`, `StreakResetWorker.kt` |
| K2 | **Worker çalışsa bile yanlış karar verir:** `DailySession.date` `System.currentTimeMillis()` ile kaydediliyor, worker ise `date = dünün 00:00'ı` ile birebir eşleşme arıyor → hiçbir zaman bulamaz → seriyi her gece sıfırlar. | `QuizViewModel.finishQuiz`, `DailySessionDao.getSessionByDate` |
| K3 | **Aralıklı tekrar döngüsü yok.** Quiz yalnızca `repetitionCount = 0` olan yeni kelimeleri soruyor. Doğru bilinen kelime bir daha hiçbir quize girmiyor; "Tekrar Zamanı" listesi yalnızca gösterim amaçlı. SM-2 fiilen tek seferlik çalışıyor. | `WordDao.getDailyWords`, `QuizViewModel` |
| K4 | **Offset kayması:** Quizde doğru bilinen kelimeler havuzdan (`repetitionCount = 0`) düşüyor, ardından `wordOffset += goal` yapılıyor → her gün `goal` kadar hiç görülmemiş kelime atlanıyor. | `UserProgressDao.completeQuiz` |
| K5 | **C2 seviyesinde içerik yok.** DB'de 0 adet C2 kelime var; ama seviye testi tüm seviyeleri geçene C2 atıyor ve manuel seçimde C2 sunuluyor → Home ve Quiz boş kalıyor. | `LevelTestViewModel.detectLevel`, `LevelSelectionScreen` |
| K6 | **Wordbook'a kelime eklenemiyor.** `LearnViewModel.onSaveWord()` hiçbir UI öğesinden çağrılmıyor → Wordbook her zaman boş. | `LearnScreen.kt` |
| K7 | **İstatistik sayaçları hiç güncellenmiyor:** `totalWordsLearned`, `totalCorrectAnswers`, `totalAnswers` yazılmıyor → "words learned" ve "accuracy" daima 0. | `UserProgressRepositoryImpl`, `QuizViewModel` |

### 5.2 🟠 Yüksek

| # | Bulgu |
|---|---|
| Y1 | **Başarısız quizde "Tekrar dene"** farklı kelimeler getirir: SM-2 ilk denemede zaten uygulandığı için doğru bilinenler havuzdan çıkmış olur; kelimelere SM-2 iki kez uygulanır. |
| Y2 | **Gemini entegrasyonu UI'a bağlı değil;** `getRemainingFreeRequests()` sabit `2` döner, `consumeRequest()` boş ("Faz 2" yorumu). DataStore'da ilgili anahtarlar hazır ama kullanılmıyor. |
| Y3 | **Model adı `gemini-1.5-flash` sabit kodlanmış;** bu model ailesi Google tarafından kullanımdan kaldırılmış olabilir — canlıya çıkmadan güncel modelle doğrulanmalı. |
| Y4 | **Güvenlik:** API anahtarı `BuildConfig` ile APK'ya gömülü ve URL query parametresinde gönderiliyor; `HttpLoggingInterceptor.Level.BODY` release'de de açık → anahtar Logcat'e yazılır. |
| Y5 | `fallbackToDestructiveMigration()` + kullanıcı ilerlemesinin içerik tablosunda (`words`) tutulması → herhangi bir şema/DB güncellemesinde **tüm kullanıcı ilerlemesi silinir**. |
| Y6 | Release build'de `isMinifyEnabled = false`, imzalama yapılandırması yok, ProGuard kuralları boş. |
| Y7 | Stats: Seviye dağılımı **sabit kodlanmış oranlarla** üretiliyor; "due for review" sayısı tamamlanmamış oturum sayısından hesaplanıyor (yanlış metrik); haftalık grafik takvim günlerine değil son 7 kayda dayanıyor ve DESC sıralı listede `takeLast` en eski kayıtları alıyor. |

### 5.3 🟡 Orta / Teknik Borç

- **İki doğruluk kaynağı:** Seviye ve günlük hedef hem DataStore'da hem `user_progress` tablosunda; uygulama Room'dakini okuyor, DataStore'dakiler ölü veri.
- `:core:network` → `:core:data` bağımlılığı gereksiz (Clean Architecture ihlali eğilimi). Feature modülleri doğrudan `:core:data`'ya bağımlı (`UserPreferencesDataStore` ViewModel'lere enjekte ediliyor).
- İki ayrı `UiState` tanımı (`core:common` ve `core:domain`) — domain'deki kullanılmıyor.
- `isSameDay()` üç ViewModel'de kopyalanmış; zaman kaynağı (`Clock`) enjekte edilemiyor → test edilebilirlik düşük.
- `DatabaseSeeder` + `words.json` (2,2 MB) ölü kod/varlık; ayrıca `EXCLAMATION` türünü üretir ki `WordType` enum'unda yok → çalıştırılsa çöker. APK boyutunu gereksiz büyütür.
- `Room exportSchema = true` ama `room.schemaLocation` tanımlı değil; şema geçmişi tutulmuyor.
- `QuizViewModel` içinde `android.util.Log.d("QUIZ_DEBUG", …)` debug logları; Home ekranında `"Kelime sayısı"`, `"Index"` debug metinleri.
- UI metinleri sabit kodlu ve **Türkçe/İngilizce karışık**; `strings.xml` yalnızca `app_name` içeriyor.
- `Screen.WordDetail` rotası tanımlı ama ekran yok. Quiz ekranında geri butonu yok (`onNavigateBack` kullanılmıyor).
- Home'daki swipe yönü (biliyorum/bilmiyorum) yok sayılıyor; Learn ekranındaki "Don't know" doğrudan quize atıyor.
- Bildirim/hatırlatma altyapısı yok (DataStore'da `notification_hour` vb. anahtarlar hazır).
- Ayarlar ekranı yok (hedef/seviye değiştirme, ses, bildirim).
- `allowBackup = true`, `data_extraction_rules.xml` içinde şablon TODO duruyor.
- Compose BOM (2024.09) ve bazı kütüphaneler güncel değil; CI'da ktlint devre dışı.

---

## 6. Kalite ve Test Durumu

| Ölçüt | Önce | Sonra (bu çalışma) |
|---|---|---|
| Birim test sayısı | 0 (yalnızca şablon `ExampleUnitTest`) | **39** (`Sm2AlgorithmTest` 33, `UpdateWordAfterQuizUseCaseTest` 6) |
| Test altyapısı | Yok | `:core:domain` için JUnit5 + MockK + coroutines-test |
| UI / entegrasyon testi | 0 | 0 |

Çalıştırma: `./gradlew :core:domain:testDebugUnitTest`

---

## 7. Önerilen Yol Haritası (özet)

1. **Sprint 1 — Stabilizasyon:** K1–K7 kritik hatalar, debug çıktılarının temizlenmesi, C2 kısıtı.
2. **Sprint 2 — Gerçek aralıklı tekrar:** Tekrar oturumu (review quiz), offset modelinin yeniden tasarımı, istatistiklerin gerçek veriye bağlanması, kullanıcı ilerlemesinin içerik tablosundan ayrılması + migration.
3. **Sprint 3 — Özellik tamamlama:** Gemini örnek cümleleri + kota, Wordbook kaydetme/detay, bildirimler, ayarlar, i18n.
4. **Sprint 4 — Yayına hazırlık:** R8, imzalama, secrets yönetimi, Firebase/AdMob (+ UMP onayı), gizlilik politikası, Play Console.

Ayrıntılı görev listesi: [`agile/backlog.md`](../agile/backlog.md) · Yayın rehberi: [`analysis/go_live.md`](go_live.md)
