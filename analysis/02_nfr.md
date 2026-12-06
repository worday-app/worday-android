# Worday — Fonksiyonel Olmayan Gereksinimler Dokümanı (NFR)

| | |
|---|---|
| **Doküman No** | WD-NFR-02 |
| **Sürüm** | 1.0 (tersine mühendislik ile oluşturuldu) |
| **Tarih** | 05.12.2026 |
| **İlgili** | [01_brd.md](01_brd.md), [adr/](adr/) |

> Gereksinimler ISO/IEC 25010 kalite modeline göre gruplandırılmıştır. Her gereksinimin **mevcut uyum durumu** kod incelemesine dayanarak belirtilmiştir: ✅ Uyumlu · 🟡 Kısmen · ❌ Uyumsuz.

---

## 1. Offline-First Mimari

### 1.1 İlke
Uygulamanın tüm çekirdek işlevleri (onboarding, öğrenme, quiz, SM-2, seri, istatistik, kelime defteri, telaffuz) **internet bağlantısı olmadan** çalışmalıdır. Ağ bağlantısı yalnızca isteğe bağlı zenginleştirmeler (yapay zekâ örnek cümleleri, reklam, analitik) için kullanılır.

### 1.2 Gereksinimler

| No | Gereksinim | Durum | Kanıt / Not |
|---|---|---|---|
| NFR-OF-01 | Tüm kelime içeriği APK ile birlikte paketlenmiş SQLite veritabanından (`assets/worday.db`) ilk açılışta kopyalanmalıdır. İlk açılış için ağ gerekmez. | ✅ | `Room.createFromAsset("worday.db")` |
| NFR-OF-02 | Tek doğruluk kaynağı (Single Source of Truth) yerel veritabanıdır; UI yalnızca Room `Flow`'larını gözlemler. | ✅ | DAO'lar `Flow<…>` döner |
| NFR-OF-03 | Ağ gerektiren bir işlem öncesinde bağlantı kontrol edilmeli; bağlantı yoksa istek gönderilmeden kullanıcıya anlamlı durum döndürülmelidir. | ✅ | `NetworkObserver.isConnected` (`NET_CAPABILITY_VALIDATED`) → `GeminiResult.NoInternet` |
| NFR-OF-04 | Ağ hataları (DNS, zaman aşımı, 4xx/5xx) uygulamayı çökertmemeli, tiplenmiş hata sonuçlarına dönüştürülmelidir. | ✅ | `GeminiResult`, `WordayError` |
| NFR-OF-05 | Yapay zekâ ile üretilen örnek cümleler yerel olarak önbelleğe alınmalı; aynı kelime için ikinci kez ağ isteği yapılmamalıdır. | ❌ | Önbellek yok. Öneri: `ai_sentences` tablosu. |
| NFR-OF-06 | Telaffuz cihaz üzerindeki TTS motoruyla yapılmalıdır. | ✅ | `TtsHelper` |
| NFR-OF-07 | Ağ durumu değişimleri reaktif olarak izlenebilmelidir. | ✅ | `NetworkObserver.networkStatus` (`callbackFlow`) — henüz UI'da kullanılmıyor |
| NFR-OF-08 | Reklam ve analitik SDK'ları çevrimdışıyken uygulamanın açılışını veya akışını bloklamamalıdır. | — | Henüz entegre değil; entegrasyonda doğrulanmalı. |

---

## 2. Veri Güvenliği ve Gizlilik

### 2.1 Veri Sınıflandırması

| Veri | Hassasiyet | Konum | Cihaz dışına çıkar mı? |
|---|---|---|---|
| Kelime içeriği | Kamuya açık | Room | Hayır |
| Öğrenme ilerlemesi, seri, oturumlar | Düşük (kişisel ama hassas değil) | Room | Hayır (yedekleme hariç) |
| Tercihler | Düşük | DataStore | Hayır (yedekleme hariç) |
| Gemini isteği (yalnızca İngilizce kelime) | Kişisel veri içermez | Ağ | Evet → Google |
| Gemini API anahtarı | **Gizli** | `BuildConfig` | APK içinde ⚠ |
| Reklam kimliği, cihaz bilgisi (gelecek) | Kişisel veri (KVKK/GDPR) | AdMob/Firebase SDK | Evet → Google |

### 2.2 Gereksinimler

| No | Gereksinim | Durum | Kanıt / Not |
|---|---|---|---|
| NFR-SEC-01 | Gizli anahtarlar kaynak koda ve VCS'ye girmemelidir. | ✅ | `local.properties` ve `google-services.json` `.gitignore`'da |
| NFR-SEC-02 | Gizli anahtarlar **istemci uygulamasına gömülmemelidir;** ya bir arka uç vekil sunucusu (proxy) üzerinden ya da Firebase App Check ile korunan bir servis üzerinden kullanılmalıdır. | ❌ | Anahtar `BuildConfig.GEMINI_API_KEY` ile APK'ya gömülü; tersine mühendislikle elde edilebilir. Asgari önlem: Google Cloud Console'da anahtarı **Android uygulama paket adı + SHA-1** ile ve yalnızca Generative Language API ile sınırlamak. |
| NFR-SEC-03 | API anahtarı URL sorgu parametresinde değil, HTTP başlığında (`x-goog-api-key`) gönderilmelidir. | ❌ | `@Query("key")` kullanılıyor |
| NFR-SEC-04 | Release derlemelerinde HTTP gövde/başlık loglaması **kapalı** olmalıdır. | ❌ | `HttpLoggingInterceptor.Level.BODY` koşulsuz açık → anahtar Logcat'e düşer. `if (BuildConfig.DEBUG)` ile koşullanmalı. |
| NFR-SEC-05 | Tüm ağ trafiği yalnızca HTTPS üzerinden olmalı; cleartext trafik yasaklanmalıdır. | ✅ | targetSdk 36 varsayılanı cleartext'i engeller; base URL HTTPS. Ek güvence için `network_security_config.xml` önerilir. |
| NFR-SEC-06 | Release APK/AAB R8 ile küçültülmeli ve karartılmalıdır (obfuscation). | ❌ | `isMinifyEnabled = false` |
| NFR-SEC-07 | Debug logları (`Log.d`) release'de bulunmamalıdır. | ❌ | `QuizViewModel` içinde `QUIZ_DEBUG` logları. R8 `-assumenosideeffects` kuralı veya Timber önerilir. |
| NFR-SEC-08 | Uygulama verisi uygulamanın özel depolama alanında (`/data/data/<paket>`) tutulmalı; harici depolama kullanılmamalıdır. | ✅ | Room ve DataStore varsayılan konumda |
| NFR-SEC-09 | Yedekleme kapsamı bilinçli olarak tanımlanmalıdır (öğrenme ilerlemesi yedeklensin; gizli/önbellek veriler hariç). | 🟡 | `allowBackup="true"`, `data_extraction_rules.xml` şablon halinde (TODO). |
| NFR-SEC-10 | Yalnızca gerekli izinler istenmelidir. | ✅ | `INTERNET`, `ACCESS_NETWORK_STATE`. Bildirim eklenince `POST_NOTIFICATIONS` (API 33+) çalışma zamanında istenmeli. |
| NFR-SEC-11 | Kişisel veri işleme KVKK ve GDPR'a uygun olmalı; Gizlilik Politikası ve Play Console "Veri Güvenliği" formu kod davranışıyla tutarlı olmalıdır. | ❌ | Henüz politika yok → `analysis/legal/` |
| NFR-SEC-12 | Kişiselleştirilmiş reklam için AB/EEA/BK kullanıcılarından Google UMP SDK ile onay alınmalıdır. | — | AdMob entegrasyonuyla birlikte zorunlu. |
| NFR-SEC-13 | Gemini isteklerine kullanıcıya ait hiçbir tanımlayıcı veya serbest metin eklenmemelidir. | ✅ | Prompt yalnızca kelimeyi içerir. Prompt enjeksiyonuna karşı kelime DB'den gelir (kullanıcı girdisi değil). |
| NFR-SEC-14 | Veritabanı şifrelemesi (SQLCipher) **gerekli değildir**; saklanan veriler hassas kişisel veri içermez. | ✅ (bilinçli karar) | Hesap/kimlik verisi eklenirse yeniden değerlendirilmelidir. |

---

## 3. Arka Plan İşleri

### 3.1 Mevcut ve Planlanan İşler

| İş | Tetikleyici | Kısıtlar | Durum |
|---|---|---|---|
| `StreakResetWorker` | Periyodik, 24 saat; ilk çalışma gece 00:01 | Pil kısıtı yok; ağ gerekmez | ❌ Çalışmıyor |
| Günlük hatırlatma bildirimi | Periyodik, kullanıcı saati (vars. 20:00) | Ağ gerekmez | ❌ Yok |
| Tekrar hatırlatması ("X kelime tekrar bekliyor") | Günlük | Ağ gerekmez | ❌ Yok (öneri) |

### 3.2 Gereksinimler

| No | Gereksinim | Durum | Kanıt / Not |
|---|---|---|---|
| NFR-BG-01 | Ertelenebilir, garantili arka plan işleri **WorkManager** ile yürütülmelidir (Doze ve uygulama bekleme modlarına uyumlu). | ✅ | `PeriodicWorkRequestBuilder` |
| NFR-BG-02 | Periyodik işler **benzersiz (unique)** olarak kuyruğa alınmalı; her uygulama açılışında çoğalmamalıdır. | ✅ | `enqueueUniquePeriodicWork(..., UPDATE)` |
| NFR-BG-03 | Hilt ile bağımlılık alan worker'lar için `HiltWorkerFactory` WorkManager yapılandırmasına verilmeli ve varsayılan `WorkManagerInitializer` manifest'ten kaldırılmalıdır. | ❌ | **Eksik — worker hiç örneklenemez.** `WordayApplication : Configuration.Provider` + manifest `tools:node="remove"` gerekli. |
| NFR-BG-04 | Worker'lar idempotent olmalıdır; aynı gün birden fazla çalışması veya geç çalışması yanlış sonuç üretmemelidir. | 🟡 | Mantık idempotent ancak tarih eşleşmesi hatalı (oturum tarihi gün başına normalize edilmiyor). Öneri: worker yerine `lastQuizCompletedDate`'e dayalı "uygulama açılışında tembel değerlendirme" + worker'ı yalnızca bildirim için kullanmak. |
| NFR-BG-05 | Geçici hatalarda `Result.retry()` ile üstel geri çekilme uygulanmalıdır. | ✅ | `catch → Result.retry()` |
| NFR-BG-06 | Periyodik işin kesin saatte çalışması garanti edilmediğinden, iş kuralı doğruluğu tam zamanlamaya bağımlı olmamalıdır. | ❌ | Seri sıfırlama yalnızca worker'a bağlı. |
| NFR-BG-07 | Ağır veritabanı işlemleri ana iş parçacığında yapılmamalıdır. | ✅ | Room `suspend`/`Flow` + `viewModelScope` |
| NFR-BG-08 | Saat dilimi ve yaz saati değişiklikleri gün sınırı hesaplarını bozmamalıdır. | 🟡 | `Calendar.getInstance()` yerel saat kullanıyor; `ONE_DAY_MILLIS` sabiti DST günlerinde 23/25 saatlik günlerde kayma yaratır. `java.time.LocalDate` + enjekte edilebilir `Clock` önerilir. |

---

## 4. Performans

| No | Gereksinim | Hedef | Durum |
|---|---|---|---|
| NFR-PERF-01 | Soğuk başlangıç (splash dahil) | ≤ 1,5 sn (orta segment cihaz) | 🟡 Ölçülmedi. İlk açılışta 1,3 MB DB kopyalanır. Baseline Profile önerilir. |
| NFR-PERF-02 | Günlük kelime sorgusu | ≤ 50 ms | ✅ Muhtemel; `level` + `repetitionCount` üzerinde **indeks yok** → eklenmeli. |
| NFR-PERF-03 | Kart kaydırma / animasyon | 60 fps, jank < %1 | 🟡 Ölçülmedi. |
| NFR-PERF-04 | Gemini yanıt süresi | Bağlantı 15 sn, okuma 30 sn zaman aşımı; kullanıcıya yükleniyor durumu | ✅ Zaman aşımları tanımlı |
| NFR-PERF-05 | APK/AAB boyutu | ≤ 15 MB (indirme) | 🟡 Kullanılmayan `words.json` (2,2 MB) kaldırılmalı; R8 + kaynak küçültme açılmalı. |

---

## 5. Güvenilirlik ve Veri Bütünlüğü

| No | Gereksinim | Durum | Not |
|---|---|---|---|
| NFR-REL-01 | Uygulama güncellemelerinde kullanıcı ilerlemesi **asla kaybolmamalıdır.** | ❌ | `fallbackToDestructiveMigration()`; ayrıca ilerleme içerik tablosunda. Her şema değişikliği için açık `Migration` + `room.schemaLocation` ile şema geçmişi zorunlu. |
| NFR-REL-02 | İçerik güncellemesi (yeni kelimeler, düzeltmeler) kullanıcı ilerlemesini etkilemeden yapılabilmelidir. | ❌ | Öneri: `words` (salt okunur içerik) ve `word_progress` (kullanıcı durumu) tablolarına ayırma — bkz. ADR-004. |
| NFR-REL-03 | Çökme içermeyen oturum oranı | ≥ %99,5 | Ölçüm için Crashlytics gerekli. |
| NFR-REL-04 | Bilinmeyen enum değerleri (seviye/tür) çökmeye yol açmamalıdır. | 🟡 | `WordLevel.valueOf` / `WordType.valueOf` güvenli değil; `runCatching { } ?: OTHER` önerilir. |
| NFR-REL-05 | Quiz ilerlemesi süreç ölümüne (process death) dayanıklı olmalıdır. | ❌ | `QuizState` yalnızca bellekte; `SavedStateHandle` önerilir. |

---

## 6. Sürdürülebilirlik ve Test Edilebilirlik

| No | Gereksinim | Durum |
|---|---|---|
| NFR-MNT-01 | Clean Architecture katman kuralları: `domain` hiçbir Android/çerçeve bağımlılığı içermez; `feature` modülleri `data` yerine yalnızca `domain`'e bağımlı olur. | 🟡 Domain temiz; ancak feature → data ve network → data bağımlılıkları var. |
| NFR-MNT-02 | Ortak build mantığı convention plugin'lerde toplanır; bağımlılık sürümleri version catalog'dadır. | ✅ |
| NFR-MNT-03 | Domain katmanı birim test kapsamı ≥ %80; ViewModel'ler için Turbine ile akış testleri. | 🟡 SM-2 ve `UpdateWordAfterQuizUseCase` kapsandı (39 test). |
| NFR-MNT-04 | CI her PR'da lint, birim test ve derlemeyi çalıştırır. | ✅ (ktlint kapalı) |
| NFR-MNT-05 | Zamana bağlı mantık enjekte edilebilir bir saat (`Clock`/`TimeProvider`) üzerinden çalışmalıdır. | ❌ `System.currentTimeMillis()` doğrudan kullanılıyor. |

---

## 7. Kullanılabilirlik, Erişilebilirlik ve Yerelleştirme

| No | Gereksinim | Durum |
|---|---|---|
| NFR-UX-01 | Tüm UI metinleri `strings.xml` kaynaklarında olmalı; TR (varsayılan) ve EN dilleri desteklenmelidir. | ❌ Metinler sabit kodlu, TR/EN karışık. |
| NFR-UX-02 | Tüm etkileşimli öğeler için `contentDescription`; minimum dokunma alanı 48dp; TalkBack ile kullanılabilirlik. | 🟡 Emoji butonlar (🔊) için açıklama yok. |
| NFR-UX-03 | Kart kaydırmanın erişilebilir alternatifi (buton) bulunmalıdır. | ❌ |
| NFR-UX-04 | Açık/koyu tema ve dinamik yazı boyutu desteği. | 🟡 Doğrulanmalı. |
| NFR-UX-05 | Edge-to-edge ve splash ekran API'leri. | ✅ |

---

## 8. Uyumluluk ve Dağıtım

| No | Gereksinim | Durum |
|---|---|---|
| NFR-CMP-01 | minSdk 26 (Android 8.0) — aktif cihazların ~%95+'ı. targetSdk Play'in güncel zorunluluğunu karşılamalıdır. | ✅ (36) |
| NFR-CMP-02 | Play'e AAB formatında, Play App Signing ile yüklenir. | ❌ İmzalama yapılandırması yok → `go_live.md` |
| NFR-CMP-03 | Sürüm kodu her yüklemede otomatik artırılır (CI). | ❌ Sabit `versionCode = 1` |
| NFR-CMP-04 | Gizlilik politikası URL'si, Veri Güvenliği formu, içerik derecelendirmesi, reklam beyanı tamamlanmalıdır. | ❌ → `analysis/legal/` |

---

## 9. Öncelikli Düzeltme Listesi (NFR açısından)

1. NFR-BG-03 — `HiltWorkerFactory` (seri sıfırlama hiç çalışmıyor).
2. NFR-SEC-04 / 07 — Release loglarını kapat.
3. NFR-REL-01 — Destructive migration'ı kaldır, şema geçmişini aç.
4. NFR-SEC-02 / 03 — Anahtarı başlığa taşı, Cloud Console kısıtlaması; orta vadede proxy.
5. NFR-SEC-06 — R8 + kurallar.
6. NFR-UX-01 — Yerelleştirme.
