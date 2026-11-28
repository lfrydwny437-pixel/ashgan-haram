# Offline messaging core (domain starter)

This module is original, dependency-free project code for message envelope validation, per-recipient receipt tracking, expiry and relay eligibility.

It does **not** implement encryption, signature verification, secure key storage, database persistence, Nearby Connections, BLE, Wi-Fi Aware, background scanning or a production messenger. Those belong in the Android-native transport/storage layers.

Before relay:
1. Verify the sender's origin signature and ciphertext SHA-256 using vetted cryptography.
2. Validate recipient/group membership and envelope schema.
3. Persist atomically in SQLite/Room.
4. Apply size, rate, expiry and hop limits.
5. Exchange missing IDs with trusted peers only.

The origin signature must cover immutable origin fields plus ciphertext; hopCount is mutable relay metadata and is intentionally excluded. Add authenticated per-hop custody/relay records in the native layer. Never trust a relay's claimed recipient delivery. Only a signed receipt from the intended recipient marks that recipient delivered.

See docs/offline-peer-messaging.md and docs/offline-transport-license-review.md.
