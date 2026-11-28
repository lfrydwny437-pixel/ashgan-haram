# Dependency audit — Ashiqan-e Haram / عاشقان حرم

Audit date: 2026-11-28

## Execution target

The executable frontend currently lives in the Lovable project "Ashiqan-e Haram" (TanStack Start, React 19, TypeScript, Vite 8, Bun lockfile). The GitHub repository `lfrydwny437-pixel/ashgan-haram` currently contains documentation only and has no executable source tree or package manifest. Installing npm packages in that docs-only repository would not install them into the app.

## Current runtime manifest audit

Read from the Lovable project's current `package.json`:
- React 19, TypeScript 5.8, TanStack Start/Router, Vite 8.1.7, Vitest 4.1.12 and existing UI/form/validation dependencies are present.
- `@supabase/supabase-js`, `@supabase/ssr`, `leaflet`, `dexie`, and `fuse.js` are not listed.
- Current source search found no imports/usages of those five packages.
- Supabase-managed database reports enabled, but that alone does not install a client SDK or configure authentication, tables, storage buckets, or RLS.

## License review of candidate dependencies

| Package | Upstream repository | License source checked | Intended use | Installation decision |
|---|---|---|---|---|
| `@supabase/supabase-js` | https://github.com/supabase/supabase-js | Repository LICENSE: MIT | Browser/server-safe Supabase client for Auth, Postgres, Storage, Realtime | Required when implementing Mawkib backend integration |
| `@supabase/ssr` | https://github.com/supabase/ssr | Repository LICENSE: MIT | Cookie/session helpers for SSR framework integration | Add only when SSR auth/session implementation requires it |
| `leaflet` | https://github.com/Leaflet/Leaflet | Repository LICENSE: BSD-2-Clause | Lightweight interactive map | Candidate for real map UI; do not add until map source/tile plan is selected |
| `dexie` | https://github.com/dexie/Dexie.js | Repository LICENSE: Apache-2.0 | IndexedDB wrapper | Defer until structured offline records justify it; native IndexedDB is enough for smaller needs |
| `fuse.js` | https://github.com/krisk/Fuse | Repository LICENSE: Apache-2.0 | Fuzzy search for Mawkib and service directory | Useful optional improvement; current search can first be improved with Persian normalization and tested native filtering |
| `vite-plugin-pwa` | https://github.com/vite-pwa/vite-plugin-pwa | Repository LICENSE: MIT | PWA service worker and caching | Defer: current Vite config is managed by `@lovable.dev/vite-tanstack-config`; compatibility must be validated before changing plugin pipeline |
| `@turf/turf` | https://github.com/Turfjs/turf | Repository LICENSE: MIT | GeoJSON spatial operations | Do not add as a full umbrella package unless actual spatial geometry operations require it; prefer specific modules |
| `rbush` | https://github.com/mourner/rbush | Repository LICENSE: MIT | Spatial index for large point sets | Defer until Mawkib dataset volume requires spatial indexing |
| `adhan` / Adhan JS | https://github.com/batoulapps/adhan-js | Repository LICENSE: MIT | Prayer-time and Qibla calculations | Feature-specific, not needed to enable Mawkib profiles or uploads |
| `jalaali-js` | https://github.com/jalaali/jalaali-js | Repository LICENSE: MIT | Jalali/Gregorian date conversion | Not needed for current display; existing Intl formatter is already present |

## Minimal next install set

When the Lovable build agent or connected terminal is available:
1. Install `@supabase/supabase-js` only after confirming the project is not already receiving the client through a Lovable-managed runtime integration.
2. Add `@supabase/ssr` only if cookie-based SSR authentication is actually implemented in this TanStack Start project.
3. Add `leaflet` only after choosing a licensed tile provider and implementing the real map route.
4. Defer Dexie/Fuse/PWA/Turf/RBush/Adhan/Jalaali until their features are ready and bundle/build impact is measurable.

## Current blocker and truthfulness

No package was installed by this audit. The Lovable agent currently rejects build requests with the workspace-credit error `out_of_credits`. The local terminal bridge also reported that its tunnel-client had not been seen for 300 seconds. No files in the actual Lovable project were changed by this dependency audit, and no lockfile/build verification was performed. Do not report installation or runtime readiness until a package-manager install and app build have succeeded.
