#!/bin/bash
# Isolated emulator only. A disposable signing identity pairs instrumentation and a test copy.
set -euxo pipefail
trap 'timeout -k 2 10 adb logcat -b crash -d | tail -45 || true; timeout -k 2 10 adb logcat -s WalletProbe -d | tail -15 || true' ERR
app=$(cat package.id)
timeout 10 adb shell am force-stop "$app"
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
timeout 30 keytool -genkeypair -alias probe -keystore temp.jks -storepass ephemeral -keypass ephemeral -keyalg RSA -dname CN=Fixture -validity 1
for f in check.apk ../update.apk; do
  "$sdk/apksigner" sign --ks temp.jks --ks-pass pass:ephemeral --out "test-${f##*/}" "$f"
done
timeout -k 3 30 adb uninstall "$app"
timeout -k 3 75 adb install --streaming test-update.apk
timeout -k 3 75 adb install --streaming test-check.apk
timeout -k 2 15 adb shell svc wifi disable
timeout -k 2 15 adb shell svc data disable
timeout -k 3 160 adb shell am instrument -w org.flygram.walletcheck/.Probe | tee result
for f in gram stars header gift username0 username1 username2 username3 style0 style1; do
 timeout -k 2 15 adb exec-out run-as "$app" cat "files/$f.png" > "screens/$f.png" || true
done
grep 'probe=passed' result
timeout 10 adb logcat -s WalletProbe -d |tail -15
timeout 45 python3 -m pip install --only-binary=:all: -q zxing-cpp Pillow
python3 - <<'PY'
from PIL import Image
import zxingcpp
# The recording uses Amber and Pine Green. Check multiple pixels away from the curved corners.
for handle, index, edge in [('monkdefi', 0, (177,128,42)), ('crow', 3, (62,121,112))]:
    screen=Image.open(f'screens/username{index}.png').convert('RGB')
    w,h=screen.size
    samples=[screen.getpixel((int(w*.04), int(h*y/100))) for y in range(60,73)]
    hits=sum(max(abs(c-e) for c,e in zip(sample,edge)) < 5 for sample in samples)
    print(handle, 'matched header samples:', hits)
    assert hits >= 5, samples
from PIL import ImageChops
before=Image.open('screens/style0.png').convert('RGB')
after=Image.open('screens/style1.png').convert('RGB')
assert ImageChops.difference(before,after).getbbox(), 'message styles have identical previews'
for name, expected in [('gram', 'EQabcdef1234567890abcdef1234567890abcdef12345678'), ('stars', 'flygram://stars/123456789/fixture')]:
    values = [x.text for x in zxingcpp.read_barcodes(Image.open('screens/'+name+'.png'))]
    print(name, values)
    assert values == [expected]
PY
