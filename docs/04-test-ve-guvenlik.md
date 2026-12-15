# 04 – Gerçekçi Sahte Belgelerle Test ve Güvenlik Denetimi

Tarih: 15 Aralık 2026 · Durum: PR'da (telefon testi sonuçları aşağıda)

Bu adımda uygulama, gerçek müvekkil verisi kullanılmadan, gerçeğe benzeyen **uydurma** belgelerle denendi.
Hiçbir ad, numara ya da adres gerçek değildir; kimlik/IBAN/vergi numaraları kontrol hanesi tutacak şekilde rastgele üretildi.

## Test belgeleri (`testdata/sahte-belgeler/`)
| # | Belge | Biçim | Neyi dener? |
|---|---|---|---|
| 01 | Ortaklığın giderilmesi + muris muvazaası | 5 sayfalık PDF, ~15.500 karakter | Uzun belge (4.096 token sınırını aşar, parça parça özet), aynı soyadlı 6 kişi, 5 TCKN, 2 IBAN, şirket, plaka, adresler |
| 02 | İşçilik alacakları | DOCX (tablo içerir) | Şirket unvanı ("ve" içeren), SGK/MERSİS no, e-posta |
| 03 | Şikâyet dilekçesi (ceza) | PDF | Aynı soyadlı eşler, kredi kartı, sosyal medya kullanıcı adı, plaka |
| 04 | Noter ihtarnamesi | **Taranmış** PDF (görüntü, metin katmanı yok) | Telefonda OCR ile okuma, VKN, IBAN satır sonunda bölünmüş |
| 05 | Kira tahliye | DOCX | Aynı soyadlı kardeşler, "Meltem Hanım", "Tolga Bey", boşluklu TCKN |
| 06 | Trafik kazası bilirkişi raporu | PDF | Şasi no, poliçe no, "sürücü …" |
| 07 | Boşanma ve velayet | DOCX | **Kör ölçüm**: tüm düzeltmelerden sonra yazıldı |

Her belgenin yanında `*.beklenen.tsv` var: maskelenmesi gereken her değer ve **açık kalması gereken** ifadeler
(mahkeme adı, tutar, kanun maddesi). Belgeleri yeniden üretmek için: `python3 tools/sahte-belgeler/uret.py`.

## Maskeleme ölçümü
`MaskAudit` maskeli metinde, beklenen değerlerden açıkta kalan var mı diye bakar (ad ve soyad ayrı ayrı, Türkçe ekli hâlleriyle;
numaralarda boşluk/nokta farkı gözetilmeden).

| Ölçüm | Kaçan değer | Not |
|---|---|---|
| İlk ölçüm (01-05, düzeltmeden önce) | 152 değerden **6** kaçtı, 3 gereksiz maske | Aşağıdaki düzeltmeler yapıldı |
| Belge 06 (düzeltmelerden sonra yazıldı, ilk ölçüm) | 29 değerden **3** kaçtı | "sürücü Berkant Sofuoğlu", şasi numarası |
| Belge 07 (kör ölçüm) | 29 değerden **6** kaçtı (%79) | Tek başına geçen çocuk adları ("Defne ile"), "öğretmeni Rıdvan Gülmez" |
| Son durum (7 belge, metin + DOCX + PDF) | 208 değerden **0** kaçak, 0 gereksiz maske | Testler bunu her derlemede denetler |

**Dürüst sonuç:** Kurallar bu belgelerde artık her şeyi yakalıyor, ama kör ölçüm gösterdi ki **sözlükte olmayan ve önünde
"davacı/tanık/sürücü" gibi bir ipucu kelimesi olmayan tek başına ad** hâlâ kaçabilir. Bu yüzden:
1. Dosyaya özel taraf adlarını uygulamaya girmek (bilinen kişiler) en güvenli yoldur; girilen ad belgede her yerde maskelenir.
2. Maskeli metin zaten telefondan çıkmaz; sunucuya giden her sorgu ayrıca sızıntı kapısından geçer (aşağıda).

### Yapılan düzeltmeler
- Ardından kimlik/telefon gelen ad ("Saniye Ocaklı (Tel: …)", "Zeliha KARAKOÇ (T.C. Kimlik No …)").
- PDF'te satır sonunda bölünen ad ("… Saniye⏎Ocaklı").
- "Ekin adında", "Defne isimli", "doğumlu Defne" kalıpları; yeni rol kelimeleri (sürücü, yolcu, öğretmeni, kardeşi, komşusu …).
- Yan yana iki parça tek kişi sayılır ("[KISI_5] [KISI_6]" yerine "[KISI_5]").
- İl adları kişi sanılmaz ("murisi İzmir'e götürdü").
- Sosyal medya kullanıcı adı (@…), harf-rakam karışık numaralar (şasi no).
- "Marmara Lojistik ve Depolama A.Ş." gibi "ve" içeren unvanlar tek şirket.
- Adres ve etiketli alan taşmaları: "Abone No: …" artık cümlenin geri kalanını yutmuyor; paragraf numaraları adrese katılmıyor;
  adres başka satırdaki baro sicil numarasıyla birleşmiyor.
- Ad sözlüğüne ~110 ad, soyad sözlüğüne ~60 soyad eklendi (test belgelerindeki adlar bilerek eklenmedi).

## Dilekçe taslağı düzeltmeleri (Adım 3'ten kalanlar)
- **Tekrarlar:** Modelin aynı paragrafı/cümleyi yeniden yazması temizlenir, paragraflar yeniden numaralanır, uyarı gösterilir.
- **Davalı adı:** İstem artık "ilk paragrafta tarafları etiketleriyle an; anlatımda geçmese de davalıyı yaz" diyor.
  Taslakta karşı taraf hiç geçmezse uyarı çıkar.

## Ağ güvenliği
1. **Sızıntı kapısı:** 7 belgedeki her hassas değer (ad, soyad, ekli hâli, TCKN, IBAN, adres …) içtihat sorgusuna eklenerek
   **522 sorgu** denendi; hepsi ağa hiç çıkmadan engellendi (`CorpusOutboundTest`). Temiz hukuki sorgular geçti ve gönderilen
   içerikte kasadaki hiçbir değer yoktu.
2. **Uygulamanın bağlandığı yer:** Kodda tek ağ çağrısı `KendiYargiClient` (yalnızca kullanıcının girdiği HTTPS adresi,
   yönlendirme izlenmez, şifresiz bağlantı yasak).
3. **Derleme denetimi** (`tools/ag-denetimi.sh`, her GitHub derlemesinde çalışır):
   - İzinler: yalnızca `INTERNET` ve `ACCESS_NETWORK_STATE`. Kütüphanelerin getirdiği açılışta başlama, ön plan hizmeti
     ve ekranı uyanık tutma izinleri **kaldırıldı**.
   - Analitik, çökme raporu, reklam kimliği kütüphanesi yok. ML Kit'in Google'a kullanım istatistiği gönderen
     "datatransport" bileşenleri manifestten çıkarılmış durumda; denetim bunlar geri gelirse derlemeyi durdurur.
   - LiteRT, Google Play'in "model teslim" kütüphanesini (asset-delivery, WorkManager) beraberinde getiriyor. Uygulama modeli
     dosyadan yüklediği için bu kod çağrılmıyor; izinleri kaldırıldığı için arka planda da çalışamaz.
4. **Telefonda ölçüm:** Belge testi boyunca uygulamanın gönderdiği/aldığı bayt Android'in kendi sayacıyla ölçülür (aşağıda).

## Telefon testi (Samsung A33, Android 14)
Başlatma: test belgeleri `Android/data/tr.avukatasistan.app/files/test-corpus/` klasörüne kopyalanır, sonra
`adb shell am start -n tr.avukatasistan.app/.MainActivity --ez korpusTest true`. Rapor: `files/korpus-test.txt`.

İlk çalıştırma (15 Aralık 2026, commit bcd0424; o sırada 07 yalnızca metindi, 6 belge denendi):

| Ölçüm | Sonuç |
|---|---|
| Maskeleme (PDF, DOCX, taranmış PDF → OCR) | 179 değer, **0 kaçak**, 0 gereksiz maske |
| Taranmış PDF okuma (OCR, 1 sayfa) | 2,0 sn, OCR sonrası da sızıntı yok (bir harf farkı da sızıntı sayıldı) |
| Uzun belge (14.728 karakter → 3 parça) kısa özeti | 413 sn (~7 dk), modele giden 4 istemde açık veri yok |
| Dilekçe taslağı (davalı anlatımda yok) | 53 sn; davalı açıklamalarda anıldı, tutar doğru, istemde açık veri yok |
| Ağ trafiği (tüm test boyunca) | **0 bayt gönderildi, 0 bayt alındı** |
| En yüksek bellek | ~2,2 GB; çökme ya da donma yok |

Bulunan ve düzeltilen: özette model bir tarihi "12.1. [Yıl]" diye boşluklu yazdı. İstemlere "tarihleri aynen yaz,
[Yıl] gibi boşluk açma" kuralı eklendi; uygulama artık bu tür boşlukları da uyarı olarak gösteriyor. Ayrıca SONUÇ
bölümünde "Yukarıda arz ve izah edilen nedenlerle;" satırına yanlışlıkla numara verilmesi düzeltildi.

İkinci çalıştırma (commit 549db11, 7 belge): **208 değer, 0 kaçak, 0 gereksiz maske; ağ trafiği 0 bayt**; özette boşluk yok,
SONUÇ bölümü düzgün; çökme yok, en yüksek bellek ~2,2 GB. Ancak model adımları yavaşladı (uzun özet 692 sn, dilekçe 245 sn):
test sırasında ekran kararıyordu ve Android arka plandaki uygulamayı yavaşlatıyor. Bu yüzden uygulama artık uzun bir iş
sürerken ekranı açık tutuyor.

## Açık kalanlar
- UDF: gerçek bir UYAP dosyasıyla denenmedi (kullanıcı örnek verince).
- Sözlükte olmayan, ipucu kelimesiz tek başına adlar (yukarıda).
- Sağlık, din gibi özel nitelikli veriler kuralla maskelenmez (belge telefondan çıkmadığı için yalnızca sorgular için önemli; sorgular kapıdan geçer).
