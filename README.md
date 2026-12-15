# Avukat Asistanı (Cihaz İçi LLM)

Android telefonda (hedef: Galaxy A33 5G, 6 GB RAM) cihaz içinde çalışan hukuk asistanı: belge özetleme, KVKK maskeleme, dilekçe taslağı. PDF, DOC/DOCX ve UDF (UYAP) belgeleri.

**İlke:** Veri sızıntısı yok. Belgeler cihazda işlenir; dışarıya yalnızca maskelenmiş metin ve yalnızca kullanıcının kendi sunucusuna (Kendi Yargı MCP) gider.

## Yol haritası
1. Model ve çalıştırıcı seçimi → [docs/01-model-secimi.md](docs/01-model-secimi.md)
2. KVKK maskeleme çekirdeği + PDF/DOCX/UDF okuma → [docs/02-maskeleme-cekirdegi.md](docs/02-maskeleme-cekirdegi.md)
3. Android uygulaması (MVP) → [docs/03-android-uygulamasi.md](docs/03-android-uygulamasi.md)
4. Test ve güvenlik kontrolü

## Derleme ve test
```
./gradlew test                    # çekirdek testleri (Android SDK gerekmez)
./gradlew :app:assembleRelease    # APK (Android SDK gerekir; Android Studio ile gelir)
```
JDK 17+ gerekir. Testler yalnızca uydurma veri kullanır. Her gönderimde GitHub Actions testleri çalıştırır ve APK'yı derler (Actions → Artifacts → `avukat-asistan-apk`).
