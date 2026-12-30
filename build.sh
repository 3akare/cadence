#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bt=${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}
jar=${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}
cc=$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android30-clang
lib=build/lib/arm64-v8a
rm -rf build/classes build/gen build/lib build/assets/notices
mkdir -p "$lib" build/classes build/assets/notices
cp notices/* build/assets/notices/
if [[ ${OFFLINE:-0} != 1 ]]; then python3 fetch.py; fi
cargo build --manifest-path build/tinyasr/Cargo.toml --release --features c-api --target aarch64-linux-android
blood check
blood lint
blood test
blood build cadence --emit cdylib --target android-arm64 --emit-header build/cadence.h -o "$lib/libcadence.so"
"$cc" -shared -O2 -fPIC -Ibuild -Ibuild/tinyasr/include android/bridge.c \
  build/tinyasr/target/aarch64-linux-android/release/libtinyasr.a -L"$lib" -lcadence -lm -ldl -llog \
  -Wl,--exclude-libs,ALL,-z,max-page-size=16384,--no-undefined -s -o "$lib/libspeech.so"
"$bt/aapt2" compile --dir android/res -o build/res.zip
"$bt/aapt2" link -I "$jar" --manifest android/AndroidManifest.xml --java build/gen -o build/base.apk build/res.zip
java com.sun.tools.javac.Main -source 11 -target 11 -classpath "$jar" -d build/classes build/gen/local/cadence/R.java android/src/*.java
"$bt/d8" --lib "$jar" --min-api 30 --output build build/classes/local/cadence/*.class
(cd build && zip -q base.apk classes.dex && zip -q -0 -r base.apk lib assets/en assets/vad assets/notices)
"$bt/zipalign" -f -P 16 4 build/base.apk build/aligned.apk
key="$HOME/.android/cadence-debug.jks"
mkdir -p "$HOME/.android"
if [[ ! -e "$key" ]]; then
  keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias cadence -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=Cadence local development"
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out build/Cadence.apk build/aligned.apk
"$bt/apksigner" verify --verbose build/Cadence.apk
"$bt/zipalign" -c -P 16 4 build/Cadence.apk
"$bt/aapt" dump permissions build/Cadence.apk
