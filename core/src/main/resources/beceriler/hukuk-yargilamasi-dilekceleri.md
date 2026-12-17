---
name: hukuk-yargilamasi-dilekceleri
description: Hukuk ve icra dilekçeleri (dava, cevap, replik, ıslah, bilirkişi itirazı, tedbir, istinaf, temyiz, icra itirazları) yazar; devir notunda "beceri: hukuk-yargilamasi-dilekceleri" görünce kullan.
---

# Hukuk yargılaması ve icra dilekçeleri

Asliye hukuk, sulh hukuk, iş, aile, tüketici, ticaret ve icra mahkemeleri ile BAM ve Yargıtay önündeki dilekçeleri, Kendi Yargı araçlarıyla araştırıp doğrulayarak yazar. Usul kanunu 6100 sayılı HMK'dır (kanun_no=6100). İcra işlerinde 2004 sayılı İİK, esasta ilgili maddi kanun (TBK 6098, TMK 4721, TTK 6102, İş K. 4857, 6502, 7036 …) uygulanır.

## Ürünler

Madde numaraları yalnızca arama başlangıcıdır: her birini `mevzuat_madde_getir` ile okuyup süre ve şartı oradan al.

| İstenen ürün | Okunacak başlangıç maddeleri | Dilekçede mutlaka |
|---|---|---|
| Dava dilekçesi | HMK 119, 107 (belirsiz alacak), 114-115 (dava şartları), görev/yetki maddeleri | Dava şartı arabuluculuk var mı (7036 m.3, TTK 5/A, 6325 m.18/A, 6502 m.73/A, kira uyuşmazlıkları); değer, harç; deliller listesi; netice-i talep |
| Cevap dilekçesi | HMK 127, 129, 116-117 (ilk itirazlar) | Süre, ilk itirazlar (yetki, iş bölümü, tahkim) cevapta ileri sürülmeli; her vakıaya açık cevap; zamanaşımı def'i |
| Karşı dava | HMK 132-133 | Bağlantı, harç, cevapla birlikte verilme |
| Cevaba cevap / ikinci cevap | HMK 136, 141 | Yalnızca karşı dilekçeye cevap; iddia/savunmanın genişletilmesi yasağı |
| Beyan dilekçesi (ön inceleme, delil/tanık) | HMK 137-140, 140/5, 240 | Delillerin listesi ve nerede olduğu, tanık listesi (adlar etiketle), uyuşmazlık noktalarının tespiti |
| Islah | HMK 176-182 | Tam/kısmi ıslah, yapılabileceği son an, harç ve masraf |
| Bilirkişi raporuna itiraz | HMK 281 | Süre; hangi tespitin hangi teknik ya da hukuki nedenle hatalı olduğu; ek rapor/yeni heyet istemi |
| İhtiyati tedbir | HMK 389-393 | Tedbir sebebi, yaklaşık ispat, teminat |
| İhtiyati haciz | İİK 257-259 | Vadesi gelmiş/rehinle temin edilmemiş alacak, teminat |
| İhtiyati tedbir / hacze itiraz | HMK 394; İİK 265 | Süre, itiraz sebepleri sınırlıdır |
| Davaya müdahale | HMK 65-69 | Asli/fer'i ayrımı, hukuki yarar |
| İstinaf | HMK 341-345, 353-355 | Kesinlik sınırı, süre, istinaf sebepleri tek tek; BAM kamu düzeni dışında sebeplerle bağlıdır |
| İstinafa cevap / katılma yoluyla istinaf | HMK 347, 348 | Süreler |
| Temyiz | HMK 361-362, 371 | Parasal sınır ve temyiz edilemeyen kararlar (362), bozma sebepleri (371) |
| Temyize cevap | HMK 366 atfıyla 347 | Süre |
| Yargılamanın iadesi | HMK 374-377 | 375'teki sebep, süre (377) |
| Hükmün tavzihi / tashihi | HMK 304-305 | Yeni hak talebi olmadığı |
| İcra: ödeme emrine / borca itiraz | İİK 62, 168-169 (kambiyo), 150/c | Süre (genel haciz/kambiyo farkı), imzaya itiraz ayrımı |
| İcra: itirazın kaldırılması | İİK 68, 68/a | 68'deki belge türleri, süre |
| İcra: itirazın iptali davası | İİK 67 | Süre, icra inkâr tazminatı (likit alacak), arabuluculuk dava şartı |
| İcra: menfi tespit / istirdat | İİK 72 | Takipten önce/sonra ayrımı, teminat, kötü niyet tazminatı |
| İcra: şikâyet | İİK 16-18 | Süresiz şikâyet hâlleri (kamu düzeni, hiç işlem yapmama) |
| İcra: istihkak | İİK 96-99 | Mülkiyet karinesi ve ispat yükü |

## Hukuka özgü araştırma

- **Yargıtay dairesi:** `karar_ara` ile konuya bakan hukuk dairesini (H1-H23, HGK) sonuçlardan çıkar; görev dağılımını hafızadan yazma. İçtihadı Birleştirme Kararı varsa önce onu oku.
- **BAM:** İstinafta kesinleşen konularda (kesinlik sınırı altı) son söz BAM'dadır; `emsal_karar_ara` ile ilgili BAM hukuk dairesi kararlarını tara ve daireler arası farkı belirt.
- **Arabuluculuk ve dava şartları:** Dava açmadan önce dava şartı arabuluculuğu, zorunlu idari başvuru, süre ve hak düşürücü süreleri `mevzuat_madde_getir` ile kontrol et; eksikse ilk satırda uyar.
- **Zamanaşımı ve hak düşürücü süre:** Maddi hukuktaki süreyi oku; olay tarihini OLAYLAR'dan al.
- **Faiz ve harç:** Faiz türünü (yasal, ticari, avans) ve başlangıcını gerekçelendir; harç miktarını hesaplama, kontrol listesine yaz.
- **Temel haklar:** Mülkiyet, adil yargılanma, aile hayatı gibi konularda `aym_karar_ara` (bireysel başvuru) ile ihlal kararlarını tara.
- Cevap tarafında yazıyorsan davacının en güçlü içtihadını bul ve karşıla; replikte cevaptaki yeni savunmaları, düplikte replikteki yeni iddiaları karşıla.

## Dilekçe iskeleti

```
[Mahkeme] SAYIN HAKİMLİĞİNE   (BAM/Yargıtay: kararı veren mahkeme aracılığıyla gönderilmek üzere)

DOSYA NO   : [DOSYA_NO_n]
DAVACI     : [KISI_n]  (adres ve TCKN telefonda gelir)
VEKİLİ     : Av. …
DAVALI     : [KISI_n] / [SIRKET_n]
DAVA DEĞERİ: …
KONU       : …

AÇIKLAMALAR      : (numaralı vakıalar; her vakıanın delili parantezle)
HUKUKİ SEBEPLER  : …
DELİLLER         : (HMK 194 uyarınca vakıa-delil eşleşmesi)
NETİCE-İ TALEP   : (numaralı; yargılama giderleri ve vekâlet ücreti)
EKLER            : …
```
## Girdi: Claude devir notu

Kullanıcı çoğunlukla telefondaki Avukat Asistanı uygulamasının ürettiği bir **devir notu** yapıştırır. Notun ilk satırı `=== CLAUDE DEVİR NOTU v1 ===` olur. Not yoksa aynı bilgileri kullanıcının mesajından çıkar; eksik ve kritik bir bilgi varsa (ör. tebliğ tarihi, hangi tarafı temsil ettiği) tek soruda sor.

Notun alanları:
- **İSTENEN ÜRÜN** → hangi belgeyi yazacağın. Aşağıdaki ürün tablosundan ilgili satırı bul.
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

## Araştırma ve doğrulama

`turkish-legal-research` becerisinin araştırma, kaynak hiyerarşisi ve doğrulama kurallarını uygula (yüklü değilse yükle). Bu beceride dilekçeye özgü ek kurallar:

1. **Süre önce.** Ürünün süre maddesini `mevzuat_madde_getir` ile oku (aşağıdaki tablodaki madde yalnızca arama başlangıcıdır; numarayı ve süreyi hafızadan yazma). TARİHLER'deki tebliğ/karar tarihinden son günü hesapla; resmî tatil ve adli tatil etkisini kontrol et. Süre geçmiş görünüyorsa bunu çıktının **ilk satırında** yaz.
2. **Her uyuşmazlık noktası için** en az: ilgili maddeyi oku (`mevzuat_madde_getir`), içtihat ara (`karar_ara` dar ve tırnaklı sorgu, gerekirse `semantik_karar_ara`), aleyhe içtihadı da ara. Ürünün kurumu dışındaki zorunlu kurum taraması (AYM, Uyuşmazlık vb.) `turkish-legal-research`'teki gibidir.
3. **Karşı tarafın dayandığı kararlar** (ATIF YAPILAN KARARLAR) varsa her birini `karar_dogrula` ile doğrula, tam metnini `karar_getir` ile oku ve dilekçede ayırt et ya da çürüt.
4. Dilekçeye koyduğun **her künyeyi** `karar_dogrula` ile (AYM, Uyuşmazlık ve kurum kararlarını kendi `_getir` aracıyla) doğrula. Doğrulanamayan künyeyi koyma.
5. Tırnak içindeki her alıntıyı `alinti_dogrula` ile denetle; yalnızca `birebir` olanı tırnakla ver.
6. Olay tarihinde yürürlükteki metni esas al; şüphede `madde_tarihcesi` kullan.

## Çıktı

Sırasıyla:
1. **Süre ve aciliyet** (1-3 satır): son gün, dayanak madde, varsa süre riski.
2. **Strateji** (en fazla 6 madde): hangi sebeplere dayanılacağı, en güçlü ve en zayıf nokta, aleyhe içtihat ve nasıl karşılandığı.
3. **Dilekçe metni**: kullanıma hazır, resmî dilekçe dili. Başlık, taraflar ve dosya bilgisinde etiketleri kullan. Hukuki dayanaklar madde ve künyeyle. Talep (netice-i talep) açık, numaralı ve uygulanabilir.
4. **Avukat kontrol listesi**: doldurulması gereken `…` yerler, eklenecek belgeler, harç/masraf/vekâlet, notla belge arasında çelişkiler, doğrulanamayan kaynaklar.
5. **Kurum taraması özeti**: `kurum_tarama_ozeti` çıktısına göre, hangi araçlar çağrıldı ve ne çıktı.

Üslup: ölçülü, kesin, gereksiz süssüz; "kanaatimizce", "takdiri Sayın Mahkemenize aittir" gibi meslekî kalıplar yerinde. Ünlem, emoji, abartı yok. Dayanağı olmayan önerme kurma. Karar ve madde uydurmak kesinlikle yasaktır.
