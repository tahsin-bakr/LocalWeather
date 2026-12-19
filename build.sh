#!/bin/sh
# Local Weather build: aapt2 + javac + d8 + zipalign, plus apksigner when a keystore is given.
# No Gradle, no third-party libraries, no network access, no prebuilt binaries.
#
#   ANDROID_HOME=/path/to/sdk ./build.sh
#       -> dist/LocalWeather-<version>-unsigned.apk
#
#   ANDROID_HOME=/path/to/sdk \
#   KEYSTORE=/path/to/key.p12 KEY_ALIAS=weather KS_PASS_FILE=/path/to/pass.txt ./build.sh
#       -> dist/LocalWeather-<version>.apk, signed
#
# Overrides: BUILD_TOOLS (default 34.0.0), PLATFORM (default android-34).
# The build needs JDK 17 (javac, keytool-free) and Android SDK build-tools + platform 34.
# res/raw/azan.mp3 is optional: without it the app uses the phone's own alarm tone.
set -eu

: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
BT="$ANDROID_HOME/build-tools/${BUILD_TOOLS:-34.0.0}"
PLAT="$ANDROID_HOME/platforms/${PLATFORM:-android-34}/android.jar"
test -x "$BT/aapt2" || { echo "aapt2 not found in $BT" >&2; exit 1; }
test -f "$PLAT" || { echo "android.jar not found at $PLAT" >&2; exit 1; }

VC=$(sed -n 's/.*android:versionCode="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)
VN=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)
test -n "$VC" -a -n "$VN" || { echo "no versionCode/versionName in AndroidManifest.xml" >&2; exit 1; }

rm -rf build
mkdir -p build/gen build/classes build/dex dist

echo "== aapt2 compile"
"$BT/aapt2" compile --dir res -o build/res.zip

echo "== aapt2 link"
"$BT/aapt2" link -o build/base.apk -I "$PLAT" --manifest AndroidManifest.xml -R build/res.zip \
    --java build/gen --min-sdk-version 26 --target-sdk-version 34 \
    --version-code "$VC" --version-name "$VN"

echo "== javac"
find src build/gen -name '*.java' | sort > build/sources.txt
javac -encoding UTF-8 -source 11 -target 11 -classpath "$PLAT" -d build/classes @build/sources.txt
test -f build/classes/com/tahsinbakr/weather/MainActivity.class

echo "== d8"
find build/classes -name '*.class' | sort > build/classes.txt
"$BT/d8" --release --lib "$PLAT" --min-api 26 --output build/dex @build/classes.txt

echo "== package"
# aapt2's output is kept exactly as written (resources.arsc must stay stored and aligned);
# classes.dex is the only entry added.
cp build/base.apk build/unsigned.apk
# A fixed timestamp on the one added entry keeps the APK byte-identical between builds.
(cd build/dex && touch -t 198001010000 classes.dex && zip -X -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

if [ -n "${KEYSTORE:-}" ]; then
    test -n "${KS_PASS_FILE:-}" || { echo "set KS_PASS_FILE with the keystore password" >&2; exit 1; }
    OUT="dist/LocalWeather-$VN.apk"
    echo "== sign"
    "$BT/apksigner" sign --ks "$KEYSTORE" --ks-key-alias "${KEY_ALIAS:-weather}" \
        --ks-pass "file:$KS_PASS_FILE" --min-sdk-version 26 --out "$OUT" build/aligned.apk
    "$BT/apksigner" verify --print-certs "$OUT" | head -5
else
    OUT="dist/LocalWeather-$VN-unsigned.apk"
    cp build/aligned.apk "$OUT"
fi

echo "== done"
"$BT/aapt" dump badging "$OUT" | head -2
sha256sum "$OUT"
