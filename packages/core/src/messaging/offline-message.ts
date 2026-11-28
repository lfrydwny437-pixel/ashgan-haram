/**
 * Ashgan Haram offline messaging domain primitives.
 *
 * No radio, database or cryptography implementation is included here.
 * The native Android layer must encrypt/sign before creating an envelope,
 * verify signatures/hashes on receipt, persist it before relay, and use
 * vetted cryptographic primitives backed by Android Keystore.
 */
export interface OfflineMessageEnvelopeV1 {
  schemaVersion: 1;
  messageId: string;
  senderKeyId: string;
  /** Exact recipients. Group sends expand trusted membership at send time. */
  recipientKeyIds: readonly string[];
  createdAtMs: number;
  expiresAtMs: number;
  maxHops: number;
  /** Mutable relay metadata; excluded from the sender's immutable origin signature. */
  hopCount: number;
  /** Must contain end-to-end ciphertext only; never plaintext. */
  ciphertextBase64: string;
  ciphertextSha256: string;
  /** Signature over canonical immutable origin fields and ciphertext hash. */
  originSignatureBase64: string;
}

export interface RecipientDeliveryReceipt {
  messageId: string;
  recipientKeyId: string;
  receivedAtMs: number;
  receiptSignatureBase64: string;
}

export type OfflineMessageState =
  | "queued"
  | "partially-delivered"
  | "delivered"
  | "expired";

export function isValidOfflineMessageEnvelope(value: unknown): value is OfflineMessageEnvelopeV1 {
  if (!value || typeof value !== "object") return false;
  const v = value as Record<string, unknown>;
  const recipients = v.recipientKeyIds;
  return (
    v.schemaVersion === 1 &&
    typeof v.messageId === "string" &&
    v.messageId.length >= 16 &&
    v.messageId.length <= 128 &&
    typeof v.senderKeyId === "string" &&
    v.senderKeyId.length >= 16 &&
    v.senderKeyId.length <= 128 &&
    Array.isArray(recipients) &&
    recipients.length > 0 &&
    recipients.length <= 128 &&
    recipients.every((id) => typeof id === "string" && id.length >= 16 && id.length <= 128) &&
    new Set(recipients).size === recipients.length &&
    Number.isSafeInteger(v.createdAtMs) &&
    Number.isSafeInteger(v.expiresAtMs) &&
    Number(v.expiresAtMs) > Number(v.createdAtMs) &&
    Number.isSafeInteger(v.maxHops) &&
    Number(v.maxHops) >= 1 &&
    Number(v.maxHops) <= 16 &&
    Number.isSafeInteger(v.hopCount) &&
    Number(v.hopCount) >= 0 &&
    Number(v.hopCount) <= Number(v.maxHops) &&
    typeof v.ciphertextBase64 === "string" &&
    v.ciphertextBase64.length > 0 &&
    v.ciphertextBase64.length <= 262144 &&
    typeof v.ciphertextSha256 === "string" &&
    /^[a-fA-F0-9]{64}$/.test(v.ciphertextSha256) &&
    typeof v.originSignatureBase64 === "string" &&
    v.originSignatureBase64.length > 0 &&
    v.originSignatureBase64.length <= 1024
  );
}

export function pendingRecipientKeyIds(
  envelope: OfflineMessageEnvelopeV1,
  receipts: readonly RecipientDeliveryReceipt[],
): string[] {
  const acknowledged = new Set(
    receipts
      .filter((receipt) => receipt.messageId === envelope.messageId)
      .map((receipt) => receipt.recipientKeyId),
  );
  return envelope.recipientKeyIds.filter((id) => !acknowledged.has(id));
}

export function getOfflineMessageState(
  envelope: OfflineMessageEnvelopeV1,
  receipts: readonly RecipientDeliveryReceipt[],
  nowMs: number,
): OfflineMessageState {
  if (nowMs >= envelope.expiresAtMs) return "expired";
  const pending = pendingRecipientKeyIds(envelope, receipts).length;
  if (pending === 0) return "delivered";
  return pending < envelope.recipientKeyIds.length ? "partially-delivered" : "queued";
}

/** A relay receipt never counts as a recipient-delivery receipt. */
export function canRelayOfflineMessage(
  envelope: OfflineMessageEnvelopeV1,
  receipts: readonly RecipientDeliveryReceipt[],
  seenMessageIds: ReadonlySet<string>,
  nowMs: number,
): boolean {
  return (
    isValidOfflineMessageEnvelope(envelope) &&
    nowMs < envelope.expiresAtMs &&
    envelope.hopCount < envelope.maxHops &&
    pendingRecipientKeyIds(envelope, receipts).length > 0 &&
    !seenMessageIds.has(envelope.messageId)
  );
}

/** Create the next-hop copy only after caller has persisted the received copy. */
export function createNextHopEnvelope(
  envelope: OfflineMessageEnvelopeV1,
  receipts: readonly RecipientDeliveryReceipt[],
  seenMessageIds: ReadonlySet<string>,
  nowMs: number,
): OfflineMessageEnvelopeV1 | null {
  if (!canRelayOfflineMessage(envelope, receipts, seenMessageIds, nowMs)) return null;
  return { ...envelope, hopCount: envelope.hopCount + 1 };
}
