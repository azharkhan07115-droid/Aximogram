Axiomgram custom UI and runtime fixes on pinned Exteraless 13.4.6.

This is a debug/test build. Compilation, APK metadata and signature checks must pass before this release is created. Prolonged Android runtime testing and UI comparison are still required; successful CI does not prove the intermittent loading issue is fully resolved.

Without the original release keystore configured as repository secrets, the APK uses a debug certificate and cannot update an installation signed with another key. Source bundle and SHA256 checksums are included. External dependency commits are locked in the source docs; bootstrap restores those trees.

Optional diagnostics: enable Diagnostics and performance reports in Other settings, then use Send test report. All collection defaults OFF. This build adds Crashlytics NDK, Analytics with advertising consent denied, and privacy-limited loading/sending traces. See source docs/AXIOM_FIREBASE_DIAGNOSTICS.md for scope and verification limits. Dashboard delivery and prolonged device testing are still pending.
