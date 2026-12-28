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
API=$PRJ/lib/api102/classes.jar
export JAVA_HOME=$JDK
export PATH=$JDK/bin:$PATH

rm -rf "$B/classes" "$B/dex" "$B/gen" "$B/base.apk" "$B/unsigned.apk" "$B/aligned.apk" "$B/res.zip"
mkdir -p "$B/classes" "$B/dex" "$B/gen"

echo "[1/6] aapt2 compile"
"$BT/aapt2.exe" compile --dir "$WIN_ROOT/res" -o "$WIN_ROOT/build/res.zip"

echo "[2/6] aapt2 link"
"$BT/aapt2.exe" link -o "$WIN_ROOT/build/base.apk" -I "$AJ" --manifest "$WIN_ROOT/AndroidManifest.xml" --java "$WIN_ROOT/build/gen" \
  --min-sdk-version 26 --target-sdk-version 33 --version-code 1 --version-name 1.0.0 "$B/res.zip"

echo "[3/6] javac"
"$JDK/bin/javac" -encoding UTF-8 -source 8 -target 8 -nowarn -bootclasspath "$AJ" -cp "$API" \
  -d "$B/classes" $(find "$PRJ/src" "$B/gen" -name "*.java")

echo "[4/6] d8"
CLASSES=$(find "$B/classes" -name "*.class")
"$JDK/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --lib "$AJ" --min-api 26 \
  --output "$B/dex" $CLASSES

echo "[5/6] package"
python - "$B/base.apk" "$B/dex/classes.dex" "$PRJ/assets/xposed_init" "$PRJ/meta" "$B/unsigned.apk" <<'PY'
import sys, zipfile, os
base, dex, init, meta, out = sys.argv[1:6]
with zipfile.ZipFile(base,'r') as zin, zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED) as zout:
    for it in zin.infolist():
        if it.filename == 'classes.dex': continue
        zout.writestr(it, zin.read(it.filename))
    zout.write(dex, 'classes.dex')
    zout.write(init, 'assets/xposed_init')
    for fn in sorted(os.listdir(meta)):
        zout.write(os.path.join(meta, fn), 'META-INF/xposed/' + fn)
PY

echo "[6/6] zipalign + sign"
"$BT/zipalign.exe" -f 4 "$B/unsigned.apk" "$B/aligned.apk"
if [ ! -f "$PRJ/qykeep.jks" ]; then
  "$JDK/bin/keytool" -genkeypair -keystore "$PRJ/qykeep.jks" -alias qykeep -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass $KS_PASS -keypass $KS_PASS -dname "CN=QunyuKeep,O=Qunyu,C=CN" >/dev/null 2>&1
fi
"$JDK/bin/java" -jar "$BT/lib/apksigner.jar" sign --ks "$PRJ/qykeep.jks" --ks-pass pass:$KS_PASS \
  --key-pass pass:$KS_PASS --out "$PRJ/QunyuKeep.apk" "$B/aligned.apk"
ls -la "$PRJ/QunyuKeep.apk"
echo "BUILD OK"
