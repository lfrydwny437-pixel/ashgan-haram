---
name: offline-first-mobile
description: Design reliable offline and low-bandwidth behavior for the Ashgan Haram mobile-first app.
category: architecture
---
# Offline-first mobile

- Define an explicit offline state per feature; do not pretend all actions work without a connection.
- Cache static app shell separately from Quran data, maps, profile media and user records.
- Let users choose large offline packs and show size, progress, storage use, update time and removal controls.
- Do not prefetch map tiles from a provider whose terms prohibit offline use.
- Queue only safe idempotent writes; show pending vs server-confirmed status.
- Never queue or silently replay sensitive SOS/location writes without the user's consent and current context.
- Keep local bookmarks/profile preferences private; avoid caching secrets or private location in public caches.
- Test cold start, airplane mode, stale cache, interrupted download, quota exceeded and app update.
