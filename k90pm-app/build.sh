#!/usr/bin/env bash
# Build k90pm-app APK with raw Android build-tools (no Gradle).
# Requires ANDROID_SDK_ROOT (platforms/android-36 + build-tools/android-37.0)
# and Shizuku api/provider AAR extracted jars via SHIZUKU_API_JAR/SHIZUKU_PROVIDER_JAR.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-/h/shuaji/.work/build/sdk}"
BT="$SDK/build-tools/android-37.0"
PLATFORM="$SDK/platforms/android-36/android.jar"
API_JAR="${SHIZUKU_API_JAR:-/h/shuaji/.work/build/api/classes.jar}"
PROV_JAR="${SHIZUKU_PROVIDER_JAR:-/h/shuaji/.work/build/provider/classes.jar}"
AIDL_JAR="${SHIZUKU_AIDL_JAR:-/h/shuaji/.work/build/aidl_aar/classes.jar}"
SHARED_JAR="${SHIZUKU_SHARED_JAR:-/h/shuaji/.work/build/shared_aar/classes.jar}"

OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$OUT/dep_api" "$OUT/dep_provider"

"$BT/aapt2.exe" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2.exe" link -o "$OUT/base.apk" -I "$PLATFORM" \
    --manifest AndroidManifest.xml --java "$OUT/gen" -A assets "$OUT/res.zip" \
    --min-sdk-version 31 --target-sdk-version 36 --version-code 1 --version-name 1.0
AIDL_DIR="$(cygpath -w "$(pwd)/aidl")"
"$BT/aidl.exe" -I "$AIDL_DIR" -o "$(cygpath -w "$(pwd)/$OUT/gen")" "$AIDL_DIR\\com\\k90pm\\temproot\\IRootService.aidl"

(cd "$OUT/dep_api" && unzip -q -o "$API_JAR")
(cd "$OUT/dep_provider" && unzip -q -o "$PROV_JAR")

find src "$OUT/gen" "$OUT/dep_api" "$OUT/dep_provider" -name '*.java' > "$OUT/sources.txt"
PLATFORM_W="$(cygpath -w "$PLATFORM")"
API_W="$(cygpath -w "$API_JAR")"
PROV_W="$(cygpath -w "$PROV_JAR")"
BT_W="$(cygpath -w "$BT")"
AIDL_W="$(cygpath -w "$AIDL_JAR")"
SHARED_W="$(cygpath -w "$SHARED_JAR")"
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
    -bootclasspath "$PLATFORM_W;$BT_W\\core-lambda-stubs.jar" -classpath "$PLATFORM_W;$API_W;$PROV_W;$AIDL_W;$SHARED_W" \
    -d "$OUT/classes" @"$OUT/sources.txt"
(cd "$OUT/classes" && jar cf ../app_classes.jar .)

java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release \
    --lib "$PLATFORM" --min-api 31 --output "$OUT/dex" \
    "$OUT/app_classes.jar" "$API_JAR" "$PROV_JAR" "$AIDL_JAR" "$SHARED_JAR"

python - "$OUT/base.apk" "$OUT/dex/classes.dex" <<'PY'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
PY

"$BT/zipalign.exe" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
if [ ! -f debug.keystore ]; then
    keytool -genkeypair -keystore debug.keystore -alias k90pm -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass android -keypass android \
        -dname "CN=K90PM,O=Local,C=CN" >/dev/null 2>&1
fi
java -jar "$BT/lib/apksigner.jar" sign --ks debug.keystore --ks-pass pass:android \
    --key-pass pass:android --out k90pm-root.apk "$OUT/aligned.apk"
ls -la k90pm-root.apk
