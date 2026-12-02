# Plan: Rich profile, full Mawkib ecosystem, addressed offline messaging

Everything already in the app stays: intro, home, map, services, Quran, ziyarat, SOS, companions, gallery, settings, and all saved data on the device (existing storage keys are read and upgraded, never wiped).

## 1. Pilgrim profile (upgrade of current page)
- Cover photo and round avatar overlapping it, both pickable from the phone, with preview, a "fill/fit" choice and position adjustment; images are shrunk on the device (JPEG/PNG/WebP only, size limit, clear error messages).
- Edit screen: display name, handle, bio, status (e.g. "on pilgrimage", "in Karbala", "do not disturb") — labelled as a personal note, not live presence.
- Optional links (Instagram, Telegram, WhatsApp, website, phone), validated and shown as plain links; no "connected account" claims.
- Visibility: "only me / trusted contacts" (local setting, clearly explained).
- Collections tabs: saved places, favourite gallery photos, Quran bookmarks, saved Mawkibs, my Mawkibs.
- Customization: accent theme choice and cover style; reset profile and reset photos, each with confirmation.

## 2. Mawkib ecosystem
- One shared Mawkib record: name, owner/contact, description, logo, cover + up to a few photos, lat/lng with map pin picker, address/landmark, services (food, water, rest, medical, pharmacy, toilet, charging, accommodation, lost-and-found, elderly/disability help, other), hours, capacity and current occupancy, open/full/closed status, languages, accessibility, facilities, announcements, last-updated time.
- Directory: search, service filter, status filter, cards with logo, status and distance-free labels; sample entries badged "نمونه".
- Detail page: cover, logo, gallery, services, capacity bar, status, contact, announcements, map location with copy coordinates, save/favourite, offline message, report sheet (reasons stored locally).
- Verification badge: only three honest states — "sample", "self-registered (unverified)", "verified" never set by the app since no review exists.
- Create/edit: multi-step form with validation, draft autosave, cancel, delete with confirmation; editing allowed only for records made on this device (stated as "made on this device", not ownership proof).
- Map: Mawkib pins with their own filter on the existing map; tapping opens the existing detail sheet with "view Mawkib profile". Services page links to the directory.

## 3. Addressed private and group offline messaging (web prototype)
- Contacts: one-time trust step via QR/fingerprint screen (demo: show own code, add contact by code); groups built from trusted contacts; changing members shows "new group key required".
- Compose: choose one or more contacts or one group, send once → item goes into a persistent outbox.
- Per-recipient status list: queued, relayed (not delivered), delivered, expired/failed; read status shown separately and optional.
- Message details: ID, created/expiry time, hop limit, size, recipients.
- Radio status banner: "Bluetooth relay unavailable in the web version"; nothing ever moves to relayed/delivered in the web app. A clearly labelled demo mode may show sample conversations only.
- A permissions/onboarding screen explains what the Android app will ask for once (Bluetooth, nearby devices, notifications) and battery limits; no guaranteed delivery promise.

## Technical details
- `src/lib/pilgrim.ts` (or split into `profile.ts`, `mawkib.ts`, `messaging/`) holds types, validation, migrations of old records (`ah.profile`, `ah.mawkibs`, `ah.messages`) to versioned shapes.
- Images: canvas resize to ~512px avatar/logo, ~1280px cover, stored as data URLs with a total-size guard; localStorage quota errors caught and reported.
- Messaging domain: `Envelope {id, senderId, sig, recipientIds, createdAt, expiresAt, hopBudget, size, type, ciphertext, dedupKey}`, `Receipt {messageId, recipientId, sig, storedAt}`, pure functions for enqueue, dedup, TTL expiry, hop decrement, bounded relay queue, per-recipient status reduction, group key-epoch bump. A `RelayTransport` interface with a `WebUnavailableTransport` implementation; native BLE/Noise/Ed25519/SQLite lives behind it in a separate Android task. Payload "ciphertext" field is a placeholder in web and labelled not encrypted.
- Routes: `/profile`, `/profile-edit`, `/mawkibs`, `/mawkibs/$id`, `/mawkib-editor`, `/messages`, `/messages/compose`, `/chat/$address`, `/contacts`, `/contacts/trust`, `/groups/$id`; navigation links from home, profile and map.
- Tests (vitest): profile validation/migration, Mawkib validation/filter/verification state, messaging rules (dedup, expiry, hop limit, queue bound, receipt only after store, per-recipient status, group rotation).
- Run lint, tests, build; check mobile screens with Playwright.
- AGENTS.md: record the transport-adapter boundary rule.

## Assumption
No AndroidHarness or offline-message schema documents exist in this project, and none were linked. I will follow the requirements above; if you share the GitHub repo link, the message envelope and helpers will be matched to it.