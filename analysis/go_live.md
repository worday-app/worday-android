# Worday — Google Play Yayına Çıkış (Go-Live) Rehberi

| | |
|---|---|
| **Tarih** | 05.12.2026 |
| **Hedef** | Google Play Store — önce *Internal testing*, sonra *Closed* → *Production* |
| **Paket adı** | `com.wordayapp.worday` (yayından sonra **değiştirilemez**) |
| **İlgili** | [02_nfr.md](02_nfr.md) · [agile/backlog.md](../agile/backlog.md) (US-34 … US-38) · [legal/](legal/) |

> ⚠️ **Mevcut durum özeti (kod taraması):**
> - Gemini anahtarı `core/network/build.gradle.kts` içinde `local.properties`'ten okunup `BuildConfig`'e gömülüyor; release'de HTTP BODY loglaması açık.
> - **Firebase ve AdMob kodda entegre değil** (yalnızca `libs.versions.toml`'da tanımlı). CI `google-services.json` dosyasını yazıyor ama Google Services plugin'i uygulanmamış.
> - `release` build tipinde `isMinifyEnabled = false`, imzalama yapılandırması yok, `versionCode = 1` sabit.
> - Mevcut CI (`.github/workflows/ci.yml`) yalnızca lint + test + debug APK üretiyor.
>
> Bu rehber, aşağıdaki adımlar uygulandığında projenin yayına hazır hale gelmesini hedefler. Kod parçacıkları önerilen hedef durumdur; henüz projeye uygulanmamıştır.

---

## 0. Yayın Öncesi Kontrol Listesi (Özet)

| # | Adım | Bölüm | Durum |
|---|---|---|---|
| 1 | Kritik hatalar düzeltildi (backlog Sprint 1) | — | ☐ |
| 2 | Gizli anahtarlar koddan ve APK loglarından arındırıldı | §1 | ☐ |
| 3 | Gemini anahtarı Cloud Console'da kısıtlandı | §1.3 | ☐ |
| 4 | Firebase projesi + `google-services.json` CI secret | §1.4 | ☐ |
| 5 | AdMob uygulaması + reklam birimleri + UMP | §1.5 | ☐ |
| 6 | Upload keystore oluşturuldu ve **güvenli yedeklendi** | §2.1 | ☐ |
| 7 | R8 + kaynak küçültme açık, kurallar doğrulandı | §2.3 | ☐ |
| 8 | Release AAB üretildi ve cihazda test edildi | §2.4–2.5 | ☐ |
| 9 | Play Console: uygulama oluşturuldu, ilk AAB **manuel** yüklendi | §3.1 | ☐ |
| 10 | Servis hesabı + GitHub Actions otomatik dağıtım | §3 | ☐ |
| 11 | Gizlilik politikası yayında (URL), Veri Güvenliği formu dolduruldu | §4 | ☐ |
| 12 | Mağaza materyalleri (`store/`), ekran görüntüleri, ikon, öne çıkan görsel | §4 | ☐ |

---

## 1. Gizli Anahtarların (Secrets) Güvenli Yönetimi

### 1.1 İlkeler

1. **Hiçbir gizli değer VCS'ye girmez.** `.gitignore` zaten `local.properties`, `google-services.json`, `*.jks`, `*.keystore`, `signing.properties` içeriyor ✅.
2. **Tek okuma noktası:** Tüm modüller gizli değerleri aynı yardımcıdan, şu öncelik sırasıyla okur:
   `Ortam değişkeni (CI)` → `Gradle property (~/.gradle/gradle.properties)` → `local.properties (yerel geliştirme)` → `boş string`.
3. **BuildConfig'e giren her şey APK'dan çıkarılabilir.** BuildConfig *depolama* yöntemidir, *koruma* değildir. Gerçek koruma için §1.3'teki kısıtlamalar ve orta vadede vekil sunucu gerekir.
4. **Debug ve release anahtarları ayrıdır.** Geliştiricinin yerel anahtarı ile canlı anahtar farklı Google Cloud projelerinde/anahtarlarda olmalı; kota ve faturalama ayrışır.

### 1.2 Gradle Yapılandırması (önerilen)

**`build-logic/convention/src/main/kotlin/Secrets.kt`** (yeni):

```kotlin
import org.gradle.api.Project
import java.util.Properties

/** CI env → Gradle property → local.properties → default */
fun Project.secret(name: String, default: String = ""): String {
    System.getenv(name)?.takeIf { it.isNotBlank() }?.let { return it }
    (findProperty(name) as String?)?.takeIf { it.isNotBlank() }?.let { return it }
    val local = rootProject.file("local.properties")
    if (local.exists()) {
        Properties().apply { local.inputStream().use(::load) }
            .getProperty(name)?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return default
}
```

**`core/network/build.gradle.kts`** (mevcut `Properties` bloğunun yerine):

```kotlin
android {
    defaultConfig {
        buildConfigField("String", "GEMINI_API_KEY", "\"${secret("GEMINI_API_KEY")}\"")
        buildConfigField("String", "GEMINI_MODEL", "\"${secret("GEMINI_MODEL", "gemini-2.5-flash")}\"")
    }
    buildFeatures { buildConfig = true }
}
```

> **Not:** Model adını yayın öncesinde Google AI Studio'da güncel ve desteklenen bir modelle doğrulayın; kodda sabit `gemini-1.5-flash` bulunuyor ve bu aile kullanımdan kaldırılmış olabilir. Model adını ileride Firebase Remote Config'e taşımak, uygulama güncellemesi gerektirmeden geçiş yapmayı sağlar.

**Yerel geliştirme — `local.properties`** (commit edilmez):
```properties
sdk.dir=/Users/<kullanici>/Library/Android/sdk
GEMINI_API_KEY=<geliştirme-anahtarı>
```

**Release derleme sırasında anahtarın boş olmadığını doğrulayın** (`app/build.gradle.kts`):
```kotlin
gradle.taskGraph.whenReady {
    if (allTasks.any { it.name.contains("Release") } && secret("GEMINI_API_KEY").isBlank()) {
        throw GradleException("GEMINI_API_KEY tanımlı değil — release derlemesi durduruldu.")
    }
}
```

### 1.3 Gemini API Anahtarının Korunması

| Seviye | Önlem | Efor |
|---|---|---|
| **Zorunlu** | Google Cloud Console → *APIs & Services → Credentials* → anahtar → **Application restrictions: Android apps** → paket adı `com.wordayapp.worday` + **Play App Signing SHA-1** (Play Console → *Test and release → App integrity*'den alınır) **ve** upload/debug SHA-1. | 10 dk |
| **Zorunlu** | **API restrictions:** yalnızca *Generative Language API*. | 2 dk |
| **Zorunlu** | Anahtarı URL'den başlığa taşıyın: `@Header("x-goog-api-key")` (şu an `@Query("key")` → URL'ler loglanır, proxy/CDN loglarına düşer). Android kısıtlamasının işlemesi için istemci `X-Android-Package` ve `X-Android-Cert` başlıklarını da göndermelidir (OkHttp interceptor). | 30 dk |
| **Zorunlu** | Release'de loglama kapalı: `level = if (BuildConfig.DEBUG) BODY else NONE` (bkz. §2.3 R8 kuralı). | 5 dk |
| **Zorunlu** | Google Cloud'da **bütçe uyarısı** ve API **kota sınırı** (istek/dakika, istek/gün). | 10 dk |
| **Önerilen (v1.1)** | **Vekil sunucu:** Firebase Cloud Functions (veya *Firebase AI Logic / Vertex AI in Firebase*) + **Firebase App Check (Play Integrity)**. Anahtar istemciden tamamen kalkar; kota sunucu tarafında kullanıcı başına uygulanır. Domain katmanı değişmez (`GeminiRepository` arayüzü). | 1–2 gün |

### 1.4 Firebase (Analytics + Crashlytics)

1. [Firebase Console](https://console.firebase.google.com) → proje oluştur → Android uygulaması ekle (`com.wordayapp.worday`, debug + release SHA-1/SHA-256).
2. `google-services.json` indir → **commit etmeyin**; `app/` klasörüne yerel olarak koyun.
3. CI için: `base64 -i app/google-services.json | pbcopy` → GitHub *Settings → Secrets and variables → Actions* → `GOOGLE_SERVICES_JSON_BASE64`.
   > Mevcut CI ham JSON'u `echo "$GOOGLE_SERVICES" > …` ile yazıyor; çok satırlı JSON'da tırnak/kaçış sorunlarını önlemek için base64 tercih edin.
4. Plugin ve bağımlılıklar (catalog'da `google-services` plugin'i **eksik**, eklenmeli):
   ```toml
   # libs.versions.toml
   [versions]
   googleServices = "4.4.2"
   crashlyticsPlugin = "3.0.2"
   [plugins]
   google-services = { id = "com.google.gms.google-services", version.ref = "googleServices" }
   firebase-crashlytics = { id = "com.google.firebase.crashlytics", version.ref = "crashlyticsPlugin" } # mevcut satır yanlış: firebaseBom sürümüne işaret ediyor
   ```
   ```kotlin
   // app/build.gradle.kts
   plugins { alias(libs.plugins.google.services); alias(libs.plugins.firebase.crashlytics) }
   dependencies {
       implementation(platform(libs.firebase.bom))
       implementation(libs.firebase.analytics)
       implementation(libs.firebase.crashlytics)
   }
   ```
   > Sürüm numaralarını eklemeden önce güncel kararlı sürümlerle doğrulayın.
5. `google-services.json` içindeki Firebase API anahtarı tasarım gereği istemcide bulunur ve gizli değildir; yine de Cloud Console'da Android kısıtlaması uygulayın.
6. Analitik toplama için onay: AB kullanıcıları için `FirebaseAnalytics.setConsent(...)` UMP sonucuna bağlanmalı.

### 1.5 AdMob

| Değer | Gizli mi? | Yönetim |
|---|---|---|
| **AdMob App ID** (`ca-app-pub-XXXX~YYYY`) | Hayır (manifest'te görünür) | `manifestPlaceholders` |
| **Reklam birimi ID'leri** | Hayır, ama debug'da **asla** canlı ID kullanılmaz (hesap askıya alınma riski) | `buildConfigField` — debug'da Google test ID'leri |

```kotlin
// app/build.gradle.kts
android {
    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713" // Google test App ID
            buildConfigField("String", "AD_UNIT_INTERSTITIAL", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "AD_UNIT_REWARDED", "\"ca-app-pub-3940256099942544/5224354917\"")
        }
        release {
            manifestPlaceholders["admobAppId"] = secret("ADMOB_APP_ID")
            buildConfigField("String", "AD_UNIT_INTERSTITIAL", "\"${secret("ADMOB_INTERSTITIAL_ID")}\"")
            buildConfigField("String", "AD_UNIT_REWARDED", "\"${secret("ADMOB_REWARDED_ID")}\"")
        }
    }
}
```
```xml
<!-- AndroidManifest.xml -->
<meta-data android:name="com.google.android.gms.ads.APPLICATION_ID" android:value="${admobAppId}" />
```

- **UMP SDK** (`com.google.android.ump:user-messaging-platform`) ile AB/EEA/BK/İsviçre için onay formu; AdMob'da *Privacy & messaging* bölümünden GDPR mesajı yayınlanmalı.
- Play Console → *App content → Ads* → "Uygulamam reklam içeriyor" beyanı.
- Ödüllü reklam doğrulaması için (AI hakkı) sunucu tarafı doğrulama (SSV) önerilir.
- Reklam ID kullanımı nedeniyle `com.google.android.gms.permission.AD_ID` izni play-services-ads ile otomatik eklenir; Veri Güvenliği formunda beyan edilmelidir.

### 1.6 GitHub Actions Secrets Tablosu

| Secret | İçerik | Kullanıldığı yer |
|---|---|---|
| `GEMINI_API_KEY` | Canlı Gemini anahtarı | release derleme |
| `GOOGLE_SERVICES_JSON_BASE64` | `google-services.json` (base64) | tüm derlemeler |
| `ADMOB_APP_ID`, `ADMOB_INTERSTITIAL_ID`, `ADMOB_REWARDED_ID` | AdMob kimlikleri | release |
| `RELEASE_KEYSTORE_BASE64` | Upload keystore (`.jks`, base64) | imzalama |
| `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` | Keystore parolaları | imzalama |
| `PLAY_SERVICE_ACCOUNT_JSON` | Play Developer API servis hesabı anahtarı (ham JSON) | dağıtım |

> Üretim secret'larını bir **GitHub Environment** (`production`) altında tanımlayıp "Required reviewers" koruması ekleyin; böylece yalnızca onaylı iş akışları erişebilir.

---

## 2. Release Build (AAB) ve R8 / ProGuard

### 2.1 Upload Keystore Oluşturma (tek seferlik)

```bash
keytool -genkeypair -v \
  -keystore worday-upload.jks \
  -alias worday-upload \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -storetype PKCS12
```
- Keystore'u **repo dışında** saklayın; parola yöneticisine + şifreli yedeğe (ör. iki ayrı konum) kaydedin.
- **Play App Signing** kullanılacaktır (yeni uygulamalarda zorunlu): Google uygulama imzalama anahtarını saklar, siz yalnızca *upload key* ile imzalarsınız. Upload key kaybolursa Play Console'dan sıfırlama talep edilebilir; uygulama imzalama anahtarı Google'dadır.
- SHA-1 parmak izleri: `keytool -list -v -keystore worday-upload.jks -alias worday-upload` → Firebase ve Cloud Console kısıtlamalarına ekleyin. Play'in *app signing* SHA-1'ini de ekleyin (kullanıcıya giden APK'lar onunla imzalanır).

### 2.2 `app/build.gradle.kts` — İmzalama, Sürümleme, Küçültme

```kotlin
android {
    defaultConfig {
        applicationId = "com.wordayapp.worday"
        minSdk = 26
        targetSdk = 36
        // CI'da GITHUB_RUN_NUMBER ile monoton artan sürüm kodu
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "1.0.0"
    }

    signingConfigs {
        create("release") {
            val ksPath = secret("RELEASE_KEYSTORE_PATH")
            if (ksPath.isNotBlank()) {
                storeFile = file(ksPath)
                storePassword = secret("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = secret("RELEASE_KEY_ALIAS")
                keyPassword = secret("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
            // Crashlytics: mapping dosyası otomatik yüklenir (plugin uygulanınca)
        }
        debug {
            applicationIdSuffix = ".debug"   // debug ve release yan yana kurulabilir
            versionNameSuffix = "-debug"
        }
    }

    bundle {
        language { enableSplit = false } // TR/EN dil değişimi uygulama içinden yapılacaksa
    }
}
```

> `applicationIdSuffix = ".debug"` eklerseniz Firebase'e `com.wordayapp.worday.debug` uygulamasını da kaydedin.

**Ek temizlik (APK boyutu):** `core/data/src/main/assets/words.json` (2,2 MB) ve `DatabaseSeeder`/`WordJsonModel` artık kullanılmıyor → silin. (`createFromAsset("worday.db")` kullanılıyor.)

### 2.3 R8 / ProGuard Kuralları

AGP 8+ varsayılan olarak **R8 full mode** kullanır. Room, Hilt, WorkManager, Retrofit, OkHttp ve Coroutines kendi *consumer* kurallarını AAR içinde getirir. Projeye özgü risk noktaları **Gson ile yansıma (reflection)** kullanan veri sınıflarıdır.

**`app/proguard-rules.pro`** (önerilen içerik):

```proguard
# ---------- Hata ayıklama: okunabilir stack trace (Crashlytics mapping ile çözülür)
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ---------- Kotlin / genel
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault

# ---------- Gson: Gemini istek/yanıt modelleri (reflection ile doldurulur)
-keep class com.wordayapp.worday.network.model.** { *; }
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
# Gson TypeToken (R8 full mode generic imzaları siler)
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken

# ---------- Retrofit: suspend fonksiyonlar + generic dönüş tipleri
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep interface com.wordayapp.worday.network.api.** { *; }

# ---------- Room: enum'lar TypeConverter'da valueOf ile çözülür
-keepclassmembers enum com.wordayapp.worday.domain.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ---------- Release'de Log çağrılarını tamamen kaldır
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# ---------- OkHttp (opsiyonel bağımlılık uyarıları)
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
```

> `DatabaseSeeder` silinmezse `com.wordayapp.worday.data.local.database.seed.**` için de Gson keep kuralı gerekir.

**Doğrulama adımları**
1. `./gradlew :app:assembleRelease` → `app/build/outputs/mapping/release/` altında `mapping.txt`, `usage.txt` (silinenler), `seeds.txt` (korunanlar) kontrol edilir.
2. Kritik akışlar release APK'da manuel test edilir: onboarding, quiz (Room enum dönüşümü), Gemini isteği (Gson ayrıştırma), seri worker'ı (Hilt + WorkManager).
3. `-printconfiguration build/r8-config.txt` ile birleşik kural seti incelenebilir.
4. Firebase Test Lab / Play *Pre-launch report* çökme sonuçları kontrol edilir.

### 2.4 AAB Üretimi

```bash
# Yerel (ortam değişkenleriyle)
export RELEASE_KEYSTORE_PATH=$HOME/keys/worday-upload.jks
export RELEASE_KEYSTORE_PASSWORD=***  RELEASE_KEY_ALIAS=worday-upload  RELEASE_KEY_PASSWORD=***
export GEMINI_API_KEY=***  VERSION_CODE=2  VERSION_NAME=1.0.0

./gradlew clean :app:bundleRelease
# Çıktı: app/build/outputs/bundle/release/app-release.aab
```

İmza doğrulama: `jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab`

### 2.5 AAB'yi Cihazda Test Etme (bundletool)

```bash
bundletool build-apks --bundle=app-release.aab --output=worday.apks \
  --ks=$RELEASE_KEYSTORE_PATH --ks-key-alias=worday-upload --connected-device
bundletool install-apks --apks=worday.apks
```

### 2.6 Diğer Release Hazırlıkları
- **Baseline Profile** (`androidx.baselineprofile`) — soğuk başlangıç ve kaydırma performansı (%20–30 iyileşme tipik).
- **targetSdk:** Play'in güncel hedef API zorunluluğunu Console'dan kontrol edin (proje 36 hedefliyor ✅).
- **Yedekleme kuralları:** `data_extraction_rules.xml` içindeki TODO'yu doldurun (Room DB + DataStore dahil, önbellekler hariç).
- **`network_security_config.xml`:** `cleartextTrafficPermitted="false"` açıkça.

---

## 3. GitHub Actions ile Otomatik Google Play Dağıtımı

### 3.1 Tek Seferlik Hazırlık

1. **Play Console'da uygulamayı oluşturun** ve **ilk AAB'yi elle** *Internal testing* kanalına yükleyin. (Play Developer API, hiç yükleme yapılmamış bir uygulamaya ilk paketi kabul etmez.)
2. **Google Cloud'da servis hesabı:**
   - Play Console'a bağlı Google Cloud projesinde *Google Play Android Developer API*'yi etkinleştirin.
   - *IAM → Service Accounts → Create* (`play-deployer@<proje>.iam.gserviceaccount.com`) → *Keys → Add key → JSON*.
3. **Play Console → Users and permissions → Invite new users** → servis hesabının e-postası → uygulama bazında yetkiler: *Release to testing tracks* (ve hazır olduğunuzda *Release to production*), *View app information*.
4. JSON anahtarını `PLAY_SERVICE_ACCOUNT_JSON` secret'ı olarak ekleyin; yerel kopyayı silin.
5. Keystore'u base64'leyin: `base64 -i worday-upload.jks | pbcopy` → `RELEASE_KEYSTORE_BASE64`.

### 3.2 Mevcut `ci.yml` için Küçük Düzeltmeler
- `google-services.json` adımını base64 secret'a geçirin (Firebase plugin'i eklendiğinde debug derlemesi de bu dosyayı gerektirir).
- ktlint'i (`fix(ci): remove ktlint until modules are configured`) yeniden etkinleştirin.
- `gradle/actions/setup-gradle@v3` → güncel ana sürüm.

### 3.3 Yeni İş Akışı: `.github/workflows/release.yml`

```yaml
name: Release to Google Play

on:
  push:
    tags: [ 'v*.*.*' ]          # git tag -a v1.0.0 -m "..." && git push origin v1.0.0
  workflow_dispatch:
    inputs:
      track:
        description: 'Play track'
        required: true
        default: 'internal'
        type: choice
        options: [ internal, alpha, beta, production ]

permissions:
  contents: write              # GitHub Release oluşturmak için

concurrency:
  group: release
  cancel-in-progress: false

jobs:
  release:
    runs-on: ubuntu-latest
    environment: production    # Secret'lar + onay koruması
    timeout-minutes: 45

    env:
      VERSION_CODE: ${{ github.run_number }}
      VERSION_NAME: ${{ github.ref_type == 'tag' && github.ref_name || format('0.0.{0}', github.run_number) }}
      GEMINI_API_KEY: ${{ secrets.GEMINI_API_KEY }}
      ADMOB_APP_ID: ${{ secrets.ADMOB_APP_ID }}
      ADMOB_INTERSTITIAL_ID: ${{ secrets.ADMOB_INTERSTITIAL_ID }}
      ADMOB_REWARDED_ID: ${{ secrets.ADMOB_REWARDED_ID }}
      RELEASE_KEYSTORE_PATH: ${{ github.workspace }}/release.jks
      RELEASE_KEYSTORE_PASSWORD: ${{ secrets.RELEASE_KEYSTORE_PASSWORD }}
      RELEASE_KEY_ALIAS: ${{ secrets.RELEASE_KEY_ALIAS }}
      RELEASE_KEY_PASSWORD: ${{ secrets.RELEASE_KEY_PASSWORD }}

    steps:
      - uses: actions/checkout@v4

      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - uses: gradle/actions/setup-gradle@v4

      - name: Decode secrets
        run: |
          echo "${{ secrets.RELEASE_KEYSTORE_BASE64 }}" | base64 --decode > "$RELEASE_KEYSTORE_PATH"
          echo "${{ secrets.GOOGLE_SERVICES_JSON_BASE64 }}" | base64 --decode > app/google-services.json

      - name: Unit tests
        run: ./gradlew testReleaseUnitTest

      - name: Build signed AAB
        run: ./gradlew :app:bundleRelease

      - name: Strip VERSION_NAME prefix
        run: echo "CLEAN_VERSION=${VERSION_NAME#v}" >> "$GITHUB_ENV"

      - name: Upload to Google Play
        uses: r0adkll/upload-google-play@v1
        with:
          serviceAccountJsonPlainText: ${{ secrets.PLAY_SERVICE_ACCOUNT_JSON }}
          packageName: com.wordayapp.worday
          releaseFiles: app/build/outputs/bundle/release/app-release.aab
          track: ${{ github.event.inputs.track || 'internal' }}
          status: ${{ (github.event.inputs.track || 'internal') == 'production' && 'draft' || 'completed' }}
          releaseName: ${{ env.CLEAN_VERSION }} (${{ env.VERSION_CODE }})
          mappingFile: app/build/outputs/mapping/release/mapping.txt
          whatsNewDirectory: distribution/whatsnew   # whatsnew-tr-TR, whatsnew-en-US dosyaları

      - name: Archive AAB + mapping
        uses: actions/upload-artifact@v4
        with:
          name: worday-release-${{ env.VERSION_CODE }}
          path: |
            app/build/outputs/bundle/release/app-release.aab
            app/build/outputs/mapping/release/mapping.txt
          retention-days: 90

      - name: GitHub Release
        if: github.ref_type == 'tag'
        uses: softprops/action-gh-release@v2
        with:
          generate_release_notes: true

      - name: Cleanup
        if: always()
        run: rm -f "$RELEASE_KEYSTORE_PATH" app/google-services.json
```

**"Yenilikler" metinleri:** `distribution/whatsnew/whatsnew-tr-TR` ve `whatsnew-en-US` (her biri ≤ 500 karakter).

> Üçüncü taraf Action'ları güvenlik için **commit SHA'sına sabitleyin** (`uses: r0adkll/upload-google-play@<sha>`) ve sürümlerini Dependabot ile takip edin. Alternatif: Fastlane `supply`.

### 3.4 Önerilen Sürüm Akışı

```
feature/* ──PR──► develop ──(CI: lint+test+debug)──► PR ──► main
                                                          │
                                         git tag v1.2.0 ──┘
                                                          ▼
                                   release.yml → internal track (otomatik)
                                                          ▼
                       Play Console: internal → closed testing → production (%10 → %50 → %100 aşamalı)
```

- Production'a otomatik yükleme `draft` olarak yapılır; yayına alma (ve aşamalı dağıtım yüzdesi) Play Console'dan bilinçli olarak tetiklenir.
- **Yeni kişisel geliştirici hesapları için not:** Play, production erişimi öncesinde belirli bir süre ve sayıda test kullanıcısıyla *closed testing* yapılmasını şart koşabilir; güncel gereksinimi Play Console'da kontrol edin ve takvime ekleyin.

---

## 4. Play Console İçerik ve Politika Gereksinimleri

| Bölüm | Gereken | Kaynak |
|---|---|---|
| **Gizlilik politikası** | Herkese açık URL (GitHub Pages / web sitesi) | [`analysis/legal/privacy_policy.md`](legal/privacy_policy.md) |
| **Veri Güvenliği formu** | Toplanan veriler: Uygulama etkileşimleri & çökme günlükleri (Firebase), Cihaz/reklam kimliği (AdMob). Şifreli aktarım: Evet. Silme talebi yöntemi. | Politika ile tutarlı olmalı |
| **Reklam beyanı** | "Reklam içerir" | AdMob |
| **İçerik derecelendirmesi** | IARC anketi (eğitim, şiddet yok) | — |
| **Hedef kitle** | 13+ önerilir (Families politikası ve COPPA yükümlülüklerinden kaçınmak için çocuklara yönelik değil) | Kullanım Koşulları |
| **Uygulama erişimi** | Giriş yok → "Tüm işlevler kısıtlamasız" | — |
| **Mağaza listesi** | Ad, kısa/uzun açıklama (TR + EN), ikon 512×512, öne çıkan görsel 1024×500, en az 2 telefon ekran görüntüsü | [`store/`](../store/) |
| **Yapay zekâ içeriği** | Üretken yapay zekâ özelliği için Play'in AI-Generated Content politikası: kullanıcıların sakıncalı içeriği bildirebilmesi için uygulama içi bildirim/geri bildirim mekanizması | Backlog'a eklenmeli |

---

## 5. Yayın Sonrası İzleme

- **Crashlytics:** çökme içermeyen kullanıcı oranı ≥ %99,5; yeni sürümde ilk 24 saat yakından izleme.
- **Android Vitals:** ANR oranı < %0,47, çökme oranı < %1,09 (Play'in "kötü davranış" eşikleri).
- **Gemini kota/bütçe** uyarıları.
- **AdMob:** geçersiz trafik uyarıları; kendi reklamlarınıza tıklamayın, test cihazlarını kaydedin.
- Aşamalı dağıtımda sorun görülürse Play Console'dan **dağıtımı durdurun** (halt rollout).
