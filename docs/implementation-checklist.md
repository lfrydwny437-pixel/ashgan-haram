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


## Lost Pilgrim / SOS
- [ ] Define verified helper/dispatcher roles and operating zones
- [ ] Create SOS request lifecycle and schema migration
- [ ] RLS for requester/helper/dispatcher; location privacy
- [ ] Atomic accept/claim and release/reassignment
- [ ] Cancel request with confirmation and release assigned helper
- [ ] Found/resolved confirmation and dispatcher override with reason
- [ ] Optional GPS and manual landmark fallback
- [ ] Rate limiting, abuse reporting, retention, guardian/official escalation
- [ ] Test race conditions, roles, cancellation, release, reassignment, resolution, offline and expiry


## Open-source resources and assets
- [x] Research resource candidates and licenses (catalog only; dependency installs pending)
- [x] Add service-category JSON catalog
- [x] Add service-point JSON schema
- [x] Add dependency-free geospatial helper starter (distance, bearing/Qibla, nearest sort, search normalization)
- [x] Add algorithm sanity test vectors
- [ ] Review/execute algorithm tests in the actual app runtime
- [ ] Confirm final map renderer, tile source, offline region format, and routing service
- [ ] Select Quran text edition, verify exact source/license/attribution and validate integrity before bundling
- [ ] Import font files and license notices only after size/rendering review
- [ ] Pin dependencies and run install/build/typecheck/test in Lovable project once app scaffold exists
- [ ] Mesh is research-only; no fake mesh connectivity or UI status until compatible devices and protocol are tested


## Offline Mesh Messaging
- [ ] Review Zemzeme/Bitchat BLE mesh source and MIT notices before selective code adaptation
- [ ] Perform separate license/SBOM audit for all transitive libraries used by copied components
- [ ] Implement automatic BLE peer discovery after one-time opt-in; no repeated system pairing per contact
- [ ] Implement one-time QR/fingerprint contact identity verification
- [ ] Implement destination-addressed encrypted direct/group messages
- [ ] Implement durable sender outbox and relay store-forward queue (survive process death/reboot)
- [ ] Implement deduplication, TTL/hop budget, expiry, quotas, retry/backoff and conflict handling
- [ ] Implement destination-signed delivery receipts; distinguish queued, relayed, delivered and optional read
- [ ] Verify relays cannot read message bodies and minimize routing/location metadata
- [ ] Add Android BLE/Nearby permissions, foreground service and transparent battery controls
- [ ] Test two-phone direct, three-phone relay, process-kill recovery, no path, Bluetooth off, permission denial and battery saver
- [ ] Never claim guaranteed delivery; validate on real devices and vendor Android builds
