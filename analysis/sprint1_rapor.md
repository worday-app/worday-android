# Sprint 1 Raporu — "Bozuk hiçbir şey kalmasın"

**Tarih:** 06.12.2026 · **Dal:** `fix/build-setup` · **Kapsam:** US-01, US-02, US-03, US-04, US-05, US-06, US-12, US-18

Bu belge, Sprint 1'de neyin neden değiştiğini ve nasıl test edildiğini ekipteki herkesin (geliştirici olmayanlar dahil) anlayacağı dilde anlatır.

---

## 1. Özet

| | Önce | Sonra |
|---|---|---|
| Seri (streak) | Hiç sıfırlanmıyordu | Gün kaçırılınca 0 olur, en iyi seri korunur |
| Günlük kelimeler | Her gün 10 kelime gösterilmeden atlanıyordu | Hiç çalışılmamış kelimeler sırayla gelir |
| Yanlış bilinen kelime | Bir daha hiç gösterilmiyordu | Tekrar listesine düşer |
| "Tekrar dene" | Farklı kelimeler getiriyordu | Aynı kelimeler, aynı sıra |
| İleri seviye kullanıcı | Boş ana ekran (C2 içeriği yok) | En fazla C1; içerik bitince bilgi mesajı |
| Kelime defteri | Ekleme butonu yoktu, hep boştu | Kartlarda kaydet/kaldır butonu |
| İstatistikler | Hep 0 | Her quizden sonra güncellenir |
| Ekrandaki debug yazıları | Vardı | Temizlendi |
| Release APK boyutu | Küçültme kapalıydı | 2,6 MB (R8 açık) |
| API anahtarı | URL'de ve loglarda görünüyordu | HTTP başlığında; release'de log yok |

---

## 2. Yapılan işler (sorun → kullanıcı etkisi → çözüm)

### 2.1 Seri hiç sıfırlanmıyordu (US-01, US-02)
- **Sorun:** Her gece seriyi kontrol eden arka plan görevi hiç çalışmıyordu. Görevi oluşturan "fabrika" ayarı (androidx `hilt-compiler` ve WorkManager yapılandırması) eksikti. Görev çalışabilseydi bile tarihleri yanlış karşılaştırdığı için **her gece** seriyi sıfırlayacaktı.
- **Kullanıcı ne yaşıyordu:** 10 gün uygulamaya girmese bile serisi aynı kalıyordu.
- **Çözüm:** Eksik ayar eklendi. Ayrıca seri artık uygulama her açıldığında son başarılı quiz tarihinden hesaplanıyor (dün ya da bugün değilse 0). Gece görevi yalnızca veritabanını tutarlı tutuyor; çalışmasa bile kullanıcı doğru seriyi görür. Saat dilimi ve yaz saati geçişlerine dayanıklı.

### 2.2 Günlük kelimeler atlanıyordu
- **Sorun:** Kullanıcının listede nerede kaldığı bir sayaçla tutuluyordu. Quiz bitince hem bilinen kelimeler listeden çıkıyor hem de sayaç ileri gidiyordu, yani ilerleme iki kez sayılıyordu.
- **Kullanıcı ne yaşıyordu:** Her gün 10 kelime hiç gösterilmeden kayboluyordu. Yanlış bilinen kelimeler bir daha gelmiyordu.
- **Çözüm:** Sayaç kaldırıldı. Kural artık şu: "Bu seviyede hiç çalışılmamış kelimelerden 10 tanesini göster." Yanlış bilinen kelime ertesi gün tekrar listesine düşer.

### 2.3 "Tekrar dene" farklı kelimeler getiriyordu (US-05, US-18)
- **Sorun:** Her cevaptan hemen sonra kelimenin durumu kaydediliyordu.
- **Çözüm:** Kelime ilerlemesi (SM-2) artık yalnızca quiz **geçildiğinde** (≥ %60) kaydediliyor. Kalınırsa kelimeler değişmiyor. Tüm kayıtlar tek bir veritabanı işleminde (transaction) yapılıyor; telefon quizin ortasında kapanırsa yarım kayıt kalmaz.

### 2.4 İleri seviye kullanıcı boş ekran görüyordu (US-03)
- **Sorun:** Seviye testinde her şeyi bilen kullanıcıya C2 atanıyordu, ama uygulamada C2 kelimesi yok (C1'e kadar 5.604 kelime var).
- **Çözüm:** En yüksek seviye C1. C2 seçeneği kaldırıldı, daha önce C2 atanmış kullanıcılar otomatik olarak C1'e alınıyor. Bir seviyedeki kelimeler bitince "Bu seviyede yeni kelime kalmadı" mesajı çıkıyor.

### 2.5 Kelime defterine kelime eklenemiyordu (US-04)
- **Sorun:** Kaydetme kodu vardı ama ekranda ona bağlı bir buton yoktu.
- **Çözüm:** Kelime kartlarına 🔖 butonu eklendi. Bir kez basınca kaydeder, tekrar basınca kaldırır.

### 2.6 İstatistikler hep 0'dı (US-06)
- **Çözüm:** Cevap sayıları her quizden sonra ekleniyor. "Öğrenilen kelime" sayısı ayrı bir sayaçta tutulmak yerine doğrudan veritabanından sayılıyor, böylece sayaç kayması yaşanmaz.

### 2.7 Home ve Learn ekranları uyumsuzdu (US-12)
- **Çözüm:** Learn ekranı kelimelerin detaylı görünümü oldu: tanım, iki örnek cümle, telaffuz, kaydet ve Önceki/Sonraki düğmeleri. İlerleme iki ekranda ortak tutuluyor.

### 2.8 Temizlik ve ek düzeltmeler
- Ekrandaki debug yazıları ve geliştirici logları silindi.
- **Geri tuşu:** Quiz sonuç ekranından geri basınca tekrar sonuç ekranına dönülüyordu; düzeltildi.
- **İki doğru şık:** Aynı Türkçe anlama sahip kelimeler yüzünden iki şık birden doğru görünebiliyordu; düzeltildi.
- Veritabanında bilinmeyen bir seviye veya tür değeri artık uygulamayı çökertmiyor, varsayılan değere düşüyor.
- **Splash ekranı:** "Hazır" kararı ekran çizimine bağlıydı; artık ayarlar okunur okunmaz veriliyor. Bu bağımlılık UI testlerinin sonsuza kadar beklemesine yol açıyordu. Ayrıca onboarding bitince gezinme yapısının gereksiz yere baştan kurulması da ortadan kalktı.

### 2.9 Güvenlik ve performans
- Gemini API anahtarı URL'den `x-goog-api-key` başlığına taşındı (URL'ler sunucu ve proxy loglarına düşer).
- Release sürümde HTTP loglama kapalı. Debug sürümde de anahtar loglarda maskeleniyor.
- R8 (kod küçültme ve karartma) ve kaynak küçültme açıldı, gerekli koruma kuralları yazıldı.
- Kullanılmayan `words.json` (2,2 MB) ve onu okuyan eski kod silindi.

---

## 3. Ürün kararları

1. **Başarısız quizde SM-2 uygulanmaz.** "Aynı kelimelerle tekrar dene" ancak böyle tutarlı çalışabiliyor.
2. **En yüksek seviye C1.** C2 içeriği eklenene kadar C2 seçeneği gösterilmiyor.
3. **Seri, okunduğu anda hesaplanıyor.** Gece görevine bağımlı değil.
4. **Learn ekranı detay görünümü oldu.** Ayrı bir çalışma akışı değil.

---

## 4. Testler — ne var, nasıl çalıştırılır?

**Son çalıştırma (06.12.2026, Pixel 6 emülatörü, Android 14):** 67 birim + 21 veri katmanı + 3 UI testi, hepsi geçti. Veri katmanı testleri yaklaşık 2 saniye, UI testleri yaklaşık 26 saniye sürüyor.

### 4.1 Birim testler (bilgisayarda, emülatörsüz) — 67 test
Küçük kod parçalarını tek tek, saniyeler içinde kontrol eder.

| Dosya | Neyi test ediyor |
|---|---|
| `Sm2AlgorithmTest` | Üst üste yanlış cevap, 100 gün sonra açma, sınır değerleri |
| `StreakRulesTest` | Gün kaçırma, aynı gün iki quiz, yılbaşı, saatin geri alınması |
| `QuizRulesTest` | %60 eşiği, boş quiz |
| `TimeProviderTest` | Gece yarısı, yaz saati geçişi |
| `CompleteQuizUseCaseTest` | Geçince ve kalınca ne olduğu, hata durumu (MockK ile) |
| `UpdateWordAfterQuizUseCaseTest` | SM-2 sonucunun doğru yazılması |

```bash
./gradlew :core:domain:testDebugUnitTest
open core/domain/build/reports/tests/testDebugUnitTest/index.html
```

### 4.2 Veri katmanı testleri (emülatörde, gerçek veritabanı) — `core/data/src/androidTest` — 21 test
Gerçek Room veritabanı (bellekte) ve **sahte saat** (`FakeTimeProvider`) kullanır. Test kodu `time.advanceDays(3)` diyerek günler ileri gidebilir. Cihaz saatini değiştirmeye, root yetkisine veya gece yarısını beklemeye gerek yoktur.

| Dosya | Senaryolar |
|---|---|
| `UserProgressRepositoryTest` | Ardışık günlerde seri artışı; aynı gün iki başarıda seri bir kez artar; gün kaçırılınca seri 0 olur, en iyi seri korunur; başarısız quiz seriye dokunmaz; C2 → C1; gün başına tek oturum kaydı |
| `WordRepositoryTest` | Günün kelimeleri yalnızca hiç çalışılmamış ve doğru seviyedekilerden gelir; liste gün içinde değişmez; bugün ve yarın çakışmaz; yanlış bilinen kelime tekrar listesine düşer; kaydet/kaldır; bilinmeyen değerde çökme olmaz |
| `CompleteQuizIntegrationTest` | Başarılı quizden sonra ertesi gün yeni kelimeler gelir, atlama olmaz; başarısız quizde kelimeler değişmez; transaction ortasında hata olursa her şey geri alınır |
| `StreakResetWorkerTest` | Gece görevi gün kaçırılmışsa seriyi sıfırlar, dün tamamlanmışsa dokunmaz; geçici hatada yeniden dener, 3 denemeden sonra vazgeçer |

```bash
./gradlew :core:data:connectedDebugAndroidTest
```

### 4.3 Arayüz (UI) testleri (emülatörde, uygulama gerçekten açılır) — `app/src/androidTest` — 2 akış testi (+1 örnek test)
Uygulama başlatılır, butonlara gerçekten dokunulur ve ekran kontrol edilir. Gerçek `worday.db` yerine her testte sıfırdan, bellekte bir veritabanı kullanılır (Hilt `TestDatabaseModule`); testler birbirini etkilemez.

| Dosya | Akış |
|---|---|
| `QuizFlowTest` | Quiz 4/10 ile kalınır → seri 0, kelimeler değişmez → "Tekrar dene" aynı kelimeleri aynı sırayla getirir → 8/10 ile geçilir → seri 1, sayaçlar 20/12 → ana sayfada "Bugünü tamamladın!" görünür |
| `WordbookFlowTest` | Ana sayfadaki kartta 🔖 → Kelime Defteri'nde görünür → silinir → "No saved words yet" görünür |

```bash
./gradlew :app:connectedDebugAndroidTest
```

> Emülatör testlerinden önce emülatörde animasyonları kapatmak testleri hızlandırır ve kararsızlığı azaltır:
> Ayarlar → Geliştirici seçenekleri → üç "animasyon ölçeği" ayarını kapat.

### 4.4 Otomatik çalıştırma (CI)
`.github/workflows/ci.yml` her PR'da otomatik çalışır:
- **Lint**, **Unit Tests**, **Build Debug APK:** derleme, birim testler, lint (önceden vardı)
- **Instrumented Tests (Emulator)** (yeni): GitHub sunucusunda bir Android emülatörü açar ve 4.2 ile 4.3'teki testleri çalıştırır

Bir test kırılırsa PR kırmızı görünür. Test raporları PR sayfasındaki "Artifacts" bölümünden indirilebilir.

### 4.5 Güvenlik ve performans — dürüst durum
| Konu | Durum | Nasıl doğrulanır |
|---|---|---|
| API anahtarı loglarda | ✅ Kodla engellendi | Release APK'da `adb logcat \| grep -i goog-api-key` boş çıkmalı |
| API anahtarı APK içinde | ❌ **Hâlâ duruyor** | `jadx-gui` ile APK'da arama yapılabilir. Kesin çözüm sunucu tarafı proxy (US-36). O zamana kadar Google Cloud Console'da anahtar paket adı ve SHA-1 ile kısıtlanmalı |
| Otomatik güvenlik taraması | ⏳ Yapılmadı | MobSF (Docker) ile APK taranabilir |
| APK boyutu | ✅ Ölçüldü: 2,6 MB | `ls -la app/build/outputs/apk/release/` |
| Açılış süresi | ⏳ Anlamlı ölçüm yok | Release sürüm gerçek cihazda: `adb shell am start -W …` → `TotalTime` < 1500 ms |
| Takılma ve bellek | ⏳ Yapılmadı | Android Studio Profiler; ileride Macrobenchmark ve Baseline Profile |

---

## 5. Bilinen riskler ve sonraki adımlar

1. **Veritabanı sürümü:** Paketlenmiş `worday.db` sürüm numarası 0, Room 1 bekliyor. Normal kullanımda veri korunuyor (emülatörde doğrulandı). Ama veritabanı sürümü artırılırsa `fallbackToDestructiveMigration` kullanıcı ilerlemesini silebilir. **US-10 (Sprint 2)** bu riski kullanıcı ilerlemesini içerik tablosundan ayırarak çözer.
2. **Release APK cihazda çalıştırılmadı.** Derleme ve R8 kuralları doğrulandı; cihaz testi Sprint 4'te yapılacak.
3. **API anahtarı APK'da** (yukarıya bakın).
4. **Sprint 2:** Gerçek tekrar oturumu ve kullanıcı ilerlemesinin içerik tablosundan ayrılması.
