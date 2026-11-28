# Mawkib Network (Mawkib Mesh) — Implementation Specification

## Goal
Add a real, searchable network of community Mawkibs to Ashiqan-e Haram. Mawkib organizers can submit a public profile with images and service details; visitors can browse and find help; organizers receive privacy-friendly aggregated engagement statistics.

## Project state at specification time
- Existing Lovable project: Ashiqan-e Haram (mobile-first Persian RTL).
- Existing directory data is simulated; clearly label it and do not present sample records as verified.
- Lovable-managed Supabase database was provisioned and reports enabled.
- The Lovable AI build message could not be sent because the workspace has no credits. Therefore, this specification is recorded but the app feature and dependencies have NOT been installed/implemented yet.
- Do not publish/deploy until reviewed.

## Feature UX
### Visitor discovery
- New route and entry points: “شبکه موکب‌ها” / “موکب‌یار”.
- Search name, services and area; category filters; card/list and map views using current app map if available.
- Public detail page with cover, logo, gallery, description, public location, operating hours, service/capacity information the organizer elects to share, current status, last update, and optional public contact channel.
- Show “اطلاعات نمونه” for demo content; “تأییدنشده” for pending profiles; “تأییدشده” only after moderator review.
- Never imply a status is live unless the owner recently updated it. Show last-update time and stale status.

### Organizer registration and management
- Registration wizard: Mawkib name, type/category, service tags, description, optional logo/cover/gallery, public map pin and area, schedule, selected service/capacity fields, optional public contact, and consent to publish.
- Clear preview of exactly which profile fields/images/location will be public before submission.
- Management dashboard: edit own profile, update status (open/closed/temporarily unavailable), update service availability, manage images, view aggregate stats, submit profile for verification, and see review status.
- Organizer account is intended for responsible adult representatives. Avoid collecting private identity documents, precise home locations, sensitive personal data, or minors' contact information. Public contact is optional.

### Moderation and trust
- Status workflow: draft → pending_review → approved/verified or rejected; changes that materially affect public listing may return to review.
- Admin/moderator-only verification and review tools. Never let ordinary owners self-assign verified status.
- Report listing / flag inaccurate information; rate-limit submissions and protect against spam.
- Verified badge is only based on completed moderation, never sample data.

### Network / “Mesh” concept
- Build a logical Mawkib network/cluster, not a false claim of device-to-device mesh networking.
- Connect profiles by shared service tags, nearby public locations, and organizer-selected coordination tags.
- Provide a graph/cluster or network view with filters, cards, and direct profile links.
- Realtime updates only when the backend actually receives an update. Use offline cache/queued changes only where conflict handling is safe.

### Analytics
Aggregate counts per profile and date window: profile views, gallery views, service interactions, map/directions taps, and outbound-contact taps (if any).
- Do not track individual visitors or collect sensitive analytics.
- Owner and authorized moderator can view only the appropriate aggregates.
- Include privacy-conscious event deduplication/rate limiting and meaningful empty states.
- Analytics are approximate and should be labeled accordingly.

## Data model (suggested)
- `profiles`: auth user id, display name/avatar (private account fields separate), created_at.
- `mawkibs`: id, owner_id, slug, name, category, description, public_area, public_location (only intended public pin), hours_json, services_json, capacity_json (optional), public_contact (optional), listing_status, verification_status, updated_at, created_at.
- `mawkib_media`: id, mawkib_id, owner_id, kind (avatar/cover/gallery), object_path, alt_text, sort_order, created_at.
- `mawkib_reports`: id, mawkib_id, reporter_id nullable, category, description, status, created_at (limit report text and rate).
- `mawkib_analytics_daily`: mawkib_id, date, event_type, count (aggregated; no visitor identities).
- `mawkib_tags` and `mawkib_tag_links`: controlled category tags and links for mesh clusters.
- `moderation_actions`: moderator id, target, action, timestamp, note; only trusted moderators can write.

Use the database's existing identity and project schema conventions; avoid duplicating account identity or exposing private profile fields. Exact schema is subject to implementation review.

## Security / permissions
- Enable RLS for every app table and verify policies using test users and roles.
- Visitors: read only published public Mawkib fields/media; no private account/profile data.
- Owners: create/edit only their own draft/pending listing and media; cannot approve, verify, or edit analytics counters directly.
- Moderators: explicit trusted role assignment from a protected server-side/admin mechanism; never infer moderator access from user-editable metadata.
- Analytics: only owner of the corresponding listing and moderator may read; event increments must use protected server-side logic or constrained RPC.
- Storage: buckets/prefixes for avatars, covers, and gallery; allow image MIME types (JPEG/PNG/WebP), sensible per-file limits, validate actual image content server-side where possible, and use owner-scoped paths. Public read only for media belonging to published listings; uploads/deletes restricted to owner and appropriate listing state. Do not create unrestricted upload/delete policies.
- Keep secret/service-role keys server-only. Frontend uses publishable key with RLS.
- Public location is explicitly a Mawkib location, not organizer's home address.
- Optional public contact should be limited and reviewed; don't expose private phone numbers by default.

## Dependencies
Audit the current package manifest before adding anything. Prefer the existing React/router/UI components and minimal additions. Add the official Supabase JS client only if the current project lacks it and the implementation requires it. Avoid adding analytics, graph, image, or map packages until an existing feature/library cannot support the task.

## Acceptance criteria
1. Browse/search/filter works without account.
2. Organizer can register, upload validated images, preview and submit a listing.
3. Listing remains pending and is not labeled verified until moderator review.
4. Owner can edit listing and update status; other users cannot.
5. Public can read only published listing details and public media.
6. RLS and Storage policies are tested with anonymous, owner, other-user, and moderator roles.
7. Mawkib Mesh view is populated from actual database relationships, with a clear empty state.
8. Aggregate analytics work without identifying individual visitors.
9. Mobile RTL accessibility, loading/error/retry, offline/empty states, reduced-motion behavior.
10. Run tests, lint, and production build; fix failures before asking for review.
11. No deployment/publication until owner reviews.

## Build handoff
Send this specification to Lovable's project agent when workspace credits are available. Its build chat is currently blocked by the workspace-credit error. Database provisioning succeeded, but no code edits, dependency installation, bucket creation, policies, or authentication configuration have been completed.
