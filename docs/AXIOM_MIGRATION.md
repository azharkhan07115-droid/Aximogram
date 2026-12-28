# Axiomgram migration checkpoint

Source version: 13.2.2-Axiomgram.1.1.3 (1272), original upstream 31a35e4683fb420ee782cdd32f36aea812bf756c.
Target: 13.4.6-Axiomgram.1.1.4 (1273), package com.axiomgram.app.
Upstream pin: https://github.com/exteraless/exteraless/tree/13ffa838d1cc8ac34a297913e44b6fd6c8cb8516.
This is a pinned upstream main/CI snapshot, not a claim that it is a stable release or still the newest revision.

## Archive/loading investigation

The supplied fork added synchronous pre-delete archiving to Telegram's storage queue and a synchronized archive method. Sender lookup could await that storage queue. This creates a concrete circular-wait risk; attachment copy/move work on the same queue can also produce temporary stalls. The reported freeze was intermittent, at least one hour after use, and sometimes recovered. No phone trace establishes that every occurrence came from this path. The hourly custom control client is retained; its server was not contacted. Cache clearing is not a source-code fix.

MessagesController.java and MessagesStorage.java now match the pinned upstream byte for byte. The custom pre-delete archive hook is absent. Latest upstream batching, I/O queue and 2-second sender-lookup timeout are retained. Legacy onMessageDeleted(..., false) calls now dispatch onto the same I/O queue; exceptions are caught inside the runnable. There is no extra synchronized archive monitor. The archive preference has one authoritative NaConfig value; the redundant legacy preference write and duplicate eligibility/attachment helpers are removed. Secret/disappearing content exclusions and private attachment directory remain. The storage lookup always releases its latch in finally.

## UI and features

The custom theme, fonts, drawer, main tabs, profile styling/local status emoji, local name colors, Aa formatting, own-message trash, filtered-message UI and control client are carried forward by three-way merge from the original baseline. docs/axiom-ui-assets.json records original asset byte matches. The 128-entry name-color cache now falls back to saved preferences, so older identities beyond its capacity do not lose their styles.

Current upstream privacy/Other settings pages retain their newer controls; the custom Story/Filters entry and title are present. The custom category shell is retained. There is no pixel-comparison or device render test; do not interpret this checkpoint as a pixel-identical UI guarantee. Current lyrics/audio/native implementations are retained where old performance patches conflict. Latest ghost-request interception is retained. Chat menu IDs are moved to 2090/2091 to avoid collision with upstream 2042. Inactive-account guards reduce unnecessary work with the fork's 128 account slots; repeated all-account language updates and an always-true unread-update mask were corrected.

## Build and dependencies

Use BUILDING.md. This source ZIP omits external Git submodule trees, as upstream source ZIPs do. Tools/fetch_pinned_dependencies.py restores the 23 exact Git commits listed in docs/pinned-submodules.json, verifies each HEAD and initializes nested submodules. Existing unversioned nonempty dependencies are never silently replaced. Keep network access available during bootstrap and Gradle dependency resolution.

Old donor APK native .so files are not suitable for the upgraded Java/JNI interface and are not included. AXIOMGRAM_REUSE_NATIVE=1 fails explicitly. Build the native code for arm64-v8a or x86_64; current upstream does not support 32-bit targets. The source includes upstream's same-revision prebuilt static archives where upstream itself uses them.

Firebase is enabled only for a matching package registration. The upstream APK updater is disabled for the custom package to avoid incompatible installs; the custom update policy remains. Your Telegram API credentials and production signing key are separate inputs. Debug signing cannot update an installation signed with a different certificate. Keep the original release key for an in-place upgrade; no production keystore is included.

## UI overlay reuse

The separate UI overlay includes modified UI files/assets and two patches against the exact upstream pin: UI and runtime integration. It is not a standalone Android module. Apply both patches to that exact base, restore pinned dependencies, and follow build instructions. For future upstream versions, use a three-way merge and repeat compile/device checks. Copying old MessagesStorage/MessagesController back would reintroduce the old path.

## Current limits

See AXIOM_VALIDATION.md. This checkpoint has host tests and syntax/resource checks, but is not Android typechecked or an APK. The previous session's build outputs were lost; this session's disk workspace became read-only and local extracted data failed integrity checks. Fresh network archives in a writable temporary folder passed CRC and were used for reconstruction. Native compilation, APK signature verification, device UI comparison and prolonged runtime verification remain required.

The historical merge manifest records which files initially conflicted; all conflict markers were resolved before packaging. Those historical statuses are not unresolved conflicts.
