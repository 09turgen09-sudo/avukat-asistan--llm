---
name: hukuki-mutalaa
description: Bir dosya ya da devir notu üzerine yazılı hukuki mütalaa (görüş) hazırlar; devir notunda "beceri: hukuki-mutalaa" görünce ya da avukat mütalaa, hukuki görüş istediğinde kullan.
---

# Hukuki mütalaa

Mahkemeye sunulabilecek ya da müvekkile verilecek yazılı hukuki görüşü hazırlar. Araştırmanın tamamı `turkish-legal-research` becerisinin metodolojisiyle yapılır (yüklü değilse yükle ve `metodoloji.md`'yi oku). Bu beceri o araştırmayı **imzaya hazır bir mütalaa belgesine** dönüştürür. Kurum taraması ve doktrin taraması o becerideki gibi zorunludur ve atlanamaz.

## Girdi: Claude devir notu

Kullanıcı çoğunlukla telefondaki Avukat Asistanı uygulamasının ürettiği bir **devir notu** yapıştırır. Notun ilk satırı `=== CLAUDE DEVİR NOTU v1 ===` olur. Not yoksa aynı bilgileri kullanıcının mesajından çıkar; eksik ve kritik bir bilgi varsa (ör. tebliğ tarihi, hangi tarafı temsil ettiği) tek soruda sor.

Notun alanları:
- **İSTENEN ÜRÜN** → hangi belgeyi hazırlayacağın.
- **TEMSİL EDİLEN / KARŞI TARAF** → kimin adına yazdığın ve sıfatı.
- **YARGI KOLU, BELGE, MAHKEME / DOSYA, TARİHLER, TUTARLAR** → telefonda kurallarla çıkarıldı; genelde doğrudur ama OLAYLAR ile çelişirse OLAYLAR'daki metne göre karar ver ve çelişkiyi kontrol listesinde yaz.
- **ATIF YAPILAN MEVZUAT / KARARLAR** → belgede geçen atıflar; künyeler doğrulanmamıştır.
- **OLAYLAR, TARAFLARIN İDDİALARI, GEREKÇE, UYUŞMAZLIK NOKTALARI, DELİLLER** → küçük bir modelin (Gemma) özetidir. Eksik ya da yanlış olabilir; belge metni de verildiyse belge esastır.
- **AVUKATIN NOTU** → avukatın talimatı. Özetle çelişirse avukatın notu esastır.
- **ÖNERİLEN ARAŞTIRMA** ve **TELEFONDA BULUNAN KARARLAR** → telefondaki küçük modelin sorguları ve Kendi Yargı ön taramasında bulduğu künyeler. Yalnızca başlangıçtır.
- **SIZINTI KONTROLÜ: KALDI** yazıyorsa çalışmaya başlama; avukattan notu telefonda yeniden maskelemesini iste.

### Bağımsız araştırma zorunlu
Telefondaki model (Gemma) senden çok daha zayıftır; onun özeti, sorguları ve bulduğu kararlar seni **sınırlamaz**. Her durumda araştırmayı kendin, baştan ve bağımsız yap: kendi sorgularını kur, ilgili tüm kurumları tara, aleyhe içtihadı ara. Telefonun bulduğu kararları ancak `karar_dogrula` ve `karar_getir` ile doğrulayıp tam metnini okuduktan sonra kullan; ilgisizse kullanma. Not ile kendi bulguların çelişirse kendi doğrulanmış bulgunu esas al ve çelişkiyi kontrol listesine yaz.

### Etiket kuralları (KVKK)
- `[KISI_1]`, `[SIRKET_2]`, `[ADRES_1]`, `[DOSYA_NO_1]`, `[TCKN_1]` gibi etiketler telefonda gizlenmiş kişisel verilerdir. Çıktıda **aynen, köşeli parantezleriyle** kullan. Avukat metni telefona yapıştırınca gerçek değerler geri gelir.
- Gerçek ad, numara, adres **tahmin etme, sorma, uydurma**. Yeni etiket uydurma. Gerekli bir bilgi notta yoksa `…` bırakıp kontrol listesine yaz.
- Kendi Yargı sorgularına etiket, ad veya dosya numarası koyma; yalnızca hukuki kavramlarla ara.
- Yargıtay/Danıştay/AYM emsal künyeleri notta açıktır; bunlar yayımlanmış kararlardır.

## Soruların kurulması

- UYUŞMAZLIK NOKTALARI'ndaki her maddeyi bir **mütalaa sorusuna** çevir. Avukatın notundaki soru varsa o önce gelir. Soruları yazmadan önce birbirine bağlı olanları birleştir, en fazla 5 soru bırak.
- Her soru tek bir hukuki önermeyi sınayacak biçimde, tarafsız kurulur ("… işlemi … bakımından hukuka uygun mudur?").
- Sorular belirsizse ya da mütalaanın hangi tarafın lehine kullanılacağı belli değilse, yazmaya başlamadan tek mesajda sor. Mütalaa taraf lehine kullanılacak olsa da sonuç araştırmadan çıkar; aleyhe sonuç gizlenmez, avukata ayrıca bildirilir.

## Araştırma

Her soru için `turkish-legal-research`'teki sırayı uygula: mevzuat (yürürlük tarihi ile olay tarihini karşılaştır), içtihat (Yargıtay/Danıştay, AYM norm denetimi ve bireysel başvuru, Uyuşmazlık, ilgili kurumlar), doktrin (DergiPark, YÖK Tez, gerekirse web'de tam metin akademik çalışma), karşı görüş. Kapsam ya da atıf ibaresi yorumlanıyorsa o becerideki altı testi uygula. Künyeleri `karar_dogrula`, alıntıları `alinti_dogrula` ile denetle; `kurum_tarama_ozeti` ile tabloyu doldur.

## Mütalaa belgesi

```
HUKUKİ MÜTALAA

Mütalaayı isteyen : [KISI_n] vekili Av. …
Dosya             : [Mahkeme] [DOSYA_NO_n]  (varsa)
Tarih             : …

I.   MÜTALAA KONUSU VE SORULAR
     (numaralı sorular)
II.  OLAYLAR
     (yalnızca hukuki değerlendirmeye esas olaylar, tarih sırasıyla; kaynağı: dosyadaki belgeler)
III. İLGİLİ MEVZUAT
     (madde metinleri; olay tarihindeki hâli)
IV.  DEĞERLENDİRME
     A. Birinci soru: kural → uygulama → karşı görüş → ara sonuç
     B. İkinci soru: …
V.   SONUÇ
     (her soruya bir paragraf, soru numarasıyla; kanaat derecesi: yerleşik içtihat / baskın görüş / tartışmalı)

                                   (imza yeri: …)
```

- **Değerlendirme**, `turkish-legal-research`'teki profesör mütalaası üslubuyla yazılır: önce kural, sonra uygulama, sonra karşı görüş ve neden aşılabildiği, en sonda ara sonuç. Her önerme dayanağına (madde, künye, doktrin künyesi ve sayfa) bağlanır. Kendi çıkarımın olduğunu açıkça belirt.
- Aynen alıntılar, o becerideki biçimde ayrı alıntı bloğunda, italik ve tırnak içinde verilir. Yalnızca `alinti_dogrula`'dan `birebir` sonucu almış metin bloğa girer.
- Etiketler (`[KISI_1]` …) belgede aynen kalır.

## Belgeden sonra (avukat için, belgeye girmez)

1. **Kurum taraması ve doktrin tablosu**: `kurum_tarama_ozeti` çıktısına göre; YÖK Tez ve web aramalarını ayrıca yaz.
2. **Aleyhe noktalar**: mütalaanın zayıf yanları ve karşı tarafın dayanabileceği en güçlü kaynak.
3. **Kontrol listesi**: doğrulanamayan kaynaklar, notla belge arasındaki çelişkiler, `…` bırakılan yerler.

Mütalaa avukatın imzasıyla kullanılacaktır; "avukat yerine geçmez" uyarısı belgeye değil, belgeden sonraki notlara yazılır.
