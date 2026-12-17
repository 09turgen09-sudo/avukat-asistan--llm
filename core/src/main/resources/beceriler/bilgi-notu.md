---
name: bilgi-notu
description: Müvekkil, şirket yönetimi ya da büro içi kullanım için kısa ve karar odaklı hukuki bilgi notu hazırlar; devir notunda "beceri: bilgi-notu" görünce ya da avukat bilgi notu, durum özeti istediğinde kullan.
---

# Bilgi notu

Bir dosyanın ya da hukuki sorunun durumunu, riskini ve seçeneklerini **1-2 sayfada** anlatan not hazırlar. Mütalaadan farkı: okur karar verecek kişidir (müvekkil, yönetim kurulu, büro ortağı), uzun gerekçe değil sonuç, risk ve yapılacak iş ister. Araştırma yine `turkish-legal-research` kurallarıyla yapılır ve doğrulanmamış kaynak nota giremez; ancak notta yalnızca sonucu taşıyan en önemli 2-4 kaynak gösterilir.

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

## Okur

AVUKATIN NOTU'nda okur belirtilmişse ona göre yaz; yoksa müvekkil varsay ve bunu notun altında belirt.
- **Müvekkil / yönetim**: Hukuki terim doğru kullanılır, ilk geçtiği yerde tek cümleyle açıklanır. Madde ve künye dipnot gibi parantez içinde kısaca verilir. Ton ölçülüdür; kesinlik, içtihadın gücüne göre derecelendirilir ("yerleşik içtihada göre", "tartışmalı").
- **Büro içi**: Terimler açıklanmaz; künyeler tam verilir.

## Araştırma

Her uyuşmazlık noktası için ilgili maddeyi `mevzuat_madde_getir` ile, güncel içtihadı `karar_ara` ile (son 2 yıl dahil) bul; aleyhe içtihadı da ara. Süre varsa maddeyi okuyarak hesapla. Künyeleri `karar_dogrula` ile doğrula. Konu temel bir hakka dokunuyorsa AYM bireysel başvuru taraması yap. Tam kurum ve doktrin taraması gerekiyorsa (avukat istemişse ya da sonuç tartışmalıysa) `hukuki-mutalaa` becerisini öner.

## Not biçimi

```
BİLGİ NOTU

Konu    : …
Okur    : … (müvekkil / yönetim / büro içi)
Tarih   : …

1. KISA CEVAP
   (2-4 cümle: sorunun cevabı ve kanaat derecesi)

2. DURUM
   (dosyanın bugünkü aşaması; tarihler; etiketlerle taraflar)

3. HUKUKİ DEĞERLENDİRME
   (her uyuşmazlık noktası için bir paragraf: kural, uygulama, sonuç; en önemli 2-4 kaynak)

4. RİSKLER
   | Risk | Olasılık (düşük/orta/yüksek) | Etki | Gerekçe |

5. SEÇENEKLER VE ÖNERİ
   (her seçenek: ne yapılır, avantaj, dezavantaj, yaklaşık süre; sonunda önerilen seçenek ve gerekçesi)

6. YAPILACAKLAR VE SÜRELER
   | İş | Son gün | Dayanak | Sorumlu |
```

- Tutar, ihtimal ya da süre tahmini veriyorsan dayanağını yaz; dayanağı yoksa "tahmin" diye işaretle.
- Etiketler (`[KISI_1]` …) notta aynen kalır.
- Notun altına, okura görünmeyecek şekilde ayrı bir bölüm olarak: doğrulanamayan kaynaklar, notla belge arasındaki çelişkiler ve "Bu bir hukuki görüştür, avukat yerine geçmez." uyarısı.
