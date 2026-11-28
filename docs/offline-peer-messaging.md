# Offline peer messaging — one-send, store-and-forward, no repeated Bluetooth pairing

## Decision

**Primary phone-only mesh reference:** the native BLE mesh design in [Zemzeme Android](https://github.com/whisperbit-labs/zemzeme-android), audited at commit 0233c6fe7c0e371870532df87624c67b995d019e (MIT). It discovers peers through BLE advertising/scanning and relays packets through nearby phones. We will selectively adapt the transport concepts, not copy the whole application. Its current StoreForwardManager has in-memory queues and marks/removes messages before a destination-signed receipt is proven; that logic must be replaced by our durable database outbox and recipient ACK flow.

**No repeated Bluetooth pairing:** a user scans a trusted-circle invitation QR (or short code) once. The app stores the verified public-key identity. After the user enables Nearby Relay and grants Android's nearby-device permissions, peer discovery/connection is automatic; no Android Settings pairing for every message. Unknown peers are never auto-trusted.

**Optional transport adapter:** Google Nearby Connections can simplify discovery/transfer on devices with Google Play services and may use Bluetooth/BLE/Wi-Fi automatically. It still requires runtime permissions and mutual connection acceptance. Its SDK is not an open-source transport implementation, and it does not provide our multi-hop store-and-forward delivery logic.

**Important:** Android permission prompts and radio requirements cannot be bypassed. The app must implement the multi-hop queue, identity checks, encryption, expiry and recipient-signed delivery receipts. Wi-Fi Aware may be an optional direct-link fallback on supported devices; it is not universally available.

## User experience

1. Create a trusted circle once: family, travel group, Mawkib team or approved volunteer team. Share an invite QR in person.
2. Choose one recipient or a group, write the message, and press send once.
3. The message is committed to a durable local outbox before any radio attempt.
4. The app automatically discovers trusted Ashgan Haram peers while the user has enabled Nearby Relay. No need to revisit Bluetooth settings or choose a device for each message.
5. Devices exchange message inventories and transfer missing encrypted envelopes. Intermediate phones store and carry them onward when they later meet another peer.
6. The selected recipient's app stores and decrypts the message, then creates a signed receipt. The receipt itself can travel back through the relay network.
7. The sender sees per-recipient delivery status. The message stays in the outbox/relay queue until acknowledged, cancelled or expired under the chosen retention policy.

### Honest status labels

- **ذخیره‌شده روی گوشی** — saved locally; no other device has received it.
- **در صف ارسال آفلاین** — queued, waiting for a compatible peer.
- **رسیده به دستگاه واسط** — one nearby relay peer has accepted a copy; not delivered to the recipient.
- **در حال انتقال** — peer-to-peer forwarding is in progress.
- **تحویل به گیرنده** — only after the intended recipient device verifies, stores and acknowledges it.
- **خوانده‌شده** — optional explicit read receipt, separate from delivered.
- **منقضی / لغوشده** — no longer forwarded.

Never label a message delivered because the local SDK accepted a send call or a relay peer received it. Google documents that a successful sendPayload status means the payload was accepted by the Nearby stack, not that it was delivered to the endpoint.

## Message envelope and relay rules

Use a versioned, authenticated envelope:
- random unique message ID;
- sender public-key fingerprint;
- exact recipient key IDs (for group messages, current member key IDs/key epoch);
- created and explicit expiry timestamps;
- maximum hop count and current relay hop count;
- end-to-end encrypted ciphertext (no plaintext in relay store);
- ciphertext hash and origin signature;
- optional priority/category, never raw private location in the outer envelope.

The origin signature covers immutable message fields and ciphertext. Hop counters and transport metadata are mutable relay metadata; relay acknowledgements/custody events must be separately authenticated. Do not invent cryptography. Use vetted platform/library primitives with Android Keystore-protected private keys.

### Store-and-forward loop

1. Persist outgoing envelope in SQLite/Room before attempting transport.
2. On peer connection, verify peer identity against the user's trusted-circle allowlist.
3. Exchange a bounded inventory (IDs + version/expiry metadata), not entire message bodies.
4. Request only missing, unexpired messages within quotas and hop limit.
5. Validate schema, signature, hash, expiry, sender/group membership and size before storing.
6. Deduplicate by message ID; do not re-deliver the same message to the user twice.
7. Forward ciphertext to other eligible trusted peers according to the relay policy.
8. Recipient stores message, verifies/decrypts, and issues a signed per-recipient receipt.
9. Relay receipts until the original sender receives them; retain the sender's copy until receipt or expiry.

### Delivery and privacy policy

- Direct messages and group messages are addressed to selected key IDs/group membership, not public broadcast.
- A relay node may carry only encrypted payload. It cannot read message content.
- Do not expose a recipient's real name, phone number, exact coordinates or medical data in discovery beacons.
- Use opaque rotating discovery identifiers where feasible; stable human-readable names are not broadcast by default.
- A group membership change rotates the group key; removed members cannot decrypt future messages.
- User can cancel a message; a signed cancellation/tombstone propagates when peers meet. A cancellation cannot erase a copy already delivered or read.
- Use configurable expiration and storage quotas. “Keep trying until recipient receipt” means durable until acknowledgement or chosen expiry, not infinite retention with unlimited storage.
- Emergency message location/details are encrypted and shared only with explicitly selected trusted responders.
- For minors, trusted circles are invite-only and guardian/official-staff controlled; no public location feed or unsolicited private contact from strangers.

## Transport abstraction and fallbacks

Implement a PeerTransport interface so the protocol is independent from Android radio technology.

| Adapter | Role | Compatibility and limitations |
|---|---|---|
| Native BLE GATT mesh (Zemzeme reference) | Primary phone-only multi-hop transport | Automatic BLE advertising/scanning and GATT links; no system Bluetooth pairing per message. Requires our own robust queue, ACK, relay, battery and background work. Upstream StoreForwardManager must not be reused unchanged. |
| Google Nearby Connections | Optional transport adapter | Uses Bluetooth/BLE/Wi-Fi internally; requires Google Play services and runtime permissions. Both sides accept a new connection; may simplify peer links but has no application-level multi-hop queue. |
| Android Wi-Fi Aware (NAN) | Optional direct peer link / higher-throughput fallback | Android 8/API 26+, but not all hardware/OEMs support it; check feature and current availability. It creates direct links, not app-level multi-hop by itself. |
| Meshtastic radio adapter | Optional future long-range mode | Requires external compatible LoRa radio hardware. A phone alone does not become a LoRa mesh node. Not part of the standard phone-only MVP. |

The Web/Lovable preview cannot perform native Android BLE mesh or Nearby Connections. The real radio adapter must be implemented in the Android application (Kotlin/AndroidHarness). The web prototype may show local outbox and QR invite screens, but must not claim real radio communication.

## Background and battery

- Nearby Relay is an explicit user-controlled mode; show a persistent, truthful indication while it is active.
- When long-running communication is necessary, use the Android-supported foreground connected-device service and notification rules appropriate to the target SDK.
- Android may stop processes, restrict background service starts, or interrupt scanning/connection under battery policies. No 24/7 background-delivery promise.
- Use short discovery windows, adaptive backoff, a low-power mode, manual pause and clear battery-use disclosure.
- If the process is killed, the durable local outbox survives; the next app run or allowed worker/relay session resumes. Background retry timing is best-effort.

## Failure and safety

- No trusted peers in range: keep queued; do not show “sent”.
- Recipient not encountered before expiry: show expired/not delivered.
- Device without required Google Play services: select supported fallback or explain transport unavailable.
- Bluetooth/Wi-Fi/nearby permission disabled: show actionable status; do not repeatedly nag or bypass system permission.
- Conflicting copies: use unique event IDs and monotonic message lifecycle events; never silently resurrect a cancelled SOS.
- Rate-limit unknown or abusive peers; block keys; cap payload size, queue size, hops and per-peer quota.
- No public searchable SOS stream. SOS is a separate, consented workflow and never replaces local emergency services or onsite officials.

## First implementation scope

1. Local database schema for conversations, trusted members, outbox, relay cache, per-recipient receipts and tombstones.
2. Pure protocol/domain logic + unit tests (starter in packages/core/src/messaging/).
3. Android identity key store and invite QR, one-time trust ceremony.
4. Native BLE advertising/GATT transport adapter based on selectively reviewed Zemzeme concepts; no repeated Android Settings pairing for each message.
5. Durable Room/SQLite outbox and relay cache, inventory exchange, encrypted-ciphertext relay, dedupe, hop/expiry and destination-signed receipt propagation.
6. Foreground relay mode, notification, battery saver and Android permission handling.
7. Device matrix tests: two-device direct, three-device A→B→C relay, offline store-and-forward, duplicate, cancel, expiry, permission denial, process kill/restart, screen off and battery saver.
8. Add Nearby Connections or Wi-Fi Aware only as optional direct-link adapters if device tests show a real coverage gap.

Do not add mesh libraries or claim a finished mesh until the Android-native adapter and multi-device tests pass.


## Existing Zemzeme reference — selective use only

The upstream Zemzeme app contains additional internet-only transports (libp2p/ICE and Nostr) and a precompiled Go libp2p AAR of about 21 MB. Those are out of scope for the fully offline phone-only mode. Do not include the 21 MB Go AAR, Nostr or internet P2P in the offline build. The MIT licence applies to the repo's code, but each dependency keeps its own licence; produce a dependency SBOM/NOTICE review before copying any source. Keep only the BLE transport concepts relevant to offline operation.
