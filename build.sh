#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
project_root="$PWD"
sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${sdk_root:?Set ANDROID_SDK_ROOT to your Android SDK directory}"
build_tools="$sdk_root/build-tools/36.0.0"
android_jar="$sdk_root/platforms/android-36/android.jar"
xposed_jar="${XPOSED_API_JAR:-$project_root/app/libs/api-82.jar}"
test -f "$xposed_jar" || { echo 'Set XPOSED_API_JAR to an Xposed API 82 jar.' >&2; exit 1; }
mkdir -p build/classes build/dex build/res dist
rm -rf build/classes build/dex
mkdir -p build/classes build/dex
rm -f build/classes.jar build/unsigned.apk build/aligned.apk
"$build_tools/aapt2" compile --dir app/src/main/res -o build/res/resources.zip
"$build_tools/aapt2" link -I "$android_jar" --manifest app/src/main/AndroidManifest.xml \
    -A app/src/main/assets -o build/base.apk build/res/resources.zip
find app/src/main/java -name '*.java' -print > build/sources.txt
"${JAVAC:-javac}" -encoding UTF-8 -source 8 -target 8 \
    -bootclasspath "$android_jar:$build_tools/core-lambda-stubs.jar" \
    -cp "$android_jar:$xposed_jar" -d build/classes @build/sources.txt
python3 - <<'PY'
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
with ZipFile('build/classes.jar', 'w', ZIP_DEFLATED) as z:
    for path in sorted(Path('build/classes').rglob('*.class')):
        z.write(path, path.relative_to('build/classes'))
PY
"$build_tools/d8" --min-api 36 --lib "$android_jar" --classpath "$xposed_jar" \
    --output build/dex build/classes.jar
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q "$project_root/build/unsigned.apk" classes.dex)
"$build_tools/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk
key_file="${SIGNING_KEYSTORE:-$project_root/local-debug.keystore}"
key_alias="${SIGNING_ALIAS:-locationlab}"
export LAB_KS_PASS="${LAB_KS_PASS:-android}"
if [ ! -f "$key_file" ]; then
    keytool -genkeypair -keystore "$key_file" -alias "$key_alias" \
        -storepass:env LAB_KS_PASS -keypass:env LAB_KS_PASS -keyalg RSA -keysize 3072 \
        -validity 3650 -dname 'CN=LocationLab Local Development' >/dev/null 2>&1
fi
"$build_tools/apksigner" sign --ks "$key_file" --ks-key-alias "$key_alias" \
    --ks-pass env:LAB_KS_PASS --key-pass env:LAB_KS_PASS \
    --out dist/K70-LocationLab-0.12.0-alpha.apk build/aligned.apk
"$build_tools/apksigner" verify --verbose dist/K70-LocationLab-0.12.0-alpha.apk
echo 'Built dist/K70-LocationLab-0.12.0-alpha.apk'

