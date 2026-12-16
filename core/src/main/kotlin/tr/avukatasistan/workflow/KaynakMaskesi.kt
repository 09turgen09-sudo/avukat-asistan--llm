package tr.avukatasistan.workflow

import tr.avukatasistan.mask.MaskingVault

/**
 * Sohbet kaynakları (karar ve kanun metinleri) oturum kasasının bir kopyasıyla maskelenir: kararlarda geçen isimler
 * belgenin kasasına eklenmez, belgenin "kişisel veri" sayısına karışmaz. Müvekkilin etiketleri kopyada da aynıdır.
 */
object KaynakMaskesi {
    fun kopya(oturum: MaskingVault): MaskingVault = MaskingVault.deserialize(oturum.serialize())

    /**
     * Cevaptaki yalnızca karar metinlerinden gelen etiketleri (oturum kasasında olmayanları) gerçek değerle açar;
     * müvekkile ait etiketler maskeli kalır. Model köşeli parantezi düşürebiliyor ("KISI_7"); "KISI_70" ile
     * karışmasın diye rakamdan sonra sınır aranır.
     */
    fun kaynakEtiketleriniAc(cevap: String, kaynakKasasi: MaskingVault, oturum: MaskingVault): String {
        val oturumEtiketleri = oturum.entries().keys
        var metin = cevap
        kaynakKasasi.entries().filterKeys { it !in oturumEtiketleri }.forEach { (etiket, deger) ->
            val cekirdek = Regex.escape(etiket.trim('[', ']'))
            metin = Regex("\\[?$cekirdek(?!\\d)]?").replace(metin) { deger }
        }
        return metin
    }
}
