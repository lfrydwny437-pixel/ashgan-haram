# Third-party license records

## Zemzeme Android (reference implementation)
- Upstream: https://github.com/whisperbit-labs/zemzeme-android
- Audited snapshot: `0233c6fe7c0e371870532df87624c67b995d019e`
- Audited release tag: `v2.0.7` at `1f7fde8cd4f81c50524443706734462f866edffb`
- License copied from upstream `LICENSE`: MIT.
- Local copy: `licenses/ZEMZEME-MIT.txt`
- Original notices: Copyright (c) 2026 Zemzeme Contributors; Copyright (c) 2024 bitchat Contributors.
- Intended use: study/possible selective adaptation of BLE discovery, packet relay, Noise integration and store-forward design. No upstream source code has been copied into this repository yet.
- MIT permission requires retaining copyright and permission notices in copies/substantial portions.
- The upstream app's third-party dependencies (AndroidX, Nordic BLE, BouncyCastle, Tink, libp2p, etc.) have their own licenses. Zemzeme's MIT license does **not** relicense those dependencies. Any actual source extraction requires a dependency-by-dependency NOTICE/SBOM review.

## Other references (not copied)
| Project | Upstream license | Decision |
|---|---|---|
| Google Nearby Connections | SDK/API از طریق Google Play services؛ نه یک کتابخانهٔ متن‌باز قابل vendoring. نمونه‌کدهای رسمی مستندات Apache-2.0 هستند | گزینهٔ transport مکمل؛ نیازمند Play services و مجوزهای Android؛ بدون صف چندمرحله‌ای داخلی |
| Meshtastic Android + firmware | GPL-3.0 | Reference only; designed for compatible LoRa radio hardware, not phone-only transport |
| Briar | GPL-3.0-or-later | Reference only; substantial independent architecture and copyleft obligations |
| Nordic Android nRF Mesh Library | BSD-3-Clause | Reference only; Bluetooth Mesh provision/configure/control for mesh devices, not a complete phone-to-phone messenger |

Only `ZEMZEME-MIT.txt` is copied as a license text in this repository. See source links in `docs/offline-messaging-architecture.md`.
