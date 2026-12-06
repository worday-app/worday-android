# ADR-006: Offline-First Yaklaşım, Yapay Zekâ İsteğe Bağlı

- **Durum:** Kabul edildi
- **Tarih:** 02.05.2026 (retrospektif kayıt: 05.12.2026)

## Bağlam
Hedef kitlenin önemli bir kısmı toplu taşımada, sınırlı mobil veriyle veya kararsız bağlantıyla çalışır. Bir LLM (Gemini) zengin ve bağlama uygun örnek cümleler üretebilir; ancak her istek maliyetli, gecikmeli ve kotaya tabidir. LLM'i çekirdek akışa koymak uygulamayı ağa bağımlı ve işletme maliyetini kullanıcı sayısıyla doğrusal hale getirir.

## Karar
1. **Çekirdek deneyim tamamen yereldir:** İçerik paketlenmiş DB'de, her kelime için 2 hazır örnek cümle, telaffuz cihaz TTS'i ile.
2. **Gemini yalnızca isteğe bağlı zenginleştirmedir:** Kullanıcı açıkça "daha fazla örnek" istediğinde çağrılır.
3. İstemci: Retrofit + Gson, `generativelanguage.googleapis.com` REST uç noktası (`gemini-1.5-flash:generateContent`), sıcaklık 0,7, en fazla 256 token.
4. **Ağ farkındalığı:** İstekten önce `NetworkObserver.isConnected` (doğrulanmış internet) kontrolü; yoksa `GeminiResult.NoInternet`.
5. **Tiplenmiş sonuçlar:** `Success | Error(WordayError) | NoInternet | QuotaExceeded` — UI her durumu ayrı ele alabilir.
6. **Maliyet kontrolü:** Günlük ücretsiz istek kotası (varsayılan 2); yalnızca başarılı yanıt kotadan düşer (`GetExampleSentencesUseCase`).
7. Prompt'a yalnızca kelime eklenir; kişisel veri gönderilmez.

## Sonuçlar
### Olumlu
- Uygulama uçak modunda tüm temel işlevleriyle çalışır; Play Store'da "çevrimdışı çalışır" vaadi güvenle verilebilir.
- LLM maliyeti kullanıcı başına sınırlı ve öngörülebilir.
- LLM sağlayıcısı `GeminiRepository` arayüzü arkasında; başka bir sağlayıcıya geçiş domain'i etkilemez.

### Olumsuz / Gözlemlenen
- **Entegrasyon yarım:** UI'da tetikleyici yok; kota `2` sabit, `consumeRequest()` boş.
- **Güvenlik:** API anahtarı APK'ya gömülü ve URL parametresinde; release'de BODY loglama açık (bkz. NFR-SEC-02/03/04).
- Üretilen cümleler önbelleğe alınmıyor; aynı kelime için tekrar ücret ödenir.
- Model adı sabit kodlu; Gemini 1.5 ailesi kullanımdan kaldırılmış olabilir → yayın öncesi güncel model ile doğrulanmalı ve model adı uzaktan yapılandırılabilir olmalı (Remote Config).
- Yanıt ayrıştırma basit (satır bölme); model numaralı liste döndürürse "1." önekleri temizlenmez. JSON çıktı modu (`responseMimeType: application/json`) önerilir.

## Gelecekteki Avantajlar
- **Vekil sunucuya (Firebase Cloud Functions / Vertex AI in Firebase + App Check) geçiş** domain'i değiştirmeden yapılabilir; anahtar istemciden tamamen kalkar.
- Aynı altyapı ile ileride "kelimeyi cümlede kullan — yapay zekâ değerlendirsin" gibi premium özellikler eklenebilir.
- Ödüllü reklamla ek kota → gelir modeline doğal bağlantı.
