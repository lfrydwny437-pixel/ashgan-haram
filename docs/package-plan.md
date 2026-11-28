# Package installation plan for the Lovable application

The runnable Lovable application is a separate target from this GitHub source/resource branch. Package installation must happen in the actual Lovable app package root and preserve its Bun lockfile. This file is not a lockfile and does not report installed packages.

## First implementation set
- `@supabase/supabase-js` (MIT): app client for the already-provisioned Supabase database, Auth, Storage, and Realtime.
- `@supabase/ssr` (MIT): only if the TanStack Start SSR auth/session flow needs cookie-aware helpers.
- `leaflet` (BSD-2-Clause): initial mobile-friendly 2D map renderer.
- `@types/leaflet` (MIT): if the selected Leaflet release does not provide the needed types.
- `pmtiles` (BSD-3-Clause): only when a licensed Karbala offline tile archive exists.
- `adhan` 4.4.6 (MIT): prayer times and Qibla calculation, with explicit calculation method settings.

## Optional later packages
- `dexie` (Apache-2.0): only when structured offline records need IndexedDB management beyond native APIs.
- `fuse.js` (Apache-2.0): only if Persian-normalized native search is insufficient.
- `maplibre-gl` (BSD-3-Clause): only after performance tests justify WebGL/vector rendering on low-end Android.
- `rbush` (MIT): only once the Mawkib/location catalogue is large enough to need spatial indexing.
- `@turf/*` (MIT): add specific modules only when GeoJSON polygon/buffer operations are actually used.

## Avoid for the first app bundle
- GraphHopper (Apache-2.0) and OSRM (BSD-2-Clause) are server-side routing engines. Do not bundle their engines in the browser.
- Do not add `vite-plugin-pwa` blindly. Lovable's `@lovable.dev/vite-tanstack-config` manages the Vite plugin pipeline. Validate a supported TanStack Start/Workbox approach first.
- Do not install dependencies just to claim the project is "fully equipped". Every package must have a real import/use, version/lockfile entry and passing build.

## Current facts
- The existing Lovable `package.json` includes React 19, TanStack Start/Router, TypeScript, Vite 8, Vitest, Zod, React Hook Form and existing UI packages.
- At the last audit, Supabase JS/SSR, Leaflet, Dexie and Fuse were not present or imported.
- Supabase database provisioning is enabled, but schema, RLS, Storage buckets and application Auth integration are separate work.
- No npm package has been installed by this GitHub import commit.
