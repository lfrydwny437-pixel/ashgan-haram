---
name: qa-release
description: Verify app changes with focused tests, build, accessibility, security and release checks.
category: testing
---
# QA and release review
- Identify project scripts and available runtime first; don't invent commands.
- Run focused tests then broader tests, typecheck, lint and production build when scripts exist.
- Verify mobile/RTL, empty/error/offline, form validation, upload failures, and accessibility.
- Check secrets, unsafe permissions, dependency licenses, dependency audit, RLS and Storage access.
- Report exact commands, outcomes and unverified checks; distinguish blocker from warning.
- Never deploy or publish without explicit authorization.
