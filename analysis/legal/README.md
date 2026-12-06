# Yasal Metinler — Hazırlık Notları

| Dosya | Amaç | Yayın yeri |
|---|---|---|
| [privacy_policy.md](privacy_policy.md) | Gizlilik Politikası ve KVKK Aydınlatma Metni | Herkese açık URL (Play Console zorunlu) + uygulama içi Ayarlar |
| [terms_of_service.md](terms_of_service.md) | Kullanım Koşulları | Herkese açık URL + uygulama içi Ayarlar |

## Yayından önce mutlaka yapılacaklar

1. **Yer tutucuları doldurun:** `[GELİŞTİRİCİ / ŞİRKET ADI]`, `[İLETİŞİM E-POSTASI]`, `[ADRES]`, `[YÜRÜRLÜK TARİHİ]`. Kişisel e-posta yerine uygulamaya özel bir adres (ör. `privacy@alanadiniz.com`) önerilir.
2. **Kod ile metni eşitleyin.** Metinler, `go_live.md`'de tarif edilen **hedef durumu** (Firebase Analytics + Crashlytics + AdMob + UMP onayı) varsayar. Bu SDK'lar şu an kodda **entegre değildir.** Yayın anında hangi SDK'lar gerçekten varsa metin ve Play Console *Veri Güvenliği* formu yalnızca onları içermelidir. Tutarsızlık, Play politika ihlali sayılır.
3. **Hukuki inceleme:** Bu metinler kapsamlı bir şablondur, hukuki danışmanlık yerine geçmez. KVKK (6698 s. Kanun, 2024 değişiklikleriyle yurt dışı aktarım hükümleri), GDPR ve 6502 s. Tüketicinin Korunması Hakkında Kanun açısından bir hukukçuya kontrol ettirin.
4. **VERBİS:** Veri sorumlusunun VERBİS kayıt yükümlülüğü olup olmadığını (çalışan sayısı / bilanço eşikleri, yurt dışı yerleşik olma) kontrol edin.
5. **İçerik lisansı:** README'de kelime listesinin "Oxford 5000 tabanlı" olduğu belirtiliyor. Kelime listesi, tanımlar ve örnek cümlelerin telif/lisans durumunu doğrulayın; ticari kullanım izni yoksa içeriği lisanslı veya özgün kaynaklarla değiştirin.
6. **Barındırma:** GitHub Pages (`docs/` klasörü) veya bir web sitesi. URL kalıcı olmalı, giriş gerektirmemeli, PDF değil HTML olmalı.
7. **İngilizce sürüm:** Global açılımda bu metinlerin İngilizce çevirileri hazırlanmalıdır.
