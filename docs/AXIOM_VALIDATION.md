# Validation status — 14 December 2026

| Check | Result |
|---|---|
| Original archive | 389325544 bytes, SHA256 5a04d636650888733f0bc4ce974d83bd8757d34826bad15ee47063bffcdc4068; ZIP CRC passes on fresh download |
| Pinned upstream archive | SHA256 440c47c6eb565e22b9321aa95e86c794cc8c8242718a476c7aed3852595044de; ZIP CRC passes |
| Original baseline archive | SHA256 a0308382bd49cd8d4f8aa858c522586e406ee947ac9aa3d9db55b4c08ae44291; ZIP CRC passes |
| Java syntax and duplicate declarations | 2840 files, 0 errors; JDK 21 parser, no Android type resolution |
| Resource XML | 2103 XML files parsed, 0 parse errors or duplicate value resource keys |
| Host regression harness | PASS: production local colors, 260 historical IDs, account isolation, invalid/reset values; sync clock rollback/retries; waveform edge cases/packing; recorder API gate |
| Production archive dispatch harness | PASS: both legacy flags keep storage queue progressing, archive lookup progresses, exception recovery and serialized dispatch |
| Android Java/Kotlin typecheck | Pending for reconstructed checkpoint |
| Fresh native compile and APK assemble | Pending; no APK produced |
| APK metadata / signing verification | Pending; checker supplied but not run against an APK |
| Real Android SQLite/chat regression | Pending; host harness is not a phone reproduction |
| UI screenshots and >1h use | Pending |

On a test device/account, verify login, opening/sending/receiving chats, background/foreground and network transitions after more than one hour. Exercise delete/edit batches and media with anti-delete enabled and disabled, uncached senders, multiple accounts, local colors, filtered messages and own-message trash. Inspect thread dumps/logcat during any stall before attributing it to a particular cause. Do not distribute this checkpoint as a verified production release.
