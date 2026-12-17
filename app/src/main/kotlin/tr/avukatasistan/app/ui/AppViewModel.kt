package tr.avukatasistan.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tr.avukatasistan.app.docs.DocumentLoader
import tr.avukatasistan.app.llm.LiteRtLlm
import tr.avukatasistan.app.llm.ModelManager
import tr.avukatasistan.app.security.SecureStore
import tr.avukatasistan.draft.PetitionDraft
import tr.avukatasistan.draft.PetitionDrafter
import tr.avukatasistan.draft.PetitionInput
import tr.avukatasistan.handoff.DevirGirdisi
import tr.avukatasistan.handoff.DevirNotu
import tr.avukatasistan.handoff.DevirNotuYazici
import tr.avukatasistan.handoff.HukukiUrun
import tr.avukatasistan.handoff.OnTarama
import tr.avukatasistan.handoff.Sifat
import tr.avukatasistan.llm.SecondaryCheck
import tr.avukatasistan.mask.EntityType
import tr.avukatasistan.mask.MaskResult
import tr.avukatasistan.mask.MaskingConfig
import tr.avukatasistan.mask.MaskingEngine
import tr.avukatasistan.mask.MaskingVault
import tr.avukatasistan.mask.OutboundGuard
import tr.avukatasistan.net.AramaSonucu
import tr.avukatasistan.net.BlockedQueryException
import tr.avukatasistan.net.BaglantiTesti
import tr.avukatasistan.net.IctihatKaynagi
import tr.avukatasistan.net.KaynakMetni
import tr.avukatasistan.net.KararOzet
import tr.avukatasistan.net.KendiYargiClient
import tr.avukatasistan.net.SemantikSorgu
import tr.avukatasistan.net.SorguIyilestirici
import tr.avukatasistan.net.SunucuAdresi
import tr.avukatasistan.net.ServerConfig
import tr.avukatasistan.workflow.CevapDenetimi
import tr.avukatasistan.workflow.ChatPrompt
import tr.avukatasistan.workflow.KaynakMaskesi
import tr.avukatasistan.workflow.SoruBolucu
import tr.avukatasistan.workflow.PlaceholderCheck
import tr.avukatasistan.workflow.Summarizer
import tr.avukatasistan.workflow.SummaryStyle
import java.util.concurrent.CancellationException

enum class Screen { HOME, DOCUMENT, SUMMARY, CHAT, DRAFT, CASELAW, SETTINGS, SURE, SERI, KLASOR, YAZIM }

/** Sohbet mesajı. Metin MASKELİ saklanır; ekranda kasa ile açılır. */
data class ChatMsg(
    val fromUser: Boolean,
    val masked: String,
    /** Cevap denetiminin uyarıları (kaynakta olmayan numara, atlanan soru…). */
    val uyarilar: List<String> = emptyList(),
    /** Cevap verilirken kullanılan kaynak sayısı (0 = kaynaksız). */
    val kaynakSayisi: Int = 0,
    /** Claude'dan yapıştırılan cevap (Gemma yazmadı). */
    val claudeCevabi: Boolean = false,
    /** Soru Claude'a gönderildi bilgisi (cevap değil). */
    val claudeyaGitti: Boolean = false,
    /** Büyük modelin (OpenRouter) cevabıysa model adı ve kullanım özeti. */
    val buyukModel: String? = null,
)

/** Büyük modele gönderilmeyi bekleyen istek: avukat gidecek maskeli metni görüp onaylar. */
data class BuyukIstek(
    val baslik: String,
    /** Gidecek MASKELİ metnin tamamı (sızıntı kontrolünden geçti). */
    val metin: String,
    val beceri: String?,
    /** Sohbetten geldiyse soru balonunda gösterilecek maskeli soru; devir notundan geldiyse null. */
    val maskeliSoru: String?,
    val belgeyiKullan: Boolean,
)

enum class ModelState { NONE, NOT_LOADED, LOADING, READY, ERROR }

data class Busy(val label: String, val step: Int = 0, val total: Int = 0, val partial: String = "", val cancellable: Boolean = false)

data class UiState(
    val screen: Screen = Screen.HOME,
    val modelState: ModelState = ModelState.NONE,
    val modelPath: String? = null,
    val modelInfo: String = "",
    val useGpu: Boolean = false,
    /** Ekran görüntüsü/yansıtma izni (scrcpy ile bilgisayara yansıtmak için). Kaydedilmez: uygulama açılınca hep kapalı. */
    val ekranPaylasimi: Boolean = false,
    val session: Session = Session(),
    val maskCounts: Map<EntityType, Int> = emptyMap(),
    val busy: Busy? = null,
    val message: String? = null,
    val draft: PetitionDraft? = null,
    val serverUrl: String = "",
    val serverTokenSet: Boolean = false,
    /** Büyük model (OpenRouter) ayarı; anahtarın kendisi state'e konmaz. */
    val buyukModelAdi: String = "",
    val buyukAnahtarVar: Boolean = false,
    val doktrinUrl: String = "",
    val doktrinTokenSet: Boolean = false,
    /** Onay bekleyen büyük model isteği (gönderilecek metin ekranda gösterilir). */
    val buyukOnay: BuyukIstek? = null,
    /** Büyük modelin son ürettiği ürün (devir notundan); özet ekranında "cevap" alanına konur. MASKELİ. */
    val buyukUrun: String? = null,
    val search: AramaSonucu? = null,
    val decisionText: String? = null,
    val selfTestReport: String? = null,
    val baglantiRaporu: String? = null,
    /** Telefondaki modelle sohbet (yalnızca bellekte; uygulama kapanınca silinir). */
    val chat: List<ChatMsg> = emptyList(),
    /** Sohbette yazılmakta olan cevap (gerçek değerlerle). */
    val chatStreaming: String? = null,
    /** "Yeni belge → Claude ile" seçildiğinde özet ekranında önceden seçilecek şablon. */
    val handoffTemplateId: String? = null,
    /** Son hazırlanan Claude devir notu ve kontrol sonuçları (metin [Session.devirNotu]'nda da saklanır). */
    val devir: DevirNotu? = null,
    /** Sohbette Gemma'ya dayanak olarak verilecek kararlar ve kanun maddeleri (yalnızca bellekte). */
    val kaynaklar: List<IctihatKaynagi> = emptyList(),
    /** Son aramada sunucuya gerçekten giden sorgu (daraltılmışsa kullanıcıya gösterilir). */
    val gidenSorgu: String? = null,
    /** Kaynaklar "Kaynaklı soru" ile otomatik bulunduysa true: bir sonraki soruda yenileri aranır. */
    val kaynakOtomatik: Boolean = false,
    /** Otomatik kaynaklar konu tablosu dışında (Gemma arama ifadesiyle) bulunduysa true: cevaba uyarı eklenir. */
    val kaynakTabloDisi: Boolean = false,
    /** Kayıtlı seri davalar (şifreli saklanır). */
    val seriler: List<tr.avukatasistan.seri.SeriKaydi> = emptyList(),
    /** Yeni seri kurulurken doldurulan bilgiler. */
    val seriKurulum: SeriKurulum? = null,
    /** Açık serinin kimliği ve toplu işlem sonuçları (yalnızca bellekte). */
    val aktifSeriId: String? = null,
    val seriSonuclari: List<tr.avukatasistan.seri.SeriSonuc> = emptyList(),
    /** Dava klasörleri (şifreli saklanır) ve açık klasör. */
    val klasorler: List<tr.avukatasistan.dosya.DavaKlasoru> = emptyList(),
    val aktifKlasorId: String? = null,
    /** Klasöre eklenmek üzere okunmuş, taraf ve türü seçilmeyi bekleyen belge (ad, metin). */
    val bekleyenBelge: Pair<String, String>? = null,
    /** Klasörde gösterilen sonuç: yeni iddialar ya da dilekçe kıyası. */
    val klasorGorunum: KlasorGorunum? = null,
    /** Açık yazım denetimi. */
    val yazim: YazimDurumu? = null,
)

/** Dava klasöründe gösterilen sonuç. */
sealed class KlasorGorunum {
    /** Karşı tarafın bir dilekçesindeki yeni / değiştirilmiş kısımlar ve (hazırlandıysa) Claude devir notu. */
    data class YeniIddialar(
        val belgeId: String,
        val parcalar: List<tr.avukatasistan.dosya.YeniIddia.Parca>,
        val not: tr.avukatasistan.dosya.KlasorDevirNotu.Not? = null,
    ) : KlasorGorunum()

    /** İki dilekçemizin kıyası. */
    data class Kiyas(val eskiAd: String, val yeniAd: String, val bloklar: List<tr.avukatasistan.dosya.DilekceKiyas.Blok>) : KlasorGorunum()
}

/** Yazım denetimi: denetlenen metin, bulgular, avukatın seçimi ve (uygulandıysa) sonuç. */
data class YazimDurumu(
    val kaynak: String,
    val metin: String,
    val bulgular: List<tr.avukatasistan.yazim.YazimBulgusu>,
    /** Seçili bulguların [bulgular] içindeki sıra numaraları. */
    val secili: Set<Int>,
    val duzeltilmis: String? = null,
    val uygulananlar: List<tr.avukatasistan.yazim.YazimBulgusu> = emptyList(),
    /** Dönülecek ekran ve (taslaksa) düzeltilmiş metnin geri yazılacağı yer. */
    val donus: Screen,
    val taslagaYaz: Boolean = false,
)

/** Yeni seri kurulumu: örnek dava dilekçesi, Claude'un nihai cevabı ve avukatın onayladığı bilgiler. */
data class SeriKurulum(
    val ad: String = "",
    val davaAdi: String = "",
    val davaMetni: String = "",
    val cevapAdi: String = "",
    val cevapMetni: String = "",
    val alanlar: Map<tr.avukatasistan.seri.Alan, String> = emptyMap(),
    /** Her bilginin cevap dilekçesinde kaç yerde bulunduğu (0 ise o bilgi cevapta değiştirilmez). */
    val bulunan: Map<tr.avukatasistan.seri.Alan, Int> = emptyMap(),
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app)
    private val models = ModelManager(app)
    private val loader = DocumentLoader(app)
    private var llm: LiteRtLlm? = null
    private var job: Job? = null
    private var client: KendiYargiClient? = null

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        refreshModel()
        viewModelScope.launch(Dispatchers.IO) {
            val s = store.get(SESSION)?.let { runCatching { Session.deserialize(it) }.getOrNull() }
            val server = store.getString(SERVER)?.split('\n')
            val seriler = store.get(SERILER)?.let { runCatching { tr.avukatasistan.seri.SeriKaydi.oku(it) }.getOrNull() }.orEmpty()
            _state.update {
                it.copy(
                    seriler = seriler,
                    klasorler = store.get(KLASORLER)?.let { b -> runCatching { tr.avukatasistan.dosya.DavaKlasoru.oku(b) }.getOrNull() }.orEmpty(),
                    session = s ?: Session(),
                    draft = it.draft ?: taslakOku(),
                    serverUrl = server?.getOrNull(0).orEmpty(),
                    serverTokenSet = !server?.getOrNull(1).isNullOrBlank(),
                ).let { st -> buyukAyariYansit(st) }
            }
        }
    }

    fun go(screen: Screen) = _state.update { it.copy(screen = screen, message = null) }

    /** Yeni belge ekranından "Claude ile hazırla": özet ekranına geçer ve ürünü önceden seçer. */
    fun prepareForClaude(templateId: String) = _state.update { it.copy(handoffTemplateId = templateId, screen = Screen.SUMMARY, message = null) }
    fun uyar(metin: String) = msg(metin)

    fun dismissMessage() = _state.update { it.copy(message = null) }
    private fun msg(m: String) = _state.update { it.copy(message = m) }

    // ---------- Model ----------

    fun refreshModel() {
        val path = models.selectedPath
        val f = path?.let { java.io.File(it) }
        _state.update {
            it.copy(
                modelPath = path,
                useGpu = models.useGpu,
                modelState = when {
                    path == null -> ModelState.NONE
                    llm?.isLoaded == true -> ModelState.READY
                    it.modelState == ModelState.LOADING -> ModelState.LOADING
                    else -> ModelState.NOT_LOADED
                },
                modelInfo = f?.let { "${it.name} (${it.length() / 1024 / 1024} MB)" }.orEmpty(),
            )
        }
    }

    fun importModel(uri: Uri, name: String) = launchTask("Model kopyalanıyor") {
        models.import(uri, name) { p -> setBusy(Busy("Model kopyalanıyor %${(p * 100).toInt()}")) }
        unloadModel()
        refreshModel()
        msg("Model kopyalandı.")
    }

    fun setEkranPaylasimi(on: Boolean) = _state.update { it.copy(ekranPaylasimi = on) }

    fun setGpu(on: Boolean) {
        models.useGpu = on
        unloadModel()
        refreshModel()
    }

    private fun unloadModel() {
        llm?.close(); llm = null
        _state.update { it.copy(modelState = if (it.modelPath == null) ModelState.NONE else ModelState.NOT_LOADED) }
    }

    /** Modeli gerekirse yükler ve döndürür (arka planda çağrılır). */
    private fun ensureModel(): LiteRtLlm {
        llm?.takeIf { it.isLoaded }?.let { return it }
        val path = models.selectedPath ?: throw IllegalStateException("Önce Ayarlar'dan model dosyasını seçin.")
        _state.update { it.copy(modelState = ModelState.LOADING) }
        setBusy(Busy("Model belleğe yükleniyor (10-20 sn)"))
        try {
            val m = LiteRtLlm(path, getApplication<Application>().cacheDir.path, models.useGpu)
            m.load()
            llm = m
            _state.update { it.copy(modelState = ModelState.READY) }
            return m
        } catch (e: Throwable) {
            _state.update { it.copy(modelState = ModelState.ERROR) }
            throw IllegalStateException("Model yüklenemedi: ${e.message}", e)
        }
    }

    fun loadModel() = launchTask("Model yükleniyor") { ensureModel() }

    // ---------- Belge ----------

    fun openDocument(uri: Uri) = launchTask("Belge açılıyor") {
        val loaded = loader.load(uri) { s -> setBusy(Busy(s)) }
        if (loaded.doc.text.isBlank()) throw IllegalStateException("Belgede okunabilir metin bulunamadı.")
        val vault = MaskingVault()
        val result = mask(loaded.doc.text, "", vault)
        val warnings = loaded.doc.warnings + (if (loaded.doc.metadata.isNotEmpty()) listOf("Belge özelliklerinde (yazar vb.) bilgi var; metne dahil edilmedi.") else emptyList())
        _state.value.session.vault.clear()
        setSession(Session(loaded.name, loaded.doc.text, "", result.maskedText, "", warnings, vault), result)
        _state.update { it.copy(devir = null) }
    }

    /** Avukatın eklediği isimlerle yeniden maskeler. */
    fun remask(extraNames: String) = launchTask("Yeniden maskeleniyor") {
        val s = _state.value.session
        s.vault.clear()
        val vault = MaskingVault()
        val result = mask(s.originalText, extraNames, vault)
        setSession(s.copy(extraNames = extraNames, maskedText = result.maskedText, summaryMasked = "", bolumOzetleri = emptyList(), devirNotu = "", urunMetni = "", vault = vault), result)
        _state.update { it.copy(devir = null, chat = emptyList(), chatStreaming = null) } // etiketler yeniden numaralandı: eski sohbet yanlış isim gösterirdi
    }

    fun secondaryCheck() = launchTask("Model ile ek kontrol", cancellable = true) {
        val s = _state.value.session
        val m = ensureModel()
        setBusy(Busy("Model maskelenmemiş veri arıyor (birkaç dakika sürebilir)", cancellable = true))
        val before = MaskResult(s.maskedText, emptyList(), s.vault)
        val after = SecondaryCheck(m).run(before)
        val added = after.detections.size
        setSession(s.copy(maskedText = after.maskedText), null)
        msg(if (added == 0) "Ek kontrol: yeni kişisel veri bulunmadı." else "Ek kontrol: $added yer daha maskelendi.")
    }

    fun summarize(style: SummaryStyle) = launchTask("Özetleniyor", cancellable = true) {
        val s = _state.value.session
        val m = ensureModel()
        val sonuc = Summarizer(m).summarizeWithSections(s.maskedText, style) { p ->
            setBusy(Busy(p.label, p.step, p.total, s.vault.unmask(p.partial), cancellable = true))
        }
        val summary = sonuc.ozet
        val unknown = PlaceholderCheck.problems(summary + "\n" + sonuc.bolumler.joinToString("\n") { it.ozet }, s.vault)
        setSession(s.copy(summaryMasked = summary, bolumOzetleri = sonuc.bolumler), null)
        if (unknown.isNotEmpty()) msg("Dikkat: özette belgede karşılığı olmayan etiket ya da boşluklar var (${unknown.joinToString()}). Bu yerleri belgeyle karşılaştırın.")
    }

    // ---------- Claude devir notu ----------

    /** Müvekkil / karşı taraf seçimi için: yer tutucu → gerçek ad (yalnızca ekranda gösterilir). */
    fun taraflar(): List<Pair<String, String>> = _state.value.session.vault.entries()
        .filterKeys { it.startsWith("[KISI_") || it.startsWith("[SIRKET_") }.toList()

    /**
     * Claude'a verilecek maskeli devir notunu hazırlar: telefondaki model sabit başlıklı bölümleri yazar,
     * kod üst bilgiyi ve arama önerilerini ekler, sonuç sızıntı kontrolünden geçer.
     * [DevirNotu.gonderilebilir] false ise arayüz kopyala/paylaş düğmelerini kapatmalıdır.
     */
    fun devirNotuHazirla(
        urun: HukukiUrun,
        muvekkil: String? = null,
        sifat: Sifat? = null,
        karsiTaraf: List<String> = emptyList(),
        avukatNotu: String = "",
        /** Sunucu ayarlıysa önerilen karar_ara sorgularını Kendi Yargı'da çalıştırıp künyeleri nota ekle. */
        onTarama: Boolean = true,
    ) = launchTask("Claude devir notu hazırlanıyor", cancellable = true) { devirNotuUret(urun, muvekkil, sifat, karsiTaraf, avukatNotu, onTarama) }

    /**
     * Tek tuşla: devir notunu hazırlar, sızıntı kontrolü geçerse büyük modele gönderim onayını açar.
     * Avukat yalnızca son onayı verir (gidecek metni görerek).
     */
    fun buyukTekTusla(urun: HukukiUrun, muvekkil: String?, sifat: Sifat?, karsiTaraf: List<String>, avukatNotu: String) =
        launchTask("Devir notu hazırlanıyor (sonra büyük model)", cancellable = true) {
            val n = devirNotuUret(urun, muvekkil, sifat, karsiTaraf, avukatNotu, true)
            if (n.gonderilebilir) buyukUrunHazirla()
        }

    private suspend fun devirNotuUret(
        urun: HukukiUrun, muvekkil: String?, sifat: Sifat?, karsiTaraf: List<String>, avukatNotu: String, onTarama: Boolean,
    ): DevirNotu {
        val s = _state.value.session
        val m = ensureModel()
        val govde = Summarizer(m).summarize(s.maskedText, SummaryStyle.DEVIR) { p ->
            setBusy(Busy(p.label, p.step, p.total, s.vault.unmask(p.partial), cancellable = true))
        }
        val not = DevirNotuYazici.yaz(
            s.maskedText, govde, DevirGirdisi(urun, muvekkil, sifat, karsiTaraf, avukatNotu), s.vault, _state.value.maskCounts,
        ).let { n ->
            val sunucuVar = store.getString(SERVER)?.substringBefore('\n').orEmpty().isNotBlank()
            if (!onTarama || !sunucuVar || !n.gonderilebilir) return@let n
            val sorgular = OnTarama.sorgular(n.metin)
            if (sorgular.isEmpty()) return@let n
            setBusy(Busy("Kendi Yargı'da ön tarama (${minOf(4, sorgular.size)} sorgu)", cancellable = true))
            val c = client()
            val mahkeme = OnTarama.mahkeme(n.metin)
            OnTarama.ekle(n, OnTarama.calistir(sorgular) { q -> c.kararAra(OnTarama.sorguMetni(q), mahkeme = mahkeme, vault = s.vault) }, s.vault)
        }
        _state.update { it.copy(devir = not) }
        setSession(_state.value.session.copy(devirNotu = if (not.gonderilebilir) not.metin else ""), null)
        when {
            !not.gonderilebilir -> msg("Devir notu GÖNDERİLEMEZ: ${not.sizintilar.size} olası kişisel veri bulundu: ${not.sizintilar.take(2).joinToString(" | ")}. Ek isimleri girip yeniden maskeleyin.")
            not.uyarilar.isNotEmpty() -> msg("Not hazır. Kontrol edin: ${not.uyarilar.joinToString("; ")}")
        }
        return not
    }

    /**
     * Claude'un cevabını (dilekçe, mütalaa…) telefonda gerçek isimlerle açar.
     * İkinci değer: kasada karşılığı olmayan etiketler (Claude uydurmuş olabilir).
     */
    fun claudeCevabiniAc(text: String): Pair<String, List<String>> {
        val vault = _state.value.session.vault
        return vault.unmask(text) to PlaceholderCheck.unknown(text, vault)
    }

    private fun mask(text: String, extraNames: String, vault: MaskingVault): MaskResult {
        val known = extraNames.split(',', '\n', ';').map { it.trim() }.filter { it.length >= 2 }.associateWith { EntityType.KISI }
        return MaskingEngine(MaskingConfig(knownEntities = known)).mask(text, vault)
    }

    private fun setSession(s: Session, result: MaskResult?) {
        _state.update { st ->
            st.copy(session = s, maskCounts = result?.countsByType() ?: st.maskCounts)
        }
        store.put(SESSION, s.serialize())
    }

    fun clearSession() {
        _state.value.session.vault.clear()
        store.delete(SESSION)
        taslakJob?.cancel()
        store.delete(TASLAK)
        _state.update { it.copy(session = Session(), maskCounts = emptyMap(), draft = null, search = null, decisionText = null, devir = null, chat = emptyList(), kaynaklar = emptyList(), gidenSorgu = null) }
        msg("Oturum silindi.")
    }

    // ---------- Dilekçe ----------

    fun draft(input: PetitionInput) = launchTask("Dilekçe taslağı yazılıyor", cancellable = true) {
        _state.update { it.copy(draft = null) }
        val m = ensureModel()
        val vault = _state.value.session.vault
        setBusy(Busy("Dilekçe taslağı yazılıyor (1-3 dk)", cancellable = true))
        val d = PetitionDrafter(m).draft(input, vault) { partial ->
            setBusy(Busy("Dilekçe taslağı yazılıyor (1-3 dk)", partial = partial, cancellable = true))
        }
        _state.update { it.copy(draft = d) }
        taslakKaydet()
        // Kasa yeni etiketler aldıysa şifreli olarak kaydet.
        store.put(SESSION, _state.value.session.serialize())
    }

    fun updateDraftText(text: String) {
        _state.update { it.copy(draft = it.draft?.copy(text = text)) }
        taslakKaydetGecikmeli()
    }

    // Taslak telefonda şifreli saklanır: Android arka plandaki uygulamayı (2,5 GB model yüzünden sık) kapatınca
    // yazılan ya da düzeltilen dilekçe kaybolmasın.
    private var taslakJob: kotlinx.coroutines.Job? = null

    private fun taslakKaydetGecikmeli() {
        taslakJob?.cancel()
        taslakJob = viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(1500)
            taslakKaydet()
        }
    }

    private fun taslakKaydet() {
        val d = _state.value.draft
        if (d == null) store.delete(TASLAK)
        else store.putString(TASLAK, listOf(d.text, d.maskedBody, d.warnings.joinToString("\u0001")).joinToString("\u0000"))
    }

    private fun taslakOku(): PetitionDraft? = store.getString(TASLAK)?.split('\u0000')?.takeIf { it.size == 3 }?.let {
        PetitionDraft(it[0], it[1], it[2].split('\u0001').filter { w -> w.isNotBlank() })
    }


    // ---------- Sohbet (telefondaki model) ----------

    /**
     * Gemma'ya soru sorar. Soru modele gitmeden önce oturumun kasasıyla maskelenir; bağlam olarak açık belgenin
     * maskeli özeti (yoksa maskeli metnin başı) verilir. Hiçbir şey ağa çıkmaz.
     */
    /**
     * Soruyu Claude'a (claude.ai) gönderilecek maskeli nota çevirir ve sohbete ekler. Sızıntı kontrolünden geçmezse
     * null döner ve kullanıcıya söyler. Kullanıcı bankacılık, ceza, idare ve ticaret sorularında araştırmayı
     * Claude'un yapmasını istedi (2026-12-17).
     */
    fun claudeSorusuHazirla(text: String, useDocument: Boolean): String? {
        if (text.isBlank()) return null
        val s = _state.value.session
        val maskedQ = mask(text.trim(), s.extraNames, s.vault).maskedText
        val context = when {
            !useDocument || !s.hasDocument -> ""
            s.summaryMasked.isNotBlank() -> s.summaryMasked
            else -> s.maskedText
        }
        val onceki = _state.value.chat.lastOrNull { it.fromUser }?.masked
        val not = tr.avukatasistan.handoff.ClaudeSorusu.yaz(maskedQ, context, s.docName.takeIf { context.isNotBlank() }, onceki)
        val leaks = OutboundGuard().check(not, s.vault)
        if (leaks.isNotEmpty()) {
            msg("Claude'a gönderilmedi: metinde kişisel veri olabilir (" + leaks.take(3).joinToString { it.reason } + "). Ek isimleri girip yeniden deneyin.")
            return null
        }
        _state.update {
            it.copy(chat = it.chat + ChatMsg(true, maskedQ) + ChatMsg(false, "Soru maskelenip Claude'a hazırlandı. Claude'un cevabını kopyalayıp buraya yapıştırın ve \"Claude'un cevabını ekle\"ye dokunun; isimler telefonda geri açılır.", claudeyaGitti = true))
        }
        return not
    }

    /** claude.ai'den kopyalanan (maskeli) cevabı sohbete ekler; ekranda oturum kasasıyla gerçek isimlere açılır. */
    fun claudeCevabiEkle(text: String) {
        if (text.isBlank()) return
        val vault = _state.value.session.vault
        val bilinmeyen = PlaceholderCheck.unknown(text, vault)
        val uyari = if (bilinmeyen.isEmpty()) emptyList() else listOf("Kasada karşılığı olmayan etiket: ${bilinmeyen.joinToString()}. Claude uydurmuş olabilir.")
        _state.update { it.copy(chat = it.chat + ChatMsg(false, text.trim(), uyari, claudeCevabi = true)) }
    }

    fun chatSend(text: String, useDocument: Boolean) {
        if (text.isBlank()) return
        launchTask("Gemma yazıyor", cancellable = true) { sohbetCevabi(text, useDocument) }
    }

    /**
     * Tek dokunuşla kaynaklı cevap: kaynak eklenmemişse Gemma sorudan arama ifadesi ve madde önerisi çıkarır,
     * uygulama Kendi Yargı'da arar, en ilgili 2 kararı ve önerilen maddeleri ekler, sonra cevaplar.
     * Sunucu ayarlı değilse ya da kaynak bulunamazsa kaynaksız cevaplar ve bunu söyler.
     */
    fun kaynakliSor(text: String, useDocument: Boolean) {
        if (text.isBlank()) return
        launchTask("Kaynak aranıyor", cancellable = true) {
            var uyari: String? = null
            if (_state.value.kaynaklar.isEmpty() || _state.value.kaynakOtomatik) {
                val rapor = runCatching { otomatikKaynakBul(text) }
                rapor.exceptionOrNull()?.let { e ->
                    if (_state.value.kaynakOtomatik) _state.update { it.copy(kaynaklar = emptyList(), kaynakOtomatik = false) }
                    val neden = ((if (e is java.io.IOException) BaglantiTesti.aciklama(e) + ". " + tailscaleIpucu(e) else e.message ?: "sunucu hatası")).trim().trimEnd('.')
                    // Kısa bildirim gözden kaçabiliyor; cevabın altında da kalıcı olarak yazılır.
                    uyari = "KAYNAKSIZ CEVAP: Kendi Yargı'dan kaynak alınamadı ($neden). Bu cevap yalnızca modelin bilgisine dayanır, güvenmeyin. Ayarlar → \"Bağlantıyı sına\"."
                    msg("Kaynak bulunamadı; kaynaksız cevaplanıyor.")
                }
            }
            sohbetCevabi(text, useDocument, uyari)
        }
    }

    /** @return bulunan kaynakların kısa açıklaması (test raporu için). */
    private fun otomatikKaynakBul(text: String): String {
        val s = _state.value.session
        val vault = s.vault
        if (store.getString(SERVER)?.substringBefore('\n').isNullOrBlank()) throw IllegalStateException("Kendi Yargı sunucusu ayarlı değil")
        val maskedQ = mask(text.trim(), s.extraNames, vault).maskedText
        val P = tr.avukatasistan.workflow.KaynakPlani
        // Önce elle hazırlanmış konu tablosu (hızlı ve isabetli); yoksa Gemma arama ifadesi önerir.
        val konu = P.konu(maskedQ)
        val plan = if (konu != null) tr.avukatasistan.workflow.KaynakPlani.Plan(konu.arama, konu.maddeler) else {
            val m = ensureModel()
            setBusy(Busy("Arama ifadesi çıkarılıyor", cancellable = true))
            P.coz(m.generate(P.istem(maskedQ), 120) {})
        }
        if (plan.arama.isBlank()) throw IllegalStateException("arama ifadesi çıkarılamadı")
        val c = client()
        val odak = P.odak(plan.arama, konu)
        // İdari konularda kararlar Danıştay'dan aranır (testte Yargıtay araması idari süre sorusuna hukuk kararı getirdi).
        val mahkeme = konu?.mahkeme ?: "yargitay"
        // 1) Anlamsal arama: soru cümlesine anlamca en yakın kararlar (anahtar kelime aramasının tarihe göre sıralı,
        //    çoğu zaman ilgisiz sonuçları yerine). Çalışmazsa 2) eski anahtar kelime aramasına düşülür.
        setBusy(Busy("Kendi Yargı'da anlamsal arama (yaklaşık 1 dakika)", cancellable = true))
        val soruCumlesi = SemantikSorgu.cumle(maskedQ)
        val anahtarlar = SemantikSorgu.anahtarlar(
            if (konu != null) "" else soruCumlesi,
            P.genisletmeler(plan.arama).take(2).map { SorguIyilestirici.iyilestir(it) },
        )
        val anlamsal = runCatching {
            runCatching { c.semantikAra(anahtarlar, soruCumlesi.ifBlank { plan.arama }, mahkeme, 5, ADAY_SAYISI, vault) }
                .recoverCatching { e -> if (e is BlockedQueryException) c.semantikAra(anahtarlar, plan.arama, mahkeme, 5, ADAY_SAYISI, vault) else throw e }
                .getOrThrow().kararlar
        }
        var giden = "anlamsal: " + anahtarlar.joinToString(" | ")
        val secilen: List<IctihatKaynagi>
        val anlamsalKararlar = anlamsal.getOrNull().orEmpty()
        if (anlamsalKararlar.isNotEmpty()) {
            // Sunucu zaten anlamca sıraladı: en yakın 3 kararın gerekçesi okunur, ilk 2'si kaynak olur.
            setBusy(Busy("Kararlar okunuyor (${minOf(4, anlamsalKararlar.size)})", cancellable = true))
            // Telefon testi: anlamca 1. sıradaki karar bazen sorunun kelimelerinden hiçbirini içermiyordu (puan 0).
            // Sunucu sırası korunur, ama hiç örtüşmeyen karar, örtüşen başka karar varken elenir.
            val okunan = anlamsalKararlar.take(4).mapNotNull { k -> runCatching { c.kararKaynagi(k, odak = odak) }.getOrNull() }
            val ortusen = okunan.filter { P.puan(it.metin, maskedQ) > 0 }
            secilen = (if (ortusen.size >= 2) ortusen else ortusen + (okunan - ortusen.toSet())).take(2)
        } else {
            setBusy(Busy("Anahtar kelimeyle aranıyor: ${plan.arama}", cancellable = true))
            var kararlar = emptyList<KararOzet>()
            for (q in P.genisletmeler(plan.arama)) {
                giden = SorguIyilestirici.iyilestir(q)
                kararlar = c.kararAra(giden, mahkeme, 1, vault).kararlar
                if (kararlar.isNotEmpty()) break
            }
            giden = "anahtar kelime (anlamsal: ${anlamsal.exceptionOrNull()?.message ?: "sonuç yok"}): $giden"
            // İlk 5 sonucun gerekçesi alınır, soruyla en çok örtüşen 2 karar seçilir (arama sonuçları tarihe göre sıralı geliyor).
            setBusy(Busy("Kararlar okunuyor (${minOf(5, kararlar.size)})", cancellable = true))
            val adaylar = kararlar.take(5).mapNotNull { k -> runCatching { c.kararKaynagi(k, odak = odak) }.getOrNull() }
            secilen = adaylar.sortedByDescending { P.puan(it.metin, maskedQ) }.take(2)
        }
        val eklenen = secilen.toMutableList()
        // Konu tablosundaki doğrulanmış uygulama notu (temel ilke, süreler, şartlar) en başa konur.
        if (konu != null) tr.avukatasistan.workflow.KonuNotlari.not(konu.ad)?.let { eklenen.add(0, IctihatKaynagi("Uygulama notu: ${konu.ad}", it, IctihatKaynagi.Tur.NOT)) }
        plan.maddeler.forEach { (kn, mn) ->
            runCatching { c.kanunMaddesi(kn, mn) }.getOrNull()
                ?.takeIf { konu != null || (P.maddeIlgili(it, plan.arama) && P.puan(it.metin, maskedQ) > 0) }
                ?.let { eklenen += it }
        }
        // Tablo dışı soru: kararların dayandığı maddeler getirilir, soruyla örtüşenlerden en çok 2'si eklenir.
        var atif = ""
        if (konu == null && secilen.isNotEmpty()) {
            setBusy(Busy("Kararların dayandığı maddeler getiriliyor", cancellable = true))
            val adaylar = P.atifAdaylari(secilen.map { it.metin }, plan.maddeler)
            val maddeler = adaylar.mapNotNull { (kn, mn) -> runCatching { c.kanunMaddesi(kn, mn) }.getOrNull() }
                .map { it to P.puan(it.metin, maskedQ) }.filter { it.second > 0 }
                .sortedByDescending { it.second }.take(2).map { it.first }
            eklenen += maddeler
            atif = " | Atıf maddeleri: " + adaylar.joinToString { "${it.first}/${it.second}" }.ifBlank { "yok" } + " → " + maddeler.size + " eklendi"
        }
        if (eklenen.isEmpty()) throw IllegalStateException("\"$giden\" için sonuç yok")
        _state.update { it.copy(kaynaklar = eklenen, kaynakOtomatik = true, kaynakTabloDisi = konu == null) }
        return "Konu: ${konu?.ad ?: "tabloda yok (Gemma)"} | Arama: $giden | Madde: ${plan.maddeler.joinToString { "${it.first}/${it.second}" }.ifBlank { "yok" }}" +
            " | Seçilen: " + secilen.joinToString { "${it.kunye} (puan ${P.puan(it.metin, maskedQ)})" } + atif
    }

    /** Soruyu maskeler, kaynaklar ve belgeyle istemi kurar, cevabı üretip denetler ve sohbete ekler. */
    private fun sohbetCevabi(text: String, useDocument: Boolean, kaynakUyarisi: String? = null): ChatMsg {
        val s = _state.value.session
        val vault = s.vault
        val maskedQ = mask(text.trim(), s.extraNames, vault).maskedText
        val history = _state.value.chat
        _state.update { it.copy(chat = it.chat + ChatMsg(true, maskedQ), chatStreaming = "") }
        setBusy(Busy("Gemma yazıyor", cancellable = true))
        try {
            val m = ensureModel()
            setBusy(Busy("Gemma yazıyor", cancellable = true))
            val context = when {
                !useDocument || !s.hasDocument -> ""
                s.summaryMasked.isNotBlank() -> s.summaryMasked
                else -> s.maskedText
            }
            // Kaynak metinleri de maskelenir (kararlarda bazen gerçek isim kalıyor; müvekkil adı da geçebilir); künye
            // maskelenmez. Oturum kasasının kopyası kullanılır, bkz. KaynakMaskesi.
            val kaynakKasasi = KaynakMaskesi.kopya(vault)
            val kaynaklar = ChatPrompt.sirala(_state.value.kaynaklar).map { k -> k.copy(metin = mask(k.metin, s.extraNames, kaynakKasasi).maskedText) }
            val prompt = ChatPrompt.build(context, s.docName.takeIf { useDocument && s.hasDocument }, history.filterNot { it.claudeyaGitti || it.buyukModel != null }.map { it.fromUser to it.masked }, maskedQ, kaynaklar)
            val raw0 = m.generate(prompt, if (kaynaklar.isEmpty()) 700 else 850) { partial ->
                _state.update { it.copy(chatStreaming = kaynakKasasi.unmask(partial)) }
            }.trim()
            val raw = KaynakMaskesi.kaynakEtiketleriniAc(raw0, kaynakKasasi, vault)
            val d0 = CevapDenetimi.denetle(raw, vault, kaynaklar, SoruBolucu.bol(maskedQ).size)
            val d = d0.copy(metin = tr.avukatasistan.workflow.CevapDuzeni.duzenle(d0.metin, kaynaklar))
            val ekUyari = if (_state.value.kaynakOtomatik && _state.value.kaynakTabloDisi && kaynaklar.isNotEmpty())
                listOf("Kaynaklar otomatik arandı ve konu tablosunda yok; kararlar soruyla ilgisiz olabilir. Künyeleri İçtihat ekranından kontrol edin.") else emptyList()
            val cevap = ChatMsg(false, d.metin, listOfNotNull(kaynakUyarisi) + d.uyarilar + ekUyari, kaynaklar.size)
            _state.update { it.copy(chat = it.chat + cevap) }
            if (s.hasDocument) store.put(SESSION, _state.value.session.serialize())
            return cevap
        } finally {
            _state.update { it.copy(chatStreaming = null) }
        }
    }

    /**
     * Bilgisayardan sohbet kalite testi (uydurma, kişisel veri içermeyen sorularla). Senaryolar
     * Android/data/tr.avukatasistan.app/files/sohbet-testi.txt dosyasından okunur; bu klasöre yalnızca
     * uygulama ve adb yazabilir. Her senaryo "###" ile ayrılır:
     *   arama: <sorgu>        mahkeme: yargitay       karar: 2026/311 (esas no) ya da 2 (ilk 2 sonuç)
     *   madde: 4857/24        soru: <soru>            kaynaksiz: evet (kaynak eklemeden sor)
     * Rapor: files/sohbet-testi-rapor.txt.
     * Başlatma: adb shell am start -n tr.avukatasistan.app/.MainActivity --ez sohbetTesti true
     */
    fun sohbetTesti() = launchTask("Sohbet testi", cancellable = true) {
        val dir = getApplication<Application>().getExternalFilesDir(null) ?: throw IllegalStateException("Dosya klasörü yok")
        val girdi = java.io.File(dir, "sohbet-testi.txt")
        if (!girdi.exists()) throw IllegalStateException("sohbet-testi.txt bulunamadı")
        val rapor = StringBuilder()
        girdi.readText().split(Regex("(?m)^###.*$")).map { it.trim() }.filter { it.isNotBlank() }.forEachIndexed { i, blok ->
            val alanlar = blok.lines().mapNotNull { l -> l.indexOf(':').takeIf { it > 0 }?.let { l.substring(0, it).trim() to l.substring(it + 1).trim() } }
            fun hepsi(ad: String) = alanlar.filter { it.first == ad }.map { it.second }
            fun tek(ad: String) = hepsi(ad).firstOrNull().orEmpty()
            _state.update { it.copy(chat = emptyList(), kaynaklar = emptyList()) }
            rapor.append("=== Senaryo ${i + 1} ===\n")
            if (tek("otomatik") == "evet") {
                // "Kaynaklı soru" akışı: Gemma arama ifadesini ve maddeleri kendisi çıkarır.
                val t0 = System.currentTimeMillis()
                rapor.append(runCatching { otomatikKaynakBul(tek("soru")) }.getOrElse { "Otomatik kaynak bulunamadı: ${it.message}" })
                rapor.append(" (${(System.currentTimeMillis() - t0) / 1000} sn)\n")
            } else if (tek("kaynaksiz") != "evet") {
                val arama = tek("arama")
                if (arama.isNotBlank()) {
                    val giden = SorguIyilestirici.iyilestir(arama)
                    val r = client().kararAra(giden, tek("mahkeme").ifBlank { "hepsi" }, 1, _state.value.session.vault)
                    rapor.append("Arama: $giden → ${r.toplam} karar\n")
                    hepsi("karar").forEach { k ->
                        val secilen = k.toIntOrNull()?.let { n -> r.kararlar.take(n) } ?: r.kararlar.filter { it.esasNo == k }
                        if (secilen.isEmpty()) rapor.append("! Sonuçlarda yok: $k\n")
                        secilen.filter { o -> _state.value.kaynaklar.none { it.kunye == KaynakMetni.kunye(o) } }
                            .forEach { o -> val kk = client().kararKaynagi(o); _state.update { st -> st.copy(kaynaklar = st.kaynaklar + kk) } }
                    }
                }
                hepsi("madde").forEach { m ->
                    val (kn, mn) = m.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                    val km = client().kanunMaddesi(kn, mn); _state.update { st -> st.copy(kaynaklar = st.kaynaklar + km) }
                }
            }
            _state.value.kaynaklar.forEach { rapor.append("Kaynak: ${it.kunye} (${it.metin.length} karakter)\n") }
            val soru = tek("soru")
            rapor.append("Soru: $soru\n")
            val t0 = System.currentTimeMillis()
            val cevap = sohbetCevabi(soru, useDocument = false)
            rapor.append("Süre: ${(System.currentTimeMillis() - t0) / 1000} sn\nCevap:\n${unmask(cevap.masked)}\n")
            cevap.uyarilar.forEach { rapor.append("UYARI: $it\n") }
            rapor.append('\n')
            java.io.File(dir, "sohbet-testi-rapor.txt").writeText(rapor.toString())
        }
        _state.update { it.copy(selfTestReport = rapor.toString()) }
        msg("Sohbet testi bitti.")
    }

    fun chatClear() = _state.update { it.copy(chat = emptyList(), chatStreaming = null) }

    /** Ekranda gösterilecek (gerçek değerli) metin. */
    fun unmask(masked: String): String = _state.value.session.vault.unmask(masked)

    /**
     * Dışarıya (Claude'a) verilecek maskeli metni son kez denetler. Kişisel veri görürse null döner ve uyarır.
     */
    fun checkedForShare(masked: String): String? {
        val leaks = OutboundGuard().check(masked, _state.value.session.vault)
        if (leaks.isEmpty()) return masked
        msg("Paylaşılmadı: metinde kişisel veri olabilir (" + leaks.take(3).joinToString { it.reason } + ").")
        return null
    }

    // ---------- İçtihat (kendi sunucu) ----------

    fun saveServer(url: String, token: String?) {
        val adres = if (url.isBlank()) "" else SunucuAdresi.duzelt(url).let { d ->
            d.adres ?: run { msg(d.hata ?: "Adres geçersiz"); return }
        }
        val oldToken = store.getString(SERVER)?.split('\n')?.getOrNull(1).orEmpty()
        val newToken = token?.trim() ?: oldToken
        store.putString(SERVER, adres + "\n" + newToken)
        client = null
        _state.update { it.copy(serverUrl = adres, serverTokenSet = newToken.isNotBlank(), baglantiRaporu = null) }
        msg("Sunucu ayarı kaydedildi.")
    }

    /** Kayıtlı sunucuya bağlantıyı adım adım sınar (kullanıcı metni gönderilmez). */
    fun baglantiSina() = launchTask("Sunucu bağlantısı sınanıyor") {
        val parts = store.getString(SERVER)?.split('\n').orEmpty()
        val url = parts.getOrNull(0).orEmpty()
        if (url.isBlank()) throw IllegalStateException("Önce adresi yazıp Kaydet'e basın.")
        val r = BaglantiTesti().calistir(url, parts.getOrNull(1).orEmpty())
        client = null
        _state.update { it.copy(baglantiRaporu = r.metin) }
        msg(if (r.basarili) "Sunucu bağlantısı çalışıyor." else "Bağlantı kurulamadı; ayrıntı Ayarlar'da.")
    }

    private fun client(): KendiYargiClient {
        client?.let { return it }
        val parts = store.getString(SERVER)?.split('\n').orEmpty()
        val url = parts.getOrNull(0).orEmpty()
        if (url.isBlank()) throw IllegalStateException("Önce Ayarlar'dan kendi sunucunuzun adresini girin.")
        return KendiYargiClient(ServerConfig(url, parts.getOrNull(1).orEmpty())).also { client = it }
    }

    // ---------- Büyük model (OpenRouter) ----------
    // Satırlar: 0 anahtar, 1 model, 2 Doktrin adresi, 3 Doktrin erişim anahtarı. Şifreli saklanır.

    private fun buyukSatirlar() = store.getString(BUYUK)?.split('\n').orEmpty()

    private fun buyukAyariYansit(st: UiState): UiState {
        val b = buyukSatirlar()
        return st.copy(
            buyukModelAdi = b.getOrNull(1).orEmpty(), buyukAnahtarVar = !b.getOrNull(0).isNullOrBlank(),
            doktrinUrl = b.getOrNull(2).orEmpty(), doktrinTokenSet = !b.getOrNull(3).isNullOrBlank(),
        )
    }

    /** null alan "değiştirme" demektir (anahtarlar ekranda gösterilmez). */
    fun saveBuyuk(anahtar: String?, model: String, doktrinUrl: String, doktrinToken: String?) {
        val b = buyukSatirlar()
        val m = model.trim()
        if (m.isNotBlank() && !Regex("[a-z0-9][a-z0-9._-]*/[A-Za-z0-9._:-]+").matches(m)) { msg("Model adı \"sağlayıcı/model\" biçiminde olmalı (ör. anthropic/claude-sonnet-4.5)."); return }
        val dAdres = if (doktrinUrl.isBlank()) "" else SunucuAdresi.duzelt(doktrinUrl).let { d -> d.adres ?: run { msg(d.hata ?: "Doktrin adresi geçersiz"); return } }
        val yeni = listOf(anahtar?.trim() ?: b.getOrNull(0).orEmpty(), m, dAdres, doktrinToken?.trim() ?: b.getOrNull(3).orEmpty())
        store.putString(BUYUK, yeni.joinToString("\n"))
        _state.update { buyukAyariYansit(it) }
        msg("Büyük model ayarı kaydedildi.")
    }

    /** Sohbetteki soruyu büyük modele gönderilmek üzere hazırlar; avukat metni görüp onaylar. */
    fun buyukModeleSor(text: String, useDocument: Boolean) {
        if (text.isBlank()) return
        val s = _state.value.session
        val maskedQ = mask(text.trim(), s.extraNames, s.vault).maskedText
        val context = when {
            !useDocument || !s.hasDocument -> ""
            s.summaryMasked.isNotBlank() -> s.summaryMasked
            else -> ""
        }
        // Takip soruları için konuşmanın tamamı (maskeli; bilgi balonları hariç) gider.
        val gecmis = _state.value.chat.filterNot { it.claudeyaGitti }.map { it.fromUser to it.masked }
        val not = tr.avukatasistan.handoff.ClaudeSorusu.yaz(maskedQ, context, s.docName.takeIf { context.isNotBlank() }, gecmis = gecmis)
            .replace(tr.avukatasistan.handoff.ClaudeSorusu.BASLIK, "=== HUKUKİ SORU (maskeli) ===")
        buyukOnayIste(BuyukIstek("Soru", not, null, maskedQ, useDocument && s.hasDocument))
    }

    /** Hazırlanmış devir notundan istenen ürünü (dilekçe, mütalaa…) büyük modele yazdırmak için onay ister. */
    fun buyukUrunHazirla() {
        val not = _state.value.session.devirNotu
        if (not.isBlank()) { msg("Önce devir notunu hazırlayın."); return }
        val beceri = tr.avukatasistan.buyuk.BuyukModelTalimati.beceriAdi(not)
        buyukOnayIste(BuyukIstek("Ürün" + (beceri?.let { " ($it)" } ?: ""), not, beceri, null, _state.value.session.hasDocument))
    }

    private fun buyukOnayIste(istek: BuyukIstek) {
        if (buyukSatirlar().getOrNull(0).isNullOrBlank() || buyukSatirlar().getOrNull(1).isNullOrBlank()) { msg("Önce Ayarlar'dan OpenRouter anahtarını ve model adını girin."); return }
        val leaks = OutboundGuard().check(istek.metin, _state.value.session.vault)
        if (leaks.isNotEmpty()) { msg("Gönderilmedi: metinde kişisel veri olabilir (" + leaks.take(3).joinToString { it.reason } + "). Ek isimleri girip yeniden maskeleyin."); return }
        _state.update { it.copy(buyukOnay = istek) }
    }

    fun buyukVazgec() = _state.update { it.copy(buyukOnay = null) }

    /** Onaylanan isteği gönderir: araştırma döngüsü telefonda çalışır, araç çağrıları kendi sunuculara gider. */
    fun buyukGonder() {
        val istek = _state.value.buyukOnay ?: return
        _state.update { it.copy(buyukOnay = null) }
        launchTask("Büyük model çalışıyor", cancellable = true) {
            val ctx = kotlin.coroutines.coroutineContext
            val b = buyukSatirlar()
            val ayar = tr.avukatasistan.buyuk.OpenRouterAyari(b.getOrNull(0).orEmpty(), b.getOrNull(1).orEmpty())
            val s = _state.value.session
            val sunucular = buildList {
                store.getString(SERVER)?.split('\n')?.takeIf { !it.getOrNull(0).isNullOrBlank() }?.let { p ->
                    add(tr.avukatasistan.buyuk.AracSunucusu("Kendi Yargı", tr.avukatasistan.net.McpBaglanti(ServerConfig(p[0], p.getOrNull(1).orEmpty())), tr.avukatasistan.buyuk.AracKoprusu.KENDI_YARGI_ARACLARI))
                }
                b.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { u ->
                    add(tr.avukatasistan.buyuk.AracSunucusu("Doktrin", tr.avukatasistan.net.McpBaglanti(ServerConfig(u, b.getOrNull(3).orEmpty())), tr.avukatasistan.buyuk.AracKoprusu.DOKTRIN_ARACLARI))
                }
            }
            val kopru = tr.avukatasistan.buyuk.AracKoprusu(sunucular, s.vault, if (istek.belgeyiKullan) s.maskedText else "")
            if (istek.maskeliSoru != null) _state.update { it.copy(chat = it.chat + ChatMsg(true, istek.maskeliSoru)) }
            // Ürün (dilekçe): 14 çağrı madde okumaya gidiyor, içtihada yer kalmıyordu (telefon testi 0,49 $); 20'ye çıkarıldı.
            val sonuc = tr.avukatasistan.buyuk.BuyukModelAjani(
                tr.avukatasistan.buyuk.OpenRouterIstemci(ayar), kopru, azamiArac = if (istek.maskeliSoru == null) 20 else 14,
            ).calistir(
                tr.avukatasistan.buyuk.BuyukModelTalimati.icin(istek.beceri), istek.metin, s.vault,
                ilerleme = { setBusy(Busy("Büyük model: $it", cancellable = true)) },
                iptalMi = { !ctx.isActive },
                azamiToken = if (istek.maskeliSoru == null) 16_000 else 4_000,
                arastirmaZorunlu = istek.maskeliSoru == null,
            )
            val bilinmeyen = PlaceholderCheck.unknown(sonuc.metin, s.vault)
            val uyarilar = sonuc.uyarilar + listOfNotNull(
                bilinmeyen.takeIf { it.isNotEmpty() }?.let { "Kasada karşılığı olmayan etiket: ${it.joinToString()}. Model uydurmuş olabilir." },
                "Künyeleri İçtihat ekranından ya da UYAP'tan kontrol edin.".takeIf { sonuc.adimlar.none { a -> a.startsWith("karar_getir") || a.startsWith("karar_dogrula") } && Regex("\\d{4}/\\d+").containsMatchIn(sonuc.metin) },
            )
            val ozet = "${ayar.model} · ${sonuc.adimlar.size} araç çağrısı · ${sonuc.girdiToken + sonuc.ciktiToken} token" +
                (sonuc.maliyet?.let { " · ≈ $" + String.format(java.util.Locale.US, "%.3f", it) } ?: "")
            if (istek.maskeliSoru != null) {
                _state.update { it.copy(chat = it.chat + ChatMsg(false, sonuc.metin, uyarilar, sonuc.adimlar.size, buyukModel = ozet)) }
            } else {
                // Ücretli ürün kaybolmasın: oturumla birlikte şifreli saklanır.
                if (_state.value.session.hasDocument) setSession(_state.value.session.copy(urunMetni = sonuc.metin), null)
                _state.update { it.copy(buyukUrun = sonuc.metin) }
                msg("Büyük model ürünü hazırladı ($ozet). Aşağıdaki cevap alanına kondu." + (if (uyarilar.isNotEmpty()) " Uyarı: " + uyarilar.joinToString(" ") else ""))
            }
        }
    }

    fun buyukUrunAlindi() = _state.update { it.copy(buyukUrun = null) }

    /** Yapıştırılan Claude cevabını (maskeli) oturumda saklar. */
    fun urunKaydet(maskeli: String) {
        val s = _state.value.session
        if (s.hasDocument && s.urunMetni != maskeli) setSession(s.copy(urunMetni = maskeli), null)
    }

    /** Sorgu gönderilmeden önceki denetim sonucu (null = temiz). */
    fun checkQuery(q: String): String? = OutboundGuard().check(q, _state.value.session.vault)
        .takeIf { it.isNotEmpty() }?.joinToString(prefix = "Sorguda kişisel veri olabilir: ") { "${it.reason}: ${it.sample}" }

    /**
     * İçtihat araması. Varsayılan anlamsal aramadır (semantik_karar_ara: sorunun anlamına en yakın kararlar);
     * sunucuda anlamsal arama çalışmazsa ya da [anlamsal] kapalıysa anahtar kelime aramasına (karar_ara) düşülür.
     */
    fun search(q: String, mahkeme: String, anlamsal: Boolean = true) = launchTask(if (anlamsal) "Anlamsal arama (yaklaşık 1 dakika)" else "Kendi sunucunuzda aranıyor", cancellable = true) {
        try {
            val vault = _state.value.session.vault
            if (anlamsal) {
                val anahtarlar = SemantikSorgu.anahtarlar(q)
                val sonuc = runCatching {
                    client().semantikAra(anahtarlar, SemantikSorgu.cumle(q).ifBlank { q.trim() }, mahkeme, 10, ADAY_SAYISI, vault)
                }
                sonuc.exceptionOrNull()?.let { if (it is BlockedQueryException) throw it }
                val r = sonuc.getOrNull()
                if (r != null && r.kararlar.isNotEmpty()) {
                    _state.update { it.copy(search = r, decisionText = null, gidenSorgu = "Anlamsal · anahtar ifadeler: " + anahtarlar.joinToString(" | ")) }
                    return@launchTask
                }
                val neden = sonuc.exceptionOrNull()?.message ?: "sonuç yok"
                val giden = SorguIyilestirici.iyilestir(q)
                setBusy(Busy("Anahtar kelimeyle aranıyor", cancellable = false))
                val k = client().kararAra(giden, mahkeme, 1, vault)
                _state.update { it.copy(search = k, decisionText = null, gidenSorgu = "Anlamsal arama olmadı ($neden); anahtar kelimeyle arandı: $giden") }
                return@launchTask
            }
            val giden = SorguIyilestirici.iyilestir(q)
            val r = client().kararAra(giden, mahkeme, 1, vault)
            _state.update { it.copy(search = r, decisionText = null, gidenSorgu = giden.takeIf { g -> g != q.trim() }?.let { g -> "Daraltılmış sorgu gönderildi: $g" }) }
        } catch (e: BlockedQueryException) {
            msg("Sorgu GÖNDERİLMEDİ: kişisel veri içeriyor (" + e.leaks.joinToString { "${it.reason}: ${it.sample}" } + "). Sorgudan isim, numara ve adresleri çıkarın.")
        }
    }

    fun openDecision(id: String) = launchTask("Karar metni getiriliyor") {
        // Sunucu karar_getir sonucunu JSON olarak döndürüyor; ekranda ham JSON değil kararın metni görünsün.
        val t = KaynakMetni.karar(client().kararGetir(id))
        _state.update { it.copy(decisionText = t) }
    }

    fun closeDecision() = _state.update { it.copy(decisionText = null) }

    // ---------- Sohbet kaynakları (Kendi Yargı → Gemma) ----------

    /** Kararın gerekçesini sunucudan alıp sohbet kaynaklarına ekler. */
    fun kaynakEkle(k: KararOzet) = launchTask("Karar sohbete ekleniyor") {
        val kunye = KaynakMetni.kunye(k)
        if (_state.value.kaynaklar.any { it.kunye == kunye }) { msg("Bu karar zaten ekli."); return@launchTask }
        if (_state.value.kaynaklar.size >= AZAMI_KAYNAK) { msg("En çok $AZAMI_KAYNAK kaynak eklenebilir (modelin bağlamı sınırlı)."); return@launchTask }
        val kaynak = client().kararKaynagi(k)
        _state.update { it.copy(kaynaklar = it.kaynaklar + kaynak, kaynakOtomatik = false) }
        msg("Sohbete eklendi: ${kaynak.kunye}")
    }

    /** Kanun maddesinin yürürlükteki metnini sohbet kaynaklarına ekler. */
    fun maddeEkle(kanunNo: String, maddeNo: String) = launchTask("Kanun maddesi getiriliyor") {
        if (_state.value.kaynaklar.size >= AZAMI_KAYNAK) { msg("En çok $AZAMI_KAYNAK kaynak eklenebilir (modelin bağlamı sınırlı)."); return@launchTask }
        val kaynak = client().kanunMaddesi(kanunNo, maddeNo)
        if (_state.value.kaynaklar.any { it.kunye == kaynak.kunye }) { msg("Bu madde zaten ekli."); return@launchTask }
        _state.update { it.copy(kaynaklar = it.kaynaklar + kaynak, kaynakOtomatik = false) }
        msg("Sohbete eklendi: ${kaynak.kunye}")
    }

    fun kaynakCikar(kunye: String) = _state.update { it.copy(kaynaklar = it.kaynaklar.filterNot { k -> k.kunye == kunye }) }

    fun kaynaklariTemizle() = _state.update { it.copy(kaynaklar = emptyList(), kaynakOtomatik = false) }

    // ---------- Öz test (uydurma örnek dilekçeyle) ----------

    fun selfTest() = launchTask("Öz test", cancellable = true) {
        val report = SelfTest(getApplication()).run({ ensureModel() }) { s -> setBusy(Busy("Öz test: $s", cancellable = true)) }
        _state.update { it.copy(selfTestReport = report) }
    }

    /** Uydurma test belgeleriyle belge testi (bkz. [CorpusTest]). */
    fun corpusTest(withModel: Boolean) = launchTask("Belge testi", cancellable = true) {
        val report = CorpusTest(getApplication()).run({ ensureModel() }, withModel) { s -> setBusy(Busy("Belge testi: $s", cancellable = true)) }
        _state.update { it.copy(selfTestReport = report) }
    }

    // ---------- Seri dava ----------
    // Dil modeli kullanılmaz; kıyaslama ve bilgi değiştirme kesin kurallarla yapılır (tr.avukatasistan.seri).

    fun seriYeni() = _state.update { it.copy(seriKurulum = SeriKurulum(), aktifSeriId = null, seriSonuclari = emptyList()) }

    fun seriKurulumKapat() = _state.update { it.copy(seriKurulum = null) }

    fun seriAdi(ad: String) = _state.update { st -> st.copy(seriKurulum = st.seriKurulum?.copy(ad = ad)) }

    fun seriDavaSec(uri: Uri) = launchTask("Örnek dava dilekçesi okunuyor") {
        val l = loader.load(uri) { s -> setBusy(Busy(s)) }
        if (l.doc.text.isBlank()) throw IllegalStateException("Belgede okunabilir metin bulunamadı.")
        _state.update { st -> st.copy(seriKurulum = seriKurulumYenile(st.seriKurulum!!.copy(davaAdi = l.name, davaMetni = l.doc.text), true)) }
    }

    fun seriCevapSec(uri: Uri) = launchTask("Cevap dilekçesi okunuyor") {
        val l = loader.load(uri) { s -> setBusy(Busy(s)) }
        if (l.doc.text.isBlank()) throw IllegalStateException("Belgede okunabilir metin bulunamadı.")
        _state.update { st -> st.copy(seriKurulum = seriKurulumYenile(st.seriKurulum!!.copy(cevapAdi = l.name, cevapMetni = l.doc.text), true)) }
    }

    fun seriCevapYapistir(metin: String) = _state.update { st ->
        st.copy(seriKurulum = seriKurulumYenile(st.seriKurulum!!.copy(cevapAdi = "Yapıştırılan metin", cevapMetni = metin.trim()), true))
    }

    fun seriKurulumAlan(alan: tr.avukatasistan.seri.Alan, deger: String) = _state.update { st ->
        val k = st.seriKurulum ?: return@update st
        st.copy(seriKurulum = seriKurulumYenile(k.copy(alanlar = k.alanlar + (alan to deger)), false))
    }

    /** Bilgileri (istenirse yeniden) çeker ve her bilginin cevapta kaç yerde geçtiğini hesaplar. */
    private fun seriKurulumYenile(k: SeriKurulum, yenidenCek: Boolean): SeriKurulum {
        if (k.davaMetni.isBlank() || k.cevapMetni.isBlank()) return k
        val alanlar = if (yenidenCek) tr.avukatasistan.seri.SeriKaydi.ornekAlanlari(k.davaMetni, k.cevapMetni) else k.alanlar
        val temiz = alanlar.filterValues { it.isNotBlank() }
        return k.copy(alanlar = alanlar, bulunan = tr.avukatasistan.seri.SablonMotoru.olustur(k.cevapMetni, temiz).bulunan)
    }

    fun seriKaydet() {
        val k = _state.value.seriKurulum ?: return
        val ad = k.ad.trim().ifBlank { k.davaAdi.substringBeforeLast('.') }
        val (seri, bulunan) = tr.avukatasistan.seri.SeriKaydi.kur(ad, k.davaMetni, k.cevapMetni, k.alanlar.filterValues { it.isNotBlank() }, System.currentTimeMillis())
        if ((bulunan[tr.avukatasistan.seri.Alan.AD] ?: 0) == 0) { msg("Davacının adı cevap dilekçesinde bulunamadı; adı cevapta yazıldığı gibi düzeltin."); return }
        val liste = _state.value.seriler + seri
        store.put(SERILER, tr.avukatasistan.seri.SeriKaydi.yaz(liste))
        _state.update { it.copy(seriler = liste, seriKurulum = null, aktifSeriId = seri.id, seriSonuclari = emptyList()) }
        msg("Seri kaydedildi: ${seri.ad}")
    }

    fun seriSil(id: String) {
        val liste = _state.value.seriler.filterNot { it.id == id }
        store.put(SERILER, tr.avukatasistan.seri.SeriKaydi.yaz(liste))
        _state.update { it.copy(seriler = liste, aktifSeriId = if (it.aktifSeriId == id) null else it.aktifSeriId, seriSonuclari = if (it.aktifSeriId == id) emptyList() else it.seriSonuclari) }
    }

    fun seriAc(id: String) = _state.update { it.copy(aktifSeriId = id, seriSonuclari = emptyList(), seriKurulum = null) }

    fun seriKapat() = _state.update { it.copy(aktifSeriId = null, seriSonuclari = emptyList()) }

    private fun aktifSeri() = _state.value.seriler.firstOrNull { it.id == _state.value.aktifSeriId }

    /** Seçilen dava dilekçelerini sırayla okur, örnekle kıyaslar ve cevaplarını hazırlar. */
    fun seriTopluIsle(uris: List<Uri>) = launchTask("Dava dilekçeleri işleniyor", cancellable = true) {
        val seri = aktifSeri() ?: return@launchTask
        uris.forEachIndexed { i, uri ->
            setBusy(Busy("Dilekçe ${i + 1}/${uris.size} okunuyor", i + 1, uris.size, cancellable = true))
            val sonuc = runCatching {
                val l = loader.load(uri) { }
                if (l.doc.text.isBlank()) throw IllegalStateException("okunabilir metin yok")
                tr.avukatasistan.seri.SeriSonuc.isle(seri, l.name, l.doc.text)
            }.getOrElse { e ->
                tr.avukatasistan.seri.SeriSonuc(
                    uri.lastPathSegment ?: "belge", emptyMap(),
                    tr.avukatasistan.seri.Kiyas(tr.avukatasistan.seri.Kiyas.Durum.FARKLI, 0.0, emptyList()),
                    tr.avukatasistan.seri.SablonMotoru.Doldurma("", emptyList(), emptyList()), hata = e.message ?: "okunamadı",
                )
            }
            _state.update { it.copy(seriSonuclari = it.seriSonuclari + sonuc) }
        }
        val s = _state.value.seriSonuclari
        msg("${uris.size} dilekçe işlendi: ${s.count { it.kiyas.durum == tr.avukatasistan.seri.Kiyas.Durum.AYNI && it.hata == null }} aynı, " +
            "${s.count { it.kiyas.durum != tr.avukatasistan.seri.Kiyas.Durum.AYNI || it.hata != null }} fark ya da hata.")
    }

    fun seriSonucAlan(index: Int, alan: tr.avukatasistan.seri.Alan, deger: String) {
        val seri = aktifSeri() ?: return
        _state.update { st -> st.copy(seriSonuclari = st.seriSonuclari.mapIndexed { i, r -> if (i == index) r.guncelle(seri, alan, deger) else r }) }
    }

    /** Aynı bilgiyi (ör. mahkeme) bu toplu işlemdeki bütün dilekçelere uygular. */
    fun seriTumuneUygula(alan: tr.avukatasistan.seri.Alan, deger: String) {
        val seri = aktifSeri() ?: return
        if (deger.isBlank()) return
        _state.update { st -> st.copy(seriSonuclari = st.seriSonuclari.map { r -> if (r.hata == null) r.guncelle(seri, alan, deger) else r }) }
    }

    fun seriYineDeUret(index: Int) = _state.update { st ->
        st.copy(seriSonuclari = st.seriSonuclari.mapIndexed { i, r -> if (i == index) r.copy(onaylandi = true) else r })
    }

    fun seriSonuclariTemizle() = _state.update { it.copy(seriSonuclari = emptyList()) }

    /** Hazır olan cevapları seçilen klasöre Word ya da UDF olarak yazar. */
    fun seriKlasoreKaydet(agac: Uri, udf: Boolean) = launchTask("Cevap dilekçeleri kaydediliyor") {
        val cr = getApplication<Application>().contentResolver
        val kok = android.provider.DocumentsContract.buildDocumentUriUsingTree(agac, android.provider.DocumentsContract.getTreeDocumentId(agac))
        val hazir = _state.value.seriSonuclari.filter { it.hazir }
        var yazilan = 0
        hazir.forEachIndexed { i, r ->
            setBusy(Busy("Kaydediliyor ${i + 1}/${hazir.size}", i + 1, hazir.size))
            val ad = r.dosyaAdi.substringBeforeLast('.') + "-cevap" + if (udf) ".udf" else ".docx"
            val mime = if (udf) UDF_MIME else DOCX_MIME
            val belge = android.provider.DocumentsContract.createDocument(cr, kok, mime, ad) ?: return@forEachIndexed
            cr.openOutputStream(belge, "wt")?.use {
                it.write(if (udf) tr.avukatasistan.export.UdfWriter.write(r.doldurma.metin) else tr.avukatasistan.export.DocxWriter.write(r.doldurma.metin))
            }
            yazilan++
        }
        val bekleyen = _state.value.seriSonuclari.size - hazir.size
        msg("$yazilan cevap dilekçesi kaydedildi." + if (bekleyen > 0) " $bekleyen dilekçe bekliyor (fark onayı ya da eksik bilgi)." else "")
    }

    // ---------- Dava klasörü ----------
    // Yeni iddia tespiti ve dilekçe kıyası kesin kurallarla (dil modeli yok); anlam karşılaştırması Claude'a bırakılır.

    private fun klasorleriKaydet(liste: List<tr.avukatasistan.dosya.DavaKlasoru>) {
        store.put(KLASORLER, tr.avukatasistan.dosya.DavaKlasoru.yaz(liste))
        _state.update { it.copy(klasorler = liste) }
    }

    private fun aktifKlasor() = _state.value.klasorler.firstOrNull { it.id == _state.value.aktifKlasorId }

    private fun klasorGuncelle(k: tr.avukatasistan.dosya.DavaKlasoru) =
        klasorleriKaydet(_state.value.klasorler.map { if (it.id == k.id) k else it })

    fun klasorOlustur(ad: String) {
        if (ad.isBlank()) return
        val k = tr.avukatasistan.dosya.DavaKlasoru(java.util.UUID.randomUUID().toString(), ad.trim(), System.currentTimeMillis())
        klasorleriKaydet(_state.value.klasorler + k)
        _state.update { it.copy(aktifKlasorId = k.id, klasorGorunum = null, bekleyenBelge = null) }
    }

    fun klasorAc(id: String) = _state.update { it.copy(aktifKlasorId = id, klasorGorunum = null, bekleyenBelge = null) }
    fun klasorKapat() = _state.update { it.copy(aktifKlasorId = null, klasorGorunum = null, bekleyenBelge = null) }
    fun klasorGorunumKapat() = _state.update { it.copy(klasorGorunum = null) }

    fun klasorSil(id: String) {
        klasorleriKaydet(_state.value.klasorler.filterNot { it.id == id })
        _state.update { it.copy(aktifKlasorId = if (it.aktifKlasorId == id) null else it.aktifKlasorId, klasorGorunum = null) }
    }

    fun klasorBelgeOku(uri: Uri) = launchTask("Belge okunuyor") {
        val l = loader.load(uri) { s -> setBusy(Busy(s)) }
        if (l.doc.text.isBlank()) throw IllegalStateException("Belgede okunabilir metin bulunamadı.")
        _state.update { it.copy(bekleyenBelge = l.name to l.doc.text) }
    }

    fun klasorBelgeVazgec() = _state.update { it.copy(bekleyenBelge = null) }

    fun klasorBelgeEkle(taraf: tr.avukatasistan.dosya.Taraf, tur: tr.avukatasistan.dosya.BelgeTuru) {
        val k = aktifKlasor() ?: return
        val (ad, metin) = _state.value.bekleyenBelge ?: return
        val b = tr.avukatasistan.dosya.KlasorBelgesi(java.util.UUID.randomUUID().toString(), ad, taraf, tur, System.currentTimeMillis(), metin)
        klasorGuncelle(k.copy(belgeler = k.belgeler + b))
        _state.update { it.copy(bekleyenBelge = null) }
        // Karşı taraftan ikinci ya da sonraki dilekçe geldiyse yeni kısımlar hemen gösterilir.
        if (taraf == tr.avukatasistan.dosya.Taraf.KARSI && k.belgeler.any { it.taraf == tr.avukatasistan.dosya.Taraf.KARSI }) klasorYeniIddialar(b.id)
    }

    fun klasorBelgeSil(belgeId: String) {
        val k = aktifKlasor() ?: return
        klasorGuncelle(k.copy(belgeler = k.belgeler.filterNot { it.id == belgeId }))
        _state.update { it.copy(klasorGorunum = null) }
    }

    fun klasorYeniIddialar(belgeId: String) {
        val k = aktifKlasor() ?: return
        val b = k.belgeler.firstOrNull { it.id == belgeId } ?: return
        val oncekiler = k.belgeler.filter { it.taraf == b.taraf && it.eklenme < b.eklenme }.map { it.metin }
        _state.update { it.copy(klasorGorunum = KlasorGorunum.YeniIddialar(belgeId, tr.avukatasistan.dosya.YeniIddia.bul(b.metin, oncekiler))) }
    }

    /** Klasörün kasası: bütün belgeler sırayla maskelenir; aynı belgelerle hep aynı etiketler çıkar (saklamaya gerek yok). */
    private fun klasorKasasi(k: tr.avukatasistan.dosya.DavaKlasoru): MaskingVault {
        val v = MaskingVault()
        k.belgeler.sortedBy { it.eklenme }.forEach { mask(it.metin, "", v) }
        return v
    }

    fun klasorDevirNotu() = launchTask("Claude devir notu hazırlanıyor") {
        val k = aktifKlasor() ?: return@launchTask
        val g = _state.value.klasorGorunum as? KlasorGorunum.YeniIddialar ?: return@launchTask
        val b = k.belgeler.first { it.id == g.belgeId }
        val not = tr.avukatasistan.dosya.KlasorDevirNotu.yaz(k, b, g.parcalar, klasorKasasi(k))
        _state.update { it.copy(klasorGorunum = g.copy(not = not)) }
        if (!not.gonderilebilir) msg("Devir notu GÖNDERİLEMEZ: ${not.sizintilar.size} olası kişisel veri bulundu.")
    }

    /** Claude'un cevabındaki etiketleri klasörün kasasıyla gerçek değerlere çevirir; kasada olmayan etiketleri de döndürür. */
    fun klasorCevabiniAc(metin: String): Pair<String, List<String>> {
        val k = aktifKlasor() ?: return metin to emptyList()
        val v = klasorKasasi(k)
        return v.unmask(metin) to PlaceholderCheck.unknown(metin, v)
    }

    fun klasorKiyasla(eskiId: String, yeniId: String) {
        val k = aktifKlasor() ?: return
        val a = k.belgeler.firstOrNull { it.id == eskiId } ?: return
        val b = k.belgeler.firstOrNull { it.id == yeniId } ?: return
        _state.update { it.copy(klasorGorunum = KlasorGorunum.Kiyas(a.ad, b.ad, tr.avukatasistan.dosya.DilekceKiyas.kiyasla(a.metin, b.metin))) }
    }

    // ---------- Yazım denetimi ----------
    // Zemberek ~1 sn'de ve ~150 MB bellekle yüklenir: yalnızca denetim sırasında tutulur, ekran kapanınca bırakılır.

    private var sozluk: tr.avukatasistan.yazim.ZemberekSozluk? = null

    /** Ana sayfadan: önce belge seçilir. */
    fun yazimAc() = _state.update { it.copy(yazim = null, screen = Screen.YAZIM) }

    fun yazimBaslat(metin: String, kaynak: String, taslagaYaz: Boolean = false) = launchTask("Yazım denetimi") { yazimHazirla(metin, kaynak, taslagaYaz) }

    private fun yazimHazirla(metin: String, kaynak: String, taslagaYaz: Boolean) {
        if (metin.isBlank()) throw IllegalStateException("Denetlenecek metin yok.")
        // Ana sayfadan belge seçilerek başlatıldıysa kapatınca ana sayfaya dönülür.
        val donus = _state.value.screen.let { if (it == Screen.YAZIM) Screen.HOME else it }
        setBusy(Busy("Türkçe sözlük yükleniyor"))
        val s = sozluk ?: tr.avukatasistan.yazim.ZemberekSozluk().also { sozluk = it }
        setBusy(Busy("Yazım denetleniyor"))
        // Belgedeki kişi, şirket ve yer adları hata sayılmasın: maskeleme motorunun bulduğu değerler özel kelime olur.
        val ozel = MaskingEngine().mask(metin).vault.originals().toSet()
        val bulgular = tr.avukatasistan.yazim.YazimDenetimi.denetle(metin, s, ozel)
        val secili = bulgular.indices.filter { bulgular[it].oneri != null }.toSet()
        _state.update { it.copy(yazim = YazimDurumu(kaynak, metin, bulgular, secili, donus = donus, taslagaYaz = taslagaYaz), screen = Screen.YAZIM) }
    }

    fun yazimDosyaSec(uri: Uri) = launchTask("Belge okunuyor") {
        val l = loader.load(uri) { s -> setBusy(Busy(s)) }
        yazimHazirla(l.doc.text, l.name, false)
    }

    fun yazimSecim(index: Int, secili: Boolean) = _state.update { st ->
        val y = st.yazim ?: return@update st
        st.copy(yazim = y.copy(secili = if (secili) y.secili + index else y.secili - index, duzeltilmis = null, uygulananlar = emptyList()))
    }

    fun yazimUygula() = _state.update { st ->
        val y = st.yazim ?: return@update st
        val secilenler = y.secili.sorted().map { y.bulgular[it] }.filter { it.oneri != null }
        st.copy(yazim = y.copy(duzeltilmis = tr.avukatasistan.yazim.YazimDenetimi.uygula(y.metin, secilenler), uygulananlar = secilenler))
    }

    /** Düzeltilmiş metni dilekçe taslağına geri yazar. */
    fun yazimTaslagaYaz() {
        val y = _state.value.yazim ?: return
        y.duzeltilmis?.let { updateDraftText(it) }
        yazimKapat()
    }

    fun yazimKapat() {
        val donus = _state.value.yazim?.donus ?: Screen.HOME
        sozluk = null
        _state.update { it.copy(yazim = null, screen = donus) }
    }

    // ---------- Genel ----------

    fun cancel() {
        llm?.cancel()
        job?.cancel()
        // Sunucu isteği sürerken iş hemen duramaz (yanıt gelince durur); kullanıcı düğmenin çalışmadığını sanmasın.
        _state.value.busy?.let { b -> setBusy(b.copy(label = "Durduruluyor… (sürmekte olan adım bitince)", cancellable = false, partial = "")) }
    }

    fun wipeEverything() {
        cancel()
        unloadModel()
        _state.value.session.vault.clear()
        // Sunucu adresi ve anahtarı müvekkil verisi değil; her silmede elle yeniden yazılmasın diye korunur.
        // Anahtar (Keystore) da silindiği için yeni anahtarla yeniden şifrelenir.
        val sunucu = store.getString(SERVER)
        val buyuk = store.getString(BUYUK)
        taslakJob?.cancel()
        store.wipeAll()
        if (!sunucu.isNullOrBlank()) store.putString(SERVER, sunucu)
        if (!buyuk.isNullOrBlank()) store.putString(BUYUK, buyuk)
        client = null
        _state.update {
            buyukAyariYansit(UiState(modelPath = it.modelPath, modelInfo = it.modelInfo, modelState = it.modelState, serverUrl = it.serverUrl, serverTokenSet = it.serverTokenSet))
        }
        msg("Tüm oturum verileri ve kasa silindi. Sunucu ayarı ve model dosyası duruyor.")
    }

    private fun setBusy(b: Busy?) = _state.update { it.copy(busy = b) }

    private fun launchTask(label: String, cancellable: Boolean = false, block: suspend () -> Unit) {
        if (_state.value.busy != null) return
        setBusy(Busy(label, cancellable = cancellable))
        job = viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) { block() }
            } catch (e: CancellationException) {
                msg("İşlem durduruldu.")
            } catch (e: Throwable) {
                // Hata mesajlarında belge içeriği yoktur (çekirdek bunu garanti eder).
                msg(
                    if (e is java.io.IOException) "Sunucu: " + BaglantiTesti.aciklama(e) + ". " + tailscaleIpucu(e) + "Ayarlar → \"Bağlantıyı sına\" ile nedenini görün."
                    else e.message ?: e.javaClass.simpleName,
                )
            } finally {
                setBusy(null)
            }
        }
    }

    /** Sunucu Tailscale ağındaysa ve bağlantı hiç kurulamadıysa en sık neden Tailscale'in kapalı olması. */
    private fun tailscaleIpucu(e: Throwable): String {
        val ag = e is java.net.UnknownHostException || e is java.net.SocketTimeoutException ||
            e is java.net.ConnectException || e is java.net.NoRouteToHostException
        val host = runCatching { java.net.URI(_state.value.serverUrl).host.orEmpty() }.getOrDefault("")
        val ts = host.endsWith(".ts.net") || Regex("^100\\.(6[4-9]|[7-9]\\d|1[01]\\d|12[0-7])\\.").containsMatchIn(host)
        return if (ag && ts) "Telefonda Tailscale uygulaması açık ve bağlı mı? " else ""
    }

    override fun onCleared() {
        llm?.close()
    }

    private companion object {
        const val SESSION = "oturum.bin"
        const val TASLAK = "taslak.bin"
        const val SERVER = "sunucu.bin"
        const val BUYUK = "buyuk-model.bin"
        const val AZAMI_KAYNAK = 4
        /** Anlamsal aramada tam metni indirilecek aday sayısı (sunucu aday başına ~3.5 sn bekliyor: 15 aday ≈ 1 dk). */
        const val ADAY_SAYISI = 15
        const val SERILER = "seriler.bin"
        const val KLASORLER = "klasorler.bin"
    }
}
