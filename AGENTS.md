# Ashgan Haram — Agent Working Agreement

## Mission
Build a trustworthy, polished Persian-first service for pilgrims and shrine visitors, with a practical Mawkib directory and Mawkib owner onboarding/profile uploads. Work incrementally, test, and preserve existing product decisions.

## Project facts and boundaries
- GitHub repository currently holds documentation and project scaffolding; executable app code is maintained in the connected Lovable project until intentionally migrated.
- Do not claim a package was installed, a feature works, or a build passed unless verified in the target runtime.
- Preserve Persian RTL, accessible mobile layouts, and low-bandwidth/low-end-phone support.
- No fake map pins, invented Mawkib profiles, fabricated statistics, or simulated upload success.
- Never commit secrets, API keys, access tokens, service-role keys, private user data, or environment files.

## Safe change protocol
1. Read README, docs/product-brief.md, docs/roadmap.md, docs/design-system.md, and relevant feature docs first.
2. Inspect the target runtime and dependency manifest before installing anything.
3. Keep changes additive; do not overwrite user work. If a target file exists, inspect and merge it.
4. Prefer stable, maintained, license-compatible libraries; install only packages used by code. Record version, license, reason, and test evidence.
5. For Supabase, use public anon/publishable key only on client; never use service-role key in browser. Require RLS for every exposed table/storage bucket and verify policies.
6. Auth/profile upload work must include input validation, file type/size limits, upload error handling, privacy consent, and moderation/status workflow.
7. Do not deploy, change production data, delete user content, or enable paid services without explicit confirmation.
8. Use tests and production build when available. Report blockers accurately.

## UX quality
- Mobile-first, Persian RTL, consistent tokens, no generic empty/loading screens.
- Loading, empty, error, offline, permission-denied, and success states must be designed.
- Respect reduced-motion preferences and avoid excessive animation.
- Profile uploads: preview, progress, cancel/retry, validation, and clear privacy explanation.
- Mawkib onboarding: simple step-by-step form; draft persistence only if safe and explained.

## Workflow
- Delegate independent research or reviews to read-only subagents when supported.
- Keep agent task boundaries explicit and have a lead reconcile results.
- For each change: summarize scope, list files, run checks, and note unresolved issues.
