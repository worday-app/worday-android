# ADR-001: Çok Modüllü Clean Architecture + MVVM

- **Durum:** Kabul edildi
- **Tarih:** 30.04.2026 (retrospektif kayıt: 05.12.2026)
- **Karar vericiler:** Geliştirme ekibi

## Bağlam
Worday iki geliştiricinin paralel çalıştığı, beş ayrı ürün alanı (onboarding, öğrenme, quiz, kelime defteri, istatistik) olan bir uygulamadır. İş kuralları (SM-2, seri, günlük hedef) uzun ömürlü olup UI'dan bağımsız test edilebilmelidir. Tek modüllü bir yapı; derleme sürelerini uzatır, katman ihlallerini derleyici seviyesinde engelleyemez ve paralel geliştirmede birleştirme çakışmalarını artırır.

## Karar
Proje **katman bazlı çekirdek modüller** ve **özellik bazlı feature modülleri** olarak bölünmüştür:

```
:app                     → Kompozisyon kökü: Navigation, Application, MainActivity
:feature:{onboarding, learn, quiz, wordbook, stats} → Ekran + ViewModel (MVVM)
:core:domain             → Modeller, repository arayüzleri, use case'ler, SM-2 (çerçeveden bağımsız)
:core:data               → Room, DataStore, repository implementasyonları, Worker
:core:network            → Retrofit/Gemini istemcisi
:core:ui                 → Tema, ortak Compose bileşenleri, TTS
:core:common             → UiState, UiEvent, NetworkResult
```

- **Bağımlılık kuralı:** Bağımlılıklar içe doğru akar; `domain` hiçbir modüle bağımlı değildir. `data` ve `network`, `domain` arayüzlerini uygular (Dependency Inversion).
- **Sunum deseni:** MVVM — `@HiltViewModel` + tek `MutableStateFlow<XState>` (UDF), tek seferlik olaylar için `SharedFlow<UiEvent>`.
- Feature modülleri **birbirine bağımlı değildir;** ekranlar arası geçiş `:app` içindeki `NavGraph` ile yapılır.

## Sonuçlar

### Olumlu
- **Paralel geliştirme:** Git geçmişi her feature'ın ayrı PR'la (#8–#11) çakışmasız birleştirildiğini gösteriyor.
- **Artımlı derleme:** Bir feature'daki değişiklik yalnızca o modülü ve `:app`'i yeniden derler.
- **Test edilebilirlik:** `Sm2Algorithm` ve use case'ler Android olmadan JVM'de test edilebiliyor (39 test, emülatörsüz).
- **Değiştirilebilirlik:** Room yerine başka bir depolama veya Gemini yerine başka bir LLM sağlayıcısı, yalnızca ilgili `core` modülü değiştirilerek takılabilir.

### Olumsuz / Gözlemlenen sapmalar
- **Katman ihlalleri:** Tüm feature modülleri `:core:data`'ya bağımlı; `OnboardingViewModel` ve `LearnViewModel` doğrudan `UserPreferencesDataStore` enjekte ediyor. `:core:network` → `:core:data` bağımlılığı gereksiz.
- `:core:domain` bir Android library olarak tanımlı; saf `kotlin("jvm")` modülü olsaydı Android bağımlılığı derleme seviyesinde imkânsız olurdu ve testler daha hızlı çalışırdı.
- İki ayrı `UiState` (`core:common`, `core:domain`) — kavramsal tekrar.
- Bazı ViewModel'ler use case yerine doğrudan repository kullanıyor (`LevelTestViewModel`, `HomeViewModel`).

## Gelecekteki Avantajlar
- Dinamik özellik modüllerine (Play Feature Delivery) geçiş için hazır yapı (ör. ileride "Dilbilgisi" modülü isteğe bağlı indirilebilir).
- Kotlin Multiplatform'a geçişte `:core:domain` doğrudan `commonMain`'e taşınabilir → iOS sürümü için iş kuralları yeniden yazılmaz.
- Yeni geliştiriciler tek bir feature modülünde izole çalışabilir.

## Takip Aksiyonları
- [ ] Feature modüllerinden `:core:data` bağımlılığını kaldır; DataStore'u domain arayüzü arkasına al.
- [ ] `:core:network` → `:core:data` bağımlılığını kaldır.
- [ ] `:core:domain`'i JVM modülüne dönüştür (veya `com.android.lint` ile kısıtla).
- [ ] Modül bağımlılık kurallarını CI'da doğrula (ör. `dependency-analysis-gradle-plugin`).
