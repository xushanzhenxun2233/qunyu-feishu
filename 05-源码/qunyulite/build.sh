#!/bin/bash
set -e
: "${KS_PASS:?请先 export KS_PASS=你的签名口令}"
ROOT=$(cd "$(dirname "$0")" && pwd)
WIN_ROOT=$(cd "$(dirname "$0")" && pwd -W | tr '/' '\\')
TOOLS=${QY_TOOLS:-/f/AI/2026-12-26-11-01-03/tools}
JDK=$TOOLS/jdk17/jdk-17.0.2
BT=$TOOLS/bt34/android-14
AJ=$TOOLS/plat33/android-13/android.jar
PRJ=$ROOT
B=$PRJ/build

export JAVA_HOME=$JDK
export PATH=$JDK/bin:$PATH

rm -rf "$B/classes" "$B/dex" "$B/gen" "$B/base.apk" "$B/unsigned.apk" "$B/aligned.apk" "$B/res.zip"
mkdir -p "$B/classes" "$B/dex" "$B/gen"

echo "[1/7] aapt2 compile"
"$BT/aapt2.exe" compile --dir "$WIN_ROOT/res" -o "$WIN_ROOT/build/res.zip"

echo "[2/7] aapt2 link"
"$BT/aapt2.exe" link -o "$WIN_ROOT/build/base.apk" -I "$AJ" --manifest "$WIN_ROOT/AndroidManifest.xml" --java "$WIN_ROOT/build/gen" \
  --min-sdk-version 26 --target-sdk-version 33 --version-code 1 --version-name 1.0.0 "$B/res.zip"

echo "[3/7] javac"
SRCS=$(find "$PRJ/src" "$B/gen" -name "*.java")
"$JDK/bin/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$AJ" -d "$B/classes" $SRCS

echo "[4/7] d8"
CLASSES=$(find "$B/classes" -name "*.class")
"$JDK/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --lib "$AJ" --min-api 26 --output "$B/dex" $CLASSES

echo "[5/7] package"
python "$PRJ/add_dex.py" "$B/base.apk" "$B/dex/classes.dex" "$B/unsigned.apk" "$ROOT/../magisk/qy_lite_keepalive.sh"

echo "[6/7] zipalign"
"$BT/zipalign.exe" -f 4 "$B/unsigned.apk" "$B/aligned.apk"

echo "[7/7] sign"
if [ ! -f "$PRJ/qunyulite.jks" ]; then
  "$JDK/bin/keytool" -genkeypair -keystore "$PRJ/qunyulite.jks" -alias qunyulite -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass $KS_PASS -keypass $KS_PASS -dname "CN=QunyuFeishuPrimary,O=Qunyu,C=CN" >/dev/null 2>&1
fi
"$JDK/bin/java" -jar "$BT/lib/apksigner.jar" sign --ks "$PRJ/qunyulite.jks" --ks-pass pass:$KS_PASS \
  --key-pass pass:$KS_PASS --out "$PRJ/QunyuFeishuPrimary.apk" "$B/aligned.apk"
"$JDK/bin/java" -jar "$BT/lib/apksigner.jar" verify --print-certs "$PRJ/QunyuFeishuPrimary.apk" | head -3
ls -la "$PRJ/QunyuFeishuPrimary.apk"
echo "BUILD OK"
