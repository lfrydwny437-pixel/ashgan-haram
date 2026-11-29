# Lovable PWA source export

Exported from the existing Lovable project **Ashiqan-e Haram** (project ID `3df686ec-5c7e-46b1-b205-d0580c8cb6aa`) at source commit `fe5005830a5a9b5c059b9eebb371a122d32f1554`.

All 105 UTF-8 source/config/test files were retrieved from Lovable and copied under `apps/lovable-pwa/`.

## Excluded files

- `.env` was intentionally excluded because it can contain credentials. Use `.env.example` as a template; never commit actual secrets.
- `public/favicon.ico` and `src/assets/shrine-1.jpg` through `shrine-4.jpg` are binary assets. The Lovable source reader returned lossy text for them, so they were not copied as corrupt files. Restore these five original binaries from the Lovable project before building.
- The separately provided splash/brand image was not yet included in this source export.

## Current implementation scope

- Includes the existing splash, home, map, services, SOS, Quran/ziyarat, companions, gallery, profile/settings, Mawkib directory/editor/details, and locally addressed messaging UI.
- The messaging feature stores addressed drafts locally. It does NOT implement native BLE mesh, cryptographic end-to-end delivery, background relaying, or destination-confirmed receipts.
- The current splash source still contains the prior 5.5-second intro. The new provided image and the requested 0-to-100 auto-entry timer were not applied because the Lovable workspace ran out of credits.

## Build and verification

From this directory, run `bun install` (or `npm install`), then `bun run lint`, `bun run test`, and `bun run build`.

Lovable's latest recorded agent run reported that the 11 tests and browser flow checks passed and compilation succeeded, but lint formatting errors remained when its credits ran out. Those results belong to the Lovable environment; this GitHub export has not yet been independently built because the original binary assets are missing.

## Environment setup

Copy `.env.example` to a private `.env.local` or configure variables in the deployment host. `SUPABASE_SERVICE_ROLE_KEY` is server-only and must never be placed in any `VITE_` variable or committed.