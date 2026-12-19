#!/usr/bin/env bash
set -euo pipefail
here=.github/flygram-winter-emulator
output="$PWD/winter-probe.apk"
temp=$(mktemp -d)
trap 'rm -rf "$temp"' EXIT
sdk=$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -type d -name '[0-9]*' | sort -V | tail -1)
api="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir "$temp/classes" "$temp/dex"
javac -source 8 -target 8 -cp "$api" -d "$temp/classes" "$here/WinterSmoke.java"
jar cf "$temp/test.jar" -C "$temp/classes" .
"$sdk/d8" --lib "$api" --min-api 23 --output "$temp/dex" "$temp/test.jar"
"$sdk/aapt2" link -I "$api" --manifest "$here/AndroidManifest.xml" -o "$temp/unsigned.apk"
zip -jq "$temp/unsigned.apk" "$temp/dex/classes.dex"
"$sdk/zipalign" -f 4 "$temp/unsigned.apk" "$temp/aligned.apk"
for key in RELEASE_STORE_PASSWORD RELEASE_KEY_PASSWORD RELEASE_KEY_ALIAS; do
  export "$key=$(sed -n "s/^$key=//p" gradle.properties | tr -d '\r')"
done
"$sdk/apksigner" sign --ks TMessagesProj/config/release.keystore --ks-pass env:RELEASE_STORE_PASSWORD --key-pass env:RELEASE_KEY_PASSWORD --ks-key-alias "$RELEASE_KEY_ALIAS" --out "$output" "$temp/aligned.apk"
