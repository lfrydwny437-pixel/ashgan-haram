---
name: mawkib-platform
description: Build the real Mawkib directory, owner onboarding, image uploads, moderation, analytics and Mawkib network.
category: product
---
# Mawkib platform

- Read `docs/mawkib-network-spec.md` and the resource/implementation manifests before coding.
- Only owner-submitted, published profiles appear in public discovery; verification badge requires moderator approval.
- Profile uploads must validate actual image type/size, show preview/progress/retry and use owner-scoped Storage paths.
- Enable RLS for all exposed tables and Storage operations. Test anonymous, owner, moderator and unauthorized access.
- Collect only the public Mawkib location, never the owner's home location. Contact fields are optional and private by default.
- Build "Mawkib Mesh" as a database-backed relationship graph using public service tags and confirmed public coordinates; do not call it Bluetooth or device-to-device mesh.
- Use Supabase Realtime only for states actually updated on the server. Show "last updated" and stale-state labels.
- Analytics must be aggregated and privacy-friendly; no individual visitor tracking.
- Demo/sample Mawkibs must never appear as verified or live.
