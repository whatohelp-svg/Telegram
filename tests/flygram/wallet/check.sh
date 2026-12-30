#!/bin/bash
# Isolated emulator only. A disposable signing identity pairs instrumentation and a test copy.
set -euo pipefail
app=$(cat package.id)
sdk=$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -type d -name '[0-9]*'|sort -V|tail -1)
android=$(find "$ANDROID_HOME/platforms" -name android.jar|sort -V|tail -1)
mkdir -p probe/classes probe/screens
cd probe
cat >AndroidManifest.xml <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.flygram.walletcheck">
<uses-sdk android:minSdkVersion="28" android:targetSdkVersion="35"/>
<application android:debuggable="true"/>
<instrumentation android:name=".Probe" android:targetPackage="$app"/>
</manifest>
XML
javac -source 8 -target 8 -classpath "$android" -d classes ../tests/flygram/wallet/Probe.java
"$sdk/d8" --min-api 28 --lib "$android" --output . classes/org/flygram/walletcheck/*.class
"$sdk/aapt" package -f -M AndroidManifest.xml -I "$android" -F check.apk
zip -q check.apk classes.dex
keytool -genkeypair -alias probe -keystore temp.jks -storepass ephemeral -keypass ephemeral -keyalg RSA -dname CN=Fixture -validity 1
for f in check.apk ../update.apk; do
  "$sdk/apksigner" sign --ks temp.jks --ks-pass pass:ephemeral --out "test-${f##*/}" "$f"
done
adb shell svc wifi disable
adb shell svc data disable
adb uninstall "$app"
adb install --streaming test-update.apk
adb install --streaming test-check.apk
timeout 110 adb shell am instrument -w org.flygram.walletcheck/.Probe | tee result
for f in gram stars header; do
 adb exec-out run-as "$app" cat "files/$f.png" > "screens/$f.png"
done
grep 'probe=passed' result
python3 -m pip install -q zxing-cpp Pillow
python3 - <<'PY'
from PIL import Image
import zxingcpp
for name, expected in [('gram', 'EQabcdef1234567890abcdef1234567890abcdef12345678'), ('stars', 'flygram://stars/123456789/fixture')]:
    values = [x.text for x in zxingcpp.read_barcodes(Image.open('screens/'+name+'.png'))]
    print(name, values)
    assert values == [expected]
PY
