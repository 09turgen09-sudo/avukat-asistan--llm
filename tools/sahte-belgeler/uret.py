#!/usr/bin/env python3
"""
Sahte (uydurma) test belgeleri üretir. Hiçbir ad, numara ya da adres gerçek bir kişiye ait değildir;
kimlik/IBAN/vergi numaraları kontrol hanesi tutacak şekilde rastgele üretilir.

Çıktı: testdata/sahte-belgeler/
  NN-ad.txt            belgenin düz metni (çekirdek testleri)
  NN-ad.beklenen.tsv   maskelenmesi gereken değerler (TUR<TAB>değer) ve açık kalması gerekenler (KORU)
  NN-ad.pdf / .docx    aynı metnin telefonda açılacak hâli
  04-...-taranmis.pdf  metin katmanı olmayan, tarayıcıdan çıkmış gibi görüntü PDF'i (OCR testi)

Kullanım: python3 tools/sahte-belgeler/uret.py   (reportlab, python-docx, Pillow gerekir)
Aynı tohum (seed) ile her çalıştırmada aynı dosyalar üretilir.
"""
import io
import os
import random
import sys

from docx import Document
from docx.shared import Pt
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import cm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import Paragraph, SimpleDocTemplate, Spacer

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "testdata", "sahte-belgeler")
FONT = "/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf"
FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"
rnd = random.Random(20261215)


# --------------------------------------------------------------------------- numara üreticileri
def tckn():
    while True:
        d = [rnd.randint(1, 9)] + [rnd.randint(0, 9) for _ in range(8)]
        d.append(((sum(d[0:9:2]) * 7 - sum(d[1:8:2])) % 10 + 10) % 10)
        d.append(sum(d) % 10)
        return "".join(map(str, d))


def vkn():
    while True:
        d = [rnd.randint(0, 9) for _ in range(9)]
        s = 0
        for i in range(9):
            t = (d[i] + 10 - (i + 1)) % 10
            if t == 9:
                s += 9
            else:
                s += (t * pow(2, 10 - (i + 1))) % 9
        c = (10 - s % 10) % 10
        return "".join(map(str, d)) + str(c)


def iban(spaced=True):
    bank = rnd.choice(["00010", "00012", "00015", "00046", "00062", "00064", "00067", "00111"])
    acct = bank + "0" + "".join(str(rnd.randint(0, 9)) for _ in range(16))
    num = int(acct + "2927" + "00")  # T=29 R=27
    chk = 98 - num % 97
    raw = "TR%02d%s" % (chk, acct)
    return " ".join(raw[i:i + 4] for i in range(0, len(raw), 4)) if spaced else raw


def luhn_card(prefix="4543"):
    d = [int(c) for c in prefix] + [rnd.randint(0, 9) for _ in range(15 - len(prefix))]
    s = 0
    for i, x in enumerate(reversed(d)):
        if i % 2 == 0:
            x *= 2
            if x > 9:
                x -= 9
        s += x
    d.append((10 - s % 10) % 10)
    c = "".join(map(str, d))
    return " ".join(c[i:i + 4] for i in range(0, 16, 4))


def gsm():
    return "05%d%d %03d %02d %02d" % (rnd.choice([3, 4, 5]), rnd.randint(0, 9), rnd.randint(100, 999), rnd.randint(10, 99), rnd.randint(10, 99))


# --------------------------------------------------------------------------- belge kayıtları
class Doc:
    def __init__(self, ad, baslik):
        self.ad = ad
        self.baslik = baslik
        self.parts = []
        self.expect = []  # (tür, değer)

    def p(self, s=""):
        self.parts.append(s)

    def e(self, tur, *vals):
        for v in vals:
            if (tur, v) not in self.expect:
                self.expect.append((tur, v))
        return vals[0] if vals else None

    @property
    def text(self):
        return "\n".join(self.parts).strip() + "\n"


def person(doc, ad, soyad, *extra_tokens):
    """Kişi adını beklenenlere ekler; ad ve soyad ayrı ayrı da aranır."""
    doc.e("KISI", f"{ad} {soyad}")
    for t in [*ad.split(), *soyad.split(), *extra_tokens]:
        if len(t) >= 3:
            doc.e("KISI", t)
    return f"{ad} {soyad}"


def up(s):
    return s.replace("i", "İ").replace("ı", "I").upper()


# =========================================================================== 01 uzun dava dilekçesi
def doc01():
    d = Doc("01-ortakligin-giderilmesi-uzun", "Ortaklığın giderilmesi ve muris muvazaası (uzun, çok sayfa)")
    # Aynı soyadlı birden fazla kişi + sözlükte olmayan adlar.
    murisT, hatT, musT, osmT, zelT = tckn(), tckn(), tckn(), tckn(), tckn()
    for n in ["Hüseyin Yılmaz", "Hatice Yılmaz", "Mustafa Yılmaz", "Osman Yılmaz", "Zeliha Karakoç", "Serdar Ekinci",
              "Nurettin Gözübüyük", "Saniye Ocaklı", "Fikriye Yılmaz", "Ramazan Karakoç", "Selahattin Dürüst", "Yüksel Akdoğan"]:
        a, s = n.rsplit(" ", 1)
        person(d, a, s)
    d.e("TCKN", murisT, hatT, musT, osmT, zelT)
    adrH = "Esentepe Mahallesi Gülbahar Sokak No: 14 Daire: 3 Kartal/İSTANBUL"
    adrM = "Yenidoğan Mah. Fevzi Çakmak Cad. No: 211/7 Sancaktepe/İSTANBUL"
    adrO = "Kemalpaşa Mahallesi 1453. Sokak No: 8 Bornova/İZMİR"
    adrZ = "Karşıyaka Mahallesi Ilgaz Sokak Gül Apartmanı No: 5 Daire: 9 Keçiören/ANKARA"
    adrV = "Kordonboyu Mah. Ankara Cad. Ekinci Plaza No: 77 Kat: 4 Kartal/İSTANBUL"
    d.e("ADRES", "Esentepe Mahallesi Gülbahar Sokak", "Yenidoğan Mah. Fevzi Çakmak Cad.", "Kemalpaşa Mahallesi 1453. Sokak",
        "Karşıyaka Mahallesi Ilgaz Sokak", "Gül Apartmanı", "Kordonboyu Mah. Ankara Cad.", "No: 211/7", "No: 14 Daire: 3")
    telV, telH, telT1, telT2 = "0 (216) 455 12 90", gsm(), gsm(), gsm()
    d.e("TELEFON", telV, telH, telT1, telT2)
    mail = d.e("EPOSTA", "serdar.ekinci@ekinci-hukuk.com.tr")
    ibanH = d.e("IBAN", iban())
    ibanO = d.e("IBAN", iban(spaced=False))
    plaka = d.e("PLAKA", "34 FKT 862")
    baro = d.e("NUMARA", "41873")
    esas1, esas2 = d.e("DOSYA_NO", "2019/4471"), d.e("DOSYA_NO", "2021/1186")
    dogumZ = d.e("DOGUM_TARIHI", "17.09.1968")
    vknE = d.e("VKN", vkn())
    sirket = d.e("SIRKET", "Ekinci Gayrimenkul Danışmanlık Ltd. Şti.")
    sirket2 = d.e("SIRKET", "Karakoç Yapı Malzemeleri Ticaret Limited Şirketi")
    for k in ["KARTAL 3. SULH HUKUK MAHKEMESİ", "4721 sayılı Türk Medeni Kanunu", "TMK m. 698", "Kartal Tapu Müdürlüğü",
              "1.850.000,00 TL", "Yargıtay 1. Hukuk Dairesi", "Yargıtay İçtihadı Birleştirme", "01.04.1974"]:
        d.e("KORU", k)

    d.p("KARTAL 3. SULH HUKUK MAHKEMESİ SAYIN HAKİMLİĞİNE")
    d.p("")
    d.p(f"DAVACILAR      : 1- Hatice YILMAZ (T.C. Kimlik No: {hatT})")
    d.p(f"                 Adres: {adrH}")
    d.p(f"                 2- Mustafa YILMAZ (T.C. Kimlik No: {musT})")
    d.p(f"                 Adres: {adrM}")
    d.p(f"VEKİLİ         : Av. Serdar EKİNCİ, İstanbul Barosu Sicil No: {baro}")
    d.p(f"                 {adrV}")
    d.p(f"                 Tel: {telV}  E-posta: {mail}")
    d.p(f"DAVALILAR      : 1- Osman YILMAZ (T.C. Kimlik No: {osmT})")
    d.p(f"                 Adres: {adrO}")
    d.p(f"                 2- Zeliha KARAKOÇ (T.C. Kimlik No: {zelT}), Doğum Tarihi: {dogumZ}")
    d.p(f"                 Adres: {adrZ}")
    d.p(f"MURİS          : Hüseyin YILMAZ (T.C. Kimlik No: {murisT}), Baba Adı: Ramazan, Ana Adı: Fikriye")
    d.p("DAVA DEĞERİ    : 1.850.000,00 TL")
    d.p("KONU           : Muris muvazaası nedeniyle tapu iptali ve tescil, olmadığı takdirde ortaklığın satış suretiyle giderilmesi talebidir.")
    d.p("")
    d.p("AÇIKLAMALAR    :")

    parseller = [
        ("Kartal", "Esentepe", 1172, 14, "mesken", "185,40 m²"),
        ("Kartal", "Esentepe", 1172, 15, "dükkan", "96,10 m²"),
        ("Pendik", "Kurtköy", 882, 3, "tarla", "4.210,00 m²"),
        ("Sancaktepe", "Yenidoğan", 3410, 22, "arsa", "612,75 m²"),
        ("Bornova", "Kemalpaşa", 15520, 6, "mesken", "142,00 m²"),
        ("Keçiören", "Karşıyaka", 40211, 1, "bağ evi", "1.030,00 m²"),
    ]
    n = 1
    d.p(f"{n}. Müvekkillerimizin murisi Hüseyin YILMAZ, 01.04.1974 tarihinde Fikriye YILMAZ ile evlenmiş, bu evlilikten Hatice, Mustafa, Osman ve Zeliha adlı dört çocuğu olmuştur. Muris {murisT} T.C. kimlik numaralı Hüseyin YILMAZ 12.11.2022 tarihinde vefat etmiş olup geride yasal mirasçı olarak davacılar ve davalılar kalmıştır. Mirasçılık belgesi Kartal 2. Sulh Hukuk Mahkemesinin {esas1} Esas sayılı dosyasında verilmiştir.")
    n += 1
    d.p(f"{n}. Murisin adına kayıtlı taşınmazlar aşağıda gösterilmiştir. Bu taşınmazların önemli bir kısmı, murisin ölümünden kısa süre önce, gerçekte bağış olduğu halde satış gibi gösterilerek davalı oğul Osman YILMAZ'a ve davalı kız Zeliha KARAKOÇ'a devredilmiştir.")
    for (ilce, mah, ada, parsel, cins, alan) in parseller:
        n += 1
        d.p(f"{n}. {ilce} İlçesi {mah} Mahallesi {ada} ada {parsel} parsel sayılı, {alan} yüzölçümlü {cins} vasıflı taşınmaz. Taşınmazın tapu kaydında murisin tam hissedar olduğu, üzerinde herhangi bir ipotek ya da haciz şerhi bulunmadığı görülmektedir. Taşınmaz, bölgedeki emsal satışlar ve belediye rayiç değerleri dikkate alındığında dava tarihi itibarıyla yüksek bir piyasa değerine sahiptir; değer tespiti için mahallinde keşif ve bilirkişi incelemesi yapılmasını talep ediyoruz.")
    n += 1
    d.p(f"{n}. Davalı Osman YILMAZ, babası Hüseyin YILMAZ'ın 2020 yılından itibaren ağır kalp yetmezliği nedeniyle bakıma muhtaç hâle gelmesinden yararlanarak, murisi İzmir'e yanına aldırmış ve bu dönemde 1172 ada 14 ve 15 parsel sayılı taşınmazları kendi adına devralmıştır. Tapudaki satış bedeli 150.000,00 TL olarak gösterilmiş ise de bu bedelin murise ödendiğine dair hiçbir banka kaydı bulunmamaktadır. Osman'ın o tarihte düzenli bir geliri olmadığı da tanık anlatımlarıyla sabit olacaktır.")
    n += 1
    d.p(f"{n}. Davalı Zeliha KARAKOÇ ise eşi Ramazan KARAKOÇ'un ortağı olduğu {sirket2} unvanlı şirketin borçları nedeniyle zor durumda olduğunu ileri sürerek, 3410 ada 22 parsel sayılı arsanın kendisine devrini sağlamıştır. Devirden yalnızca iki ay sonra taşınmaz üzerine şirketin bankaya olan borcu için ipotek konulmuştur. Bu durum, devrin gerçek bir satış değil, murisin kızına yaptığı bir kazandırma olduğunu açıkça göstermektedir.")
    n += 1
    d.p(f"{n}. Muris, ölümünden önceki son yıllarda kira gelirlerini Hatice YILMAZ adına açılmış {ibanH} IBAN numaralı hesaba yatırmakta idi. Bu hesaba ait dökümler incelendiğinde, devir tarihlerinde murisin hesabına herhangi bir satış bedeli girişinin olmadığı görülmektedir. Buna karşılık davalı Osman'ın {ibanO} IBAN numaralı hesabından devir tarihinden sonra yüklü miktarda nakit çekildiği anlaşılmaktadır.")
    yillar = list(range(2015, 2025))
    n += 1
    satir = []
    for y in yillar:
        kira = rnd.randint(42, 98) * 1000
        satir.append(f"{y} yılı: {kira:,}".replace(",", ".") + ",00 TL")
    d.p(f"{n}. Taşınmazlardan elde edilen yıllık kira gelirleri, Kartal Tapu Müdürlüğü kayıtları ve kira sözleşmelerine göre şöyledir: " + "; ".join(satir) + ". Bu gelirlerin davalılar tarafından paylaşılmadığı, ecrimisil talebimizin ayrıca saklı olduğu bilinmelidir.")
    for y in yillar[:6]:
        n += 1
        d.p(f"{n}. {y} yılında Esentepe'deki dükkan, murisin yakın arkadaşı Selahattin DÜRÜST'e kiraya verilmiş, kira bedelleri her ay elden tahsil edilerek makbuz karşılığında murise teslim edilmiştir. Makbuzların asılları davacı Hatice YILMAZ'dadır ve duruşmada ibraz edilecektir. Kiracı DÜRÜST, kira ilişkisini ve bedellerin kime ödendiğini tanık sıfatıyla açıklayabilecektir. Bu yıla ait aidat, emlak vergisi ve sigorta giderleri de muris tarafından ödenmiştir.")
    n += 1
    d.p(f"{n}. Davalı Osman YILMAZ, murisin ölümünden sonra muris adına kayıtlı {plaka} plakalı aracı da teslim almış ve kullanmaya devam etmektedir. Aracın ruhsat sahibinin hâlâ muris olduğu, trafik sigortası ve zorunlu muayene ücretlerinin ise tereke hesabından ödendiği anlaşılmaktadır. Aracın da terekeye dahil edilerek değerinin paylaştırılması gerekmektedir.")
    n += 1
    d.p(f"{n}. Müvekkillerimiz, davalıların bu tutumu üzerine Kadıköy 14. Noterliği aracılığıyla davalılara ihtarname keşide etmiş, taşınmazların terekeye iadesini ve kira gelirlerinin paylaşılmasını talep etmişlerdir. Davalı Zeliha'nın ihtarnameyi tebliğ almadığı, Osman YILMAZ'ın ise ihtarnameye verdiği cevapta devirlerin gerçek satış olduğunu ileri sürdüğü görülmüştür. Ancak bu iddia murisin mali durumu ve banka kayıtlarıyla çelişmektedir.")
    n += 1
    d.p(f"{n}. Muris muvazaasına ilişkin Yargıtay İçtihadı Birleştirme Büyük Genel Kurulunun 01.04.1974 tarihli kararı uyarınca, mirasbırakanın mirasçılardan mal kaçırmak amacıyla tapuda satış gösterip gerçekte bağışladığı taşınmazlar yönünden açılan tapu iptali ve tescil davaları kabul edilmelidir. Yargıtay 1. Hukuk Dairesi de istikrarlı uygulamasında, murisin gerçek iradesinin araştırılmasını, satış bedelinin ödenip ödenmediğinin ve murisin taşınmazı satmakta makul bir nedeni bulunup bulunmadığının incelenmesini aramaktadır.")
    n += 1
    d.p(f"{n}. Davada dinlenmesini talep ettiğimiz tanıklar şunlardır: Nurettin GÖZÜBÜYÜK (Tel: {telT1}), murisin 30 yıllık komşusu olup murisin taşınmazları çocukları arasında eşit paylaştırmak istediğini defalarca dile getirdiğini bilmektedir. Saniye Ocaklı (Tel: {telT2}), murise 2021-2022 yıllarında bakım hizmeti veren kişi olup, murisin son dönemdeki sağlık durumunu ve davalı Osman'ın murisi tapu müdürlüğüne götürdüğü günleri bilmektedir. Yüksel Akdoğan ise taşınmazların bulunduğu bölgede emlakçılık yapmakta olup taşınmazların gerçek değerini bilmektedir.")
    n += 1
    d.p(f"{n}. Davalı Zeliha KARAKOÇ'un eşi Ramazan KARAKOÇ'un ortağı olduğu şirketin vergi kimlik numarası {vknE} olup, şirketin ticaret sicil kayıtları ve ipotek işlemleri celbedildiğinde devrin şirket borçlarını kapatmak amacıyla yapıldığı ortaya çıkacaktır. Şirketin aynı dönemde Ankara 9. İcra Dairesinin {esas2} Esas sayılı dosyasında borçlu olarak takip edildiği de bilinmektedir.")
    for i in range(4):
        n += 1
        d.p(f"{n}. Mahallinde yapılacak keşifte, {parseller[i][1]} Mahallesindeki {parseller[i][2]} ada {parseller[i][3]} parsel sayılı taşınmazın imar durumu, yola cephesi, üzerindeki yapının yaşı ve kullanım durumu ile bölgedeki emsal satışlar birlikte değerlendirilmelidir. Taşınmazın aynen taksiminin mümkün olmadığı açık olduğundan, muvazaa iddiamızın kabul edilmemesi halinde ortaklığın satış suretiyle giderilmesine karar verilmesi gerekmektedir. Satış bedelinin paydaşlar arasında tapudaki payları oranında paylaştırılmasını talep ediyoruz.")
    n += 1
    d.p(f"{n}. Davalı Osman YILMAZ'ın yaşadığı Bornova'daki taşınmaz bakımından da aynı durum söz konusudur. Muris, bu evi 1998 yılında kendi birikimiyle almış, uzun yıllar yazlık olarak kullanmıştır. Davalının taşınmazı kendi adına tescil ettirmesinin ardından evin kilidini değiştirdiği, diğer mirasçıların taşınmaza girmesine engel olduğu bilinmektedir. Davalı YILMAZ'ın bu eylemi nedeniyle müvekkillerimiz taşınmazdan yararlanamamaktadır.")
    n += 1
    d.p(f"{n}. Davacı Mustafa YILMAZ, babasının hastalığı döneminde tedavi giderlerinin bir kısmını kendisi karşılamış, hastane ve ilaç masraflarına ilişkin faturalar dava dilekçemiz ekinde sunulmuştur. Bu giderlerin de tereke borcu olarak dikkate alınması gerekmektedir. Davacı Hatice ise babasına son iki yıl boyunca bizzat bakmış, bu süre zarfında çalışma hayatına ara vermek zorunda kalmıştır.")
    d.p("")
    d.p("HUKUKİ NEDENLER : 4721 sayılı Türk Medeni Kanunu (TMK m. 698 ve devamı), Türk Borçlar Kanunu, HMK, 01.04.1974 tarihli İçtihadı Birleştirme Kararı ve ilgili mevzuat.")
    d.p("HUKUKİ DELİLLER : Tapu kayıtları ve tapu dayanak belgeleri, mirasçılık belgesi, nüfus kayıtları, banka hesap dökümleri, kira sözleşmeleri ve makbuzlar, ihtarname, tanık beyanları, keşif, bilirkişi incelemesi, yemin ve her türlü yasal delil.")
    d.p("SONUÇ VE İSTEM  : Yukarıda açıklanan nedenlerle; davamızın kabulü ile muris muvazaası nedeniyle davalılar adına yapılan tescillerin iptali ile taşınmazların mirasçılar adına miras payları oranında tesciline, bu talebimizin kabul edilmemesi halinde ortaklığın satış suretiyle giderilmesine, yargılama giderleri ve vekalet ücretinin davalılara yükletilmesine karar verilmesini vekaleten saygıyla arz ve talep ederiz.")
    d.p("")
    d.p("                                                        Davacılar Vekili")
    d.p("                                                        Av. Serdar EKİNCİ")
    d.p(f"EKLER: 1- Vekaletname 2- Mirasçılık belgesi 3- Tapu kayıtları 4- {sirket} ile yapılan danışmanlık sözleşmesi 5- Banka dökümleri")
    return d


# =========================================================================== 02 iş davası (DOCX, tablo)
def doc02():
    d = Doc("02-is-davasi-kidem-ihbar", "İşçilik alacakları dava dilekçesi (DOCX, tablo içerir)")
    for n in ["Kadir Bozdoğan", "Selin Aksungur", "Emre Taşkıran", "Gökhan Kuytu", "Dilara Benlioğlu", "Cengiz Bozdoğan"]:
        a, s = n.rsplit(" ", 1)
        person(d, a, s)
    kT = d.e("TCKN", tckn())
    sgk = d.e("NUMARA", "34201188877451")
    ib = d.e("IBAN", iban())
    tel = d.e("TELEFON", gsm())
    tel2 = d.e("TELEFON", "+90 212 344 50 60")
    mail = d.e("EPOSTA", "kadir.bozdogan1984@gmail.com")
    mersis = d.e("NUMARA", "0612004587300015")
    sirket = d.e("SIRKET", "Marmara Lojistik ve Depolama Anonim Şirketi")
    d.e("ADRES", "Atatürk Mahallesi Menekşe Sokak", "Orhangazi Mah. Tuzla Cad.", "Aydınlı Mahallesi Organize Sanayi Bölgesi 3. Cadde")
    dog = d.e("DOGUM_TARIHI", "1984")
    for k in ["İSTANBUL ANADOLU 21. İŞ MAHKEMESİ", "4857 sayılı İş Kanunu", "7036 sayılı İş Mahkemeleri Kanunu", "38.420,00 TL"]:
        d.e("KORU", k)
    d.p("İSTANBUL ANADOLU 21. İŞ MAHKEMESİ SAYIN HAKİMLİĞİNE")
    d.p("")
    d.p(f"DAVACI       : Kadir BOZDOĞAN (TCKN: {kT}), {dog} doğumlu")
    d.p("Adres: Atatürk Mahallesi Menekşe Sokak No: 23/4 Ataşehir/İSTANBUL")
    d.p(f"SGK Sicil No: {sgk}")
    d.p("VEKİLİ       : Av. Dilara BENLİOĞLU")
    d.p("Adres: Orhangazi Mah. Tuzla Cad. No: 41 Kat: 2 Pendik/İSTANBUL")
    d.p(f"DAVALI       : {sirket}")
    d.p(f"MERSİS No: {mersis}")
    d.p("Adres: Aydınlı Mahallesi Organize Sanayi Bölgesi 3. Cadde No: 12 Tuzla/İSTANBUL")
    d.p("KONU         : Kıdem tazminatı, ihbar tazminatı, fazla mesai ve yıllık izin ücreti alacaklarının tahsili (şimdilik 38.420,00 TL).")
    d.p("")
    d.p("AÇIKLAMALAR  :")
    d.p(f"1. Müvekkil Kadir BOZDOĞAN, davalı şirkette 03.02.2016 tarihinden 28.06.2024 tarihine kadar forklift operatörü olarak kesintisiz çalışmıştır. Müvekkilin son brüt ücreti 41.250,00 TL olup ücret her ay {ib} IBAN numaralı hesabına yatırılmıştır.")
    d.p("2. Müvekkilin iş sözleşmesi, depo müdürü Selin AKSUNGUR tarafından sözlü olarak ve hiçbir gerekçe gösterilmeden feshedilmiştir. Fesih bildirimi yazılı yapılmamış, müvekkile ihbar süresi tanınmamış ve kıdem tazminatı ödenmemiştir.")
    d.p("3. Müvekkil haftada altı gün, sabah 07:30 ile akşam 20:00 saatleri arasında çalışmış; ayda en az iki pazar günü de depo sayımı için işe çağrılmıştır. Fazla mesai ücretleri bordrolara yansıtılmamıştır. Aynı vardiyada çalışan Emre TAŞKIRAN ve Gökhan KUYTU bu durumu bilmektedir.")
    d.p(f"4. Müvekkilin kardeşi Cengiz Bozdoğan da aynı işyerinde 2019 yılına kadar çalışmış ve benzer uygulamalara maruz kalmıştır. Müvekkile {tel} numaralı telefondan ulaşılabilir; davalı şirketin santral numarası {tel2}'dir. Müvekkilin e-posta adresi {mail} olup fesih günü yapılan yazışmalar bu adrestedir.")
    d.p("5. Arabuluculuk görüşmesi 15.08.2024 tarihinde anlaşmama ile sonuçlanmış, son tutanak dilekçemiz ekinde sunulmuştur. 7036 sayılı İş Mahkemeleri Kanunu uyarınca dava şartı yerine getirilmiştir.")
    d.p("ALACAK KALEMLERİ TABLOSU")
    d.tablo = [("Alacak kalemi", "Dönem", "Tutar (şimdilik)"),
               ("Kıdem tazminatı", "2016-2024", "20.000,00 TL"),
               ("İhbar tazminatı", "8 hafta", "8.000,00 TL"),
               ("Fazla mesai", "2022-2024", "7.420,00 TL"),
               ("Yıllık izin", "2023-2024", "3.000,00 TL")]
    for r in d.tablo:
        d.p("\t".join(r))
    d.p("HUKUKİ NEDENLER : 4857 sayılı İş Kanunu, 1475 sayılı Kanunun 14. maddesi, 7036 sayılı İş Mahkemeleri Kanunu.")
    d.p("DELİLLER     : SGK hizmet dökümü, bordrolar, banka kayıtları, işyeri giriş-çıkış kayıtları, tanık Emre TAŞKIRAN ve Gökhan KUYTU, bilirkişi incelemesi.")
    d.p("SONUÇ VE İSTEM : Fazlaya ilişkin haklarımız saklı kalmak kaydıyla şimdilik 38.420,00 TL'nin en yüksek mevduat faiziyle davalıdan tahsiline karar verilmesini saygıyla arz ve talep ederiz.")
    d.p("Davacı Vekili Av. Dilara BENLİOĞLU")
    return d


# =========================================================================== 03 şikâyet (ceza), aynı soyadlı eşler
def doc03():
    d = Doc("03-sikayet-dilekcesi-ceza", "Şikâyet dilekçesi (aynı soyadlı eşler, plaka, sosyal medya)")
    for n in ["Elif Nur Çakıroğlu", "Burak Çakıroğlu", "Tuğba Erdinç", "Halil İbrahim Sezgin", "Necmiye Çakıroğlu"]:
        a, s = n.rsplit(" ", 1)
        person(d, a, s)
    eT, bT = d.e("TCKN", tckn()), d.e("TCKN", tckn())
    tel = d.e("TELEFON", "5427718830")
    plaka = d.e("PLAKA", "06 BK 4417")
    kart = d.e("KART", luhn_card())
    sor = d.e("DOSYA_NO", "2025/18342")
    hesap = d.e("DIGER", "@burak.cakir_06")
    d.e("ADRES", "Bahçelievler Mahallesi 7. Cadde", "Ayrancı Mahallesi Hoşdere Caddesi", "No: 38/11")
    d.e("DOGUM_TARIHI", "22.01.1991")
    for k in ["ANKARA CUMHURİYET BAŞSAVCILIĞINA", "5237 sayılı Türk Ceza Kanunu", "TCK m. 86", "TCK m. 106", "6284 sayılı Kanun", "Ankara Şehir Hastanesi"]:
        d.e("KORU", k)
    d.p("ANKARA CUMHURİYET BAŞSAVCILIĞINA")
    d.p("")
    d.p(f"MÜŞTEKİ      : Elif Nur ÇAKIROĞLU (T.C. No: {eT}), D.T.: 22.01.1991")
    d.p("               Bahçelievler Mahallesi 7. Cadde No: 38/11 Çankaya/ANKARA")
    d.p("VEKİLİ       : Av. Tuğba ERDİNÇ")
    d.p(f"ŞÜPHELİ      : Burak ÇAKIROĞLU (T.C. No: {bT})")
    d.p("               Ayrancı Mahallesi Hoşdere Caddesi No: 102 Çankaya/ANKARA")
    d.p("SUÇ          : 5237 sayılı Türk Ceza Kanunu kapsamında kasten yaralama (TCK m. 86), tehdit (TCK m. 106), kişisel verilerin hukuka aykırı olarak ele geçirilmesi")
    d.p(f"SUÇ TARİHİ   : 04.03.2025 ve devamı · İlgili soruşturma: {sor} Soruşturma No")
    d.p("")
    d.p("AÇIKLAMALAR  :")
    d.p("1. Müvekkil ile şüpheli 2016 yılında evlenmiş olup aralarında görülmekte olan boşanma davası devam etmektedir. Şüpheli, müvekkilin evden ayrılmasından sonra müvekkili sürekli takip etmeye başlamıştır.")
    d.p(f"2. 04.03.2025 günü saat 19:40 sularında şüpheli, {plaka} plakalı aracıyla müvekkilin iş çıkışında önünü kesmiş, müvekkili kolundan tutarak araca bindirmeye çalışmış ve yüzüne tokat atmıştır. Müvekkilin yaralandığına dair Ankara Şehir Hastanesi tarafından düzenlenen adli rapor ektedir.")
    d.p(f"3. Şüpheli olaydan sonra müvekkile {tel} numaralı hattından çok sayıda mesaj göndermiş, \"seni yaşatmam\" şeklinde tehditlerde bulunmuştur. Ayrıca {hesap} kullanıcı adlı sosyal medya hesabından müvekkilin fotoğraflarını izinsiz paylaşmıştır.")
    d.p(f"4. Şüpheli, müvekkilin {kart} numaralı kredi kartını da müvekkilin rızası dışında kullanarak alışveriş yapmıştır. Kart ekstresi ektedir.")
    d.p("5. Olayı, müvekkilin iş arkadaşı Halil İbrahim SEZGİN görmüş olup tanık olarak dinlenmesini talep ediyoruz. Şüphelinin annesi Necmiye ÇAKIROĞLU'nun da olaylardan haberdar olduğu bilinmektedir. Çakıroğlu ailesinin müvekkil üzerinde baskı kurduğu da dikkate alınmalıdır.")
    d.p("6. Müvekkil hakkında 6284 sayılı Kanun kapsamında koruma tedbiri kararı verilmiş olmasına rağmen şüpheli tedbire aykırı davranmaya devam etmektedir.")
    d.p("SONUÇ VE İSTEM : Şüpheli Burak ÇAKIROĞLU hakkında gerekli soruşturmanın yapılarak kamu davası açılmasını, müvekkilin korunmasını vekaleten talep ederiz.")
    d.p("Müşteki Vekili Av. Tuğba ERDİNÇ")
    return d


# =========================================================================== 04 ihtarname (taranmış PDF)
def doc04():
    d = Doc("04-ihtarname-taranmis", "Noter ihtarnamesi (taranmış görüntü PDF, OCR testi)")
    for n in ["Recep Altınbaş", "Gönül Altınbaş", "Orhan Tezcan"]:
        a, s = n.rsplit(" ", 1)
        person(d, a, s)
    sirket = d.e("SIRKET", "Doğuş Tekstil Sanayi ve Ticaret A.Ş.")
    v = d.e("VKN", vkn())
    rT = d.e("TCKN", tckn())
    ib = d.e("IBAN", iban())
    tel = d.e("TELEFON", "0 (224) 443 18 27")
    d.e("ADRES", "Nilüfer Organize Sanayi Bölgesi Kahverengi Cadde", "Konak Mahallesi Kırlangıç Sokak", "No: 6/2")
    icra = d.e("DOSYA_NO", "2025/4411")
    for k in ["BURSA 7. NOTERLİĞİ", "245.600,00 TL", "TBK m. 117", "7 (yedi) gün"]:
        d.e("KORU", k)
    d.p("BURSA 7. NOTERLİĞİ ARACILIĞIYLA")
    d.p("İHTARNAME")
    d.p("")
    d.p(f"İHTAR EDEN   : {sirket}")
    d.p(f"               Vergi No: {v}")
    d.p("               Nilüfer Organize Sanayi Bölgesi Kahverengi Cadde No: 14 Nilüfer/BURSA")
    d.p("VEKİLİ       : Av. Orhan TEZCAN")
    d.p(f"MUHATAP      : Recep ALTINBAŞ (TCKN: {rT})")
    d.p("               Konak Mahallesi Kırlangıç Sokak No: 6/2 Osmangazi/BURSA")
    d.p("KONU         : Cari hesap borcunun ödenmesi ihtarıdır.")
    d.p("")
    d.p("1. Müvekkil şirket ile muhatap arasında 2023 yılından bu yana süregelen ticari ilişki kapsamında muhataba kumaş satışı yapılmış, faturalar muhataba tebliğ edilmiş ve itiraz edilmemiştir.")
    d.p("2. Cari hesap kayıtlarına göre muhatabın müvekkile 245.600,00 TL borcu bulunmaktadır. Muhatabın eşi Gönül ALTINBAŞ adına düzenlenen teminat senedi de vadesinde ödenmemiştir.")
    d.p(f"3. İşbu ihtarnamenin tebliğinden itibaren 7 (yedi) gün içinde borcun {ib} IBAN numaralı müvekkil hesabına ödenmesini, aksi halde TBK m. 117 uyarınca temerrüde düşeceğinizi ve aleyhinize icra takibi başlatılacağını ihtar ederiz. Bursa 3. İcra Dairesinin {icra} E. sayılı dosyası saklıdır.")
    d.p(f"Bilgi için: {tel}")
    d.p("İhtar Eden Vekili Av. Orhan TEZCAN")
    return d


# =========================================================================== 05 kira tahliye (DOCX), aynı soyadlı kardeşler
def doc05():
    d = Doc("05-kira-tahliye-ayni-soyad", "Kira tahliye (aynı soyadlı iki taraf, hitap kalıpları)")
    for n in ["Meltem Sarıgül", "Tolga Sarıgül", "Pınar Erkılıç", "Zübeyde Kantarcı"]:
        a, s = n.rsplit(" ", 1)
        person(d, a, s)
    mT, tT = d.e("TCKN", tckn()), d.e("TCKN", tckn())
    tel = d.e("TELEFON", "+90 533 612 40 18")
    abone = d.e("NUMARA", "Abone No: 4100288371")
    d.e("ADRES", "Fenerbahçe Mahallesi Fener Kalamış Caddesi", "Koşuyolu Mah. Mahmut Yesari Sok.", "Daire: 12")
    for k in ["İSTANBUL ANADOLU 9. SULH HUKUK MAHKEMESİ", "TBK m. 315", "18.000,00 TL"]:
        d.e("KORU", k)
    d.p("İSTANBUL ANADOLU 9. SULH HUKUK MAHKEMESİ SAYIN HAKİMLİĞİNE")
    d.p("")
    d.p(f"DAVACI       : Meltem SARIGÜL (TCKN {mT[:3]} {mT[3:6]} {mT[6:9]} {mT[9:]})")
    d.e("TCKN", f"{mT[:3]} {mT[3:6]} {mT[6:9]} {mT[9:]}")
    d.p("İkametgah: Koşuyolu Mah. Mahmut Yesari Sok. No: 9 Kadıköy/İSTANBUL")
    d.p("VEKİLİ       : Av. Pınar ERKILIÇ")
    d.p(f"DAVALI       : Tolga SARIGÜL (TCKN: {tT})")
    d.p("Kiralanan: Fenerbahçe Mahallesi Fener Kalamış Caddesi No: 58 Daire: 12 Kadıköy/İSTANBUL")
    d.p("KONU         : Kira bedelinin ödenmemesi nedeniyle tahliye ve 18.000,00 TL kira alacağı.")
    d.p("")
    d.p("AÇIKLAMALAR  :")
    d.p("1. Müvekkil Meltem Hanım, maliki olduğu daireyi 01.09.2022 tarihli sözleşme ile kardeşi Tolga Bey'e aylık 6.000,00 TL bedelle kiraya vermiştir.")
    d.p("2. Davalı Sarıgül, 2025 yılı Mart, Nisan ve Mayıs aylarına ait kira bedellerini ödememiş; TBK m. 315 uyarınca gönderilen ihtara rağmen süresi içinde ödeme yapmamıştır.")
    d.p(f"3. Kiralananın elektrik aboneliği hâlâ müvekkil adına olup ({abone}) birikmiş borçlar müvekkilden istenmektedir. Davalıya {tel} numaralı telefondan defalarca ulaşılmaya çalışılmıştır.")
    d.p("4. Bina yöneticisi Zübeyde KANTARCI, davalının kiralananı başka birine kullandırdığını ve aidatları da ödemediğini bildirmiştir.")
    d.p("SONUÇ VE İSTEM : Davalının kiralanandan tahliyesine ve 18.000,00 TL kira alacağının davalıdan tahsiline karar verilmesini talep ederiz.")
    d.p("Davacı Vekili Av. Pınar ERKILIÇ")
    return d


# =========================================================================== 06 trafik kazası bilirkişi raporu
def doc06():
    """Kurallar düzeltildikten SONRA yazıldı; ayar yapılmadan ölçülür (kuralların ezberlenmediğini görmek için)."""
    d = Doc("06-trafik-kazasi-bilirkisi", "Trafik kazası bilirkişi raporu (kurallar düzeltildikten sonra eklendi)")
    for n in ["Şerafettin Kocagöz", "Gülnihal Kocagöz", "Taner Yazıcıoğlu", "Mükerrem Ilıcak", "Berkant Sofuoğlu", "Hayrünnisa Dalgıç"]:
        a, s_ = n.rsplit(" ", 1)
        person(d, a, s_)
    p1, p2 = d.e("PLAKA", "16 AHT 207"), d.e("PLAKA", "35 KR 6104")
    t1, t2 = d.e("TCKN", tckn()), d.e("TCKN", tckn())
    pol = d.e("NUMARA", "Poliçe No: 92013388")
    sasi = d.e("NUMARA", "NM0KXXTTGKMB42719")
    tel = d.e("TELEFON", "0 532 718 44 09")
    dosya = d.e("DOSYA_NO", "2024/8823")
    d.e("ADRES", "Hürriyet Mahallesi Şehit Er Ali Sokak", "No: 17/5")
    d.e("DOGUM_TARIHI", "03.11.1959")
    sig = d.e("SIRKET", "Anadolu Kalkan Sigorta A.Ş.")
    for k in ["BURSA 4. ASLİYE TİCARET MAHKEMESİ", "2918 sayılı Karayolları Trafik Kanunu", "KTK m. 84", "%75", "312.400,00 TL", "Mudanya Yolu"]:
        d.e("KORU", k)
    d.p("BURSA 4. ASLİYE TİCARET MAHKEMESİ SAYIN HAKİMLİĞİNE")
    d.p(f"DOSYA NO     : {dosya} Esas")
    d.p("BİLİRKİŞİ RAPORU")
    d.p("")
    d.p(f"1. Kaza 14.06.2024 günü saat 22:15 sularında Mudanya Yolu üzerinde meydana gelmiştir. Sürücü Taner Yazıcıoğlu yönetimindeki {p1} plakalı otomobil ile sürücü Berkant Sofuoğlu yönetimindeki {p2} plakalı kamyonet çarpışmıştır.")
    d.p(f"2. Kazada otomobilde yolcu olarak bulunan Gülnihal KOCAGÖZ (TCKN {t1}) yaralanmış, eşi Şerafettin KOCAGÖZ (TCKN {t2}, D.T. 03.11.1959) ise hastanede vefat etmiştir. Müteveffanın ikametgahı Hürriyet Mahallesi Şehit Er Ali Sokak No: 17/5 Nilüfer/BURSA adresidir.")
    d.p(f"3. Kamyonetin zorunlu mali sorumluluk sigortası {sig} tarafından {pol} ile yapılmıştır. Aracın şasi numarası {sasi} olarak tespit edilmiştir.")
    d.p("4. Kaza tespit tutanağı, olay yeri krokisi ve tanık Mükerrem Ilıcak'ın beyanı birlikte değerlendirildiğinde, 2918 sayılı Karayolları Trafik Kanunu kapsamında kamyonet sürücüsü Sofuoğlu'nun şerit ihlali yaptığı ve %75 oranında kusurlu olduğu kanaatine varılmıştır.")
    d.p(f"5. Destekten yoksun kalma tazminatı aktüerya hesabına göre 312.400,00 TL'dir. Davacı vekili Av. Hayrünnisa Dalgıç ile {tel} numaralı telefondan görüşülerek eksik belgeler tamamlanmıştır. Sigorta şirketinin sorumluluğu KTK m. 84 kapsamındadır.")
    d.p("Bilirkişi")
    return d


# =========================================================================== 07 boşanma (kör ölçüm)
def doc07():
    """Tüm kural düzeltmelerinden SONRA yazıldı ve hiç ayar yapılmadan ölçüldü (kör ölçüm)."""
    d = Doc("07-bosanma-velayet-kor", "Anlaşmalı olmayan boşanma ve velayet (kör ölçüm belgesi)")
    for n in ["Ayşe Gül Tamerkan", "Volkan Tamerkan", "Defne Tamerkan", "Ekin Tamerkan", "Nesibe Oflaz", "Cüneyt Harmancı", "Rıdvan Gülmez"]:
        a, s_ = n.rsplit(" ", 1)
        person(d, a, s_)
    t1, t2 = d.e("TCKN", tckn()), d.e("TCKN", tckn())
    de_iban = d.e("IBAN", "DE89 3704 0044 0532 0130 00")
    tel = d.e("TELEFON", "0543 902 11 76")
    mail = d.e("EPOSTA", "volkan.tamerkan@outlook.com")
    d.e("ADRES", "Barbaros Mahallesi Ihlamur Bulvarı", "Lale Sitesi B Blok", "Mimar Sinan Mah. Gazi Cad.")
    d.e("DOGUM_TARIHI", "2014", "09.05.2017")
    for k in ["İZMİR 3. AİLE MAHKEMESİ", "TMK m. 166", "TMK m. 182", "aylık 15.000,00 TL", "Almanya"]:
        d.e("KORU", k)
    d.p("İZMİR 3. AİLE MAHKEMESİ SAYIN HAKİMLİĞİNE")
    d.p("")
    d.p(f"DAVACI       : Ayşe Gül TAMERKAN - T.C. {t1}")
    d.p("               Barbaros Mahallesi Ihlamur Bulvarı Lale Sitesi B Blok D: 14 Bayraklı / İzmir")
    d.p("VEKİLİ       : Av. Cüneyt HARMANCI")
    d.p(f"DAVALI       : Volkan TAMERKAN - T.C. {t2}")
    d.p("               Mimar Sinan Mah. Gazi Cad. No: 3 Konak / İzmir")
    d.p("KONU         : Evlilik birliğinin temelinden sarsılması nedeniyle boşanma, velayet ve nafaka talebidir.")
    d.p("")
    d.p("AÇIKLAMALAR  :")
    d.p("1. Taraflar 2012 yılında evlenmiş olup bu evlilikten 2014 doğumlu Defne ile 09.05.2017 doğumlu Ekin adında iki müşterek çocukları vardır.")
    d.p("2. Davalı Volkan, 2022 yılında iş için Almanya'ya gitmiş, bu tarihten sonra müvekkil ve çocuklarla ilgilenmemiştir. Davalının maaşını yatırdığı hesap DE89 3704 0044 0532 0130 00 IBAN numaralıdır.")
    d.p(f"3. Müvekkilin annesi Nesibe OFLAZ, davalının telefonla ({tel}) müvekkile hakaret ettiğine bizzat tanık olmuştur. Davalının {mail} adresinden gönderdiği e-postalar ektedir.")
    d.p("4. Çocukların okul rehber öğretmeni Rıdvan Gülmez'in raporuna göre çocuklar annelerinin yanında güvende ve mutludur. Velayetin anneye verilmesi çocukların üstün yararına uygundur.")
    d.p("5. Davalının gelir durumu dikkate alınarak çocuklar için ayrı ayrı aylık 15.000,00 TL iştirak nafakası takdiri gerekmektedir. Tamerkan ailesinin diğer üyeleri de davalının tutumunu bilmektedir.")
    d.p("HUKUKİ NEDENLER : TMK m. 166, TMK m. 182 ve ilgili mevzuat.")
    d.p("SONUÇ VE İSTEM : Tarafların boşanmalarına, müşterek çocukların velayetinin anneye verilmesine, nafakaya hükmedilmesine karar verilmesini talep ederiz.")
    d.p("Davacı Vekili Av. Cüneyt HARMANCI")
    return d


# --------------------------------------------------------------------------- çıktı biçimleri
def write_txt_tsv(d):
    with open(os.path.join(OUT, d.ad + ".txt"), "w", encoding="utf-8") as f:
        f.write(d.text)
    with open(os.path.join(OUT, d.ad + ".beklenen.tsv"), "w", encoding="utf-8") as f:
        f.write(f"# {d.baslik}\n# UYDURMA VERİ. TUR<TAB>değer. KORU: maskelenMEMESİ gereken (anlam için açık kalmalı).\n")
        for t, v in d.expect:
            f.write(f"{t}\t{v}\n")


def write_pdf(d, name):
    pdfmetrics.registerFont(TTFont("DejaVuSerif", FONT))
    st = ParagraphStyle("n", fontName="DejaVuSerif", fontSize=10.5, leading=14.5, spaceAfter=4)
    doc = SimpleDocTemplate(os.path.join(OUT, name), pagesize=A4, leftMargin=2.5 * cm, rightMargin=2 * cm,
                            topMargin=2 * cm, bottomMargin=2 * cm, title="", author="", creator="", producer="")
    story = []
    for line in d.parts:
        if not line.strip():
            story.append(Spacer(1, 6))
            continue
        safe = line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        lead = len(line) - len(line.lstrip(" "))
        story.append(Paragraph(("&nbsp;" * lead) + safe.lstrip(" "), st))
    doc.build(story)


def write_docx(d, name):
    doc = Document()
    doc.core_properties.author = ""
    doc.core_properties.last_modified_by = ""
    doc.core_properties.comments = ""
    style = doc.styles["Normal"]
    style.font.name = "Times New Roman"
    style.font.size = Pt(12)
    tablo = getattr(d, "tablo", None)
    rows_as_text = {"\t".join(r) for r in tablo} if tablo else set()
    table_done = False
    for line in d.parts:
        if line in rows_as_text:
            if not table_done:
                t = doc.add_table(rows=len(tablo), cols=len(tablo[0]))
                t.style = "Table Grid"
                for i, r in enumerate(tablo):
                    for j, c in enumerate(r):
                        t.cell(i, j).text = c
                table_done = True
            continue
        doc.add_paragraph(line.strip())
    doc.save(os.path.join(OUT, name))


def write_scanned_pdf(d, name):
    """Metni A4 sayfa görüntüsüne çizer, hafif eğiklik/gürültü ekler; metin katmanı yoktur."""
    W, H = 1654, 2339  # A4 @ 200 dpi
    font = ImageFont.truetype(FONT, 30)
    bold = ImageFont.truetype(FONT_BOLD, 32)
    margin, lh, maxw = 170, 46, W - 2 * 170
    lines = []
    tmp = ImageDraw.Draw(Image.new("L", (10, 10)))
    for para in d.parts:
        if not para.strip():
            lines.append(("", font))
            continue
        f = bold if para.isupper() and len(para) < 60 else font
        indent = para[: len(para) - len(para.lstrip(" "))]
        words, cur = para.strip().split(" "), indent
        for w in words:
            trial = (cur + " " + w) if cur.strip() else (cur + w)
            if tmp.textlength(trial, font=f) > maxw:
                lines.append((cur, f))
                cur = indent + w
            else:
                cur = trial
        lines.append((cur, f))
    per_page = (H - 2 * margin) // lh
    pages = []
    for p in range(0, len(lines), per_page):
        img = Image.new("L", (W, H), 247)
        dr = ImageDraw.Draw(img)
        y = margin
        for text, f in lines[p:p + per_page]:
            dr.text((margin + rnd.randint(-2, 2), y), text, fill=rnd.randint(20, 45), font=f)
            y += lh
        # Tarayıcı etkisi: hafif eğiklik, bulanıklık, gürültü, JPEG kaybı.
        img = img.rotate(rnd.uniform(-0.8, 0.8), resample=Image.BICUBIC, fillcolor=240)
        img = img.filter(ImageFilter.GaussianBlur(0.7))
        noise = Image.effect_noise((W, H), 18)
        img = Image.blend(img, noise, 0.06)
        buf = io.BytesIO()
        img.save(buf, "JPEG", quality=70)
        pages.append(Image.open(io.BytesIO(buf.getvalue())).convert("RGB"))
    pages[0].save(os.path.join(OUT, name), "PDF", resolution=200.0, save_all=True, append_images=pages[1:])


def main():
    os.makedirs(OUT, exist_ok=True)
    docs = [doc01(), doc02(), doc03(), doc04(), doc05(), doc06(), doc07()]
    for d in docs:
        write_txt_tsv(d)
    write_pdf(docs[0], docs[0].ad + ".pdf")
    write_docx(docs[1], docs[1].ad + ".docx")
    write_pdf(docs[2], docs[2].ad + ".pdf")
    write_scanned_pdf(docs[3], docs[3].ad + ".pdf")
    write_docx(docs[4], docs[4].ad + ".docx")
    write_pdf(docs[5], docs[5].ad + ".pdf")
    write_docx(docs[6], docs[6].ad + ".docx")
    for d in docs:
        print(f"{d.ad}: {len(d.text)} karakter, {sum(1 for t, _ in d.expect if t != 'KORU')} hassas değer", file=sys.stderr)


if __name__ == "__main__":
    main()
