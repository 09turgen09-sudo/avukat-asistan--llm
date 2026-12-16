package tr.avukatasistan.sure

import tr.avukatasistan.sure.SureHesaplayici.Birim
import tr.avukatasistan.sure.SureHesaplayici.Rejim
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SureHesaplayiciTest {
    private fun tur(id: String) = SureHesaplayici.TURLER.single { it.id == id }
    private fun d(y: Int, m: Int, g: Int) = LocalDate.of(y, m, g)

    @Test fun ikiHaftaAyniGundeBiter() {
        // HMK 92/2: başladığı güne karşılık gelen gün.
        assertEquals(d(2026, 12, 16), SureHesaplayici.hesapla(tur("hmk-istinaf"), d(2026, 12, 2)).sonGun)
    }

    @Test fun cumartesiPazartesiyeKayar() {
        assertEquals(d(2026, 12, 21), SureHesaplayici.hesapla(tur("hmk-istinaf"), d(2026, 12, 5)).sonGun)
    }

    @Test fun gunSuresiTebligGunuSayilmaz() {
        // İİK 62: 7 gün; 1 Aralık Salı tebliğ → 8 Aralık Salı.
        assertEquals(d(2026, 12, 8), SureHesaplayici.hesapla(tur("iik-itiraz"), d(2026, 12, 1)).sonGun)
    }

    @Test fun hmkAdliTatildeBirHaftaUzar() {
        val s = SureHesaplayici.hesapla(tur("hmk-istinaf"), d(2026, 7, 10))
        assertEquals(d(2026, 9, 7), s.sonGun)
        assertTrue(s.adimlar.any { it.contains("HMK m.104") })
    }

    @Test fun tatileTabiOlmayanIsteUzamaYok() {
        // HMK 103: işçinin açtığı davalar adli tatilde de görülür. 24 Temmuz 2026 Cuma.
        val s = SureHesaplayici.hesapla(tur("hmk-istinaf"), d(2026, 7, 10), adliTatileTabi = false)
        assertEquals(d(2026, 7, 24), s.sonGun)
    }

    @Test fun cmkAdliTatildeUcGunUzar() {
        assertEquals(d(2026, 9, 3), SureHesaplayici.hesapla(tur("cmk-istinaf"), d(2026, 7, 10)).sonGun)
    }

    @Test fun iyukAraVermedeYediGunUzar() {
        // 1 Haziran + 60 gün = 31 Temmuz (ara verme) → 7 Eylül.
        assertEquals(d(2026, 9, 7), SureHesaplayici.hesapla(tur("iyuk-iptal"), d(2026, 6, 1)).sonGun)
    }

    @Test fun icraSuresiAdliTatildeUzamaz() {
        val s = SureHesaplayici.hesapla(tur("iik-itiraz"), d(2026, 7, 22))
        assertEquals(d(2026, 7, 29), s.sonGun)
        assertTrue(s.uyarilar.any { it.contains("İcra dairesi") })
    }

    @Test fun bayramVeHaftaSonuAtlanir() {
        // 13 Mart 2026 + 7 gün = 20 Mart (Ramazan Bayramı 1. gün) → 21-22 bayram/hafta sonu → 23 Mart Pazartesi.
        assertEquals(d(2026, 3, 23), SureHesaplayici.hesapla(7, Birim.GUN, Rejim.HMK, d(2026, 3, 13)).sonGun)
    }

    @Test fun arifeUyarisi() {
        val s = SureHesaplayici.hesapla(tur("hmk-istinaf"), d(2026, 5, 12))
        assertEquals(d(2026, 5, 26), s.sonGun)
        assertTrue(s.uyarilar.any { it.contains("Kurban Bayramı arifesi") })
    }

    @Test fun ayinKarsiligiYoksaAyinSonGunu() {
        // 31 Ocak + 1 ay = 28 Şubat 2026 Cumartesi → 2 Mart Pazartesi.
        assertEquals(d(2026, 3, 2), SureHesaplayici.hesapla(tur("is-arabulucu"), d(2026, 1, 31)).sonGun)
    }

    @Test fun tabloDisiYilUyarir() {
        assertTrue(SureHesaplayici.hesapla(tur("hmk-istinaf"), d(2028, 1, 3)).uyarilar.any { it.contains("elle kontrol") })
    }
}
