import { describe, expect, it } from "vitest";
import {
  canRelayOfflineMessage,
  createNextHopEnvelope,
  getOfflineMessageState,
  isValidOfflineMessageEnvelope,
  pendingRecipientKeyIds,
  type OfflineMessageEnvelopeV1,
} from "./offline-message";

const sample: OfflineMessageEnvelopeV1 = {
  schemaVersion: 1,
  messageId: "message-id-00000001",
  senderKeyId: "sender-key-id-0001",
  recipientKeyIds: ["recipient-key-0001", "recipient-key-0002"],
  createdAtMs: 1_000,
  expiresAtMs: 100_000,
  maxHops: 6,
  hopCount: 0,
  ciphertextBase64: "ZW5jcnlwdGVk",
  ciphertextSha256: "a".repeat(64),
  originSignatureBase64: "c2lnbmF0dXJl",
};

describe("offline message envelope", () => {
  it("accepts a structurally valid versioned ciphertext envelope", () => {
    expect(isValidOfflineMessageEnvelope(sample)).toBe(true);
  });

  it("rejects an empty target list and duplicate recipients", () => {
    expect(isValidOfflineMessageEnvelope({ ...sample, recipientKeyIds: [] })).toBe(false);
    expect(isValidOfflineMessageEnvelope({
      ...sample,
      recipientKeyIds: ["recipient-key-0001", "recipient-key-0001"],
    })).toBe(false);
  });

  it("keeps messages queued until each intended recipient acknowledges", () => {
    const receipts = [{
      messageId: sample.messageId,
      recipientKeyId: "recipient-key-0001",
      receivedAtMs: 2_000,
      receiptSignatureBase64: "cmVjZWlwdA==",
    }];
    expect(pendingRecipientKeyIds(sample, receipts)).toEqual(["recipient-key-0002"]);
    expect(getOfflineMessageState(sample, receipts, 3_000)).toBe("partially-delivered");
  });

  it("marks delivered only after every intended recipient receipt exists", () => {
    const receipts = sample.recipientKeyIds.map((recipientKeyId) => ({
      messageId: sample.messageId,
      recipientKeyId,
      receivedAtMs: 2_000,
      receiptSignatureBase64: "cmVjZWlwdA==",
    }));
    expect(getOfflineMessageState(sample, receipts, 3_000)).toBe("delivered");
  });

  it("does not relay expired, duplicate, fully acknowledged or hop-exhausted messages", () => {
    expect(canRelayOfflineMessage(sample, [], new Set(), 101_000)).toBe(false);
    expect(canRelayOfflineMessage(sample, [], new Set([sample.messageId]), 3_000)).toBe(false);
    expect(canRelayOfflineMessage({ ...sample, hopCount: 6 }, [], new Set(), 3_000)).toBe(false);
    const allReceipts = sample.recipientKeyIds.map((recipientKeyId) => ({
      messageId: sample.messageId,
      recipientKeyId,
      receivedAtMs: 2_000,
      receiptSignatureBase64: "cmVjZWlwdA==",
    }));
    expect(canRelayOfflineMessage(sample, allReceipts, new Set(), 3_000)).toBe(false);
  });

  it("increments only the relay hop metadata", () => {
    expect(createNextHopEnvelope(sample, [], new Set(), 3_000)?.hopCount).toBe(1);
    expect(createNextHopEnvelope(sample, [], new Set(), 101_000)).toBeNull();
  });

  it("reports expiry separately from missing delivery receipts", () => {
    expect(getOfflineMessageState(sample, [], 100_000)).toBe("expired");
  });
});
