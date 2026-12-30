# Cadence

An offline voice keyboard for ARM64 phones running Android 11 or later. Choose English, Spanish, Italian or Portuguese manually. A take lasts up to two minutes.

## Try it

1. Open Cadence, grant microphone access, and enable Cadence in Android keyboard settings. Android gives keyboards privileged access to input. Keep Play Protect on and stop if it flags the build.
2. Choose Cadence in the keyboard picker. Focus the practice field or a message box.
3. Pick a language and tap **Start**. Wait for **Listening** before speaking. Tap **Stop**, review the result, then **Insert** or **Discard**. Scroll longer drafts to review them.
4. Tap **Switch** to return to your usual keyboard.

Cadence replaces the active keyboard while in use. There is no floating overlay. Drafts are discarded when input ends or changes. The app asks for microphone permission alone, has no network permission, and stores the selected language and permission prompt state. It does not save audio or transcript history, query surrounding text or use the clipboard. Inserted text belongs to the receiving app. Field filtering relies on the type the receiving app reports. Avoid dictating secrets.

## Implementation

- [Blood](https://github.com/anomalyco/blood) 0.0.28 compiles lib.blood into libcadence.so. It filters Android input types and renders TinyASR events, keeping revisions separate from confirmed words.
- [TinyASR](https://github.com/dkaraush/tinyasr) runs speech recognition in Rust. The multilingual model and Silero voice activity detector ship in the APK. fetch.py pins source and model revisions and checks model digests.
- android/bridge.c connects both libraries to Java. Voice.java implements Android InputMethodService, audio capture and explicit insertion. Setup.java hosts onboarding and a practice field.

## Build on Linux x86-64

Use Blood 0.0.28, Clang 19, Rust stable with the aarch64-linux-android target, JDK 21, Android SDK platform 35, build tools 35.0.0, NDK r27d, Python 3, curl and zip. Export ANDROID_HOME, ANDROID_NDK_HOME and JAVA_HOME. Include Blood and Cargo in PATH. See the [Blood installation guide](https://github.com/anomalyco/blood#get-started).

```sh
rustup target add aarch64-linux-android
./build.sh
./smoke.sh
```

The build downloads dependencies and produces build/Cadence.apk. It signs with a local development key in ~/.android/cadence-debug.jks. Keep it private for updates. Use your own release signing process for distribution. The source archive excludes the key, dependencies and build outputs. OFFLINE=1 skips dependency fetching after the first build.

Run blood check, blood lint and blood test independently for the Blood code. The Linux smoke test downloads the whisper.cpp JFK sample, opens all four language sessions and checks an English transcript through JNI. It does not exercise Android UI or microphone hardware.

## Phone checks still needed

Try airplane mode, denied microphone access, cancelling mid-sentence, switching apps during capture, returning to a password field, inserting into a message, and switching back to the usual keyboard. Confirm the microphone indicator clears and no draft crosses fields. Check transcription quality in each language. This is a development build with no Play Protect verdict.
