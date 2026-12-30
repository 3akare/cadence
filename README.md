# Cadence 0.3

[![Android build](https://github.com/3akare/cadence/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/3akare/cadence/actions/workflows/android.yml) · [Download signed APKs](https://github.com/3akare/cadence/releases)

Offline voice typing for ARM64 Android phones. TinyASR runs on the phone. Choose English, Spanish, Italian or Portuguese. Each take lasts up to two minutes.

## Floating mic on Android 13 and newer

1. Open Cadence and grant microphone access. Read the disclosure before enabling **Cadence floating mic** in Android Accessibility. Keep Play Protect on. Stop if Android flags or blocks the app.
2. Leave your usual keyboard selected. Tap a normal text field. Drag the mic above the keyboard to position it. Tap once and wait for **Listening**.
3. Speak and tap **Review**. Scroll the preview to check it. Swipe the tool row to see more edits. Choose **Insert**, **Copy** or **Discard**. Turn off review in Setup for two-tap regular dictation. Recognized commands still require review.
4. To edit existing text, select up to 8,000 characters in an editable field with the keyboard visible. Speak an editing command by itself. Check the result, then tap **Copy** to leave your text alone or **Replace** to update the selection. Some apps do not support selection access through Android's input API.

### Hold to talk

Hold the mic still for 300 ms and wait for it to grow. Speak, then release to finish. Slide left while holding to cancel. Move the mic immediately after touching it to reposition it instead. Review is on by default. With review off, release inserts ordinary dictation. Recognized editing commands always require review.

In Setup, choose **Edit vocabulary** and enter one unusual name or term per line. These hints are stored on the phone and passed to TinyASR when a session starts. They can guide recognition but do not force spelling. Save an empty list to clear them.

## English editing commands

Finish your dictation with one of these phrases. Only the final transcript is checked. A recognized command is removed from the draft. The full text tab restores the underlying message.

| Say | Result |
| --- | --- |
| Summarize my rant | Up to four key sentences in their original order |
| Turn it into a list | Bullet points |
| Turn this into a lettered list | A, B, C items |
| Copy and correct the grammar | Preview basic spelling, agreement, punctuation and capitalization changes and remove isolated filler sounds such as “um” |

For lists, pause between items or say “next item”. These are local rules. They can mishear instructions, split an item incorrectly or leave out important context. Keep review enabled if you want to check the result before insertion. The final output filter removes long dashes and repeated hyphens from all Cadence editor and clipboard writes. It preserves single hyphens. Other keyboards and receiving apps control any changes they make afterwards.

## Voice keyboard fallback

On Android 11 and newer you can enable the Cadence keyboard and choose it from the keyboard picker without granting Accessibility access. Tap **Start**, **Stop** and **Insert**. Dictation commands work on the spoken message. Selected text editing requires the floating mic. Tap **Switch** to return to your previous keyboard.

## Privacy and implementation

- The optional Accessibility service uses Android's editor connection to insert text. It checks field type and keyboard visibility. It requests the selection with zero characters on either side only for standalone editing commands and rechecks it before replacement. The app does not request the accessibility window tree, capture screenshots, subscribe to screen events or read your clipboard.
- Android grants powerful access to keyboards and Accessibility services. Only enable services you trust. Cadence relies on the receiving app to label sensitive fields correctly. Avoid dictating secrets. Copy writes to the system clipboard, which may retain text. Inserted text belongs to the receiving app.
- The APK has microphone permission and no internet permission. It stores preferences including personal vocabulary, language, mic position and review mode. It does not save audio or transcript history.
- [Blood](https://github.com/anomalyco/blood) 0.0.28 compiles lib.blood into libcadence.so. It filters Android input types and renders TinyASR events, keeping revisions separate from confirmed words.
- [TinyASR](https://github.com/dkaraush/tinyasr) runs speech recognition in Rust. The multilingual model and Silero voice activity detector ship in the APK. fetch.py pins source and model revisions and checks model digests.
- android/bridge.c connects the libraries to Java. Recorder.java shares the audio pipeline between Floating.java and Voice.java. Draft.java implements commands and Output.java filters punctuation.

## Recording and memory

Both input modes share one native model. The decoder releases it after 60 idle seconds. Capture runs independently while the model loads. A bounded queue holds up to ten seconds of 16 kHz mono audio in memory. If the decoder falls too far behind, the take fails instead of inserting incomplete text. The queue is never saved to disk.

## Build on Linux x86-64

Use Blood 0.0.28, Clang 19, Rust stable with the aarch64-linux-android target, JDK 21, Android SDK platform 35, build tools 35.0.0, NDK r27d, Python 3, curl and zip. Export ANDROID_HOME, ANDROID_NDK_HOME and JAVA_HOME. Include Blood and Cargo in PATH. See the [Blood installation guide](https://github.com/anomalyco/blood#get-started).

```sh
rustup target add aarch64-linux-android
./build.sh
./smoke.sh
```

The build downloads dependencies and produces build/Cadence.apk. It signs with a local development key in ~/.android/cadence-debug.jks. Keep it private for updates. The project prereleases use the original local development certificate. Builds made with a newly generated key cannot update those installs. The source archive excludes the key, dependencies and build outputs. OFFLINE=1 skips dependency fetching after the first build.

Run blood check, blood lint and blood test independently for the Blood code. The Linux smoke test downloads the whisper.cpp JFK sample, opens all four language sessions and checks an English transcript through JNI. It does not exercise Android UI or microphone hardware.

## CI and releases

The Android workflow runs on pull requests, pushes to main, version tags and manual dispatches. It verifies the Blood toolchain digest, builds ARM64, checks signing and alignment, runs the native and Java tests and stores an unsigned aligned APK for 14 days. The temporary CI signing key stays on the runner. Only the tag draft job has write permission.

To publish a prerelease on Linux, install GitHub CLI and jq.

1. Increment Android versionCode and versionName, update the package version and push to main. Confirm the checks pass.
2. Tag the tested commit with the Android versionName prefixed by v. For example, use `git tag v0.4` and `git push origin v0.4`.
3. The successful tag run prepares a draft. Review the notes and use the numeric run ID from its Actions URL. On the machine with the original private key run `./release.sh v0.4 RUN_ID`. This checks the run, tag, package, version and signing certificate, uploads the signed APK and SHA-256 checksum, and publishes the prerelease.

If the CLI cannot download an artifact, download the ZIP from the tag run and supply its absolute path as the third argument to `release.sh`. The script checks its SHA-256 digest against GitHub before signing.

Keep a secure private backup of the original key. Never commit it. Verify a downloaded release with `sha256sum -c SHA256SUMS.txt` beside the APK.

## Phone checks still needed

Try airplane mode, denied microphone access, cancelling mid-sentence, switching apps during capture, returning to a password field, inserting into a message, and switching back to the usual keyboard. Confirm the microphone indicator clears and no draft crosses fields. Check transcription quality in each language. This is a development build with no Play Protect verdict.
