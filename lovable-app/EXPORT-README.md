# Lovable source snapshot export

This directory contains a source-code export of the existing Lovable project, read from the project file API. It is split into JSON bundles because the full export was too large for a single upload.

## Restore text source

From the repository root, run:

```bash
python lovable-app/export/extract.py
```

This reconstructs the source project under `lovable-app/` with the original relative paths, including `package.json`, `bun.lock`, all text source files, tests, configuration and routes.

## Export omissions (honest)

- `.env` was deliberately excluded to avoid exporting secrets or credentials. Create your own local env file only with the appropriate keys.
- Binary files were not included because the file reader returned binary image data as lossy text. Missing files: `public/favicon.ico`, `src/assets/shrine-1.jpg` through `shrine-4.jpg`. They must be recovered through a proper binary export or re-uploaded from originals.
- This is a source snapshot from the current Lovable commit, not a build/test verification. No dependency installation, typecheck or build has been run on the reconstructed export yet.
- The web/PWA source cannot itself prove the Android native BLE offline mesh works.

## Source origin

Lovable project ID: `3df686ec-5c7e-46b1-b205-d0580c8cb6aa`
Snapshot SHA: `fe5005830a5a9b5c059b9eebb371a122d32f1554`
Export branch: `lovable-export-full`
