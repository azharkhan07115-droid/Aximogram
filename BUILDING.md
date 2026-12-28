# Building Axiomgram 1273

Requires full JDK 21 (including javac and jlink), Python 3.11, Git, Android SDK, NDK, CMake/ninja, and Linux native build prerequisites (including nasm, make, Perl and a C/C++ host toolchain). Use a writable disk with ample room for both NDKs, Gradle dependencies, source and native outputs; a small RAM-backed temporary directory is unsuitable for the complete build.

1. Extract the source ZIP. Restore pinned dependencies:

```bash
python3 Tools/fetch_pinned_dependencies.py
```

2. Install SDK packages:

```bash
sdkmanager "platform-tools" "platforms;android-37" "platforms;android-36" "build-tools;36.0.0" "ndk;27.2.12479018" "ndk;28.2.13676358" "cmake;3.31.6"
```

3. Create root local.properties with your SDK path, Python 3.11 path, TELEGRAM_APP_ID and TELEGRAM_APP_HASH from my.telegram.org. Keep this file private. Optionally configure MAPS_API_KEY/GLYPH_API_KEY and a Firebase registration for com.axiomgram.app. Do not copy another package's Firebase registration.

4. Run host regressions and build a fresh arm64 debug APK:

```bash
python3 tests/test_axiom_core.py
chmod +x gradlew
NATIVE_TARGET=arm64-v8a CMAKE_BUILD_PARALLEL_LEVEL=2 ./gradlew --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process '-Dorg.gradle.jvmargs=-Xmx5g -XX:ActiveProcessorCount=2 -XX:+UseG1GC -Dfile.encoding=UTF-8' :TMessagesProj:assembleDebug
```

The APK appears beneath TMessagesProj/build/outputs/apk/debug/. Native targets are arm64-v8a and x86_64; universal builds both. SKIP is only a source compile check and must never be used for an APK intended for installation. Old donor native libraries are rejected.

5. Verify before installation/distribution:

```bash
python3 Tools/check_axiom_apk.py PATH_TO_APK
apksigner verify --verbose --print-certs PATH_TO_APK
```

6. Production signing: put the original release key at TMessagesProj/release.keystore and supply KEYSTORE_PASS, ALIAS_NAME and ALIAS_PASS via private local.properties/environment. assembleRelease requires that key. Debug/staging fall back to a debug certificate. An update over an existing installation requires its matching signing certificate. Do not discard existing app data to work around a signature mismatch.

The AWS CodeBuild buildspec.yml restores dependencies and builds from source with no donor APK. Set TELEGRAM_APP_ID and TELEGRAM_APP_HASH in the runner's private environment. It produces an arm64 debug/test artifact, not a production signed release. The build recipe has not been run to completion for this reconstructed checkpoint.
