# AndroidHarness Project Setup

Use this file as the AndroidHarness workspace guidance for this repository.

## Current stage
This repo is project documentation and agent setup. The runnable frontend is in the connected Lovable workspace; verify before editing or installing. Avoid treating this docs repository as the app package root.

## Preferred task flow
1. Read `AGENTS.md` and project docs.
2. Research only what is needed; favor official docs and upstream repositories.
3. Plan small changes with acceptance criteria.
4. Implement in the actual app workspace, not in docs-only repo, unless explicitly migrating source here.
5. Test relevant functionality, typecheck, lint, and production build.
6. Review security, RTL, mobile, accessibility, offline/error states.
7. Provide a truthful completion report and commit only intentional files.

## Agent roles
Use configured Harness agent profiles if available:
- product-research: research user needs, requirements and acceptance criteria, read-only.
- frontend-ux: mobile-first Persian RTL UI and accessibility.
- backend-security: Supabase schema, Auth, RLS, Storage policies; security review first.
- qa-review: test plan, edge cases, type/build checks, read-only unless asked.

Do not assume a Mesh framework is installed. Multi-agent delegation is only a capability when supported by the active AndroidHarness runtime.
