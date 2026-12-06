set -eu
sdk=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
api="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p /tmp/smokeclasses /tmp/smokedex
javac -source 8 -target 8 -cp "$api" -d /tmp/smokeclasses spin-test/SpinSmoke.java
jar cf /tmp/test.jar -C /tmp/smokeclasses .
"$sdk/d8" --lib "$api" --min-api 23 --output /tmp/smokedex /tmp/test.jar
"$sdk/aapt2" link -I "$api" --manifest spin-test/AndroidManifest.xml -o /tmp/test0.apk
zip -jq /tmp/test0.apk /tmp/smokedex/classes.dex
"$sdk/zipalign" -f 4 /tmp/test0.apk /tmp/test1.apk
export RELEASE_STORE_PASSWORD RELEASE_KEY_PASSWORD RELEASE_KEY_ALIAS
for key in RELEASE_STORE_PASSWORD RELEASE_KEY_PASSWORD RELEASE_KEY_ALIAS; do
  export "$key=$(sed -n "s/^$key=//p" gradle.properties | tr -d '\r')"
done
"$sdk/apksigner" sign --ks TMessagesProj/config/release.keystore --ks-pass env:RELEASE_STORE_PASSWORD --key-pass env:RELEASE_KEY_PASSWORD --ks-key-alias "$RELEASE_KEY_ALIAS" --out /tmp/spintest.apk /tmp/test1.apk
