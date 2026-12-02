# Lovable project handover — selected conversation and edit history

Project: عاشقان حرم | عتبات و زیارت
Project ID: 3df686ec-5c7e-46b1-b205-d0580c8cb6aa
Snapshot commit: d902d823978833494233e4fe5f3c3dfa0a48660f

## Recent user requirements captured in Lovable project history

- Continue and complete the existing project in place; do not create a replacement project.
- Preserve working routes, current visual language, text, shrine photos, logo/emblem, localStorage keys/data.
- Do not generate replacement images, redesign logo/assets, add paid APIs, backend, Supabase, auth, cloud sync, or runtime dependencies unless truly required.
- Upgrade pilgrim profile: cover/backdrop, circular avatar, editable profile, bio, handle, status, social links, saved collections/places, customization.
- Complete Mawkib ecosystem: directory, profile, create/edit, images, coordinates, services, capacity, availability, contact/details, search/filter and map integration.
- Provide an offline addressed messaging interface, but clearly separate the local-only PWA demo from actual native BLE mesh delivery. Never fake real delivery, encryption, or background relay.
- Keep Persian-first RTL, mobile-first, preserve existing data, and test navigation, persistence, forms, errors, small screens, lint/typecheck/tests/build.

## Edit history
- 256eaa969270d38c7ac4e6e5eacfe2aff0106f4e — Built Persian RTL web app (2026-11-27)
- 0716ae2a6b53a76a835330ab956bfca86ee418a9 — Added intro, profile & settings (2026-11-28)
- fe5005830a5a9b5c059b9eebb371a122d32f1554 — Added profiles & Mawkib flow (2026-11-29)
- 3c1f14faffb5b25cf404c9ca792a3109131dcfa7 — Update plan (2026-11-30)
- 9f0e6377c61bb09c189ece83b0f60527d3910209 — Drafted Mawkib & profile plan (2026-11-30)
- d902d823978833494233e4fe5f3c3dfa0a48660f — Added map location panel (2026-12-01)

## Exclusions and limitations of this snapshot
- Never copy `.env` or secret values into GitHub. Recreate required variables privately if later needed.
- Lovable reported 4 binary assets: `public/favicon.ico`, `src/assets/shrine-1.jpg` through `src/assets/shrine-4.jpg`. The current Lovable file-reading interface exposes binary bytes as text and cannot safely preserve them through the UTF-8 GitHub file writer. Do not treat this snapshot as asset-complete until those exact originals are transferred with a binary-safe export or the Lovable GitHub sync.
- No database rows, storage objects, auth users, deployment state, secrets, or hosting configuration are included in a source-code snapshot.
- No dependency installation, typecheck, lint, test, build, or deploy was performed during this import.
