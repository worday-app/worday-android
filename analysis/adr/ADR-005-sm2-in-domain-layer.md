# ADR-005: SM-2 Algoritmasının Saf Domain Katmanında Konumlandırılması

- **Durum:** Kabul edildi
- **Tarih:** 30.04.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
Uygulamanın temel değer önerisi aralıklı tekrardır. Algoritma seçenekleri:

| Seçenek | Değerlendirme |
|---|---|
| Leitner kutuları | Çok basit, kişiselleştirme zayıf |
| **SM-2 (SuperMemo-2)** | Kamuya açık, iyi belgelenmiş, Anki'nin temeli; kelime başına 3 parametre |
| FSRS | Daha isabetli ama parametre optimizasyonu ve daha karmaşık durum gerektirir |

Algoritmanın UI'dan, veritabanından ve Android'den bağımsız; kolayca test edilebilir ve ileride değiştirilebilir olması gerekir.

## Karar
- SM-2, `:core:domain` içinde durumsuz bir `object Sm2Algorithm` olarak uygulanır; girdi olarak domain `Word` modelini alır, **değiştirilmiş bir kopyasını** döner (immutable `copy`).
- Kalite ölçeği 0–5; uygulama ikili cevabı eşler: **doğru → 4, yanlış → 1.**
- Parametreler: başlangıç EF 2,5, alt sınır 1,3; aralıklar 1 → 6 → `interval × EF` (aşağı yuvarlama); `repetitionCount ≥ 3` → öğrenildi.
- Algoritma yalnızca `UpdateWordAfterQuizUseCase` üzerinden çağrılır; use case sonucu repository'ye yazar.

## Sonuçlar
### Olumlu
- Saf fonksiyon olduğu için **33 sınır durumu testi** emülatörsüz, milisaniyeler içinde çalışıyor (`Sm2AlgorithmTest`).
- Algoritma değişikliği (ör. FSRS'ye geçiş) tek bir dosyayı ve testlerini etkiler; arayüz (`Word → Word`) sabit kalır.
- Immutable tasarım, ViewModel'de durum karışıklığını önler.

### Olumsuz / Gözlemlenen
- **Zaman kaynağı gömülü:** `System.currentTimeMillis()` doğrudan çağrılıyor; testler zaman penceresiyle doğrulanmak zorunda. `Clock` parametresi önerilir.
- **İkili eşleme bilgi kaybettirir:** Kalite 4 EF'yi hiç değiştirmez (Δ = 0). Yani doğru cevaplar kelimeyi asla "kolaylaştırmaz"; yalnızca yanlışlar zorlaştırır → EF zamanla 1,3'e yakınsar. Cevap süresi veya "kolay/zor" butonu ile 3/4/5 ayrımı önerilir.
- **Üst sınır yok:** 60 ardışık doğru cevapta aralık `Int.MAX_VALUE`'ya doyuyor (testle doğrulandı). Pratikte 365 gün üst sınır önerilir.
- **Gecikme yok sayılıyor:** 100 gün geç tekrar edilen kelime, zamanında tekrar edilenle aynı aralığı alır (testle belgelendi).
- **Algoritma doğru ama akışa bağlı değil:** Doğru bilinen kelimeler bir daha quize girmiyor (bkz. backlog US-04).

## Gelecekteki Avantajlar
- `SpacedRepetitionScheduler` arayüzü arkasına alınarak SM-2 ve FSRS A/B testi yapılabilir.
- Domain'de olduğu için KMP ile iOS'ta aynı algoritma birebir kullanılabilir.
- Testler, gelecekteki algoritma değişikliklerinde regresyon güvencesi sağlar.

## Takip Aksiyonları
- [ ] `calculate(word, quality, now: Long = clock.millis())` imzası.
- [ ] `MAX_INTERVAL_DAYS = 365` sabiti.
- [ ] 3 seviyeli cevap (Zor/İyi/Kolay → 3/4/5) UX kararı.
