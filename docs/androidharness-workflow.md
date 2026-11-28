# AndroidHarness + Lovable workflow

## Repository role
This GitHub repo provides project instructions, project-local Harness skills, a minimal Harness configuration, and checklists. The running app source remains in the Lovable workspace until a planned source migration.

## Suggested working loop
1. Open this repo in AndroidHarness and confirm the workspace path.
2. Ask the lead agent to read `AGENTS.md`, `HARNESS.md`, and relevant skills.
3. Delegate read-only work (research, security review, QA) as separate tasks when the active runtime supports subagents.
4. Have the lead consolidate recommendations and make a small implementation plan.
5. Use the Lovable-connected project as the code target. If agent credits/terminal access are unavailable, prepare a patch or command but don't claim it ran.
6. Review diff, tests, build, and verify changes before commit.

## Dependency gate
Before adding a dependency, confirm the app package root, existing imports, package manager and lockfile. Add only packages needed for a feature; document upstream license and reason. Avoid adding broad geospatial bundles or PWA plugins before use and compatibility verification.

## Features to implement in stages
- Mawkib owner registration/profile and image upload
- Moderation/review and approved public profiles
- Directory search, filters, and confirmed map locations
- Low-connectivity/offline-friendly read states
- Analytics with privacy-conscious, truthful metrics
- Security review: Auth, RLS, Storage policies and abuse reports

## No credentials in repository
Never place Supabase service-role keys, private API tokens, personal data or env files in Git. Use managed secret settings. Public client keys must still be protected by RLS.
