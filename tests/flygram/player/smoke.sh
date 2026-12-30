#!/bin/bash
# Offline rendering fixture. Only the real player view and its icons are compiled.
set -euo pipefail
sdk=$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -type d -name '[0-9]*'|sort -V|tail -1)
android=$(find "$ANDROID_HOME/platforms" -name android.jar|sort -V|tail -1)
project="$PWD/TMessagesProj/src/main"
mkdir -p fixture/{src,res/drawable,res/drawable-xhdpi,bin}
cd fixture
sed -e '/^package /cpackage org.flygram.fixture;' -e '/^import .*org.telegram/d' \
    -e '/^import java.util.Locale;/aimport static org.flygram.fixture.AndroidUtilities.dp;' \
    -e 's/androidx.core.graphics.ColorUtils/Colors/g' "$project/java/org/telegram/ui/Components/FlyPlayer.java" >src/FlyPlayer.java
for name in $(grep -oE 'R\.drawable\.\w+' src/FlyPlayer.java|cut -d. -f3|sort -u); do
 if [ -f "$project/res/drawable/$name.xml" ];then cp "$project/res/drawable/$name.xml" res/drawable/;else cp "$project/res/drawable-xhdpi/$name.webp" res/drawable-xhdpi/;fi
done
cp ../tests/flygram/player/Show.java src
cat >AndroidManifest.xml <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="org.flygram.fixture">
<uses-sdk android:minSdkVersion="28" android:targetSdkVersion="34"/>
<application android:theme="@android:style/Theme.Material.NoActionBar"><activity android:name=".Show" android:exported="true"/></application>
</manifest>
XML
"$sdk/aapt2" compile --dir res -o ui.zip
"$sdk/aapt2" link -I "$android" --manifest AndroidManifest.xml --java src -o demo.apk ui.zip
javac --release 11 -d bin -cp "$android" $(find src -name '*.java')
"$sdk/d8" --min-api 28 --lib "$android" $(find bin -name '*.class')
zip -q -0 demo.apk classes.dex
"$sdk/zipalign" -f 4 demo.apk aligned.apk
keytool -genkeypair -alias fixture -keystore fixture.jks -storepass android -keypass android -dname CN=Fixture -keyalg RSA -validity 1
"$sdk/apksigner" sign --ks fixture.jks --ks-pass pass:android aligned.apk
timeout 240 bash -ec 'until [[ "$(adb shell getprop sys.boot_completed | tr -d "\r")" == 1 ]];do sleep 3;done'
adb shell input keyevent 82
adb install aligned.apk
trap 'adb shell wm size reset; adb shell wm density reset; adb uninstall org.flygram.fixture' EXIT
adb shell wm size 786x1708
adb shell wm density 320
sleep 3
adb shell am start -W -n org.flygram.fixture/.Show
mkdir -p screens
shot() {
 sleep 1
 adb shell pidof org.flygram.fixture
 adb exec-out screencap -p > "screens/$1.png"
}
sleep 4
shot queue
adb shell input tap 705 121
shot menu
adb shell input tap 470 540
shot settings
adb shell input keyevent 4
adb shell input tap 692 1580
shot art
adb shell input tap 583 1580
shot words
