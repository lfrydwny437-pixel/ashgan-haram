# ECC and AndroidHarness compatibility plan

## Scope
Prepare this repository for additive use of Everything Claude Code (ECC) patterns alongside AndroidHarness. Do not copy a complete external agent system or overwrite existing configs.

## ECC upstream
- Upstream: https://github.com/affaan-m/everything-claude-code
- Treat upstream as external; review its license and relevant directories before copying or installing.
- The repository already has AndroidHarness-native `AGENTS.md`, `HARNESS.md`, `harness.json`, and `.harness/skills/`.

## Compatibility decisions
- AndroidHarness-native config remains the source of truth for this workspace.
- Project instructions are shared through `AGENTS.md`; skill content is authored as plain `SKILL.md) with valid frontmatter and can be adapted to ECC/Claude Code where compatible.
- Avoid duplicate copies of each skill in multiple folders unless the runtime explicitly requires it. Prefer symlinks only when verified to work in AndroidHarness Linux workspace and Windows/macOS collaborators.
- Claude Code/ECC-specific `.claude/` agents, hooks, rules, and settings must be installed only after verifying current ECC version, exact schema, and active runtime support.
- Never import hook commands that run arbitrary shell or network scripts without reviewing and sandboxing. Start with read-only hooks and explicit permission prompts.
- Keep secrets out of repository; MCP servers are opt-in and separately approved.

## Safe adoption steps
1. Verify the actual ECC install and version in the AndroidHarness Linux home.
2. Review upstream license and installation manifest.
3. Inventory existing agent, skill, hook, MCP, and config files; do not overwrite.
4. Select a small subset: product research, frontend review, Supabase security, SOS safety review, QA.
5. Add/merge ECC files with backups; verify AndroidHarness and ECC parsers.
6. Test a read-only agent and a skill invocation before enabling hooks or MCP.
7. Record installed version, files, and verification output.

## Current status
This branch has ECC compatibility guidance and Harness-native agents/skills. ECC itself is not installed or runtime-verified here; do not claim otherwise.
