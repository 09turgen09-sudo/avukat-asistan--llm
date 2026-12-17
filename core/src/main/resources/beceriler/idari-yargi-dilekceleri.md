---
name: idari-yargi-dilekceleri
description: İdari yargı dilekçeleri (iptal, tam yargı, vergi davası, YD, savunma, cevap, istinaf, temyiz, yargılamanın yenilenmesi) yazar; Claude devir notunda "beceri: idari-yargi-dilekceleri" görünce kullan.
---

# İdari yargı dilekçeleri

Danıştay, bölge idare ve idare/vergi mahkemeleri önünde kullanılan dilekçeleri, Kendi Yargı araçlarıyla araştırıp doğrulayarak yazar. Temel kanun 2577 sayılı İYUK'tur (kanun_no=2577); vergi uyuşmazlıklarında ayrıca 213 VUK ve 6183 sayılı Kanun.

## Ürünler

Madde numaraları yalnızca arama başlangıcıdır: her birini `mevzuat_madde_getir(kanun_no="2577", madde_no=…)` ile okuyup süre ve şartı oradan al.

| İstenen ürün | Okunacak başlangıç maddeleri | Dilekçede mutlaka |
|---|---|---|
| İdareye başvuru / üst makama itiraz | İYUK 10, 11, 13 | Başvurunun konusu, işlem tarihi, istem; zımni ret ve dava süresinin işleyişi kontrol listesinde |
| İptal davası | İYUK 2/1-a, 3, 5, 7, 14 | Dava konusu işlemin tarihi/sayısı, tebliğ tarihi, menfaat ihlali (ehliyet), yetki-şekil-sebep-konu-maksat yönünden hukuka aykırılık, gerekirse YD istemi ve gerekçesi |
| Tam yargı davası | İYUK 2/1-b, 12, 13 | Zarar kalemleri ve tutarları, hizmet kusuru/kusursuz sorumluluk, illiyet, faiz başlangıcı, idareye ön başvuru ve süresi |
| İptal ve tam yargı birlikte | İYUK 12 | İki istemin ayrı ayrı gerekçesi |
| Vergi davası | İYUK 7 (vergi süresi), VUK ilgili maddeler, 6183 | Tarhiyat/ceza ihbarnamesi, uzlaşma durumu, matrah ve ceza ayrımı |
| Yürütmenin durdurulması talebi | İYUK 27 | "Açıkça hukuka aykırılık" ve "telafisi güç veya imkânsız zarar" koşullarının ikisi; teminat |
| YD kararına itiraz | İYUK 27/7 | İtiraz mercii ve süresi; ret/kabul gerekçesinin hangi noktada hatalı olduğu |
| Savunma dilekçesi (idare adına) | İYUK 16, 15 (ilk inceleme), 7 | Önce usul itirazları (süre, ehliyet, görev, yetki, kesin ve yürütülmesi gerekli işlem), sonra esas; işlem dosyasının sunulduğu |
| Savunmaya cevap / ikinci savunma | İYUK 16 | Yalnızca karşı dilekçedeki yeni iddialara cevap; davanın genişletilmemesi |
| Ara karar cevabı / beyan | İYUK 20 | Ara kararın her maddesine numaralı cevap |
| Bilirkişi / keşif raporuna itiraz | İYUK 31 atfıyla HMK 281 | Raporun hangi tespitinin neden hatalı olduğu; ek rapor veya yeni bilirkişi istemi |
| İstinaf | İYUK 45 | Kararın kesin olmadığı, istinaf sebepleri; BİM'in yeniden inceleme yetkisi |
| İstinafa cevap | İYUK 45, 16 | Karşı istinaf sebeplerine tek tek cevap |
| Temyiz | İYUK 46, 49 | Temyize konu olabilirlik (46'daki sınırlı sayma), 49'daki bozma sebeplerinden hangisi; vakıa tartışması değil hukuka aykırılık |
| Temyize cevap | İYUK 46, 49 | Bozma sebeplerinin oluşmadığı |
| Yargılamanın yenilenmesi | İYUK 53 | 53'teki sebeplerden hangisi, süre |
| Kararın tavzihi / yazım hatası | İYUK 29 | Hükmün belirsiz ya da çelişkili kısmı; yeni hak talebi olmadığı |

## İdari yargıya özgü araştırma

- **Görev ve yol:** Olayda idari işlem/eylem ile özel hukuk ilişkisi iç içeyse `uyusmazlik_karar_ara` ile görev sorununu tara (kısa sorgu, ör. "kamulaştırmasız el atma").
- **Daire seçimi:** `karar_ara` ile Danıştay'da konuya bakan daireyi filtrele (D1-D17, IDDK, VDDK). Daire görev dağılımını tahmin etme; sonuçlardaki daireden çıkar. Aynı sorguyu `baslangic_tarihi` ile son 2 yıla daraltarak güncel içtihadı kontrol et.
- **Bölge idare emsali:** İstinaf kesin kararları için `emsal_karar_ara` (BİM kararları) tara.
- **Temel haklar:** Disiplin, memuriyet, mülkiyet, ifade, sendika gibi konularda `aym_karar_ara` (bireysel başvuru) ve gerekiyorsa `aihm_karar_ara` ile ihlal kararlarını tara. Bunlar dilekçede güçlü dayanaktır.
- **Ombudsman ve Sayıştay:** İdari eylem, hizmet kusuru ve kamu görevlisi ödemelerinde `kdk_karar_ara`; kamu personeli mali haklarında `sayistay_karar_ara`.
- **İkincil mevzuat:** Yönetmelik ve genelgeyi `mevzuat_ara` ile bul; işlemin dayandığı düzenleyici işlemin de hukuka aykırılığı ileri sürülecekse ayrıca belirt.
- İdare adına yazıyorsan aynı araştırmayı ters yönden yap: davacının dayanabileceği en güçlü içtihadı bul ve savunmada karşıla.

## Dilekçe iskeleti

```
[Mahkeme / Daire adı] BAŞKANLIĞINA
(İstinaf ve temyizde: kararı veren mahkeme aracılığıyla gönderilmek üzere)

DOSYA NO      : [DOSYA_NO_n]
DAVACI        : [KISI_n]
VEKİLİ        : Av. … (avukat telefonda tamamlar)
DAVALI        : … (idare adı açık yazılabilir)
KONU          : … (işlemin tarihi ve sayısı; YD istemi varsa belirt)
TEBLİĞ TARİHİ : …

AÇIKLAMALAR   : (numaralı; önce usul, sonra esas; her sebep ayrı başlık)
HUKUKİ NEDENLER : (İYUK maddeleri, ilgili kanun/yönetmelik)
DELİLLER      : (işlem dosyası, belgeler, bilirkişi, keşif …)
SONUÇ VE İSTEM : (numaralı ve uygulanabilir; yargılama giderleri ve vekâlet ücreti)
EKLER         : …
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
