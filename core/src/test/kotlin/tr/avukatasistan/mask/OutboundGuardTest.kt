package tr.avukatasistan.mask

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OutboundGuardTest {
    private val engine = MaskingEngine()
    private val guard = OutboundGuard(engine)

    @Test fun maskedQueryPasses() {
        val r = engine.mask("Davacı Ayşe Kaya kira alacağı için dava açtı.")
        val query = "kiracının temerrüdü nedeniyle tahliye ve kira alacağı Yargıtay kararı"
        assertEquals(query, guard.requireSafe(query, r.vault))
        assertEquals(r.maskedText, guard.requireSafe(r.maskedText, r.vault))
    }

    @Test fun blocksVaultValueEvenIfRulesMissIt() {
        val r = engine.mask("Davacı Ayşe Kaya kira alacağı için dava açtı.")
        // Küçük harfle ve ekle yazılmış isim: kurallar tek başına yakalamayabilir, kasa kontrolü yakalar.
        val ex = assertFailsWith<OutboundGuard.LeakException> { guard.requireSafe("ayşe kaya'nın kira borcu emsal karar", r.vault) }
        assertTrue(ex.leaks.isNotEmpty())
        // Hata mesajında gerçek değer görünmez.
        assertTrue(!ex.message!!.contains("Ayşe"))
    }

    @Test fun blocksRawPersonalData() {
        assertFailsWith<OutboundGuard.LeakException> { guard.requireSafe("12345678950 kimlik numaralı kişi") }
        assertFailsWith<OutboundGuard.LeakException> { guard.requireSafe("iletişim 0532 123 45 67") }
    }
}
