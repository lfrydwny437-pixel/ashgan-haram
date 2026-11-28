---
name: supabase-security
description: Secure Supabase Auth, database, Storage, Realtime, RLS, and user-generated content workflows.
category: backend
---
# Supabase security and implementation
- Read current schema and project configuration; never expose credentials.
- Browser code may use only public anon/publishable credentials. Service-role secrets stay server-side.
- Enable RLS for every exposed table. Policies must check ownership/role and least privilege.
- Use migrations, constraints, indexes and explicit validation; avoid destructive migrations.
- Storage buckets: define allowed MIME types and file size, private/public visibility intentionally, ownership path policy, and cleanup strategy.
- For Mawkib owner profile: draft -> submitted -> review -> approved/rejected; only approved profiles appear publicly unless product spec says otherwise.
- Uploads must handle preview, progress, cancel/retry, failures, and privacy notice.
- Test anonymous, owner, reviewer and unauthorized cases. No security claims without policy/test evidence.
