# Offline peer transport — source and licence review

Review date: 2026-11-28. This is a source review and reuse decision, not legal advice. Verify the exact upstream tag/commit and licence files again before copying code into a release.

## Selected transport

### Zemzeme Android / BLE mesh reference
- Upstream: https://github.com/whisperbit-labs/zemzeme-android
- Audited snapshot: 0233c6fe7c0e371870532df87624c67b995d019e; release v2.0.7 at 1f7fde8cd4f81c50524443706734462f866edffb.
- GitHub metadata and upstream LICENSE declare MIT. Local copy is licenses/ZEMZEME-MIT.txt; retain copyright and permission notices for any copied/substantial code.
- Upstream README says the app combines BLE mesh with separate internet-dependent libp2p and Nostr transports. For the offline app, only the BLE parts are relevant; do not bundle the internet transports or the large 21 MB precompiled Go AAR.
- The upstream StoreForwardManager was inspected: message queues are process-memory collections, messages are marked delivered before the send delegate runs, and cache entries are removed after enqueue rather than after a proven destination receipt. Do not reuse this StoreForwardManager unchanged. Rebuild durable Room/SQLite outbox, recipient receipts, retry, expiry and deduplication.
- The upstream app depends on Nordic BLE, BouncyCastle, Tink, ZXing, AndroidX and other components. MIT on the main repository does not relicense these dependencies; inspect exact versions and produce a third-party NOTICE/SBOM before importing code.
- Decision: primary BLE architecture reference and possible selective adaptation after per-file/dependency review. No upstream source code has been copied yet.

### Google Nearby Connections
- Official overview: https://developers.google.com/nearby/connections/overview
- Android setup/permissions: https://developers.google.com/nearby/connections/android/get-started
- API reference: https://developers.google.com/android/reference/com/google/android/gms/nearby/connection/ConnectionsClient
- Official sample: https://github.com/android/connectivity-samples/tree/main/NearbyConnectionsWalkieTalkie
- API model: Google Play services SDK/API; it is not an MIT/BSD open-source transport implementation that we vendor into our repository. Use through its published SDK and applicable Google terms.
- Google Developers documentation says its code samples are Apache License 2.0. The linked connectivity-samples repository was archived on 2025-07-10; use it as a reference only, not as a maintained dependency.
- Important behavior: the API combines Bluetooth/BLE/Wi-Fi, works peer-to-peer without internet, but requires nearby permissions and both endpoints must accept a new connection. A successful SDK payload enqueue does not prove remote delivery. Nearby SDK usage/performance/device metrics may be collected by Google Play services; disclose this and assess privacy policy.
- Decision: preferred Android adapter; no source copied.

### Android Wi-Fi Aware (Neighbor Awareness Networking)
- Official guide: https://developer.android.com/develop/connectivity/wifi/wifi-aware
- Android platform API, no third-party source copied.
- Available from API 26, but not every Android device supports the hardware feature. App must check FEATURE_WIFI_AWARE and isAvailable(); permissions and radio state apply.
- Creates direct peer links without an access point. It does not implement our multi-hop durable store-and-forward queue.
- Decision: optional fallback after hardware and OEM compatibility tests; no source copied.

## GitHub implementations inspected

| Repository | Declared licence status | Technical notes from upstream README/metadata | Reuse decision |
|---|---|---|---|
| https://github.com/bangash40/disaster-mesh | GitHub API returned no SPDX licence; no root licence file was found in inspected paths | Flutter prototype; describes Nearby Connections P2P_CLUSTER, SQLite outbox, duplicate suppression, hop limit and store-and-forward. README says larger multi-device field tests, battery profiling and Android 12+ coverage are pending. | Architecture reference only; do not copy source without explicit licence/permission and code/security audit. |
| https://github.com/jangkayl/ResQMesh | GitHub API returned no SPDX licence; no root licence file found in inspected paths | Native Kotlin/Compose BLE GATT with optional L2CAP; README says Nearby Connections/Wi-Fi Direct inactive. README reports intermittent far-end delivery loss and says operational reliability is unproven. | Architecture reference only; do not copy source without explicit licence/permission. |
| https://github.com/hydra-eng/resq-mesh | GPL-3.0 | Early Android BLE mesh project; README says version is early development and not field-validated. | Do not import into this project unless the whole distribution's GPL obligations are intentionally accepted. |
| https://github.com/rio-ARC/Alert-Net | MIT (GitHub repository metadata) | Offline-first Android communications candidate; not yet adopted or field-validated by Ashgan Haram. | Potentially reusable only after source/security/build audit; preserve MIT copyright and licence notice for any copied code. No code copied. |
| https://github.com/nj1i6t6/IgniRelay | AGPL-3.0 | Flutter/native BLE emergency relay project. | Do not import into this project without an explicit AGPL compatibility decision and complete source/network-copyleft review. |
| https://github.com/meshtastic/firmware | GPL-3.0 | Open-source LoRa mesh firmware for compatible external radio devices. | Optional hardware bridge only; not a phone-only solution. No firmware copied. |
| https://github.com/meshtastic/Meshtastic-Android | GPL-3.0 | Android companion app for Meshtastic radios. | Reference only; requires external radio hardware, not a standalone phone mesh. No app code copied. |

## Primary BLE reference and local licence record

Zemzeme Android is MIT-licensed in GitHub metadata and its pinned LICENSE is copied to licenses/ZEMZEME-MIT.txt. See docs/offline-messaging-architecture.md for the audited source paths and limitations. Only the BLE mesh architecture is considered; internet-only libp2p/Nostr parts and the bundled Go AAR are excluded from the offline design.

## Core code written for Ashgan Haram

The small protocol/domain module under packages/core/src/messaging/ is original project code, dependency-free, and does not copy any of the repositories above. It only models message envelopes, queue eligibility and per-recipient receipts. It does not implement cryptography, radio transport, background scanning, persistence or delivery. Those require native Android integration and real-device tests.

## Reuse gate

Before any third-party source copy:
1. Pin exact upstream commit/tag.
2. Confirm repository and all transitive component licences.
3. Keep required copyright/licence/NOTICE texts.
4. Review for vulnerabilities, hard-coded endpoints/keys, telemetry, unsafe permissions and data leakage.
5. Verify build compatibility with target Android min/target SDK and device ABI.
6. Run two-device and three-device tests plus queue/receipt/security tests.
