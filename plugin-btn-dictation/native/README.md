# TinyASR native bridge

Offline live speech recognition for `plugin-btn-dictation`, with [TinyASR](https://github.com/dkaraush/tinyasr) (Apache 2.0).
`TinyAsr.isSupported()` is false on 32-bit devices.

`../src/main/jniLibs` holds prebuilt libraries (arm64-v8a, x86_64), so the Gradle build needs neither Rust nor the NDK. After
changing `tinyasr_jni.c` or the pinned commit, rebuild and commit them:

    ANDROID_NDK_HOME=<NDK r28c> plugin-btn-dictation/native/build.sh

Or run Actions > TinyASR library and copy its artifact into `plugin-btn-dictation/src/main/jniLibs`. That run also says whether the committed
libraries match the source.
