---
name: offline-peer-transport
description: Design and review durable offline peer messaging, trusted circles, automatic discovery and store-and-forward relay on Android.
category: android
---
# Offline peer transport and durable delivery

Read docs/offline-peer-messaging.md and docs/offline-transport-license-review.md first.

- User sends once to selected people/group; durable outbox retries automatically when trusted peers appear.
- Never claim delivery on SDK enqueue or relay receipt; only destination-signed receipt is delivered.
- Use the audited Zemzeme BLE mesh as the primary architecture reference; selectively adapt only after per-file/dependency review. Nearby Connections is an optional transport adapter when Google Play services are available.
- Initial trusted-circle invitation is one-time in-app QR/code. Auto-accept only identities cryptographically matched to an already trusted member; never auto-trust unknown peers.
- Android still needs nearby permissions/radios. Do not bypass permission prompts. Background operation is best-effort and needs the proper visible foreground-service/notification path.
- Native BLE/GATT and Nearby Connections are link transports; neither replaces our application-level multi-hop store-and-forward protocol. Implement inventory exchange, durable queue, deduplication, hop budget, expiry, per-recipient ACKs and relay custody at application level.
- Encrypt direct/group payload end-to-end. Relays store ciphertext only. Do not broadcast private names, phone numbers, exact locations or medical details.
- Use vetted cryptography and Android Keystore; never write custom crypto or hardcode keys.
- Keep messages until recipient ACK or explicit expiry/cancel policy; use bounded quotas and no infinite retention.
- Keep private messaging invite-only/trusted-circle for minors; no unsolicited public stranger messages.
- Test on real devices: 2-device direct, 3-device A→B→C relay, offline queue, duplicate suppression, recipient ACK return path, cancellation, expiry, screen off, process kill, battery saver, permission denial and no-GMS fallback.
- Do not copy third-party code without an exact licence review. Do not claim mesh is functional until physical multi-device tests pass.

- Read docs/offline-messaging-architecture.md for the audited Zemzeme StoreForwardManager defects; do not reuse its in-memory queue, premature delivered marking, or post-enqueue deletion logic unchanged.
- Exclude Zemzeme's Nostr/libp2p internet transports and 21 MB Go AAR from the offline-only build.
