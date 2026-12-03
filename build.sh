#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ -f .signing/signing.env ]; then . .signing/signing.env; fi
: "${ANDROID_SDK_ROOT:=$HOME/Library/Android/sdk}"
: "${TV_BUILD_TOOLS_VERSION:=36.0.0}"
TV_BUILD_TOOLS="$ANDROID_SDK_ROOT/build-tools/$TV_BUILD_TOOLS_VERSION"
TV_ANDROID_JAR="$ANDROID_SDK_ROOT/platforms/android-34/android.jar"
VERSION_NAME=$(sed -n '1p' VERSION)
VERSION_CODE=$(sed -n '2p' VERSION)
# Start clean so classes from deleted sources never reach the APK.
rm -rf build/classes build/dex build/gen
mkdir -p build/classes build/dex build/gen
"$TV_BUILD_TOOLS/aapt2" compile --dir res -o build/resources.zip
"$TV_BUILD_TOOLS/aapt2" link -o build/unsigned.apk --manifest AndroidManifest.xml \
    -I "$TV_ANDROID_JAR" --java build/gen \
    --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" --replace-version build/resources.zip
find src build/gen -name '*.java' > build/sources.txt
javac --release 8 -classpath "$TV_ANDROID_JAR" -d build/classes @build/sources.txt
jar cf build/classes.jar -C build/classes .
"$TV_BUILD_TOOLS/d8" --min-api 26 --lib "$TV_ANDROID_JAR" --output build/dex build/classes.jar
cp build/unsigned.apk build/un-aligned.apk
(cd build/dex && zip -q ../un-aligned.apk classes.dex)
"$TV_BUILD_TOOLS/zipalign" -f 4 build/un-aligned.apk build/aligned.apk
# For distribution, supply your own signing keystore. Keep its key private.
: "${TV_SIGNING_KEYSTORE:=.signing/backlight.jks}"
"$TV_BUILD_TOOLS/apksigner" sign --ks "$TV_SIGNING_KEYSTORE" --ks-pass env:TV_SIGNING_PASSWORD --key-pass env:TV_SIGNING_PASSWORD --ks-key-alias backlight --out build/SunDim.apk build/aligned.apk
"$TV_BUILD_TOOLS/apksigner" verify build/SunDim.apk
echo "Built SunDim $VERSION_NAME ($VERSION_CODE) -> build/SunDim.apk"
