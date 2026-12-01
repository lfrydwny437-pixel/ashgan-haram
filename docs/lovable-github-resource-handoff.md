# Lovable integration handoff — resources now in GitHub

## Target
Existing Lovable project: Ashiqan-e Haram (React 19, TanStack Start, Vite). The repository branch `harness-infra` now contains reusable resources, algorithms, data and AndroidHarness Skills. The GitHub branch is not automatically the same repository as the Lovable code workspace; import/sync is a separate step.

## Imported, ready to integrate
- Tanzil Uthmani Arabic Quran: 6,236 ayahs, 114 surahs, 30 juz, 60 hizb, 604 pages; original source text must stay verbatim.
- Adhkar: 85 records, Arabic plus English translation/transliteration/source fields. English is not Persian.
- Asma: 99 records, Arabic/transliteration/English meanings.
- Quran reader: loads Arabic from local dataset, fetches QuranEnc Persian Rowwad translation v1.1.3 one chapter at a time, checks verse IDs/count, and caches only verified chapters in IndexedDB.
- Geospatial utilities: Haversine, Qibla bearing, Persian search normalization.
- Pedestrian A*: typed implementation in `packages/core/src/geo/a-star.ts`; it requires a real verified pedestrian graph.
- Mawkib logical mesh: relationship graph from published Mawkibs, confirmed public coordinates and shared service tags; not radio mesh.
- Data schemas: service point, Mawkib profile, Mawkib relationship edge.
- Map pack manifest and PMTiles header validator; no map archive is bundled yet.
- Adhan 4.4.6 integration settings; not installed in Lovable.
- AndroidHarness/ECC selected Skills and project instructions in `.harness/skills`.

## Lovable implementation sequence
1. Import this branch's assets and `packages/core` into the existing Lovable project as a source package. Preserve the existing UI/routes; do not create a new app.
2. Quran: replace `src/routes/quran.tsx` sample content with a full 114-surah reader. Lazy-load Arabic data only when Quran route opens. Pair Persian edition per chapter through `assets/islamic/quran/quran-reader.js`, verify verse IDs and show edition/source/version. Use `indexeddb-store.js` for offline chapters, bookmarks and last-read state. Do not change canonical text.
3. Map: replace SVG demo grid and fabricated x/y pins with Leaflet 1.9.4 and an adapter for a real map provider. Do not show live-looking pins unless sourced and verified.
4. Offline maps: use PMTiles JS 4.5 only after an offline-permitted, region-bounded archive is generated, hashed and tested. The manifests currently say not generated.
5. Prayer/Qibla: install `adhan@4.4.6`; provide method, Asr, timezone, manual location and calculated/verified status. `Tehran()` is a user-selectable method, not a default for all Shia users.
6. Mawkib: use the enabled Supabase DB, but add Auth, tables, RLS, Storage and moderation separately. Public search must read published/approved records only.
7. SOS: implement the state-machine/atomic assignment and reassign flow from `docs/lost-pilgrim-sos-spec.md` in Lovable. Keep precise location private and opt-in.
8. Offline and privacy: IndexedDB/cache only for data intended for local use; never put private profiles, contact data or exact GPS in public cache.

## Dependencies
Install only in the actual Lovable package root, preserving `bun.lock`:
- `@supabase/supabase-js` (MIT), required for Supabase client.
- `leaflet@1.9.4` (BSD-2-Clause); add React Leaflet only if wrapper is useful.
- `adhan@4.4.6` (MIT).
- `pmtiles@4.5.0` (BSD-3-Clause) only when real offline tile archive is ready.
- `@supabase/ssr` only if SSR cookie/session flow needs it.

No runtime npm dependency has been installed by the GitHub resource import. The Lovable workspace previously returned `out_of_credits`; the AndroidHarness terminal bridge previously reported a stale tunnel. Do not state features are live until imported, coded, built and tested.


---

## Current execution override — 2026-12-01

For the current Lovable work, follow `docs/LOVABLE_EXECUTION_BRIEF_FA.md` and the current project instructions before following older recommendations in this historical handoff.

- The existing Lovable project is a local-only web/PWA prototype. Do not enable Supabase, Auth, cloud DB, Storage or remote publishing as part of the current UI task. The older Supabase/SSR integration sequence above is historical integration guidance, not approval to add a backend now.
- The current exact blocker is that `src/routes/profile.tsx` shows a fixed SVG avatar and still uses the legacy `useProfile()`; it does not offer a photo file picker. `src/lib/profile.ts` and `src/lib/images.ts` already contain the richer profile model and local image helpers, but they are not yet wired to that screen.
- P0: connect local photo selection, validation, resize, preview, persistence, replacement and removal; preserve `ah.profile` legacy fields.
- Next: complete profile UI, Mawkib UI/map/services integration, local-only caravan and SOS/notification flows, addressed local chat UX, browser geolocation consent flow, Quran/ziyarat integrity and mobile QA.
- Web prototype must never claim native BLE Mesh, native background delivery, signed destination receipts, Android Keystore encryption, real SOS delivery or offline navigation are working. Those belong to AndroidHarness/native implementation and physical-device tests.
- Latest Lovable project audit at this update: commit `9f0e6377c61bb09c189ece83b0f60527d3910209`; project is unpublished and Lovable returned `needs_attention / out_of_credits`. UI changes after that commit were blocked; 11 prior tests were reported passing on the previous partial work, but the latest set was not rerun.

