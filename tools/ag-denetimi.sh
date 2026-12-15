#!/usr/bin/env bash
# Ağ/telemetri denetimi (CI'da APK derlendikten sonra çalışır).
# Amaç: uygulamada kullanıcının Kendi Yargı sunucusu dışında bir yere veri gönderebilecek
# bileşen (analitik, çökme raporu, reklam kimliği, ML Kit/Firebase günlük gönderimi) kalmadığını göstermek.
# Sonuçlar GitHub "annotation" olarak yazılır; yasak bileşen bulunursa adım başarısız olur.
set -uo pipefail
APK=$(ls app/build/outputs/apk/release/*.apk | head -1)
MAN=$(find app/build/intermediates -path '*merged_manifest*release*' -name AndroidManifest.xml | head -1)
fail=0

note() { echo "::notice title=$1::$2"; }
err() { echo "::error title=$1::$2"; fail=1; }

# 1) Birleştirilmiş manifest: izinler ve arka plan bileşenleri
perms=$(grep -o 'uses-permission[^>]*android:name="[^"]*"' "$MAN" | sed 's/.*name="//;s/"$//' | sort -u | tr '\n' ' ')
note "İzinler" "$perms"
comps=$(tr '\n' ' ' < "$MAN" | grep -oE '<(service|receiver|provider)[^>]*android:name="[^"]*"' | sed -E 's/<(service|receiver|provider).*name="([^"]*)"/\1:\2/' | sort -u | tr '\n' ' ')
note "Arka plan bileşenleri" "${comps:-yok}"
for bad in com.google.android.datatransport com.google.firebase.analytics crashlytics com.google.android.gms.measurement \
           com.google.android.gms.ads android.permission.ACCESS_FINE_LOCATION android.permission.READ_CONTACTS \
           com.google.android.gms.permission.AD_ID; do
  if grep -q "$bad" "$MAN"; then err "Yasak bileşen (manifest)" "$bad"; fi
done
for p in $perms; do
  case "$p" in
    android.permission.INTERNET|android.permission.ACCESS_NETWORK_STATE|*.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION) ;;
    *) err "Beklenmeyen izin" "$p" ;;
  esac
done

# 2) Bağımlılıklar: analitik/çökme/reklam kütüphanesi yok
deps=$(./gradlew -q :app:dependencies --configuration releaseRuntimeClasspath --no-daemon 2>/dev/null | grep -oE '[a-z0-9_.-]+:[a-z0-9_.-]+:[0-9][^ ]*' | sort -u)
for bad in firebase-analytics firebase-crashlytics play-services-measurement play-services-ads okhttp retrofit sentry appcenter; do
  if echo "$deps" | grep -q ":$bad"; then err "Yasak kütüphane" "$bad"; fi
done
note "Google/Firebase kütüphaneleri" "$(echo "$deps" | grep -E 'google|firebase' | sed -E 's/:[^:]*$//' | sort -u | tr '\n' ' ')"

note "WorkManager'ı getiren" "$(./gradlew -q :app:dependencyInsight --dependency androidx.work:work-runtime --configuration releaseRuntimeClasspath --no-daemon 2>/dev/null | grep -E '^[+\\| ]*--- ' | grep -v androidx.work | head -5 | tr '\n' ' ')"

# 3) APK içindeki sabit internet adresleri (bilgi amaçlı: kodda adres bulunması bağlanıldığı anlamına gelmez)
tmp=$(mktemp -d)
unzip -q -o "$APK" 'classes*.dex' 'lib/*' -d "$tmp" 2>/dev/null
urls=$(find "$tmp" -type f -exec strings -n 8 {} + 2>/dev/null | grep -oE 'https?://[A-Za-z0-9.-]+' | sort -u | grep -vE 'schemas\.android\.com|www\.w3\.org|ns\.adobe\.com|apache\.org|purl\.org|xml\.org|example\.(com|org)' | tr '\n' ' ')
note "APK içindeki sabit adresler" "${urls:-yok}"
rm -rf "$tmp"

if [ $fail -eq 0 ]; then note "Ağ denetimi" "Yasak bileşen, izin ya da kütüphane yok ✓"; fi
exit $fail
