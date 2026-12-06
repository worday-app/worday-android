# ADR-008: Arka Plan İşleri için WorkManager

- **Durum:** Kabul edildi — **düzeltme gerekli** (uygulama şu an çalışmıyor)
- **Tarih:** 01.05.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
Kullanıcı bir günü quiz tamamlamadan geçirirse seri sıfırlanmalıdır. İleride günlük hatırlatma bildirimleri de gönderilecektir. Bu işler uygulama kapalıyken, Doze modu ve pil optimizasyonlarına rağmen güvenilir şekilde çalışmalıdır. `AlarmManager` kesin zamanlama sağlar ama Android 12+ `SCHEDULE_EXACT_ALARM` kısıtlarına tabidir; `JobScheduler` düşük seviyelidir.

## Karar
- **WorkManager** kullanılır. `StreakResetWorker` (`CoroutineWorker` + `@HiltWorker`) DAO'ları enjekte alır.
- `WordayApplication.onCreate()` içinde `enqueueUniquePeriodicWork("streak_reset_worker", UPDATE, 24 saat)`; ilk gecikme bir sonraki gece 00:01'e göre hesaplanır.
- İş mantığı: Dünün başlangıç zaman damgasıyla `daily_sessions` kaydı aranır; `isCompleted` değilse `currentStreak = 0`. Hata → `Result.retry()`.

## Sonuçlar
### Olumlu
- Benzersiz periyodik iş; uygulama her açıldığında çoğalmıyor.
- Ağ veya şarj kısıtı yok; cihaz yeniden başlatıldığında WorkManager işi korur.

### Olumsuz / Gözlemlenen (kritik)
1. **Worker örneklenemiyor:** `WordayApplication`, `Configuration.Provider` uygulamıyor ve `HiltWorkerFactory` vermiyor; manifest'te varsayılan başlatıcı kaldırılmamış. Varsayılan `WorkerFactory`, `@AssistedInject` kurucusunu çağıramaz → iş her seferinde başarısız olur. **Seri hiç sıfırlanmıyor.**
2. **Tarih eşleşmesi hatalı:** Oturumlar `System.currentTimeMillis()` ile kaydedilirken worker `date = dünün 00:00'ı` eşitliği arıyor → asla eşleşmez. (1) düzeltilirse bu kez **seri her gece sıfırlanır.**
3. Periyodik işler kesin saatte çalışmaz (esneklik penceresi); DST günlerinde `24 × 60 × 60 × 1000` sabiti kayma yaratır.
4. Seri doğruluğunun tamamen arka plan işine bağlı olması, iş gecikirse kullanıcıya yanlış seri gösterilmesine yol açar.

## Önerilen Düzeltme
```kotlin
@HiltAndroidApp
class WordayApplication : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
    // onCreate: StreakResetWorker.schedule(...)
}
```
```xml
<provider android:name="androidx.startup.InitializationProvider"
    android:authorities="${applicationId}.androidx-startup" tools:node="merge">
    <meta-data android:name="androidx.work.WorkManagerInitializer"
        android:value="androidx.startup" tools:node="remove" />
</provider>
```
**Mantık revizyonu:** Seri, `lastQuizCompletedDate` ile **okuma anında** hesaplanmalı (`LocalDate.now() - lastCompleted > 1 gün` → seri 0). Worker yalnızca bildirim ve "seri tehlikede" hatırlatması için kullanılmalı. Böylece doğruluk zamanlamadan bağımsız olur.

## Gelecekteki Avantajlar
- Aynı altyapı üzerine günlük hatırlatma, "X kelime tekrar bekliyor" bildirimi, içerik ön yükleme (AI cümlelerini Wi-Fi'da önbellekleme) işleri `Constraints` ile eklenebilir.
- `work-testing` ile worker'lar `TestListenableWorkerBuilder` kullanılarak birim test edilebilir.
