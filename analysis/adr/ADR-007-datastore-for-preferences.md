# ADR-007: Tercihler için DataStore

- **Durum:** Kabul edildi — **revizyon önerildi**
- **Tarih:** 01.05.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
Onboarding durumu, ses/bildirim tercihleri, bildirim saati, yapay zekâ kullanım sayacı gibi küçük anahtar-değer verilerinin saklanması gerekir. `SharedPreferences` ana iş parçacığında senkron I/O yapabilir, hata yönetimi ve tip güvenliği zayıftır.

## Karar
- **Jetpack DataStore (Preferences)** kullanılır; `UserPreferencesDataStore` `@Singleton` sınıfı tüm anahtarları `Flow<T>` olarak sunar.
- Okuma hatalarında `catch { emit(emptyPreferences()) }` ile varsayılan değerlere düşülür.
- `MainActivity` splash ekranını `isOnboardingCompleted` akışı ilk değeri üretene kadar tutar.

## Sonuçlar
### Olumlu
- Asenkron, coroutine tabanlı, işlemsel (transactional) yazma.
- Splash + onboarding yönlendirmesi titreşimsiz (flicker-free) çalışıyor.

### Olumsuz / Gözlemlenen
- **Çift doğruluk kaynağı:** `daily_word_goal` ve `selected_level` hem DataStore'a hem Room `user_progress`'e yazılıyor; uygulama yalnızca Room'u okuyor. Ayarlar ekranı eklendiğinde senkronizasyon hatası riski.
- `UserPreferencesDataStore` `:core:data` içinde somut sınıf olarak ViewModel'lere enjekte ediliyor; domain arayüzü yok (bkz. ADR-001).
- Tanımlı ama kullanılmayan anahtarlar: ses, bildirim, bildirim saati, AI sayaç.

## Önerilen Revizyon
- **Kural:** *Öğrenme durumu* (seviye, hedef, seri, offset) → **yalnızca Room.** *Cihaz/UI tercihleri* (onboarding, ses, bildirim, tema, AI kotası) → **yalnızca DataStore.**
- DataStore'dan `daily_word_goal` ve `selected_level` kaldırılır (veya geçiş için bir kez okunup silinir).
- Domain'de `UserPreferencesRepository` arayüzü tanımlanır.

## Gelecekteki Avantajlar
- Ayarlar ekranı, bildirim zamanlaması ve AI kotası hazır anahtarlar üzerine hızla inşa edilebilir.
- İleride tip güvenli **Proto DataStore**'a geçiş, arayüz sayesinde tüketicileri etkilemez.
