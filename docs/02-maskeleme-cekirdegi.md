# 02 – KVKK Maskeleme Çekirdeği ve Belge Okuma

Tarih: 15 Aralık 2026 · Durum: İlk sürüm (PR'da)

## Ne yapar?
1. **Belgeyi okur** (PDF, DOC, DOCX, UDF, düz metin). Tür, dosya adına değil içeriğe bakılarak tanınır.
2. **Kişisel verileri bulur ve yer tutucuyla değiştirir:** `Gülizar TOPRAKLI` → `[KISI_1]`, `12345678950` → `[TCKN_1]`.
3. **Eşlemeyi yalnızca telefonda tutar** (kasa). Model cevabındaki `[KISI_1]` gibi etiketler telefonda gerçek değerlere geri çevrilir.
4. **Dışarı çıkış kapısı:** Kendi Yargı sunucusuna gidecek her sorgu önce `OutboundGuard.requireSafe` ile kontrol edilir. Metinde kişisel veri ya da kasadaki bir değer kalmışsa gönderim engellenir.

Her şey cihazda, ağ kullanmadan çalışır. Model (LLM) yalnızca **ikinci kontrol** olarak kullanılır ve sadece maske **ekleyebilir**, hiçbir maskeyi kaldıramaz.

## Örnek
Girdi (uydurma):
```
DAVACI: Gülizar TOPRAKLI (T.C. Kimlik No: 12345678950)
Adres: Caferağa Mahallesi Moda Caddesi No: 12 Daire: 5 Kadıköy/İSTANBUL
VEKİLİ: Av. Mehmet Ali KARABULUT, ... Tel: 0532 123 45 67
3. Tanık Ayşe Kaya 05.03.1985 doğumlu olup olayı görmüştür. TOPRAKLI'nın zararı belgelidir.
4. ... 3. İcra Dairesi'nin 2023/5678 E. sayılı dosyası mevcuttur.
```
Çıktı:
```
DAVACI: [KISI_1] (T.C. Kimlik No: [TCKN_1])
Adres: [ADRES_1]
VEKİLİ: Av. [KISI_2], ... Tel: [TELEFON_1]
3. Tanık [KISI_3] [DOGUM_TARIHI_1] doğumlu olup olayı görmüştür. [KISI_4]'nın zararı belgelidir.
4. ... 3. İcra Dairesi'nin [DOSYA_NO_2] E. sayılı dosyası mevcuttur.
```
Mahkeme, kurum, kanun adları, tutarlar ve olay tarihleri açık kalır; böylece özet ve dilekçe için anlam korunur.

## Yakalanan veriler
| Tür | Yöntem |
|---|---|
| T.C. kimlik no | 11 hane + kontrol hanesi. Hatalı yazılmış ama "TC/kimlik" bağlamı olan da maskelenir. |
| Vergi kimlik no | 10 hane + kontrol hanesi ya da "VKN/vergi" bağlamı |
| IBAN | TR + 24 hane (boşluklu/boşluksuz); yabancı IBAN'lar mod-97 ile |
| Kredi kartı | Luhn kontrolü |
| Telefon | +90 / 0 / (0216) biçimleri, cep ve sabit hat (444'lü kurumsal hatlar hariç) |
| E-posta | standart desen |
| Adres | "Adres:" etiketli alanlar + etiketsiz Mahallesi/Cad./Sok./No:/Daire/İlçe-İl kümeleri |
| Plaka | il kodu + harf + rakam kuralları |
| Esas/karar/soruşturma no | `2024/1234 Esas`, `E. 2023/55`, `Soruşturma No: ...`, `Talimat`, `D. İş` vb. |
| Doğum tarihi | "doğum tarihi", "doğumlu" bağlamında (diğer tarihler açık kalır) |
| Kişi adları | rol kelimeleri (Davacı, Av., Tanık, Sayın ...), ad/soyad sözlükleri, "Bey/Hanım", "oğlu/kızı", "Baba Adı:" ve **yayılma** (bulunan soyadı metnin her yerinde, ekli hâliyle de) |
| Şirket unvanları | A.Ş., Ltd. Şti., Kooperatifi ... (sır saklama için; kapatılabilir) |
| Diğer numaralar | 9+ haneli tüm sayılar (hesap, abone, MERSİS, poliçe), "Seri No:", "Sicil No:" vb. |
| Elle eklenenler | Avukatın dosya için girdiği isimler/değerler (`MaskingConfig.knownEntities`) |

**İlke:** Şüphede maskele. Fazla maskeleme yalnızca okunabilirliği azaltır; eksik maskeleme veri sızıntısıdır. İki kural aynı yeri bulursa öncelikli olan kazanır, diğerinin kalan kısmı da maskelenir (hiçbir karakter açıkta kalmaz).

## Bilinen sınırlar
- **İsim sözlükleri sınırlı** (~450 ad, ~145 soyad). Sözlükte olmayan, rol kelimesi de olmayan, küçük harfle yazılmış isimler kaçabilir. Bunun için: (1) LLM ikinci kontrolü, (2) avukatın dosyaya özel isim listesi, (3) gönderim öncesi kasa kontrolü.
- **Özel nitelikli veriler** (sağlık, ceza mahkûmiyeti, din vb.) kural ile değil, LLM ikinci kontrolü ile aranır. Bu metinler cihazdan zaten çıkmaz; yalnızca sunucuya gidecek sorgular için önemlidir.
- **Taranmış PDF** (fotoğraf/tarayıcı çıktısı): metin katmanı yok, `needsOcr = true` döner. Cihaz içi OCR (Google ML Kit, çevrimdışı) Adım 3'te eklenecek.
- **UDF**: Yapı açık kaynaklı araçlardan ve UYAP Editör çıktılarının bilinen biçiminden alındı. **Gerçek bir UDF ile denenmeli** (hassas olmayan, ör. boş bir dilekçe şablonu yeterli).
- **DOC**: Word 97-2003 biçimi desteklenir; parola korumalı ve Word 6/95 belgeleri desteklenmez (DOCX'e çevrilmeli). RTF desteklenmez.
- **Belge özellikleri** (DOCX/PDF yazar adı vb.) metne dahil edilmez, `metadata` alanında ayrıca döner.

## Kod yapısı
```
core/      Saf Kotlin, harici bağımlılık yok → Android'de doğrudan kullanılır
  mask/      Dedektörler, MaskingEngine, MaskingVault (AES-GCM), OutboundGuard
  extract/   DocumentExtractor (tür tanıma), DocxExtractor, DocExtractor (OLE2), UdfExtractor
  llm/       TextChunker (4.096 token sınırı için bölme), SecondaryCheck (LLM ikinci kontrol)
pdf-jvm/   PDFBox ile PDF okuma (bilgisayarda test için)
```
Android'de (Adım 3):
- PDF için `com.tom-roush:pdfbox-android` (aynı kod, paket adı farklı).
- Kasa anahtarı Android Keystore'da üretilir (`KeyGenParameterSpec`, AES-256-GCM); `MaskingVault.encrypt(key)` bu anahtarla çalışacak şekilde yazıldı.
- `LocalLlm` arayüzü LiteRT-LM ile uygulanacak. `TextChunker`'a gerçek tokenizer sayacı verilecek.

## Güvenlik önlemleri
- XML okumada dış varlık (XXE) ve DTD kapalı.
- Zip bombası sınırları (girdi başına 64 MB, toplam 200 MB, 5.000 dosya).
- Kasa diske yalnızca şifreli yazılır; `clear()` ile bellekten silinir. Hata mesajlarında gerçek değer gösterilmez.

## Testler
`./gradlew test` – 46 test, tamamı uydurma veriyle (`core/src/test/resources/fixtures/`). Aynı örnek dilekçe PDF, DOC, DOCX, UDF ve TXT olarak okunur, maskelenir ve 22 hassas değerin hiçbirinin kalmadığı doğrulanır. Ayrıca: geri çevirme, şifreli kasa, LLM çıktısındaki bozuk etiketler, XXE, zip bombası, taranmış PDF.
