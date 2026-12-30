#!/bin/bash
set -eu
: "${JAVA_HOME:?Set JAVA_HOME to the JDK}"
curl -fsSL https://raw.githubusercontent.com/ggml-org/whisper.cpp/c331e9ca30b539cb5104150cabd654b6d6cd011c/samples/jfk.wav -o build/jfk.wav
echo "59dfb9a4acb36fe2a2affc14bacbee2920ff435cb13cc314a08c13f66ba7860e  build/jfk.wav" | sha256sum -c -
cargo build --manifest-path build/tinyasr/Cargo.toml --release --features c-api
blood build cadence --emit cdylib --emit-header build/cadence.h -o build/libcadence.so
clang -shared -fPIC -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -Ibuild -Ibuild/tinyasr/include android/bridge.c build/tinyasr/target/release/libtinyasr.a -Lbuild -lcadence -lm -ldl -pthread -o build/libspeech.so
java com.sun.tools.javac.Main -d build/test android/src/{Engine,Draft,Output,AudioPipe}.java tests/{Smoke,DraftTest,AudioPipeTest}.java
java -ea -cp build/test local.cadence.DraftTest
java -ea -cp build/test local.cadence.AudioPipeTest
LD_LIBRARY_PATH="$PWD/build:${LD_LIBRARY_PATH:-}" java -cp build/test local.cadence.Smoke
