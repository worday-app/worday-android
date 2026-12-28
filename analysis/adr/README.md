# Mimari Karar Kayıtları (ADR)

Bu klasör, Worday projesindeki önemli mimari kararları [Michael Nygard ADR formatında](https://cognitect.com/blog/2011/11/15/documenting-architecture-decisions) kayıt altına alır. Kararlar mevcut koddan geriye dönük olarak (retrospektif) belgelenmiştir; "Sonuçlar" bölümleri kodda gözlemlenen gerçek etkileri içerir.

| No | Başlık | Durum |
|---|---|---|
| [ADR-001](ADR-001-multi-module-clean-architecture.md) | Çok modüllü Clean Architecture + MVVM | Kabul edildi |
| [ADR-002](ADR-002-convention-plugins-version-catalog.md) | Gradle convention plugin'leri ve Version Catalog | Kabul edildi |
| [ADR-003](ADR-003-hilt-dependency-injection.md) | Bağımlılık enjeksiyonu için Hilt | Kabul edildi |
| [ADR-004](ADR-004-room-prepackaged-database.md) | Room + önceden paketlenmiş veritabanı | Kabul edildi — revizyon uygulandı (v2, v5, v6) |
| [ADR-005](ADR-005-sm2-in-domain-layer.md) | SM-2 algoritmasının saf domain katmanında konumlandırılması | Kabul edildi |
| [ADR-006](ADR-006-offline-first-optional-ai.md) | Offline-first yaklaşım, yapay zekâ isteğe bağlı | Kabul edildi |
| [ADR-007](ADR-007-datastore-for-preferences.md) | Tercihler için DataStore | Kabul edildi — revizyon önerildi |
| [ADR-008](ADR-008-workmanager-background-jobs.md) | Arka plan işleri için WorkManager | Kabul edildi — düzeltme gerekli |

## Yeni ADR ekleme
1. Sıradaki numarayla `ADR-NNN-kisa-baslik.md` oluşturun.
2. Durum: `Önerildi` → PR'da tartışılır → `Kabul edildi` / `Reddedildi`.
3. Bir karar değişirse eski ADR'yi silmeyin; durumunu `Yerini aldı: ADR-NNN` yapın.
