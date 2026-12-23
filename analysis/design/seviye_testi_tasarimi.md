# Seviye Testi Tasarımı (uyarlanabilir)

- **Durum:** Uygulandı (22.12.2026)
- **İlgili hikâye:** US-42 (ayrıca US-03: C2 içeriği yok, test en fazla C1 verir)
- **Ürün kararları (22.12.2026, kullanıcı):** Uyarlanabilir test (CAT) · sonuç ekranı + başka seviye seçebilme · "Bilmiyorum" seçeneği · yönler karışık · çeldiriciler aynı seviye ve türden · soru seviyesi gösterilmez · Türkçeye geçmiş kelimeler sorulmaz
- **Kod:** `core/domain/.../placement/` (`PlacementModel`, `PlacementTest`, `LoanwordRule`), `StartPlacementTestUseCase`, `feature/onboarding/.../LevelTestScreen.kt`

---

## 1. Neden?

Eski test her seviyeden birkaç soru sorup "bu seviyeyi geçti mi?" diye bakıyordu. Üç sorunu vardı:

1. **Şans payı yok.** 4 şıklı soruda bilmeyen kişi de %25 doğru bulur. Birkaç soruda bu, seviyeyi "geçmeye" yetiyordu.
2. **Türkçeye geçmiş kelimeler.** `hotel` → "otel", `taxi` → "taksi" gibi sorular İngilizce bilmeden çözülüyor. Katalogda bunlar ~%11.
3. **Seviye gösteriliyordu.** Kullanıcı "şu an C1 sorusundayım" diye görüyordu.

Aynı sanal kullanıcı modeliyle (bkz. §4) eski testin simülasyonu:

| Gerçek seviye | Tam isabet | Olduğundan yüksek |
|---|---|---|
| A2 | %16–18 | %80–82 |
| B1 | %16–18 | %80–82 |
| B2 | %16–18 | %80–82 |

Gerçek kullanıcıdan da aynı şikâyet geldi: test "C1" dedi, kullanıcı C1 değildi.

## 2. Yöntem: madde tepki kuramı (IRT) + uyarlanabilir test

Dil sınavları (TOEFL, Duolingo English Test, Cambridge'in çevrim içi yerleştirme testi) aynı fikri kullanır: kişinin seviyesine göre sıradaki soruyu seçen bir test ve şans payını hesaba katan bir puanlama.

**Model (3 parametreli lojistik):**

- Kullanıcının tek bir yetenek puanı vardır: **θ**.
- Kelimenin zorluğu CEFR seviyesinden gelir: **b** = A1 −2, A2 −1, B1 0, B2 +1, C1 +2.
- Bilme olasılığı: `k = 1 / (1 + e^(−1,5·(θ − b)))`.
- Doğru cevap olasılığı: `0,25 + 0,75·k` (bilmeyen de şans eseri bulabilir).
- "Bilmiyorum" olasılığı: `1 − k`. Tek başına yanlış cevapla **aynı kanıttır** (olasılıkları orantılı). Faydası, bilmeyenin şans eseri doğru tutturmasını önlemesidir; bu yüzden ekranda "Emin değilsen 'I don't know' seç, sonuç daha doğru olur" yazar.

**Akış:**

1. Hiç cevap yokken θ ≈ 0 (B1) kabul edilir. İlk soru B1'den gelir.
2. Her cevaptan sonra θ Bayes kuralıyla güncellenir (−4 … 4 arası ızgara, ön dağılım N(0; 1,5)).
3. Sıradaki soru, mevcut tahminde **en çok bilgi veren** seviyeden gelir (Fisher bilgisi). Böylece sorular ne çok kolay ne çok zor olur.
4. Yönler sırayla değişir: tek sıradaki sorular EN→TR ("What does this word mean?"), çift sıradakiler TR→EN ("Which English word means this?").
5. **Bitiş:** En olası sonucun olasılığı ≥ 0,8 olunca (en az 12 soru) ya da 30 soruda.

**Sonuç:** Bir seviyeyi "biliyor" saymak için o seviyedeki kelimelerin en az %80'ini bilmek gerekir. Önerilen seviye, kişinin %80'in altında kaldığı **ilk seviyedir**: öğrenmeye oradan başlar. Bütün seviyeleri biliyorsa C1 (C2 içeriği yok).

**Neden sınırı θ'ya göre seçiyoruz, seviyeye göre değil:** En alttaki (A1) ya da en üstteki (C1) kişinin θ'sını tam ölçemeyiz, çünkü daha kolay ya da daha zor soru yok. Ama seviyesi kesindir. Bitiş kuralı bu yüzden θ'nın belirsizliğine değil, **seviye kararının kesinliğine** bakar. Hiç bilmeyen kişi 12 soruda biter.

## 3. Sorular

- **Havuz:** Her seviyeden 200 rastgele kelime. Boş karşılıklar, Türkçeye geçmiş kelimeler ve aynı İngilizcenin tekrarları elenir.
- **Türkçeye geçmiş kelime kuralı (`LoanwordRule`):** İngilizce ve Türkçe karşılık (ilk kelimesi) "ses" olarak sadeleştirilir (ph→f, c→k, w→v …) ve benzerlik ≥ %60 ise kelime sorulmaz. Katalogda 5604 kelimeden 634'ü (~%11) elenir. Birkaç yanlış eleme (`brain`/"beyin") kabul edildi: soru havuzu yeterince büyük.
- **Çeldiriciler:** Ders motoruyla aynı kurallar (`DistractorRules`): aynı seviyeden, önce aynı türden; aynı karşılığı taşıyan kelime şık olmaz. TR→EN sorularda yazımı benzeyen kelimeler öne alınır (aynı ilk harf, yakın uzunluk).
- Seviye gösterilmez; doğru/yanlış geri bildirimi verilmez (yerleştirme testlerinde yaygın: kullanıcı yanlışlarına takılmaz). Seçilen şık 0,3 saniye vurgulanır.

## 4. Doğrulama (simülasyon)

`PlacementTestTest`: her seviye için 300 sanal kullanıcı. Sanal kullanıcı kelimeyi IRT olasılığıyla bilir. Bilmediği kelimede yarı yarıya "Bilmiyorum" der ya da rastgele seçer.

| Gerçek seviye | Tam isabet | ±1 seviye | Olduğundan yüksek | Ortalama soru |
|---|---|---|---|---|
| A1 | %100 | %100 | %0 | 12,0 |
| A2 | %81 | %100 | %1 | 25,0 |
| B1 | %80 | %100 | %1 | 26,9 |
| B2 | %74 | %100 | %1 | 27,1 |
| C1 | %83 | %100 | %0 | 20,2 |

Diğer testler:

- Rastgele cevaplayan A2'yi geçmez (300'de ≤ 3).
- Her şeye "Bilmiyorum" diyen 12 soruda A1 alır.
- Her şeyi bilen C1 alır.
- "B1'in hepsini biliyor, B2'yi hiç bilmiyor" gibi keskin sınırlı kullanıcı B1 ya da B2 alır, asla daha yükseğini almaz.

Gerçek katalogla (`AssetDatabaseTest`) test baştan sona çözülür: her soruda 4 farklı şık var ve Türkçeye geçmiş kelime çıkmıyor. Uçtan uca (`LevelTestFlowTest`): "Bilmiyorum" → A1 → hedef → ana sayfa (A1 kaydedilir); her şey doğru → C1 → "Choose another level".

## 5. Denenip bırakılan: seviye sınırı modeli

Her seviyenin bilinme oranını ayrı tahmin eden, sonucu "bilinen" ve "bilinmeyen" seviyeler arasındaki sınır olarak veren bir model denendi (22.12.2026). Keskin sınırlı kullanıcıda doğru sonucu (B2) veriyordu. Ama seviyeler arasında bilgi paylaşmadığı için eşiğe yakın kullanıcılarda gürültülüydü: A2 kullanıcılarının %18'ini, B2 kullanıcılarının %25'ini bir üst seviyeye koydu. "Emin değilsen alttan başlat" kuralı da bunu düzeltmeye yetmedi. IRT'de kalındı. Keskin sınırlı kullanıcıyı bir alt seviyeye koyması tutucu ve kabul edilebilir bir davranış: bir üst seviyeye geçmek kolay, fazla zor seviyede başlamak ise kullanıcıyı kaybettirir.

## 6. Sınırlar ve sonraki adımlar

- **Zorluk = CEFR seviyesi.** Aynı seviyedeki kelimeler eşit zor sayılıyor; gerçekte değiller. İleride gerçek cevaplardan kelime bazında zorluk (b) ve ayırt edicilik (a) kalibre edilebilir (Firebase Analytics, US-3x).
- **Simülasyon modelin kendi varsayımlarını kullanıyor.** Gerçek kullanıcı farklı davranabilir. Yayından sonra "Choose another level" kullanım oranı izlenmeli: yüksekse test kullanıcıyla uyuşmuyor demektir.
- **Türkçeye geçmiş kelime kuralı sezgisel.** US-41 (Türkçe karşılık düzeltmesi) sonrası yeniden ölçülmeli.
- Test, kullanıcının yarıda bırakmasını kaydetmez; uygulama kapanırsa baştan başlar (en fazla 30 soru).
