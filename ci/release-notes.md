Axiomgram 13.4.6-Axiomgram.1.1.11 (1280) • Signed ARM32 + ARM64 release

Fixes the startup exception reproduced on build 12 in Firebase Performance AppStartTrace. Keeps the Protobuf fields used through reflection and checks TraceMetric.isAuto_ in the final APK before publishing. The account-loading changes and app settings are unchanged.

The separate Check signed APK startup workflow tests this release on an Android 11 emulator after publication. Physical device verification is pending.
