---
name: sos-workflow
description: Implement and review a privacy-safe lost pilgrim assistance request, helper assignment, cancellation, and reassignment workflow.
category: safety
---
# Lost Pilgrim / SOS
- Read `docs/lost-pilgrim-sos-spec.md` before designing or implementing.
- Treat SOS as sensitive safety data; don't expose names, precise location, contact info, or requests publicly.
- No false success states: confirm server receipt, display pending offline state if not.
- Use optional user-shared location; manual landmark must work without GPS.
- Use atomic server-side assignment/claim/release; prevent race conditions.
- Cancellation, release and resolution require confirmation and audit logs.
- When helper releases assignment, return request to the pool and notify visitor; keep assignment history.
- Prefer visitor confirmation for found/resolved; dispatcher override requires role and reason.
- Helpers must be verified and approved; avoid stranger direct-contact with minors.
- Show official emergency-services/onsite-authority escalation for urgent danger; never claim app replaces emergency help.
- Add tests for role access, concurrency, reassignment, cancel, resolution, offline states and retention.
- No schema/deploy changes until reviewed and explicitly approved.
