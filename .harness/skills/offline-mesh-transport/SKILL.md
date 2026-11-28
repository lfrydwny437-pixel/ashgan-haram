---
name: offline-mesh-transport
description: Design and review privacy-preserving, offline, automatic peer discovery and store-and-forward messaging for Ashgan Haram.
category: android-networking
---
# Offline Mesh Transport

Read these before work:
- `docs/offline-messaging-architecture.md`
- `docs/android-mesh-permissions.md`
- `licenses/README.md`

Rules:
- User wants no repeated Bluetooth system pairing. Prefer automatic BLE advertising/scanning and automatic peer connections after one-time enable + OS permissions.
- Private messages must be addressed to selected cryptographic contacts, never broadcast in plaintext. One-time QR/fingerprint verification is acceptable; Bluetooth pairing every message is not.
- Distinguish queued locally, relayed, delivered to recipient device, and optionally read. Only a verifiable recipient receipt means delivered.
- Build durable database-backed store-and-forward; survive process death/reboot. Do not copy in-memory cache logic as the reliability layer.
- Deduplicate with stable message IDs; TTL/hop limits; queue quotas; expiry; retries/backoff; atomic receipt state; avoid loops.
- Use audited cryptographic protocols/libraries. Do not design custom cryptography or trust a README security claim without code review.
- Never reveal message body to relays. Minimize routing metadata and location; no GPS unless user explicitly consents.
- Radio availability depends on Bluetooth, permissions, app installed/running, background execution and nearby relay nodes. Never promise delivery or background operation is guaranteed.
- Test 2-device direct path, 3-device relay path, process-kill persistence, duplicate/replay, tampered signature, battery saver, force-stop, and offline start.
- Treat Zemzeme as a MIT reference, not a drop-in package. Preserve license notices if code is ever adapted and audit all transitive dependency licenses.
- No code or dependency is considered installed until actually integrated and built in the Android app runtime.
