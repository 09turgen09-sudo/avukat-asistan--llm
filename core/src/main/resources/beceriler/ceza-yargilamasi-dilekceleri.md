---
name: ceza-yargilamasi-dilekceleri
description: Ceza dilekçeleri (şikâyet, savunma, KYOK ve tutuklama itirazı, katılma, HAGB, istinaf, temyiz, yenileme, infaz) yazar; devir notunda "beceri: ceza-yargilamasi-dilekceleri" görünce kullan.
---

# Ceza yargılaması dilekçeleri

Soruşturma, kovuşturma, kanun yolu ve infaz aşamasındaki dilekçeleri, Kendi Yargı araçlarıyla araştırıp doğrulayarak yazar. Usul kanunu 5271 sayılı CMK (kanun_no=5271), maddi ceza hukuku 5237 sayılı TCK (kanun_no=5237); infazda 5275 ve 4675 sayılı kanunlar. Ceza usulünde süreler 2024'ten itibaren değişikliklere uğradı: **hiçbir süreyi hafızadan yazma**, maddeyi bugünkü hâliyle oku ve gerekiyorsa `madde_tarihcesi` ile kararın tarihindeki hâline bak.

## Önce: kimi temsil ediyorsun?

TEMSİL EDİLEN satırındaki sıfat (müşteki/katılan ya da şüpheli/sanık) dilekçenin yönünü belirler. Belirsizse yazmaya başlamadan sor. Müdafi dilekçesinde masumiyet karinesi ve şüpheden sanık yararlanır ilkesi; vekil dilekçesinde suçun unsurlarının somut olayla eşleşmesi ön plandadır.

## Ürünler

| İstenen ürün | Okunacak başlangıç maddeleri | Dilekçede mutlaka |
|---|---|---|
| Suç duyurusu / şikâyet | CMK 158; TCK 73 (şikâyet süresi) ve ilgili suç maddesi | Suç tarihi, fiilin her unsuru, şikâyete bağlılık ve süre, deliller (etiketlerle), koruma tedbiri istemi |
| Uzlaşma / şikâyetten vazgeçme | CMK 253-255; TCK 73 | Suçun uzlaşmaya tabi olup olmadığı, edimin açıkça yazılması |
| Soruşturma aşaması savunma | CMK 147, 148 (yasak usuller), 217 | Unsurların oluşmadığı, delillerin hukuka uygunluğu |
| KYOK'a itiraz | CMK 172-173 | Süre ve mercii; eksik soruşturma noktaları tek tek; yeni delil |
| Tutuklama / adli kontrole itiraz, tahliye | CMK 100-101, 104, 108-109, 267-268 | Kuvvetli suç şüphesinin somut delille gösterilmemesi, ölçülülük, adli kontrolün yeterliliği; AYM ve AİHM kişi özgürlüğü kararları |
| Sulh ceza hakimliği kararına itiraz | CMK 267-271 | Süre, mercii, itirazın konusu karar (arama, elkoyma, erişim engeli vb.) |
| Katılma talebi | CMK 237-238 | Suçtan zarar görme |
| İddianameye karşı savunma | CMK 170, 174, 191 | İddianamenin iadesi sebepleri, unsur ve delil itirazları |
| Esas hakkında mütalaaya karşı savunma | CMK 216 | Mütalaadaki her nitelendirmeye cevap; suç vasfı, teşebbüs, iştirak, indirim sebepleri (TCK 29, 31, 32, 62), HAGB ve erteleme koşulları |
| Delil / tanık talebi, beyan | CMK 177-178, 206 | Delilin ispat edeceği vakıa |
| HAGB kararına itiraz | CMK 231, 267-268 | İtiraz yolunun sınırları (istinaf değil itiraz) |
| İstinaf | CMK 272-273, 280 | Süre, kesin hükümler, istinaf sebepleri; duruşmalı inceleme istemi |
| Temyiz | CMK 286, 288-289, 291 | Temyiz edilemeyen hükümler (286/2), hukuka aykırılık ve mutlak bozma sebepleri |
| İstinaf / temyiz başvurusuna cevap | CMK 277, 296 | Süre ve karşı sebeplere cevap |
| Yargılamanın yenilenmesi | CMK 311-323 | 311'deki sebep, yeni delil, AİHM/AYM ihlal kararı |
| Kanun yararına bozma talebi | CMK 309-310 | Adalet Bakanlığına başvuru; kesinleşmiş ve kanun yoluna gidilmemiş karar |
| İnfaz hakimliğine şikâyet / itiraz | 4675 sayılı Kanun 5-6; 5275 | Süre, şikâyet konusu işlem |
| Koruma tedbirleri nedeniyle tazminat | CMK 141-144 | 141'deki hâl, süre (142), zarar kalemleri |

## Cezaya özgü araştırma

- **Suçun unsurları:** İlgili TCK maddesini `mevzuat_madde_getir` ile, gerekçesini `kanun_gerekce_ara` ile oku. Unsurları (fiil, netice, illiyet, kast/taksir, hukuka aykırılık) tek tek somut olaya uygula.
- **Yargıtay ceza daireleri ve CGK:** `karar_ara` ile (C1-C23, CGK) konuya bakan daireyi sonuçlardan çıkar; CGK kararı varsa önce onu oku. Aynı sorguyu son 2 yıla daraltarak güncel içtihadı kontrol et.
- **Lehe kanun:** Suç tarihi ile karar tarihi arasında değişiklik varsa `madde_tarihcesi` ile her iki hâli al ve TCK 7/2 uyarınca karşılaştır.
- **Delil yasakları:** Arama, elkoyma, iletişimin tespiti, ifade alma usulündeki aykırılıkları CMK maddeleri ve AYM/AİHM kararlarıyla destekle (`aym_karar_ara` bireysel başvuru; `aihm_karar_ara` "Article 5", "Article 6", "fair trial").
- **BAM ceza daireleri:** İstinafta kesinleşen hükümlerde `emsal_karar_ara` ile BAM kararlarını tara.
- **Vekil tarafında** sanığın lehine içtihatları da bul ve karşıla; **müdafi tarafında** mahkûmiyet yönündeki en güçlü içtihadı bul ve ayırt et.

## Dilekçe iskeleti

```
[Cumhuriyet Başsavcılığına / Mahkeme / Hakimlik] (kanun yolunda: kararı veren mahkeme aracılığıyla)

SORUŞTURMA / DOSYA NO : [DOSYA_NO_n]
MÜŞTEKİ / SANIK        : [KISI_n]
VEKİLİ / MÜDAFİİ       : Av. …
ŞÜPHELİ / KATILAN      : [KISI_n]
SUÇ                    : … (TCK maddesiyle)
SUÇ TARİHİ             : …
KONU                   : …

AÇIKLAMALAR   : (olaylar; her iddianın delili)
HUKUKİ DEĞERLENDİRME : (unsurlar, usul aykırılıkları, içtihat)
DELİLLER      : …
SONUÇ VE TALEP: (numaralı; ör. kovuşturmaya yer olmadığına karar verilmesi, beraat, tahliye, bozma)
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
