/**
 * Pure store-and-forward messaging rules shared by the web prototype and
 * (as a reference) the future native Android relay. No crypto lives here:
 * the web build stores readable text locally and never claims encryption.
 */
export type RecipientState = "queued" | "relayed" | "delivered" | "expired" | "failed";
export type RecipientStatus = { state: RecipientState; at: number; readAt: number | null };
export type Envelope = {
  v: 1;
  id: string;
  dedupKey: string;
  senderId: string;
  /** Ed25519 signature in the native app; null in the web prototype (unsigned). */
  senderSig: string | null;
  recipientIds: string[];
  groupId: string | null;
  groupEpoch: number | null;
  createdAt: number;
  expiresAt: number;
  hopBudget: number;
  payloadType: "text";
  payloadSize: number;
  /** "none-local" = readable text that never left this device. */
  payload: { scheme: "none-local" | "noise-x25519"; data: string };
  status: Record<string, RecipientStatus>;
};
export type Receipt = {
  messageId: string;
  recipientId: string;
  storedAt: number;
  /** Signature by the recipient's identity key over messageId+recipientId+storedAt. */
  sig: string;
};

export const DEFAULT_HOPS = 8;
export const MAX_BODY_BYTES = 2000;
export const TTL_OPTIONS = [6, 24, 72].map((h) => h * 3_600_000);
export const SEND_LIMIT = { count: 20, windowMs: 10 * 60_000 };

const bytes = (t: string) => new TextEncoder().encode(t).length;

export function createEnvelope(input: {
  id: string;
  senderId: string;
  recipientIds: string[];
  body: string;
  now: number;
  ttlMs: number;
  groupId?: string;
  groupEpoch?: number;
  hopBudget?: number;
}): Envelope | string {
  const body = input.body.trim();
  const recipients = [...new Set(input.recipientIds)].filter((r) => r && r !== input.senderId);
  if (!body) return "متن پیام را وارد کنید.";
  if (bytes(body) > MAX_BODY_BYTES) return "پیام طولانی است (حداکثر ۲۰۰۰ بایت).";
  if (!recipients.length) return "حداقل یک گیرنده مورد اعتماد انتخاب کنید.";
  if (input.ttlMs <= 0) return "مدت اعتبار نامعتبر است.";
  const status: Record<string, RecipientStatus> = {};
  for (const r of recipients) status[r] = { state: "queued", at: input.now, readAt: null };
  return {
    v: 1,
    id: input.id,
    dedupKey: `${input.senderId}:${input.id}`,
    senderId: input.senderId,
    senderSig: null,
    recipientIds: recipients,
    groupId: input.groupId ?? null,
    groupEpoch: input.groupEpoch ?? null,
    createdAt: input.now,
    expiresAt: input.now + input.ttlMs,
    hopBudget: input.hopBudget ?? DEFAULT_HOPS,
    payloadType: "text",
    payloadSize: bytes(body),
    payload: { scheme: "none-local", data: body },
    status,
  };
}

/** Rate limit: max N envelopes per sender per window. */
export function canSend(outbox: Envelope[], senderId: string, now: number, limit = SEND_LIMIT) {
  return (
    outbox.filter((e) => e.senderId === senderId && now - e.createdAt < limit.windowMs).length <
    limit.count
  );
}

/** Any not-yet-delivered recipient becomes expired once the TTL passes. */
export function expireEnvelopes(list: Envelope[], now: number): Envelope[] {
  return list.map((e) => {
    if (now < e.expiresAt) return e;
    let changed = false;
    const status = { ...e.status };
    for (const [r, st] of Object.entries(status))
      if (st.state === "queued" || st.state === "relayed") {
        status[r] = { ...st, state: "expired", at: now };
        changed = true;
      }
    return changed ? { ...e, status } : e;
  });
}

/** Relay hand-off seen by the sender: relayed is NOT delivered. */
export function markRelayed(e: Envelope, recipientId: string, now: number): Envelope {
  const st = e.status[recipientId];
  if (!st || st.state !== "queued" || now >= e.expiresAt) return e;
  return { ...e, status: { ...e.status, [recipientId]: { ...st, state: "relayed", at: now } } };
}

export type RelayLimits = { maxItems: number; maxBytes: number };
export type RelayResult = { queue: Envelope[]; accepted: boolean; reason?: string };

/**
 * A relay stores ciphertext only: dedup, TTL, hop budget and bounded storage.
 * Oldest entries are evicted first when the queue is full.
 */
export function relayAccept(
  queue: Envelope[],
  incoming: Envelope,
  now: number,
  limits: RelayLimits = { maxItems: 200, maxBytes: 512_000 },
): RelayResult {
  if (incoming.payload.scheme === "none-local")
    return { queue, accepted: false, reason: "unencrypted" };
  if (queue.some((e) => e.dedupKey === incoming.dedupKey))
    return { queue, accepted: false, reason: "duplicate" };
  if (now >= incoming.expiresAt) return { queue, accepted: false, reason: "expired" };
  if (incoming.hopBudget <= 0) return { queue, accepted: false, reason: "hops" };
  if (incoming.payloadSize > limits.maxBytes) return { queue, accepted: false, reason: "size" };
  const next = [...queue.filter((e) => now < e.expiresAt), { ...incoming, hopBudget: incoming.hopBudget - 1 }];
  next.sort((a, b) => a.createdAt - b.createdAt);
  let total = next.reduce((s, e) => s + e.payloadSize, 0);
  while (next.length > limits.maxItems || total > limits.maxBytes) {
    const dropped = next.shift();
    total -= dropped?.payloadSize ?? 0;
  }
  return { queue: next, accepted: next.some((e) => e.dedupKey === incoming.dedupKey) };
}

/** Destination side: a receipt exists only once the message is durably stored. */
export function createReceipt(
  stored: Set<string>,
  e: Envelope,
  recipientId: string,
  now: number,
  sign: (payload: string) => string,
): Receipt | null {
  if (!stored.has(e.id) || !e.recipientIds.includes(recipientId)) return null;
  return { messageId: e.id, recipientId, storedAt: now, sig: sign(`${e.id}|${recipientId}|${now}`) };
}

/** Sender side: only a verified, addressed receipt marks that one recipient delivered. */
export function applyReceipt(
  e: Envelope,
  r: Receipt,
  verify: (payload: string, sig: string, recipientId: string) => boolean,
): Envelope {
  const st = e.status[r.messageId === e.id ? r.recipientId : ""];
  if (!st || st.state === "delivered") return e;
  if (!verify(`${r.messageId}|${r.recipientId}|${r.storedAt}`, r.sig, r.recipientId)) return e;
  return { ...e, status: { ...e.status, [r.recipientId]: { ...st, state: "delivered", at: r.storedAt } } };
}

export function summarize(e: Envelope) {
  const c: Record<RecipientState, number> = { queued: 0, relayed: 0, delivered: 0, expired: 0, failed: 0 };
  for (const st of Object.values(e.status)) c[st.state]++;
  return c;
}

export type Group = { id: string; name: string; memberIds: string[]; keyEpoch: number; rotatedAt: number };
/** Any membership change bumps the key epoch so removed members cannot read new messages. */
export function updateGroupMembers(g: Group, memberIds: string[], now: number): Group {
  const next = [...new Set(memberIds)].sort();
  const same = next.length === g.memberIds.length && next.every((m, i) => m === [...g.memberIds].sort()[i]);
  return same ? g : { ...g, memberIds: next, keyEpoch: g.keyEpoch + 1, rotatedAt: now };
}

export const stateLabels: Record<RecipientState, string> = {
  queued: "در صف این دستگاه",
  relayed: "به رله رسید · تحویل نشده",
  delivered: "تحویل شد (رسید امضاشده)",
  expired: "منقضی شد",
  failed: "ناموفق",
};