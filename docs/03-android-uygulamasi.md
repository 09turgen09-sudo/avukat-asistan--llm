# 03 – Android Uygulaması (MVP)

Tarih: 15 Aralık 2026 · Durum: İlk sürüm (PR'da)

## Ne yapar?
1. **Belge açar:** PDF, DOC, DOCX, UDF, metin ya da fotoğraf (JPG/PNG). Taranmış PDF sayfaları ve fotoğraflar telefonda OCR ile okunur (Google ML Kit, model APK'nın içinde, internete çıkmaz).
2. **Maskeler (KVKK):** Adım 2'deki çekirdekle. Avukat "Ek isimler" alanına müvekkil, karşı taraf, tanık adlarını yazarsa bunlar ve **ad/soyad parçaları** da her yerde maskelenir. İsteğe bağlı "Model ile ek kontrol" kuralların kaçırdığını arar (yalnızca maske ekler).
3. **Özetler:** Telefondaki Gemma 4 E2B yalnızca **maskeli** metni görür. Uzun belgeler 2.400 tokenlik bölümlere ayrılır, her bölüm özetlenir, sonra birleştirilir. Ekranda özet **gerçek isimlerle** gösterilir. Kısa ya da ayrıntılı (taraflar, olaylar, talepler, deliller, süreler) özet seçilebilir.
4. **Dilekçe taslağı:** 5 şablon (dava, cevap, icra takibine itiraz, istinaf, beyan/talep). Başlık (mahkeme, taraflar, T.C. no, adres, vekil) **modele hiç gitmez**, kodla yazılır. Model yalnızca maskeli bilgilerle AÇIKLAMALAR ve SONUÇ VE İSTEM bölümlerini yazar. Açık belgenin özeti dilekçeye eklenebilir. Taslak ekranda düzenlenir, kopyalanır ya da DOCX olarak kaydedilir.
5. **İçtihat arama (isteğe bağlı):** Yalnızca sizin Kendi Yargı sunucunuza, yalnızca HTTPS ile. Her sorgu göndermeden önce denetlenir; isim, T.C. no, dosya no gibi bir şey ya da açık dosyadaki bir kişinin adı/soyadı varsa **gönderilmez**. Sonuç listesinden karar metni açılabilir.

## Gizlilik önlemleri
| Önlem | Nasıl |
|---|---|
| Belge telefondan çıkmaz | LLM ve OCR cihazda. Tek ağ bağlantısı içtihat sorgusu (yukarıda). |
| Kasa ve oturum şifreli | Android Keystore'da üretilen AES-256-GCM anahtarı (donanımda, dışarı alınamaz). |
| Yedek kapalı | `allowBackup=false`, bulut yedeği ve cihaz aktarımı kuralları her şeyi dışlar. |
| Ekran görüntüsü kapalı | `FLAG_SECURE`: ekran görüntüsü, kayıt ve son uygulamalar önizlemesi engelli. |
| Analitik yok | Hiçbir analitik/çökme raporu kütüphanesi yok. ML Kit'in Google'a istatistik gönderen bileşeni (datatransport) manifestten çıkarıldı. |
| Ağ sınırı | Şifresiz (http) bağlantı yasak, yalnızca sistem sertifikaları, yönlendirme izlenmez, kullanıcıdan gelen sunucu adresi dışında hiçbir adrese gidilmez. |
| Pano | Kopyalanan metin Android 13+ "hassas" işaretlenir (pano önizlemesinde görünmez). |
| Tek tuşla silme | Ayarlar → "Tüm verileri sil": oturum, kasa, seri davalar, dava klasörleri ve Keystore anahtarı silinir. Kendi Yargı sunucu adresi ve anahtarı korunur (yeni anahtarla yeniden şifrelenir). |

## Kurulum (A33)
1. **APK:** GitHub'da PR'ın "Derleme ve test" işinde `avukat-asistan-apk` dosyası çıkar (Actions → ilgili çalışma → Artifacts). Ya da Android Studio ile: `./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
2. **Yükleme:** `adb install -r app-release.apk` (ya da dosyayı telefona atıp açın; "bilinmeyen kaynak" izni gerekir).
3. **Model:** `gemma-4-E2B-it.litertlm` dosyasını (Adım 1'de kullanılan dosya) telefona koyun:
   ```
   adb shell mkdir -p /sdcard/Android/data/tr.avukatasistan.app/files/models
   adb push gemma-4-E2B-it.litertlm /sdcard/Android/data/tr.avukatasistan.app/files/models/
   ```
   Uygulamada Ayarlar → "Yenile". (Alternatif: "Model dosyası seç" ile telefondaki dosyayı içeri kopyalama.)
4. İlk işte model belleğe yüklenir (10-20 sn). Sonra uygulama açık kaldıkça yüklü kalır.

## Beklenen süreler (A33, CPU; Adım 1 ölçümleri)
- 1 sayfalık belge özeti: ~40-80 sn. 10 sayfa: ~5-8 dk (bölüm bölüm ilerleme gösterilir, istenirse durdurulur).
- Dilekçe taslağı (~600-900 token): ~1,5-3 dk.
- İş sürerken ekran açık tutulur. Uygulamadan çıkılırsa Android işi durdurabilir (sonraki sürümde arka plan servisi).

## Kod yapısı
```
core/                       (saf Kotlin, bilgisayarda test edilir)
  workflow/  Summarizer (bölümle-özetle-birleştir), Prompts, PlaceholderCheck
  draft/     PetitionTemplates (5 şablon), PetitionDrafter
  export/    DocxWriter (yazar bilgisi yazmaz)
  net/       KendiYargiClient (MCP, HTTPS, OutboundGuard), küçük JSON okuyucu
app/                        (Android, Jetpack Compose)
  llm/       LiteRtLlm (Gemma 4 E2B, CPU 4 iş parçacığı, 4.096 bağlam), ModelManager
  docs/      AndroidPdfExtractor (pdfbox-android), Ocr (ML Kit), DocumentLoader
  security/  SecureStore (Android Keystore)
  ui/        AppViewModel, ekranlar
```
Bağımlılıklar: LiteRT-LM 0.20.1, pdfbox-android 2.0.27.0, ML Kit text-recognition 16.0.1 (gömülü model), AndroidX/Compose. Hedef Android 9+ (minSdk 28), yalnızca arm64.

## Bilinen sınırlar / sonraki adımlar
- **Telefonda gerçek deneme yapılmadı** (bulut ortamında telefon yok). APK GitHub'da derleniyor; A33'te açılış, OCR ve model hızı Adım 4'te denenecek.
- UDF gerçek UYAP dosyasıyla denenmedi (kullanıcı kararı: sonra). UDF olarak **kaydetme** yok; DOCX kaydedilip UYAP Editör'de açılabilir.
- Uzun işler için arka plan servisi yok (ekran açık tutuluyor).
- Model "Ek kontrol" ve özet uzun belgelerde yavaş; sayfa sayısı arttıkça süre doğrusal artar.
- Model kanun maddesi uydurabilir: maddeli taslaklarda uyarı gösterilir, kontrol avukatta.
- Release APK, kişisel kullanım için hata ayıklama anahtarıyla imzalı (debuggable değil). Mağazaya çıkılacaksa gerçek imza gerekir.
