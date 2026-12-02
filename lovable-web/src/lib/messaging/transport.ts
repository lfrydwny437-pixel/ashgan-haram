import type { Envelope, Receipt } from "./domain";

/**
 * Boundary between the app and a phone-to-phone radio. The native Android app
 * (BLE + Noise + Ed25519 + SQLite queue, foreground service) implements this;
 * the web build only ships the unavailable transport below.
 */
export interface RelayTransport {
  readonly kind: "web-unavailable" | "android-ble";
  readonly available: boolean;
  readonly reason: string;
  submit(envelope: Envelope): Promise<"queued-native" | "unavailable">;
  onReceipt(cb: (r: Receipt) => void): () => void;
}

export const webUnavailableTransport: RelayTransport = {
  kind: "web-unavailable",
  available: false,
  reason: "نسخه وب به بلوتوث و رله گوشی‌به‌گوشی دسترسی ندارد؛ پیام‌ها روی همین دستگاه در صف می‌مانند.",
  submit: async () => "unavailable",
  onReceipt: () => () => {},
};

export const getTransport = (): RelayTransport => webUnavailableTransport;