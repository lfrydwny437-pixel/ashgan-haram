# Lost Pilgrim / SOS — Product & Safety Specification

## Purpose
Provide a voluntary, privacy-respecting way for a visitor who feels lost or needs assistance to request help, and for authorized nearby helpers to coordinate until the request is resolved.

This feature is not a replacement for emergency services, police, medical care, official shrine/Arbaeen authorities, or guardian contact. In immediate danger, users must see a prominent instruction to contact official emergency services/onsite authorities.

## User flow (visitor)
1. Tap **I'm lost / I need help** (Persian UI label to be finalized with product/design).
2. Choose the request type: lost and need directions; separated from group/guardian; need accessibility assistance; urgent safety/medical help (medical/urgent cases show official-help prompt immediately).
3. Confirm request and share only the location they choose. Location permission is optional; manual landmark/meeting point entry is available.
4. See an active request card with state, assigned helper display name/role, a safe meeting-point instruction, and actions: cancel request, update details, mark resolved.
5. If the visitor cancels, the request is withdrawn and any helper assignment is released.
6. When reunited/found, visitor or authorized helper can mark **Found / Resolved**, with a confirmation step. The visitor is invited to confirm if able; a helper's resolution must not silently override a visitor's active report.

## Helper/volunteer flow
1. Authorized, vetted helpers see only active requests within the operational area, not public names or exact live coordinates.
2. Helper accepts request; assignment is atomic to prevent two helpers from being assigned at once.
3. Helper sees only minimum necessary information and a user-selected meeting point; no background tracking.
4. Helper can choose **Can't continue / Release assignment**. Confirm release, then request returns to the eligible pool and another helper can accept. The visitor sees the assignment change.
5. Helper can propose **Found / Resolved**; visitor confirmation is preferred. If visitor cannot confirm, an authorized dispatcher/moderator can close with documented reason and audit entry.
6. A helper may not reveal, export, or message personal data beyond what the task needs.

## Lifecycle state machine
- `draft`: not submitted
- `open`: visitor confirmed; available to authorized helpers
- `assigned`: helper atomically accepted
- `release_pending`: helper requested release; dispatch/automatic release policy applies
- `reassigned`: assignment released; request back in pool (can be represented as open plus assignment history)
- `resolved_pending_confirmation`: helper/dispatcher says visitor found
- `resolved`: visitor or authorized dispatcher confirmed
- `cancelled`: visitor withdrew request
- `expired`: request timed out and user/dispatcher was notified; never silently discard

Allowed transitions:
- draft -> open
- open -> assigned
- assigned -> open (helper releases; record reason and audit; then another helper may accept)
- assigned -> resolved_pending_confirmation
- resolved_pending_confirmation -> resolved (visitor confirms or authorized dispatcher closes)
- resolved_pending_confirmation -> assigned/open (visitor says still needs help; helper assignment retained or released by explicit choice)
- draft/open/assigned -> cancelled (visitor only; assignment release on cancel)
- open/assigned -> expired only after configurable timeout, notifications, and clear reopen option

## Confirmation and anti-abuse
- Every destructive or consequential action (cancel, release, resolve) requires a confirmation sheet with concise consequences.
- Resolution/cancellation require idempotent server-side operations and audit records.
- Use atomic claim/assignment (transaction or RPC) with concurrency checks.
- Rate limit new SOS requests, but never lock out genuine help; provide official-help escalation when throttled.
- Report abuse and block unsafe helpers. Helper role is granted only after vetting by authorized operators.
- For children or separated minors, do not publicly expose names, contact details, photos, or precise location. Show guardian/official-staff escalation. Avoid direct private contact between unverified strangers and minors.
- Minimize data retention; purge or anonymize location details after the operational retention period. Access to records is audited.

## Data model (proposal; no schema created)
- `help_requests`: id, requester_id (restricted), category, short_note (bounded), user_confirmed_location/meeting_point (optional), coarse operational area, state, created_at, updated_at, expires_at
- `help_assignments`: request_id, helper_id, assigned_at, released_at, release_reason, assignment_status
- `help_events`: request_id, actor_id, event_type, timestamp, metadata (strictly limited, no raw secrets)
- `helper_profiles`: verified role/status, coverage areas, availability; public profile fields minimized

## Security requirements
- RLS on every table; requester can read/update own request within allowed transitions.
- Helpers only see requests in authorized coverage and only while active/assigned.
- Atomic claim and release through server-side function/RPC; avoid race conditions.
- Never store service-role credentials in frontend.
- Exact GPS is opt-in and never publicly rendered. Prefer meeting-point/area location.
- Photo uploads not required for SOS; if enabled, avoid face/location metadata and moderation.
- No public feed of SOS requests, no searchable names, no open-ended private chat by default.
- Audit privileged actions; protect logs from PII and secret leakage.

## Acceptance criteria
- Visitor can submit, cancel, update and confirm resolution with clear states.
- Helper accepts; concurrent second helper cannot claim the same request.
- Helper releases assignment and request is available for replacement helper promptly.
- Visitor is informed of helper assignment and reassignment.
- Helper/dispatcher resolution requires confirmation and is reversible to still-needs-help when appropriate.
- Location sharing is optional; manual landmark works without location permission.
- Offline/low-connectivity handling clearly shows whether submission reached the server; no fake success.
- Accessibility, RTL, large text, and reduced-motion supported.
- Tests cover role boundaries, concurrency, cancellation, release/reassignment, resolution confirmation, expiration, abuse and location privacy.

## Operational policy questions (must be resolved before launch)
- Who verifies and authorizes helpers/dispatchers?
- Which official emergency contacts are displayed for the event/location?
- Which service areas and operating hours are staffed?
- What response-time expectations are shown (never promise unverified SLA)?
- What data retention period and guardian/child safety policy are approved?
- Who handles abuse reports and false SOS requests?
