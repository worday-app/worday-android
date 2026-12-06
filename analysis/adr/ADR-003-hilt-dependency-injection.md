# ADR-003: Bağımlılık Enjeksiyonu için Hilt

- **Durum:** Kabul edildi
- **Tarih:** 01.05.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
Clean Architecture'da `domain` katmanı arayüzleri tanımlar, `data`/`network` uygular. Bu bağlantının çalışma zamanında kurulması, ViewModel'lere use case'lerin, Worker'lara DAO'ların enjekte edilmesi gerekir. Değerlendirilen seçenekler:

| Seçenek | Artı | Eksi |
|---|---|---|
| Manuel DI (AppContainer) | Sıfır bağımlılık | 11 modülde ölçeklenmez, yaşam döngüsü yönetimi el ile |
| Koin | Basit DSL, hızlı kurulum | Çalışma zamanı çözümleme → hatalar uygulama açılınca ortaya çıkar |
| **Hilt (Dagger)** | Derleme zamanı doğrulama, Jetpack entegrasyonu (ViewModel, Navigation, WorkManager), Google tarafından önerilen | Derleme süresi (KSP ile azaltıldı), öğrenme eğrisi |

## Karar
**Hilt** seçilmiştir; anotasyon işleme **KSP** ile yapılır.

- `@HiltAndroidApp WordayApplication`, `@AndroidEntryPoint MainActivity`.
- Modüller `SingletonComponent`'e kurulur:
  - `DatabaseModule` (`@Provides @Singleton WordayDatabase`, DAO sağlayıcıları)
  - `RepositoryModule` (`@Binds @Singleton` — arayüz → implementasyon)
  - `NetworkModule` (OkHttp, Retrofit, `GeminiApiService`, `@Named("gemini_api_key")`)
  - `NetworkBindsModule` (`GeminiRepository` bağlaması)
- ViewModel'ler `@HiltViewModel` + `hiltViewModel()`; onboarding akışında **navigation graph scope'lu** ViewModel paylaşımı (`hiltViewModel(parentEntry)`).
- Use case'ler `@Inject constructor` ile modül tanımı gerektirmeden sağlanır.
- Worker'lar için `@HiltWorker` + `@AssistedInject`.

## Sonuçlar
### Olumlu
- Eksik bağlama **derleme zamanında** yakalanır.
- `@Binds` sayesinde domain, implementasyondan habersizdir; testlerde `@TestInstallIn` ile sahte (fake) repository takılabilir.
- Onboarding'de seviye bilgisi ekranlar arasında paylaşılan ViewModel ile kaybolmadan taşınıyor.

### Olumsuz / Gözlemlenen
- **`@HiltWorker` için `HiltWorkerFactory` WorkManager'a verilmemiş** → `StreakResetWorker` hiç oluşturulamıyor (bkz. ADR-008). Hilt'in derleme zamanı garantisi bu entegrasyonu kapsamaz.
- `@Named("gemini_api_key")` String niteleyicisi tip güvenli değil; özel bir `@Qualifier` anotasyonu tercih edilmeli.
- `GeminiRepositoryImpl` hem sınıfta `@Singleton` hem `@Binds @Singleton` — fazlalık.

## Gelecekteki Avantajlar
- Firebase Analytics, AdMob, bildirim servisleri gibi yeni bağımlılıklar `:core:analytics` / `:core:ads` modüllerinde arayüz + Hilt modülü olarak eklenip test ortamında boş implementasyonlarla değiştirilebilir.
- Hilt'in `hilt-android-testing` desteği ile ViewModel ve UI entegrasyon testleri gerçek grafik üzerinde yazılabilir.
- Build varyantına göre (debug/release) farklı implementasyon (ör. sahte Gemini yanıtı) sağlamak kolaydır.

## Takip Aksiyonları
- [ ] `WordayApplication : Configuration.Provider` + `HiltWorkerFactory`; manifest'te `WorkManagerInitializer` kaldırma.
- [ ] `@Named` yerine `@GeminiApiKey` qualifier.
