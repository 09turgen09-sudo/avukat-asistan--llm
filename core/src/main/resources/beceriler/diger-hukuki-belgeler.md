---
name: diger-hukuki-belgeler
description: İhtarname, cevabi ihtarname, arabuluculuk başvurusu ve anlaşma belgesi, sözleşme inceleme notu hazırlar; devir notunda "beceri: diger-hukuki-belgeler" görünce ya da avukat bu belgelerden birini istediğinde kullan.
---

# İhtarname, arabuluculuk ve sözleşme belgeleri

Dava dışı hukuki belgeleri hazırlar. Araştırma ve doğrulama `turkish-legal-research` kurallarıyla yapılır (yüklü değilse yükle); her madde `mevzuat_madde_getir` ile okunur, süre ve şartlar hafızadan yazılmaz.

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

## İhtarname / cevabi ihtarname

Önce ihtarın **hukuki işlevini** belirle, çünkü içerik ona göre değişir: temerrüde düşürme (TBK 117), süre verme ve sözleşmeden dönme/fesih (TBK 123-126), kira ihtarları (TBK 315 ve kira hükümleri; tahliye davasının ön şartı olan ihtarlar), ayıp ihbarı (TBK 223, TTK 23), tacirler arası ihbar ve ihtarların şekli (TTK 18/3), işçilik ve iş sözleşmesi fesih bildirimleri (4857), muarazanın men'i, zamanaşımını kesme amacının olmadığı (TBK 154 kesme sebeplerini oku).
- İlgili maddeleri oku; ihtarın geçerlilik şartını (şekil, süre, içerik) maddeden çıkar ve metne yansıt.
- Uyuşmazlık dava şartı arabuluculuğa tabiyse ihtarın arabuluculuk süreciyle ilişkisini kontrol listesine yaz.
- Biçim: `[Noterlik] ARACILIĞIYLA / İHTARNAME / İHTAR EDEN / VEKİLİ / MUHATAP / KONU / AÇIKLAMALAR (numaralı) / SONUÇ (açık istem, verilen süre, aksi hâlde başvurulacak yollar)`.
- Cevabi ihtarnamede muhatabın her iddiasına numaralı cevap ver; ikrar sayılabilecek ifadelerden kaçın ve bunu kontrol listesinde işaretle.

## Arabuluculuk başvurusu ve anlaşma belgesi

- Dava şartı mı, ihtiyari mi: 6325 sayılı Kanun (kanun_no=6325) m.18/A ve özel hükümler (7036 m.3 iş, TTK 5/A ticari, 6502 m.73/A tüketici, kira uyuşmazlıkları). Maddeleri oku; görevli büro ve sürenin işleyişini yaz.
- **Başvuru**: taraflar (etiketle), uyuşmazlığın konusu, talep kalemleri ve tutarları, arabulucunun bilmesi gereken olaylar; avukatın müzakere notu ayrı bölüm olarak (karşı tarafa gitmez).
- **Anlaşma belgesi**: edimlerin konusu, tutarı, vadesi, ödeme yeri, temerrüt hâli, feragat ve ibranın kapsamı; icra edilebilirlik şerhi (6325 m.18) için gereken şartlar. Belirsiz ya da ileride uyuşmazlık doğurabilecek ifadeleri kontrol listesinde işaretle.

## Sözleşme inceleme notu

Avukat bir sözleşmenin metnini (maskeli) ya da devir notunu verdiğinde:
1. **Sözleşmenin niteliği** ve uygulanacak kanun (TBK özel sözleşme hükümleri, TTK, 6502, 4857 …); emredici hükümleri `mevzuat_madde_getir` ile oku.
2. **Risk tablosu**:

| Madde | Hüküm (kısa) | Risk | Dayanak | Öneri / alternatif metin |
|---|---|---|---|---|

Mutlaka bak: genel işlem koşulları (TBK 20-25), cezai şart (TBK 179-182; tacir için TTK 22), sorumsuzluk kayıtları (TBK 115-116), yetki ve tahkim şartı (HMK 17-18, 412), fesih ve süre, gizlilik ve KVKK (6698) yükümlülükleri, rekabet yasağı (TBK 444-447), teminat ve faiz, tebligat adresleri.
3. **Lehe ve aleyhe içtihat**: tartışmalı her hüküm için `karar_ara` ile en güncel içtihadı bul; künyeleri `karar_dogrula` ile doğrula.
4. **Müzakere önerileri**: öncelik sırasıyla en fazla 7 madde.

## Çıktıdan sonra (her belge için)

1. **Süre** (varsa) ve dayanağı.
2. **Kontrol listesi**: `…` yerler, eklenecek belgeler, noter/arabulucu masrafı, doğrulanamayan kaynaklar.
3. Etiketler (`[KISI_1]` …) metinde aynen kalır; avukat gerçek bilgileri telefonda açar.
