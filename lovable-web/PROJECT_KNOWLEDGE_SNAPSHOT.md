# Lovable project knowledge snapshot

Source project ID: 3df686ec-5c7e-46b1-b205-d0580c8cb6aa
Source commit: d902d823978833494233e4fe5f3c3dfa0a48660f

# Ashiqan-e Haram — persistent implementation requirements

Project identity: «عاشقان حرم | عتبات و زیارت», Persian-first RTL, mobile-first PWA for pilgrims. Work IN PLACE in this existing project. Never create a replacement project or remove existing routes, assets, saved data, or useful flows. Preserve the current visual language and refine the requested profile screen toward the supplied screenshot: deep navy/dark panels, teal highlights, cinematic cover image, circular avatar overlapping the cover, premium typography, mobile cards and clear RTL hierarchy.

## Existing functionality to preserve
Splash/onboarding, home and shrine carousel, map and service filters/detail sheets, services directory, SOS demo, Quran and ziyarat sample content (never fabricate missing scripture), companions demo, gallery/favorites, profile/settings, localStorage persistence, PWA and RTL. Keep all labels honest about demo/simulated location/content and never imply a server/radio works when it does not.

## Required pilgrim profile
Upgrade the basic local-only profile into a polished profile page:
- cover/backdrop image and circular avatar overlapping the cover; allow selecting/replacing user avatar and cover from device files, preview and crop/fit safely.
- editable display name, unique-looking handle (local-only unless a real account system is added), bio, optional contact/social links, profile visibility/status control (do not invent online presence; label local/offline status accurately).
- profile collections: saved places, favorite shrine/gallery items, bookmarks, user's own submitted Mawkibs if applicable.
- edit-profile dialog/screen with validation, cancel/save, persistence and image size/type handling.
- settings/customization entry points and reset actions with confirmation. No cosmetics/shop/plus/game features unless requested. No fake payments, fake account sync or unimplemented social links presented as live.

## Mawkib directory and complete Mawkib profile lifecycle
Add a distinct searchable Mawkib directory and dedicated profile/detail page. Add create/edit Mawkib flows with persistent draft/local data or database-backed records only when a working backend exists. Fields: Mawkib name, owner/contact, description, logo, cover/photos, exact map location (lat/lng and map pin), address/landmark, service categories (food, water, rest, medical, pharmacy, toilet, charging, accommodation, lost-and-found, senior/disability assistance and other relevant services), hours, capacity/current capacity where known, availability/open status, language/support notes, accessibility, facilities and announcements. Include search, category and status filters, map markers and directory cards, detail view, favorite/save, report flow, and a clearly defined verification indicator (never mark unverified records as verified). Allow owner to edit own listing; don't imply identity/ownership checks unless implemented. Make mock/sample entries visibly marked as samples. Keep all Mawkib list/profile data in a coherent model and connect it to the existing map/services rather than creating disconnected mock screens.

## Private and group offline messaging — UX and honest implementation boundary
Required semantics from prior discussion:
- Sender explicitly selects one or more individual recipients or a trusted group; messages are addressed private/group messages, NOT public broadcast.
- One send action queues durably on sender device. The queue automatically forwards ciphertext phone-to-phone through trusted nearby relays until each intended recipient receives it; no repeated manual Bluetooth pairing or settings navigation for each message.
- One-time contact trust/enrolment (e.g. QR identity/fingerprint) and explicit first-time Android OS permissions/radio activation. Do not promise perpetual background delivery; Android battery/background limits apply.
- Message envelope: unique ID, sender identity/signature, recipient IDs, created/expiry timestamps, hop budget, payload size/type, encrypted content, dedup metadata.
- Relay stores ciphertext only; deduplication, TTL/expiry, hop limit, bounded queue/storage and rate limits. Retry after interruptions. Separate relay receipt from destination delivery.
- A destination ACK is generated only after destination verifies and durably stores the message; signed per-recipient receipts are relayed back to sender. Multi-recipient status is per recipient: queued, relayed (not delivered), delivered, expired/failed. Read status is optional and distinct.
- Group membership changes require key rotation. Avoid exposing content or recipient details to unrelated nodes.
- When no network path exists, keep pending until expiry; never promise guaranteed delivery.
- Web/PWA cannot itself deliver native BLE mesh in the background or provide a dependable Android foreground service. Build accurate message/contact/conversation/queue/status screens and a clean service adapter boundary only. Do not simulate a sent/delivered real message: demo mode must be visibly labeled, use only local demo records, and show radio unavailable. Do not claim real E2E crypto or native delivery without a reviewed working native implementation.
- Android-native BLE/Noise/Ed25519/Room-or-SQLite implementation remains a separate AndroidHarness/native integration task. Respect the repo's offline-message schema and core messaging domain helpers in GitHub if available. Reimplement durable queue + destination ACK correctly; don't copy unsafe in-memory relay code unchanged.

## Quality and execution rules
Inspect current implementation and project history before edits. Keep backward compatibility with localStorage keys/data. Reuse assets/components/dependencies where possible; no paid APIs or unnecessary dependency bloat. Build responsive mobile-first Persian RTL with accessible forms and reduced-motion support. Connect new routes to navigation and link Mawkib cards/map pins. Run typecheck, lint, tests and build; fix issues. Test navigation, persistence, form validation, empty/error states and small-screen layout. Summarize changed files, actual test/build results and explicit limitations.