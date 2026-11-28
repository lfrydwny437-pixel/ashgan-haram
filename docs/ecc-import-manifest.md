# ECC skills imported into AndroidHarness project skills

Upstream: https://github.com/affaan-m/ECC  
Pinned upstream commit: `4adeee6732a12d1540f49a4d50a38ce8c97f9a53`  
Upstream licence: MIT, copied to `third_party/ECC-LICENSE`.

Selected skill files copied to `.harness/skills/`:
- api-design
- backend-patterns
- security-review
- e2e-testing
- frontend-patterns
- verification-loop

Only these six skills were imported because they directly support this project's API, Supabase, upload security, RTL interface and QA workflows. The full ECC repository has thousands of files and includes Claude/Codex/Gemini-specific plugins, hooks and configs; copying everything would create collisions and enable unsupported actions.

AndroidHarness remains the active project skill loader via `harness.json`. The selected SKILL.md files are available under `.harness/skills`; ECC itself is not installed as a separate runtime, and its hooks/MCP adapters are not activated.
