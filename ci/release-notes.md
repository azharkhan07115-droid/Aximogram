Axiomgram 1.1.15 · ARM32 + ARM64

- Account-specific Local Premium controls. Telegram Premium takes priority. Subscription and payment details stay out of the sync database.
- Optional profile sync for approved devices. Settings → Profile sync → Copy device fingerprint. Send only your own fingerprint from the account being linked to the developer. After approval, enable sync on each device.
- Future profile cover and status emoji changes are shared with all approved devices. Reselect an existing cover to share it. Custom photos are limited to 5 MB. The shared preview uses 512 × 288 RGB565 pixels.
- Use Delete shared style to remove the server copy. Stopping sync alone leaves previously shared data available.
- Axiomgram profile lookups send viewed user IDs to Supabase. Community badge assignments remain publicly queryable by ID. These are independent of Telegram verification.
