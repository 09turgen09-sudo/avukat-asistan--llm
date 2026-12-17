---
name: bireysel-basvuru
description: Anayasa Mahkemesi bireysel başvuru ve AİHM başvurusu hazırlar (kabul edilebilirlik, ihlal iddiaları, tazminat); devir notunda "beceri: bireysel-basvuru" görünce ya da avukat AYM/AİHM başvurusu istediğinde kullan.
---

# AYM bireysel başvuru ve AİHM başvurusu

Kesinleşmiş bir yargısal süreç ya da idari işlem sonrasında Anayasa Mahkemesi'ne bireysel başvuru ve Avrupa İnsan Hakları Mahkemesi'ne başvuru metnini hazırlar. Dayanak: 6216 sayılı Kanun (kanun_no=6216) ve Anayasa Mahkemesi İçtüzüğü; Anayasa m.148; AİHS ve Ek Protokoller (Sözleşme m.34-35, AİHM İçtüzüğü Rule 47). Süreleri ve form şartlarını **hafızadan yazma**: 6216 ve İçtüzüğü `mevzuat_madde_getir` / `mevzuat_ara` ile oku; AİHM süresi ve form şartı için Sözleşme m.35 ve Rule 47'nin güncel hâlini doğrula (web'de yalnızca echr.coe.int gibi resmî kaynak).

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

## Önce kabul edilebilirlik

Yazmaya başlamadan şu kontrolleri yap ve sonucunu çıktının başında tablo olarak ver:

| Şart | AYM | AİHM |
|---|---|---|
| Başvuru yollarının tüketilmesi | Kanun yolları kesinleşmiş mi; ihlal iddiası kanun yolunda ileri sürülmüş mü | İç hukuk yolları + AYM bireysel başvuru tüketilmiş mi |
| Süre | Tüketme ya da öğrenme tarihinden itibaren süre (maddeden oku) | Nihai iç karardan itibaren süre (m.35/1, güncel hâli) |
| Zaman bakımından yetki | İhlal ve kesin karar, bireysel başvurunun başladığı tarihten sonra mı | Türkiye için yürürlük tarihi ve Protokoller |
| Konu bakımından yetki | Hak hem Anayasa'da hem AİHS ve Protokollerinde korunuyor mu (Türkiye'nin taraf olduğu) | Hak Sözleşme kapsamında mı |
| Kişi bakımından yetki ve mağdurluk | Başvurucu doğrudan, kişisel ve güncel olarak etkilenmiş mi | "Victim status" |
| Önemli zarar / açıkça dayanaktan yoksunluk | Anayasal ve kişisel önem | "Significant disadvantage" (m.35/3-b) |

Bir şart açıkça eksikse bunu ilk satırda yaz ve başvurunun neden riskli olduğunu açıkla.

## Araştırma

- **AYM:** `aym_karar_ara` (tur: "bireysel_basvuru") ile aynı hak ve aynı olgu tipinde ihlal ve ihlal yok kararlarını tara; ilke kararını ve en güncel kararı `aym_karar_getir` ile tam metin oku. Künyeyi yalnızca tam metinden al (`karar_dogrula` AYM'yi kapsamaz). AYM'nin aynı konudaki pilot ya da ilke kararı varsa başvuruyu ona bağla.
- **AİHM:** `aihm_karar_ara` ile İngilizce terimle (ör. "length of proceedings", "freedom of expression", "equality of arms"), `davali: "TUR"` ve Büyük Daire (`tur: "buyuk_daire"`) kararlarıyla tara. Atıfta sonuçtaki `atif` alanını ve paragraf numarasını kullan.
- **İç hukuk:** İhlalin kaynağı olan kanun maddesini ve iç mahkeme kararlarını (künyeler `karar_dogrula` ile) belirt; kanun yolunda ihlal iddiasının ileri sürüldüğünü dilekçe ve karar pasajıyla göster.
- Tırnak içindeki her alıntıyı `alinti_dogrula` ile denetle.

## Başvuru metni

AYM'de başvuru formu ve ekindeki dilekçe; AİHM'de resmî başvuru formu (Rule 47) zorunludur. Metni forma aktarılacak bölümler hâlinde yaz:

```
A. BAŞVURUCU VE TEMSİLCİ   : [KISI_n], vekili Av. …
B. OLAYLAR                  : tarih sırasıyla, numaralı, her olayın belgesi
C. İHLAL İDDİALARI          : her hak için ayrı başlık
   - İlgili hak ve hüküm (Anayasa m.… / AİHS m.…)
   - Müdahale: ne, kim tarafından, ne zaman
   - Kanunilik, meşru amaç, demokratik toplumda gereklilik/ölçülülük (ya da ilgili hakkın kendi testi)
   - AYM ve AİHM içtihadı
D. KABUL EDİLEBİLİRLİK      : yukarıdaki tablonun gerekçeli metni
E. GİDERİM / TAZMİNAT       : maddi zarar (belgeli), manevi zarar, yeniden yargılama talebi
F. EKLER                    : kesinleşmiş karar, tebliğ belgesi, kanun yolu dilekçeleri, vekâletname
```

- AİHM için C ve D bölümlerinin İngilizce ya da Fransızca özetini ayrıca ver (form dili); Türkçe metni esas al.
- Etiketler (`[KISI_1]` …) aynen kalır. Avukat gerçek bilgileri telefonda açar.

## Çıktıdan sonra (avukat için)

1. **Süre**: son gün ve dayanağı.
2. **Riskler**: kabul edilemezlik ihtimali ve nedeni; benzer başvurulardaki sonuç.
3. **Kontrol listesi**: form alanları, harç (AYM), ekler, `…` yerler, doğrulanamayan kaynaklar.
4. **Kurum taraması özeti**: `kurum_tarama_ozeti` çıktısına göre.
