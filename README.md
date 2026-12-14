# Axiomgram reproducible build

The workflow downloads pinned Exteraless 13.4.6, verifies archive and overlay checksums, restores the custom UI/fixes and exact dependencies, builds fresh arm64 native libraries, checks APK metadata/signing and publishes a GitHub test pre-release on success. The complete core source export (with pinned dependency bootstrap) is included in releases.

Push this folder's contents to the repository main branch, including the hidden .github folder, to start a build. workflow_dispatch supports manual reruns. Optional repository secrets: TELEGRAM_APP_ID, TELEGRAM_APP_HASH; for original signing, RELEASE_KEYSTORE (base64), KEYSTORE_PASS, ALIAS_NAME and ALIAS_PASS. Secrets are never included in the source export. No donor APK libraries are used. An obsolete, unused old wallet static archive is omitted from the overlay.

Source runtime verification remains pending; see the generated source docs. Without the original signing key, output is debug signed. Repository write access and workflow permission are required to upload this setup through an integration.
