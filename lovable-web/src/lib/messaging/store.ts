import { useEffect } from "react";
import { useLocal } from "@/lib/store";
import { expireEnvelopes, type Envelope, type Group } from "./domain";

export type Identity = { id: string; fingerprint: string; createdAt: number };
export type Peer = { id: string; handle: string; name: string; fingerprint: string; trustedAt: number };

const hex = (len: number) =>
  Array.from(crypto.getRandomValues(new Uint8Array(len)), (b) => b.toString(16).padStart(2, "0")).join("");

export function useIdentity() {
  const [id, setId] = useLocal<Identity | null>("ah.identity", null);
  useEffect(() => {
    if (!localStorage.getItem("ah.identity"))
      setId({ id: hex(8), fingerprint: hex(8), createdAt: Date.now() });
  }, [setId]);
  return id;
}
export const usePeers = () => useLocal<Peer[]>("ah.peers", []);
export const useGroups = () => useLocal<Group[]>("ah.groups", []);
export function useOutbox() {
  const [box, setBox] = useLocal<Envelope[]>("ah.outbox", []);
  useEffect(() => {
    const now = Date.now();
    if (box.some((e) => now >= e.expiresAt && Object.values(e.status).some((s) => s.state === "queued" || s.state === "relayed")))
      setBox((b) => expireEnvelopes(b, now));
  }, [box, setBox]);
  return [box, setBox] as const;
}

/** Demo identity code: ah1.<handle>.<id>.<fingerprint>. Not a cryptographic key. */
export const identityCode = (handle: string, i: Identity) => `ah1.${handle}.${i.id}.${i.fingerprint}`;
export function parseIdentityCode(code: string): Omit<Peer, "name" | "trustedAt"> | null {
  const m = /^ah1\.([a-z0-9_]{3,20})\.([0-9a-f]{16})\.([0-9a-f]{16})$/.exec(code.trim());
  return m ? { handle: m[1]!, id: m[2]!, fingerprint: m[3]! } : null;
}
export const fpGroups = (fp: string) => fp.match(/.{1,4}/g)?.join(" ") ?? fp;