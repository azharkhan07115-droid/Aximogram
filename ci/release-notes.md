Axiomgram 13.4.6-Axiomgram.1.1.5 (1274), arm64 test build.

Fix native account isolation: all 128 account slots plus six helper slots have separate lazy native state. JNI callbacks obtain the executing thread environment; helper-attached native threads detach on exit. Remove the inherited Exteraless GitHub release updater and sheet while retaining the custom frontend and Axiom policy update flow.

Owner TELEGRAM_APP_ID and TELEGRAM_APP_HASH are mandatory Actions secrets. Sample credentials are rejected. Successful login followed by session revocation still requires device/server diagnosis; credentials do not guarantee prevention of revocations.

Host regressions cover concurrent lazy account creation, invalid indexes, 60,000 thread-local callbacks and attachment ownership. Android compilation and real multi-account/long-running checks are separate; host tests do not establish that every reported symptom is resolved.

This is a debug test APK. Updating an installed APK requires the same signing certificate. The source archive is exported before private build inputs are written. Matching native symbols are uploaded to Crashlytics by CI.
