package tr.avukatasistan.workflow

/**
 * Konu tablosundaki her konu için kısa "uygulama notu": temel kural, süreler, şartlar ve yerleşik içtihat ilkesi.
 * Gemma'ya kaynak olarak (Kendi Yargı'dan gelen kararlar ve madde metinleriyle birlikte) verilir.
 *
 * Neden: telefon testinde (2026-12-17) küçük model, kararlarda geçmeyen temel ilkeyi (ör. 1.4.1974 tarihli
 * 1/2 sayılı İBK) bilemedi ve verilen maddenin başvuru şartını (KTK 97) atladı. Notlar yalnızca kanun metniyle
 * doğrulanmış süre ve oranları içerir (Kendi Yargı mevzuat_madde_getir ile 2026-12-17'de kontrol edildi);
 * karar esas/karar numarası içermez (onlar Kendi Yargı'dan gelir). Notu değiştiren, kanun metnini yeniden kontrol etmeli.
 */
object KonuNotlari {
    private val NOTLAR = mapOf(
        "Ücreti ödenmeyen işçinin feshi" to
            "Ücreti ödenmeyen işçi iş sözleşmesini 4857 sayılı Kanun md. 24/II-e uyarınca bildirim süresi beklemeden haklı nedenle feshedebilir. " +
            "Haklı nedenle fesheden ve en az bir yıl kıdemi olan işçi kıdem tazminatı alır (1475 sayılı Kanun md. 14). " +
            "İhbar tazminatını ise sözleşmeyi bildirim süresine uymadan fesheden taraf öder; sözleşmeyi kendisi fesheden işçi ihbar tazminatı alamaz. " +
            "Ücret ödeme gününden itibaren 20 gün içinde ödenmezse işçi iş görmekten kaçınabilir (4857 md. 34). " +
            "Kıdem ve ihbar tazminatı ile yıllık izin ücretinde zamanaşımı 5 yıldır (4857 ek md. 3). Dava açmadan önce arabulucuya başvurmak dava şartıdır (7036 sayılı Kanun md. 3).",
        "İşe iade" to
            "İşe iade için işyerinde en az 30 işçi, en az 6 aylık kıdem ve belirsiz süreli sözleşme gerekir (4857 md. 18). " +
            "Fesih bildiriminin tebliğinden itibaren 1 ay içinde arabulucuya başvurulur; anlaşma olmazsa son tutanaktan itibaren 2 hafta içinde dava açılır (4857 md. 20). " +
            "Feshin geçerli sebebe dayandığını ispat yükü işverendedir. Fesih geçersiz sayılırsa işçi kesinleşen kararın tebliğinden itibaren 10 iş günü içinde işverene başvurmalı; " +
            "işveren 1 ay içinde işe başlatmazsa 4-8 aylık ücret tutarında işe başlatmama tazminatı ve en çok 4 aylık boşta geçen süre ücreti ödenir (4857 md. 21).",
        "Fazla çalışma" to
            "Haftalık 45 saati aşan çalışma fazla çalışmadır ve her saati için ücret yüzde elli zamlı ödenir; yıllık fazla çalışma 270 saati aşamaz (4857 md. 41). " +
            "Fazla çalışmayı ispat yükü işçidedir; yazılı belge yoksa tanıkla ispat edilebilir. Yargıtay uygulamasında tanıkla ispat edilen fazla çalışma alacağından hakkaniyet indirimi yapılır " +
            "ve imzalı bordroda fazla çalışma tahakkuku varsa ihtirazi kayıt konulmadıkça o aylar için ödenmiş sayılır. Zamanaşımı 5 yıldır.",
        "Mobbing" to
            "İşveren, işçilerin işyerinde psikolojik ve cinsel tacize uğramamaları ve uğrayanların daha fazla zarar görmemeleri için önlem almakla yükümlüdür (6098 sayılı TBK md. 417). " +
            "Yargıtay uygulamasında mobbing; sistematik, belli bir süre devam eden ve işçiyi yıldırmaya yönelik davranışlardır. İşçiden kesin ispat beklenmez, olayların mobbing şüphesi uyandıracak " +
            "yoğunlukta ortaya konulması (emareler) yeterli sayılır. Mobbinge uğrayan işçi sözleşmeyi haklı nedenle feshedip kıdem tazminatı alabilir (4857 md. 24/II) ve manevi tazminat isteyebilir.",
        "Kıdem tazminatı" to
            "Kıdem tazminatı için en az 1 yıl kıdem ve kanunda sayılan sona erme hallerinden biri gerekir: işverenin 4857 md. 25/II dışındaki nedenlerle feshi, işçinin md. 24'e göre haklı feshi, " +
            "muvazzaf askerlik, emeklilik ya da yaş dışındaki şartlarla bağlanacak aylık için ayrılma, kadın işçinin evlenmesinden itibaren 1 yıl içinde ayrılması ve ölüm (1475 md. 14). " +
            "Her tam yıl için 30 günlük giydirilmiş brüt ücret ödenir, kıdem tazminatı tavanı aşılamaz. Zamanaşımı 5 yıldır (4857 ek md. 3).",
        "İhbar tazminatı" to
            "Bildirim süreleri: işi 6 aydan az sürmüş işçi için 2 hafta, 6 ay-1,5 yıl için 4 hafta, 1,5-3 yıl için 6 hafta, 3 yıldan fazla için 8 hafta (4857 md. 17). " +
            "Bildirim süresine uymayan taraf bu süreye ait ücret tutarında ihbar tazminatı öder. Haklı nedenle derhal fesihte (4857 md. 24 ve 25) bildirim süresi gerekmez. " +
            "İstifa eden işçi ihbar tazminatı alamaz. Zamanaşımı 5 yıldır (4857 ek md. 3).",
        "İki haklı ihtar" to
            "Kiracı bir kira yılı içinde (bir yıldan uzun sözleşmelerde bir kira yılı içinde) kira bedelini ödemediği için iki haklı yazılı ihtara sebep olmuşsa kiraya veren, " +
            "bir yıl ve daha kısa süreli sözleşmelerde sürenin, daha uzun süreli sözleşmelerde ihtarların yapıldığı kira yılının bitiminden başlayarak 1 ay içinde tahliye davası açabilir (6098 sayılı TBK md. 352/2). " +
            "İhtarlar aynı kira yılı içinde, ayrı aylar kirası için yapılmalıdır; ihtardan sonra kiranın ödenmesi ihtarı haksız kılmaz. Bu hüküm konut ve çatılı işyeri kiralarında uygulanır.",
        "Kira tespiti" to
            "Taraflar anlaşamazsa hakim kira bedelini önceki kira yılının TÜFE on iki aylık ortalamasındaki değişimi geçmemek üzere kiralananın durumuna göre hakkaniyete uygun belirler (6098 sayılı TBK md. 344/2). " +
            "Beş yıldan uzun süreli veya beş yıldan sonra yenilenen sözleşmelerde hakim TÜFE değişimini, kiralananın durumunu ve emsal kira bedellerini göz önünde tutarak hakkaniyete göre (hak ve nesafet) belirler (md. 344/3); " +
            "Yargıtay uygulamasında emsallere göre bulunan bedelden kiracının uzun süre oturduğu gözetilerek hakkaniyet indirimi yapılır. " +
            "Dava her zaman açılabilir; yeni dönemin başlangıcından en az 30 gün önce açılırsa ya da bu süre içinde yazılı artış bildirimi yapılmışsa karar yeni dönemin başından itibaren geçerli olur (md. 345). " +
            "Dava açmadan önce arabulucuya başvurmak dava şartıdır (6325 sayılı Kanun md. 18/B).",
        "İhtiyaç nedeniyle tahliye" to
            "Kiraya veren, kendisi, eşi, altsoyu, üstsoyu veya bakmakla yükümlü olduğu diğer kişiler için konut ya da işyeri gereksinimi varsa belirli süreli sözleşmenin bitiminden, " +
            "belirsiz süreli sözleşmede fesih dönemine ve bildirim sürelerine göre belirlenecek tarihten başlayarak 1 ay içinde dava açabilir (6098 sayılı TBK md. 350). " +
            "İhtiyaç gerçek, samimi ve zorunlu olmalıdır. Bu nedenle tahliye ettiren, haklı sebep olmadıkça 3 yıl geçmeden kiralananı eski kiracı dışında birine kiralayamaz (TBK md. 355). " +
            "Kira uyuşmazlıklarında dava öncesi arabuluculuk dava şartıdır (6325 sayılı Kanun md. 18/B).",
        "Kira bedelinin ödenmemesi" to
            "Kiracı muaccel kira bedelini ödemezse kiraya veren yazılı olarak süre verir ve bu sürede ödenmezse sözleşmeyi feshedeceğini bildirir; konut ve çatılı işyeri kiralarında bu süre en az 30 gündür (6098 sayılı TBK md. 315). " +
            "Kiraya veren ayrıca icra dairesi yoluyla ödeme emri gönderip tahliye isteyebilir (2004 sayılı İİK md. 269). " +
            "İlamsız icra yoluyla tahliye dışındaki kira uyuşmazlıklarında dava öncesi arabuluculuk dava şartıdır (6325 sayılı Kanun md. 18/B).",
        "Ayıplı araç" to
            "Tüketici ayıplı mal için seçimlik haklarından birini kullanır: sözleşmeden dönme, ayıp oranında bedel indirimi, ücretsiz onarım veya ayıpsız misli ile değiştirme; satıcı tercih edilen talebi yerine getirmek zorundadır (6502 sayılı Kanun md. 11). " +
            "Ücretsiz onarım ve misliyle değiştirme talepleri üretici veya ithalatçıya karşı da kullanılabilir ve bunlar satıcıyla müteselsilen sorumludur. " +
            "Onarım ya da değişim talebi en geç 30 iş günü içinde yerine getirilmezse tüketici diğer seçimlik haklarını kullanabilir. Tüketici ayrıca TBK hükümlerine göre tazminat isteyebilir. " +
            "Ayıplı maldan sorumluluk için zamanaşımı teslimden itibaren 2 yıldır (6502 md. 12).",
        "Ayıplı mal" to
            "Tüketici işlemlerinde tüketici; sözleşmeden dönme, ayıp oranında bedel indirimi, ücretsiz onarım veya ayıpsız misli ile değiştirme haklarından birini seçer ve satıcı bunu yerine getirmekle yükümlüdür (6502 sayılı Kanun md. 11). " +
            "Onarım ya da değişim en geç 30 iş günü içinde yapılmalıdır. Zamanaşımı teslimden itibaren 2 yıldır (6502 md. 12). " +
            "Tüketici işlemi değilse alıcı malı gözden geçirip ayıbı uygun sürede satıcıya bildirmek zorundadır (6098 sayılı TBK md. 223).",
        "Boşanmada tazminat" to
            "Mevcut veya beklenen menfaatleri boşanma yüzünden zedelenen kusursuz veya daha az kusurlu taraf, kusurlu taraftan maddi tazminat isteyebilir (4721 sayılı TMK md. 174/1). " +
            "Boşanmaya sebep olan olaylar yüzünden kişilik hakkı saldırıya uğrayan taraf, kusurlu olan diğer taraftan manevi tazminat isteyebilir (md. 174/2). " +
            "Boşanmadan doğan dava hakları boşanma kararının kesinleşmesinden itibaren 1 yıl geçmekle zamanaşımına uğrar (TMK md. 178).",
        "Nafaka" to
            "Boşanma yüzünden yoksulluğa düşecek ve kusuru daha ağır olmayan taraf, geçimi için diğer taraftan malî gücü oranında süresiz yoksulluk nafakası isteyebilir (4721 sayılı TMK md. 175). " +
            "Tarafların malî durumları değişirse veya hakkaniyet gerektirirse nafaka artırılabilir ya da azaltılabilir (md. 176/4). Çocuk için iştirak nafakası md. 182'ye, dava süresince tedbir nafakası md. 169'a dayanır. " +
            "Boşanmadan doğan dava hakları kararın kesinleşmesinden itibaren 1 yıl içinde zamanaşımına uğrar (md. 178).",
        "Velayet" to
            "Velayet düzenlenirken esas ölçüt çocuğun üstün yararıdır (4721 sayılı TMK md. 182). Yargıtay uygulamasında idrak çağındaki çocuğun görüşü alınır, uzman (pedagog) raporu değerlendirilir " +
            "ve şartları varsa ortak velayete de karar verilebilir. Durum değişirse velayetin değiştirilmesi istenebilir (TMK md. 183).",
        "Trafik kazasında zamanaşımı" to
            "Zarar gören, dava açmadan veya tahkime başvurmadan önce sigorta kuruluşuna yazılı başvurmak zorundadır; sigorta kuruluşu 15 gün içinde yazılı cevap vermez ya da cevap talebi karşılamazsa dava açılabilir veya tahkime gidilebilir (2918 sayılı KTK md. 97). " +
            "Motorlu araç kazalarından doğan maddi tazminat talepleri, zarar görenin zararı ve sorumluyu öğrendiği tarihten başlayarak 2 yıl ve her halde kaza gününden başlayarak 10 yıl içinde zamanaşımına uğrar; " +
            "eylem cezayı gerektiriyorsa ve ceza kanunu daha uzun bir zamanaşımı öngörüyorsa o süre uygulanır (KTK md. 109).",
        "Trafik kazası değer kaybı" to
            "Aracın kaza nedeniyle uğradığı değer kaybı maddi zarardır ve işleten ile zorunlu mali sorumluluk sigortacısından istenebilir (2918 sayılı KTK md. 85, 91). " +
            "Dava veya tahkimden önce sigorta kuruluşuna yazılı başvurmak zorunludur; 15 gün içinde cevap verilmez ya da talep karşılanmazsa dava açılabilir (KTK md. 97). " +
            "Yargıtay uygulamasında değer kaybı, aracın kaza öncesi ve onarım sonrası ikinci el piyasa değerleri arasındaki fark esas alınarak bilirkişiyle belirlenir. " +
            "Zamanaşımı öğrenmeden itibaren 2 yıl, her halde kazadan itibaren 10 yıldır (KTK md. 109).",
        "İtirazın iptali" to
            "Ödeme emrine itiraz edilen alacaklı, itirazın tebliğinden itibaren 1 yıl içinde genel mahkemede itirazın iptali davası açabilir (2004 sayılı İİK md. 67). " +
            "İtiraz haksız bulunur ve alacak likit ise borçlu aleyhine alacağın yüzde yirmisinden aşağı olmamak üzere icra inkar tazminatına hükmolunur. " +
            "Ticari alacaklar ve iş uyuşmazlıkları gibi arabuluculuğun dava şartı olduğu konularda önce arabulucuya başvurulmalıdır.",
        "Menfi tespit" to
            "Borçlu, takipten önce veya takip sırasında borçlu olmadığının tespiti için menfi tespit davası açabilir (2004 sayılı İİK md. 72). " +
            "Takipten önce açılan davada alacağın yüzde on beşinden az olmamak üzere teminatla takibin durdurulmasına tedbir kararı verilebilir; takipten sonra açılan davada takip durdurulamaz, " +
            "ancak aynı teminatla icra veznesindeki paranın alacaklıya verilmemesi istenebilir. Haksız ve kötü niyetli takipte alacaklı aleyhine, dava alacaklı lehine biterse tedbir nedeniyle borçlu aleyhine " +
            "yüzde yirmiden az olmamak üzere tazminata hükmolunur. Borç ödenmişse dava istirdat davası olarak devam eder; ödemek zorunda kalan kişi ödemeden itibaren 1 yıl içinde istirdat davası açabilir.",
        "Manevi tazminat" to
            "Kişilik hakkı zedelenen kişi, uğradığı manevi zarar karşılığı olarak manevi tazminat isteyebilir (6098 sayılı TBK md. 58); bedensel zarar ve ölümde md. 56 uygulanır. " +
            "Tutar hakim tarafından olayın özellikleri, tarafların sosyal ve ekonomik durumu ve kusur gözetilerek belirlenir; zenginleşme aracı olmamalıdır. " +
            "Haksız fiilden doğan tazminat istemi, öğrenmeden itibaren 2 yıl ve her halde fiilden itibaren 10 yıl içinde zamanaşımına uğrar; ceza zamanaşımı daha uzunsa o uygulanır (TBK md. 72).",
        "Ortaklıktan çıkma" to
            "Limited şirket ortağı, esas sözleşmede öngörülmüşse çıkma hakkını kullanabilir; ayrıca her ortak haklı sebeplerin varlığında şirketten çıkmasına izin verilmesi için dava açabilir (6102 sayılı TTK md. 638). " +
            "Çıkan ortak, esas sözleşmede aksi öngörülmedikçe payının gerçek değerine uygun ayrılma akçesi alır (TTK md. 641).",
        "Ecrimisil" to
            "Ecrimisil, bir taşınmazı hak sahibinin izni olmadan kullanan kötü niyetli zilyedden istenen haksız işgal tazminatıdır (4721 sayılı TMK md. 995). " +
            "Yargıtay uygulamasında dava tarihinden geriye doğru en çok 5 yıllık ecrimisil istenebilir. Paylı mülkiyette paydaşlar arasında ecrimisil istenebilmesi için kural olarak " +
            "davalının diğer paydaşı kullanmaktan men etmiş (intifadan men) olması gerekir.",
        "Muris muvazaası" to
            "1.4.1974 tarihli ve 1/2 sayılı Yargıtay İçtihadı Birleştirme Kararına göre miras bırakan, mirasçılarını miras hakkından yoksun bırakmak amacıyla gerçekte bağışlamak istediği taşınmazını " +
            "tapuda satış gibi gösterip devretmişse, saklı paylı olsun olmasın her mirasçı muvazaa nedeniyle tapu iptali ve tescil davası açabilir; gizli bağış resmi şekilde yapılmadığından geçersizdir. " +
            "Bu dava miras bırakanın ölümünden sonra açılır ve zamanaşımı ya da hak düşürücü süreye bağlı değildir. Davacı mirasçı kendi miras payı oranında tescil ister; " +
            "terditli olarak (ikincil istem) saklı pay için tenkis istenebilir (TMK md. 560 vd.; tenkiste 1 yıl / 10 yıl hak düşürücü süre, md. 571). " +
            "Mal kaçırma kastı; satış bedeli ile gerçek değer arasındaki fark, alıcının ödeme gücü, miras bırakanın satışa ihtiyacı olup olmadığı ve aile ilişkileri gibi olgulardan anlaşılır.",
        "Kat mülkiyeti aidat" to
            "Kat malikleri, aralarında başka anlaşma yoksa kapıcı, kaloriferci, bahçıvan ve bekçi giderlerine eşit olarak, sigorta, bakım, onarım, yönetici aylığı gibi diğer giderlere arsa payı oranında katılır (634 sayılı KMK md. 20). " +
            "Ortak yerleri kullanmadığını ileri sürerek ödemeden kaçınamaz. Gider veya avans payını ödemeyen kat maliki aleyhine diğer kat malikleri ya da yönetici dava açabilir veya icra takibi yapabilir; " +
            "geciken günler için aylık yüzde beş gecikme tazminatı ödenir. Kat mülkiyeti uyuşmazlıklarında dava öncesi arabuluculuk dava şartıdır (6325 sayılı Kanun md. 18/B).",
        "Haksız fiil tazminatı" to
            "Kusurlu ve hukuka aykırı bir fiille başkasına zarar veren, bu zararı gidermekle yükümlüdür (6098 sayılı TBK md. 49). Zararı ve zarar verenin kusurunu ispat yükü zarar görendedir (md. 50). " +
            "Hakim, zarar görenin müterafik kusuru gibi hallerde tazminattan indirim yapabilir (md. 51-52). " +
            "Tazminat istemi, öğrenmeden itibaren 2 yıl ve her halde fiilden itibaren 10 yıl içinde zamanaşımına uğrar; ceza zamanaşımı daha uzunsa o uygulanır (TBK md. 72).",
        "Ortaklığın giderilmesi" to
            "Paylı veya elbirliği mülkiyetinde paydaşlardan her biri ortaklığın giderilmesini isteyebilir (4721 sayılı TMK md. 698, 642). Paydaşlar anlaşamazsa hakim malın aynen bölünmesine, " +
            "bu mümkün değilse açık artırmayla satışına karar verir (TMK md. 699). Bütün paydaşlar davada yer almalıdır. " +
            "Dava açmadan önce arabulucuya başvurmak dava şartıdır (6325 sayılı Kanun md. 18/B).",
        "Tenkis" to
            "Miras bırakan saklı paylı mirasçıların saklı paylarını zedeleyen tasarruflar yaparsa, saklı payı zedelenen mirasçı tenkis davası açabilir (4721 sayılı TMK md. 560). " +
            "Dava hakkı, saklı payın zedelendiğini öğrenmeden itibaren 1 yıl ve her halde vasiyetnamede açılma tarihinden, diğer tasarruflarda mirasın açılmasından itibaren 10 yıl geçmekle düşer; " +
            "tenkis def'i yoluyla her zaman ileri sürülebilir (TMK md. 571).",
        "Mirasın reddi" to
            "Miras 3 ay içinde reddedilebilir; süre yasal mirasçılar için miras bırakanın ölümünü öğrendikleri tarihten işlemeye başlar (4721 sayılı TMK md. 606). " +
            "Ret sulh hukuk mahkemesine sözlü veya yazılı beyanla yapılır (md. 609). Ölüm tarihinde ödemeden acizliği açıkça belli veya resmen tespit edilmiş olan miras reddedilmiş sayılır (md. 605/2).",
        "Vasiyetnamenin iptali" to
            "Vasiyetname; ehliyetsizlik, irade sakatlığı, hukuka veya ahlaka aykırılık ya da şekil eksikliği nedenleriyle iptal ettirilebilir (4721 sayılı TMK md. 557). " +
            "Dava hakkı, davacının tasarrufu, iptal sebebini ve kendisinin hak sahibi olduğunu öğrenmesinden itibaren 1 yıl ve her halde vasiyetnamenin açılmasından itibaren 10 yıl geçmekle düşer; " +
            "iyiniyetli olmayan davalılara karşı bu süre 20 yıldır (TMK md. 559).",
        "İzinsiz alt kira" to
            "Konut ve çatılı işyeri kiralarında kiracı, kiraya verenin yazılı rızası olmadıkça kiralananı başkasına kiralayamaz ve kullanım hakkını devredemez (6098 sayılı TBK md. 322/2). " +
            "İzinsiz alt kira kiracının özenle kullanma ve sözleşmeye uygun kullanma borcuna aykırılıktır: kiraya veren en az 30 gün süre vererek aykırılığın giderilmesini, aksi halde sözleşmeyi feshedeceğini yazılı olarak ihtar eder; " +
            "süre içinde giderilmezse sözleşmeyi feshedip tahliye davası açabilir (TBK md. 316). Kira uyuşmazlıklarında dava öncesi arabuluculuk dava şartıdır (6325 sayılı Kanun md. 18/B).",
        "Yıllık izin ücreti" to
            "İş sözleşmesi hangi nedenle sona ererse ersin, işçinin hak kazanıp kullanmadığı yıllık izin sürelerinin ücreti sözleşmenin sona erdiği tarihteki ücret üzerinden ödenir; " +
            "bu ücretin zamanaşımı sözleşmenin sona erdiği tarihten başlar (4857 sayılı Kanun md. 59) ve 5 yıldır (4857 ek md. 3). " +
            "Yıllık izin süreleri: hizmeti 1 yıldan 5 yıla kadar olanlara 14 gün, 5 yıldan fazla 15 yıldan az olanlara 20 gün, 15 yıl ve fazla olanlara 26 gün (4857 md. 53). " +
            "İzinlerin kullandırıldığını ispat yükü işverendedir. Dava açmadan önce arabulucuya başvurmak dava şartıdır (7036 sayılı Kanun md. 3).",
        "Tahliye taahhüdü" to
            "Kiracı kiralananı belli bir tarihte boşaltmayı yazılı olarak üstlendiği halde boşaltmazsa, kiraya veren bu tarihten başlayarak 1 ay içinde icraya başvurarak veya dava açarak tahliye isteyebilir (6098 sayılı TBK md. 352/1). " +
            "Yargıtay uygulamasında taahhüt kira sözleşmesinin kurulmasından sonra verilmiş olmalıdır; sözleşmeyle aynı anda alınan taahhüt geçersiz sayılır.",
        "Anlaşmalı boşanma" to
            "Evlilik en az 1 yıl sürmüşse eşlerin birlikte başvurması ya da bir eşin diğerinin davasını kabul etmesi halinde evlilik birliği temelinden sarsılmış sayılır (4721 sayılı TMK md. 166/3). " +
            "Hakim tarafları bizzat dinler ve iradelerinin serbestçe açıklandığına kanaat getirmelidir; boşanmanın mali sonuçları ve çocukların durumu hakkındaki protokolü uygun bulmalıdır. " +
            "Hakim protokolde gerekli gördüğü değişiklikleri yapabilir; bunlar taraflarca kabul edilirse boşanmaya karar verilir.",
        "Kanun yolu süresi" to
            "Hukuk davalarında istinaf süresi iki haftadır ve kararın usulen tebliğiyle işlemeye başlar (6100 sayılı HMK md. 345); temyiz süresi de kararın tebliğinden itibaren iki haftadır (HMK md. 361). " +
            "Ceza davalarında istinaf, hükmün gerekçesiyle birlikte tebliğinden itibaren iki hafta içinde hükmü veren mahkemeye dilekçe verilerek ya da zabıt katibine beyanla yapılır (5271 sayılı CMK md. 273). " +
            "Özel kanunlardaki farklı süreler saklıdır.",
        "Bilirkişi raporuna itiraz" to
            "Taraflar bilirkişi raporunun kendilerine tebliğinden itibaren iki hafta içinde eksik hususların tamamlattırılmasını, belirsiz hususların açıklattırılmasını ya da yeni bilirkişi atanmasını isteyebilir (6100 sayılı HMK md. 281/1). " +
            "İtirazın bu sürede hazırlanması çok zor ya da teknik bir çalışma gerektiriyorsa, aynı süre içinde başvurulursa bir defaya mahsus en çok iki haftalık ek süre verilebilir.",
        "Ödeme emrine itiraz" to
            "Genel haciz yoluyla takipte borçlu ödeme emrinin tebliğinden itibaren 7 gün içinde itirazını dilekçeyle ya da sözlü olarak icra dairesine bildirir; " +
            "senetteki imzayı reddediyorsa bunu ayrıca ve açıkça belirtmelidir (2004 sayılı İİK md. 62). " +
            "Kambiyo senetlerine dayalı takipte borca ve imzaya itiraz süresi ödeme emrinin tebliğinden itibaren 5 gündür ve itiraz icra mahkemesine yapılır (İİK md. 168, 169). " +
            "Süresinde itiraz edilmezse takip kesinleşir.",
        "HAGB" to
            "Hükmün açıklanmasının geri bırakılması için: sanığa yüklenen suçtan dolayı 2 yıl veya daha az hapis ya da adli para cezası verilmiş olmalı, sanık daha önce kasıtlı bir suçtan mahkum olmamış olmalı, " +
            "mahkeme sanığın yeniden suç işlemeyeceği kanaatine varmalı ve suçun mağdura verdiği zarar tamamen giderilmiş olmalıdır; sanık HAGB'yi kabul etmezse karar verilemez (5271 sayılı CMK md. 231). " +
            "Denetim süresi 5 yıldır; bu sürede kasıtlı suç işlenmez ve yükümlülüklere uyulursa hüküm ortadan kaldırılarak düşme kararı verilir.",
        "İdari dava süresi" to
            "İdari dava açma süresi, özel kanunlarda ayrı süre gösterilmeyen hallerde Danıştay ve idare mahkemelerinde 60 gün, vergi mahkemelerinde 30 gündür (2577 sayılı İYUK md. 7). " +
            "İlgililer dava açmadan önce, dava süresi içinde idareden işlemin kaldırılmasını, geri alınmasını veya değiştirilmesini isteyebilir; bu başvuru dava süresini durdurur (İYUK md. 11). " +
            "İdari eylemden doğan zarar için tam yargı davasından önce eylemi öğrenmeden itibaren 1 yıl ve her halde eylemden itibaren 5 yıl içinde idareye başvurmak gerekir; " +
            "istek reddedilir ya da 30 gün içinde cevap verilmezse dava süresi içinde dava açılır (İYUK md. 13).",
    )

    fun not(konuAdi: String): String? = NOTLAR[konuAdi]

    /** Test için: hangi konuların notu var. */
    internal val adlar: Set<String> get() = NOTLAR.keys
}
