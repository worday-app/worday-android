# ADR-002: Gradle Convention Plugin'leri ve Version Catalog

- **Durum:** Kabul edildi
- **Tarih:** 30.04.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
11 Gradle modülünün her birinde `compileSdk`, `minSdk`, JVM hedefi, Compose ve Hilt yapılandırmasının tekrar edilmesi; sürüm kaymalarına, kopyala-yapıştır hatalarına ve bakım yüküne yol açar. `buildSrc` ise her değişiklikte tüm projenin yapılandırma önbelleğini geçersiz kılar.

## Karar
- `includeBuild("build-logic")` ile **bağımsız bir included build** içinde convention plugin'leri tanımlanır:
  | Plugin ID | Sorumluluk |
  |---|---|
  | `worday.android.library` | `compileSdk 36`, `minSdk 26`, JVM 11, coroutines |
  | `worday.android.library.compose` | Compose özelliği + BOM + Material3 |
  | `worday.android.hilt` | KSP + Hilt + hilt-work + WorkManager |
  | `worday.android.feature` | library + compose + hilt + navigation + lifecycle-viewmodel |
  | `worday.android.application` | (iskelet — henüz kullanılmıyor) |
- Tüm sürümler `gradle/libs.versions.toml` **Version Catalog**'unda tutulur; `TYPESAFE_PROJECT_ACCESSORS` ile `projects.core.domain` gibi tip güvenli modül referansları kullanılır.

## Sonuçlar
### Olumlu
- Yeni bir feature modülü **tek satırla** (`id("worday.android.feature")`) yapılandırılır.
- SDK/JVM sürümü tek bir yerden güncellenir.
- Dependabot/Renovate tek bir TOML dosyasını izleyerek tüm bağımlılıkları günceller.

### Olumsuz / Gözlemlenen
- `:app`, `worday.android.application` plugin'ini kullanmıyor; SDK değerleri `app/build.gradle.kts` içinde tekrarlanıyor.
- Bazı feature modülleri `worday.android.feature` zaten içerdiği halde `.compose` ve `.hilt` plugin'lerini tekrar uyguluyor (zararsız ama gürültü).
- `HiltConventionPlugin` WorkManager bağımlılıklarını Hilt kullanan **her** modüle ekliyor; gereksiz geniş.
- Catalog'da tanımlı ama hiç kullanılmayan girdiler (Firebase, AdMob, ktlint, kotlin-serialization) yanlış bir "entegre" algısı yaratıyor.

## Gelecekteki Avantajlar
- Test (JUnit5/MockK) yapılandırması bir `worday.android.test` / `worday.jvm.library` convention plugin'ine taşınarak tüm modüllere tek satırla eklenebilir.
- Detekt/ktlint, Jacoco kapsam raporu, R8 ayarları gibi çapraz kesen konular merkezi olarak uygulanabilir.
- Gradle yapılandırma önbelleği (configuration cache) ile uyumlu, hızlı derlemeler.

## Takip Aksiyonları
- [ ] `AndroidApplicationConventionPlugin`'i doldurup `:app`'te kullan.
- [ ] JUnit5 yapılandırmasını (şu an `:core:domain/build.gradle.kts` içinde) convention plugin'e taşı.
- [ ] Hilt plugin'inden WorkManager bağımlılıklarını ayır.
