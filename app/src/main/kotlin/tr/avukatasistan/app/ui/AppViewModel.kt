package tr.avukatasistan.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import tr.avukatasistan.net.KendiYargiClient
import tr.avukatasistan.net.SunucuAdresi
import tr.avukatasistan.net.ServerConfig
import tr.avukatasistan.workflow.ChatPrompt
import tr.avukatasistan.workflow.PlaceholderCheck
import tr.avukatasistan.workflow.Summarizer
import tr.avukatasistan.workflow.SummaryStyle
import java.util.concurrent.CancellationException

enum class Screen { HOME, DOCUMENT, SUMMARY, CHAT, DRAFT, CASELAW, SETTINGS }

/** Sohbet mesajı. Metin MASKELİ saklanır; ekranda kasa ile açılır. */
data class ChatMsg(val fromUser: Boolean, val masked: String)

enum class ModelState { NONE, NOT_LOADED, LOADING, READY, ERROR }

data class Busy(val label: String, val step: Int = 0, val total: Int = 0, val partial: String = "", val cancellable: Boolean = false)

data class UiState(
    val screen: Screen = Screen.HOME,
    val modelState: ModelState = ModelState.NONE,
    val modelPath: String? = null,
    val modelInfo: String = "",
    val useGpu: Boolean = false,
    val session: Session = Session(),
    val maskCounts: Map<EntityType, Int> = emptyMap(),
    val busy: Busy? = null,
    val message: String? = null,
    val draft: PetitionDraft? = null,
    val serverUrl: String = "",
    val serverTokenSet: Boolean = false,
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
            _state.update {
                it.copy(
                    session = s ?: Session(),
                    serverUrl = server?.getOrNull(0).orEmpty(),
                    serverTokenSet = !server?.getOrNull(1).isNullOrBlank(),
                )
            }
        }
    }

    fun go(screen: Screen) = _state.update { it.copy(screen = screen, message = null) }

    /** Yeni belge ekranından "Claude ile hazırla": özet ekranına geçer ve ürünü önceden seçer. */
    fun prepareForClaude(templateId: String) = _state.update { it.copy(handoffTemplateId = templateId, screen = Screen.SUMMARY, message = null) }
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
        setSession(s.copy(extraNames = extraNames, maskedText = result.maskedText, summaryMasked = "", devirNotu = "", vault = vault), result)
        _state.update { it.copy(devir = null) }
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
        val summary = Summarizer(m).summarize(s.maskedText, style) { p ->
            setBusy(Busy(p.label, p.step, p.total, s.vault.unmask(p.partial), cancellable = true))
        }
        val unknown = PlaceholderCheck.problems(summary, s.vault)
        setSession(s.copy(summaryMasked = summary), null)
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
    ) = launchTask("Claude devir notu hazırlanıyor", cancellable = true) {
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
            OnTarama.ekle(n, OnTarama.calistir(sorgular) { q -> c.kararAra(q, vault = s.vault) }, s.vault)
        }
        _state.update { it.copy(devir = not) }
        setSession(_state.value.session.copy(devirNotu = if (not.gonderilebilir) not.metin else ""), null)
        when {
            !not.gonderilebilir -> msg("Devir notu GÖNDERİLEMEZ: ${not.sizintilar.size} olası kişisel veri bulundu. Ek isimleri girip yeniden maskeleyin.")
            not.uyarilar.isNotEmpty() -> msg("Not hazır. Kontrol edin: ${not.uyarilar.joinToString("; ")}")
        }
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
        _state.update { it.copy(session = Session(), maskCounts = emptyMap(), draft = null, search = null, decisionText = null, devir = null, chat = emptyList()) }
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
        // Kasa yeni etiketler aldıysa şifreli olarak kaydet.
        store.put(SESSION, _state.value.session.serialize())
    }

    fun updateDraftText(text: String) = _state.update { it.copy(draft = it.draft?.copy(text = text)) }


    // ---------- Sohbet (telefondaki model) ----------

    /**
     * Gemma'ya soru sorar. Soru modele gitmeden önce oturumun kasasıyla maskelenir; bağlam olarak açık belgenin
     * maskeli özeti (yoksa maskeli metnin başı) verilir. Hiçbir şey ağa çıkmaz.
     */
    fun chatSend(text: String, useDocument: Boolean) {
        if (text.isBlank()) return
        launchTask("Gemma yazıyor", cancellable = true) {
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
                val prompt = ChatPrompt.build(context, s.docName.takeIf { useDocument && s.hasDocument }, history.map { it.fromUser to it.masked }, maskedQ)
                val answer = m.generate(prompt, 700) { partial -> _state.update { it.copy(chatStreaming = vault.unmask(partial)) } }.trim()
                _state.update { it.copy(chat = it.chat + ChatMsg(false, answer)) }
                if (s.hasDocument) store.put(SESSION, _state.value.session.serialize())
            } finally {
                _state.update { it.copy(chatStreaming = null) }
            }
        }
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

    /** Sorgu gönderilmeden önceki denetim sonucu (null = temiz). */
    fun checkQuery(q: String): String? = OutboundGuard().check(q, _state.value.session.vault)
        .takeIf { it.isNotEmpty() }?.joinToString(prefix = "Sorguda kişisel veri olabilir: ") { "${it.reason}: ${it.sample}" }

    fun search(q: String, mahkeme: String) = launchTask("Kendi sunucunuzda aranıyor") {
        try {
            val r = client().kararAra(q, mahkeme, 1, _state.value.session.vault)
            _state.update { it.copy(search = r, decisionText = null) }
        } catch (e: BlockedQueryException) {
            msg("Sorgu GÖNDERİLMEDİ: kişisel veri içeriyor (" + e.leaks.joinToString { "${it.reason}: ${it.sample}" } + "). Sorgudan isim, numara ve adresleri çıkarın.")
        }
    }

    fun openDecision(id: String) = launchTask("Karar metni getiriliyor") {
        val t = client().kararGetir(id)
        _state.update { it.copy(decisionText = t) }
    }

    fun closeDecision() = _state.update { it.copy(decisionText = null) }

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

    // ---------- Genel ----------

    fun cancel() {
        llm?.cancel()
        job?.cancel()
    }

    fun wipeEverything() {
        cancel()
        unloadModel()
        _state.value.session.vault.clear()
        store.wipeAll()
        client = null
        _state.update { UiState(modelPath = it.modelPath, modelInfo = it.modelInfo, modelState = it.modelState) }
        msg("Tüm oturum verileri, kasa ve sunucu ayarı silindi. (Model dosyası duruyor.)")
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
                    if (e is java.io.IOException) "Sunucu: " + BaglantiTesti.aciklama(e) + ". Ayarlar → \"Bağlantıyı sına\" ile nedenini görün."
                    else e.message ?: e.javaClass.simpleName,
                )
            } finally {
                setBusy(null)
            }
        }
    }

    override fun onCleared() {
        llm?.close()
    }

    private companion object {
        const val SESSION = "oturum.bin"
        const val SERVER = "sunucu.bin"
    }
}
