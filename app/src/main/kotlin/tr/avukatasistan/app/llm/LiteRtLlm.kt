package tr.avukatasistan.app.llm

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import tr.avukatasistan.llm.LocalLlm
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch

/**
 * Gemma 4 E2B'yi LiteRT-LM ile telefonda çalıştırır. Ağ kullanmaz.
 *
 * A33 ölçümü (docs/01): CPU'da ön okuma ~69 token/sn, yazma 7-8 token/sn, en fazla ~1,9 GB bellek.
 * Bağlam 4.096 token; uzun belgeler çekirdekteki TextChunker ile bölünür.
 * Her [generate] çağrısı yeni ve boş bir sohbetle başlar (önceki istem hatırlanmaz).
 */
class LiteRtLlm(
    private val modelPath: String,
    private val cacheDir: String,
    private val useGpu: Boolean = false,
) : LocalLlm, AutoCloseable {
    private var engine: Engine? = null
    @Volatile private var active: Conversation? = null
    @Volatile private var cancelled = false

    /** Modeli belleğe yükler (A33'te 10-20 sn sürebilir). Arka planda çağrılmalı. */
    fun load() {
        if (engine != null) return
        Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
        val e = Engine(
            EngineConfig(
                modelPath = modelPath,
                backend = if (useGpu) Backend.GPU() else Backend.CPU(threadCount = 4),
                maxNumTokens = 4096,
                cacheDir = cacheDir,
            ),
        )
        e.initialize()
        engine = e
    }

    val isLoaded: Boolean get() = engine != null

    override fun generate(prompt: String): String = generate(prompt, null) {}

    override fun generate(prompt: String, maxOutputTokens: Int?, onPartial: (String) -> Unit): String {
        val e = engine ?: throw IllegalStateException("Model yüklenmedi")
        cancelled = false
        val config = ConversationConfig(
            // Hukuki metinde tutarlılık için düşük sıcaklık.
            samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.3),
            maxOutputToken = maxOutputTokens,
        )
        e.createConversation(config).use { conv ->
            active = conv
            val sb = StringBuilder()
            val done = CountDownLatch(1)
            var error: Throwable? = null
            conv.sendMessageAsync(
                Message.user(prompt),
                object : MessageCallback {
                    override fun onMessage(message: Message) {
                        sb.append(message.toString())
                        onPartial(sb.toString())
                    }
                    override fun onDone() = done.countDown()
                    override fun onError(throwable: Throwable) {
                        error = throwable
                        done.countDown()
                    }
                },
            )
            done.await()
            active = null
            if (cancelled) throw CancellationException("İşlem durduruldu")
            error?.let { throw IllegalStateException("Model hatası: ${it.message}", it) }
            return sb.toString()
        }
    }

    /** Süren üretimi durdurur. */
    fun cancel() {
        cancelled = true
        runCatching { active?.cancelProcess() }
    }

    override fun close() {
        cancel()
        engine?.close()
        engine = null
    }
}
