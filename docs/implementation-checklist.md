# Implementation checklist

## Mawkib onboarding and directory
- [ ] Define public vs private profile fields and owner roles
- [ ] Create signup/owner verification flow
- [ ] Create draft profile and image upload UI (preview, progress, retry, remove)
- [ ] Configure Storage bucket, file limits and owner policies
- [ ] Create database schema/migrations and RLS policies
- [ ] Add moderator review and approved/rejected status
- [ ] Publish only approved profiles
- [ ] Directory search and filters; Persian text normalization
- [ ] Map: select provider, license/terms, tile policy, confirmed location consent
- [ ] Offline/low-bandwidth loading, cached directory and retry behavior
- [ ] Empty/error/success states and accessibility
- [ ] Test owner, anonymous visitor, moderator, unauthorized user

## Validation and release
- [ ] Typecheck
- [ ] Unit/integration tests
- [ ] Lint
- [ ] Production build
- [ ] Dependency license and security audit
- [ ] Mobile RTL review and reduced-motion check
- [ ] Secrets scan and RLS/Storage policy review
- [ ] Deployment preview reviewed; production deploy only with explicit authorization
