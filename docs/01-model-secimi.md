# 01 – Model ve Çalıştırıcı Seçimi (Karar Notu)

Tarih: 15 Aralık 2026 · Durum: Öneri (kullanıcı onayı bekleniyor) · Rev. 4: A33 üzerinde gerçek hız ölçümü eklendi

## Bağlam ve kısıtlar
- Hedef cihaz: **Samsung Galaxy A33 5G** – Exynos 1280 (5 nm; 2× Cortex-A78 2,4 GHz + 6× A55), Mali-G68 MP4 GPU, **6 GB RAM** (~5,3 GB kullanılabilir), cihazda kurulu sürüm **Android 14** (Android 16'ya kadar güncellenebilir), güncelleme desteği 2027'ye kadar.
- Yedek/test cihazı: Samsung Galaxy M31s – Exynos 9611, Mali-G72 MP3, 6 GB. Android'in kendisi ve açık uygulamalar 2,5–3,5 GB kullanır; modele pratikte **~2–2,5 GB** kalır.
- Görevler: Türkçe hukuki belge özetleme, KVKK maskelemeye yardım, dilekçe taslağı.
- **Öncelik: veri sızıntısı olmaması.** İnternet yalnızca kullanıcının kendi sunucusuna (Kendi Yargı MCP), yalnızca maskelenmiş metinle.
- Lisans ticari/mesleki kullanıma uygun olmalı.

## Karar (özet)
| | Seçim |
|---|---|
| **Ana model** | **Gemma 4 E2B** (instruction-tuned, int4, `gemma-4-E2B-it.litertlm`, 2,58 GB) |
| **Hedef telefon** | **Galaxy A33 5G** (M31s'ten ~1,5–2 kat hızlı, güncel güvenlik yamaları) |
| **Çalıştırıcı** | **LiteRT-LM** (v0.20.x); A33'te okuma GPU'da, yazma CPU'da daha hızlı (ölçüm aşağıda) |
| **E4B** | **Kullanılmayacak** (A33 6 GB; bellek sınırda) |
| **İkinci çalıştırıcı (opsiyonel)** | llama.cpp (GGUF) – Türkçe/hukuk ince ayarlı modelleri denemek için |
| **Uzun/ağır işler** | **Her şey telefonda** (kullanıcı kararı, 15.12.2026). Hiçbir LLM işi için metin cihazdan çıkmaz |
| **Maskeleme** | LLM'e güvenilmez: önce kural tabanlı (regex + sözlük) maskeleme cihazda, LLM yalnızca ikinci kontrol (Adım 2) |

## Galaxy A33 5G ile M31s karşılaştırması
| | Galaxy A33 5G | Galaxy M31s |
|---|---|---|
| İşlemci | Exynos 1280, 5 nm, 2× Cortex-A78 | Exynos 9611, 10 nm, 4× Cortex-A73 |
| GPU | Mali-G68 MP4 (2022) | Mali-G72 MP3 (2018) |
| Android | 14 kurulu (16'ya güncellenebilir), destek 2027'ye kadar | 12, güvenlik güncellemeleri bitmiş |
| E2B yazma hızı | **7,1–8,3 token/sn (ölçüldü, CPU)** | ~4–6 token/sn |
| 5 sayfa (2.593 token) okuyup 256 token özet | **~70–80 sn (ölçüldü)** | ~1–1,5 dk |
| 1–2 sayfa dilekçe taslağı (tahmin) | **~1,5–2 dk** | ~2,5–3 dk |

Tahmin dayanağı: Exynos 2200'lü Galaxy S23 FE'de llama.cpp ile Gemma 4 E2B ~11 token/sn (XDA ölçümü); Raspberry Pi 5'te LiteRT-LM CPU ile 7,6 token/sn. A33 bu ikisinin altında, M31s'in üstünde. Gerçek değerler Adım 3'te ölçülecek.

**KVKK açısından da A33 tercih edilmeli:** güvenlik güncellemesi alan bir telefon, avukatlık belgeleri için zorunlu sayılmalı. Güncelleme almayan M31s'te gerçek müvekkil belgesi işlenmemeli; yalnızca sahte belgelerle test cihazı olarak kullanılabilir.

**RAM:** A33 6 GB (kullanıcı teyit etti), bu yüzden model kesin olarak **Gemma 4 E2B**; E4B denenmeyecek.

## A33 gerçek ölçüm (15.12.2026)
Koşullar: Galaxy A33 5G (SM-A336E), Android 14; model `gemma-4-E2B-it.litertlm` (2,48 GB); LiteRT-LM v0.20.1 C API ile NDK'da derlenen küçük test programı. Girdi: **uydurma** Türkçe dilekçe, 2.593 token; görev "10 maddede özetle"; çıktı 256 token; her arka uç 2 kez.

| | CPU | GPU (Mali-G68, OpenCL) |
|---|---|---|
| Okuma (prefill) | 68,5–69,6 token/sn | **129,6–138,4 token/sn** |
| Yazma (decode) | **7,1–8,3 token/sn** | 4,4 token/sn |
| İlk kelimeye kadar | 37–38 sn | **19–20 sn** |
| Toplam süre | 70–75 sn | 78–79 sn |
| Tepe bellek | ~1,9 GB | ~2,2–2,3 GB |
| Model yükleme | 5,7 sn ilk, 0,6 sn sonra | 60 sn ilk (GPU derleme), ~6 sn sonra |

Sonuçlar:
- Model A33'te **çalışıyor ve çökmedi**; Türkçe özet yapılandırılmış ve tutarlıydı.
- Kısa cevaplı işler (maskeleme kontrolü, kısa özet): GPU. Uzun metin üretimi (dilekçe): CPU. Uygulama işe göre arka uç seçmeli.
- Boşta ~2,3 GB RAM vardı; arka planda ağır uygulama varken sistem uygulamayı kapatabilir. Uygulama ön planda çalışmalı.
- **Bağlam sınırı 4.096 token** (bu model dosyasında). ~5.400 tokenlik metin reddedildi → uzun evraklar parçalara bölünüp özetlenecek (Adım 2–3).
- Google'ın hazır Android test programı (v0.11.0) Gemma 4 dosyasını açamadı; güncel sürümde Android GPU hızlandırıcısı ayrı yayımlanmamış, test eski hızlandırıcı ile yapıldı ("kv_cache" uyarıları). GPU yazma hızı gerçek uygulamada daha iyi olabilir; Adım 3'te tekrar ölçülecek.

## Ek: Galaxy M31s ayrıntıları (yedek cihaz)
- **Bellek:** E2B CPU'da ~1,7 GB tepe bellek kullanır (S26 Ultra ölçümü). One UI 4 + arka plan uygulamaları ~3–3,5 GB kullandığı için sığar, ama uygulama çalışırken başka ağır uygulama açık olmamalı. E4B (CPU'da ~3,3 GB) arka plan öldürmelerine yol açar.
- **Hız (tahmin):** Resmi M31s ölçümü yok. En yakın referans Raspberry Pi 5 (4× Cortex-A76): E2B CPU'da 133 token/sn okuma, 7,6 token/sn yazma. M31s'in A73 çekirdekleri daha yavaş olduğundan **~60–90 token/sn okuma, ~4–6 token/sn yazma** bekliyoruz. Pratikte:
  - 1 sayfalık metni maskeleme kontrolü / kısa özet: ~20–40 sn
  - 5–6 sayfalık (≈3.000 token) dilekçeyi okuyup 1 paragraf özet: **~1–1,5 dk**
  - 1–2 sayfalık yeni dilekçe taslağı (≈800 token): **~2,5–3 dk**
- **GPU (Mali-G72 MP3):** 2018 dönemi, 3 çekirdekli zayıf bir GPU. LiteRT-LM GPU arka ucu çalışabilir ama CPU'dan belirgin hızlı olacağı garanti değil. Adım 3'te cihazda ölçülüp hızlı olan seçilecek.
- **NPU yok**, Gemini Nano / AICore bu cihazda yok.
- **Daha küçük model?** 1B sınıfı modeller (Gemma 3 1B, Qwen3.5-0.8B) 2–3 kat hızlı olur ama Türkçe hukuk metninde kalite belirgin düşer. Hukuki iş için önerilmez; yalnızca "hızlı mod" (ör. belge türü sınıflandırma) için değerlendirilebilir.
- **Sonuç:** M31s'te E2B ile her şey cihazda yapılabilir, ama **yavaş**. Kısa işler (maskeleme kontrolü, kısa özet, şablon doldurma) için uygun; uzun özet ve tam dilekçe üretimi için bekleme 1–3 dk.

## Hibrit seçenek (değerlendirildi, kullanıcı tarafından reddedildi)
Kullanıcı kararı: **tüm LLM işleri telefonda** yapılacak; uzun özet ve dilekçe için 1–2 dk bekleme kabul edildi. Kendi Yargı MCP bağlantısı yalnızca içtihat/mevzuat araması için (maskelenmiş sorgu ile) kullanılacak. Aşağıdaki seçenek kayıt için duruyor:

Kullanıcı kendi sunucusuna bağlantıya izin veriyor. Bu durumda:
1. Belge telefonda açılır, **maskeleme her zaman telefonda** yapılır (kural tabanlı, hızlı, LLM'siz çalışabilir).
2. Kısa işler telefondaki E2B ile yapılır.
3. Uzun özet / dilekçe üretimi için **yalnızca maskelenmiş metin** kullanıcının kendi sunucusunda çalışan açık modele (ör. Gemma 4 26B/31B) gönderilir; sonuç telefona döner, maskeler telefonda geri açılır.
4. Hiçbir aşamada üçüncü taraf bulut LLM kullanılmaz.

## Aday modeller
| Model | Boyut (4-bit dosya) | 6 GB'a sığar mı | Türkçe | Lisans | Not |
|---|---|---|---|---|---|
| **Gemma 4 E2B** | 2,58 GB | ✅ Rahat (GPU'da ~0,7 GB, CPU'da ~1,7 GB tepe bellek) | İyi (140+ dilde eğitim, MMMLU %67,4) | **Apache 2.0** | 128K bağlam; görsel/ses girişi de var (taranmış belge fotoğrafı için ileride faydalı) |
| Gemma 4 E4B | 3,65 GB | ⚠️ Sınırda (CPU'da ~3,3 GB tepe) | Daha iyi (MMMLU %76,6) | Apache 2.0 | Kalite daha yüksek ama 6 GB'ta uygulama kapanma riski |
| Qwen3.5-4B | ~2,7 GB (Q4) | ⚠️ Sınırda | İyi (201 dil) | Apache 2.0 | "Düşünme" modu varsayılan açık, yavaşlatır; yalnızca llama.cpp |
| Mecellem-Qwen3-4B-TR (NewMind AI) | ~2,5 GB (Q4) | ⚠️ Sınırda | Türkçe **hukuk** (Yargıtay, Danıştay, YÖKTEZ) ile ek eğitim | Apache 2.0 | Sohbet/talimat modeli değil, sürekli ön-eğitim; dilekçe için ayrıca ince ayar gerekebilir. İleride değerlendirilecek |
| Turkish-Gemma-4b-T1 (YTÜ Cosmos) | ~2,5 GB (Q4) | ⚠️ Sınırda | Türkçe ince ayarlı | Gemma (Gemma 3 lisansı) | Gemma 3 tabanlı, kısıtlı lisans |
| Llama 3.2 3B / Phi-4-mini | ~2,0–2,4 GB | ⚠️ | Zayıf–orta | Llama lisansı / MIT | Türkçe'de Gemma'nın gerisinde |

Neden Gemma 4 E2B: 6 GB'ta güvenle çalışan en güçlü çok dilli model; Apache 2.0 (Gemma 3'ün kısıtlı lisansı kalktı); Google'ın kendi çalıştırıcısında resmi ve optimize destekli. Üst seviye telefonda (S26 Ultra) GPU ile ~52 token/sn; M31s'te CPU ile ~4–6 token/sn beklenir (yukarıya bakın).

## Aday çalıştırıcılar
| Çalıştırıcı | Durum | Hızlandırma | Format | Değerlendirme |
|---|---|---|---|---|
| **LiteRT-LM** | Google'ın güncel, üretim hedefli LLM motoru (MediaPipe LLM'in yerini aldı) | CPU, GPU, NPU (Qualcomm, MediaTek, Tensor, Exynos) | .litertlm | **Seçildi.** Gemma 4 için resmi, en düşük bellek |
| llama.cpp | Olgun, açık kaynak (MIT) | CPU, Vulkan/OpenCL (GPU desteği değişken) | GGUF | Her modeli çalıştırır; Türkçe ince ayarlı modeller için yedek |
| MediaPipe LLM Inference | "Deneysel", LiteRT-LM'e devredildi | – | .task | Yeni projede kullanılmamalı |
| MLC LLM | Çalışıyor | GPU (Vulkan) | Derlenmiş | Derleme zahmetli, ek fayda yok |
| ML Kit Prompt API / AICore (Gemini Nano) | Yalnızca belirli cihazlar | NPU | Sistem modeli | Model ve güncellemeler Google'ın kontrolünde; cihaz bağımlı. Tercih edilmedi |

## Veri sızıntısına karşı kurallar (bu adımda alınan kararlar)
1. Çıkarım (inference) **tamamen cihazda**; belge metni hiçbir bulut LLM'ine gitmez.
2. Model dosyası bir kez indirilir: tercihen kullanıcının kendi sunucusundan veya USB ile; doğrulama için SHA-256 kontrolü.
3. Uygulamada analitik/telemetri/çökme raporu SDK'sı **yok**. Google AI Edge Gallery gibi hazır demo uygulamalar gerçek belgelerle kullanılmamalı.
4. Ağ erişimi yalnızca Kendi Yargı MCP sunucusunun alan adına (Network Security Config + sertifika sabitleme), yalnızca maskelenmiş metinle (Adım 2–3).
5. Belgeler uygulamanın şifreli özel depolamasında tutulur, yedeklemeye (Android Auto Backup) dahil edilmez.

## Riskler ve açık sorular
- A33 hızı ölçüldü (yukarıda); M31s değerleri hâlâ tahmin.
- Uzun işlemlerde telefon ısınabilir ve pil tüketimi artar; işlemler arka planda bildirimle çalıştırılmalı.
- Uzun belgeler: 128K bağlam teoride var, ama 6 GB'ta pratik sınır ~4–8K token. Uzun dilekçe/kararlar parça parça özetlenecek (map-reduce).
- 2B model hukuki muhakemede hata yapabilir: çıktılar taslaktır, avukat kontrolü şarttır; atıf/içtihat doğrulaması Kendi Yargı MCP ile yapılır.
- Türkçe hukuk kalitesi sahte örnek belgelerle Adım 4'te ölçülecek; yetersizse Mecellem veya Gemma 4 E2B'ye LoRA ince ayarı değerlendirilecek.

## Kaynaklar
- Gemma 4 – LiteRT-LM model sayfası (boyutlar, hız, bellek, lisans): https://developers.google.com/edge/litert-lm/models/gemma-4
- Gemma 4 model kartı (dil, bağlam, MMMLU): https://ai.google.dev/gemma/docs/core/model_card_4?hl=tr
- Gemma (Wikipedia – çıkış tarihi, Apache 2.0): https://en.wikipedia.org/wiki/Gemma_(language_model)
- Qwen3.5-4B: https://huggingface.co/Qwen/Qwen3.5-4B
- Mecellem-Qwen3-4B-TR: https://huggingface.co/newmindai/Mecellem-Qwen3-4B-TR
- Turkish-Gemma-4b-T1-Scout: https://huggingface.co/ytu-ce-cosmos/Turkish-Gemma-4b-T1-Scout
- TurkBench (Türkçe model karşılaştırması): https://arxiv.org/html/2601.07020v2
- Çalıştırıcı karşılaştırması 2026: https://appscale.blog/en/blog/on-device-ai-frameworks-compared-llamacpp-mlc-onnx-mediapipe-coreml-2026
- Küçük model bellek tablosu: https://ailocalcheck.com/guides/best-small-llm
- Gemma 4 E2B LiteRT-LM sürümleri ve cihaz ölçümleri (Raspberry Pi 5 dahil): https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm
- Galaxy A33 5G özellikleri: https://en.wikipedia.org/wiki/Samsung_Galaxy_A33_5G
- Eski Galaxy'de Gemma 4 E2B ölçümü (XDA): https://www.xda-developers.com/tried-old-samsung-galaxy-local-llm-hosting-machine-worked-better-expected/
- LiteRT-LM genel bakış: https://developers.google.com/edge/litert-lm/overview
