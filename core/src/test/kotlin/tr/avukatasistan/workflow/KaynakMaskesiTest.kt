package tr.avukatasistan.workflow

import tr.avukatasistan.mask.MaskingEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KaynakMaskesiTest {
    @Test fun kararIsimleriBelgeKasasinaGirmez() {
        val motor = MaskingEngine()
        val belge = motor.mask("Davacı Ayşe Kaya iş sözleşmesini feshetti.")
        val oturum = belge.vault
        val once = oturum.size
        val kopya = KaynakMaskesi.kopya(oturum)
        val musteriEtiketi = oturum.entries().keys.first()

        val karar = motor.mask("Davacı Serhan Bayraktar ile davalı arasında; ayrıca Ayşe Kaya tanık olarak dinlendi.", kopya)
        assertEquals(once, oturum.size, "oturum kasası büyümemeli")
        assertTrue(kopya.size > once)
        assertTrue(musteriEtiketi in karar.maskedText, "müvekkilin etiketi kopyada da aynı olmalı")

        val kararEtiketi = kopya.entries().keys.first { it !in oturum.entries().keys }
        val cevap = "$musteriEtiketi haklıdır; ${kararEtiketi} kararında ${kararEtiketi.trim('[', ']')} de geçer."
        val acik = KaynakMaskesi.kaynakEtiketleriniAc(cevap, kopya, oturum)
        assertTrue(musteriEtiketi in acik, "müvekkil etiketi maskeli kalmalı")
        assertEquals(2, Regex("Serhan Bayraktar").findAll(acik).count(), acik)
    }
}
