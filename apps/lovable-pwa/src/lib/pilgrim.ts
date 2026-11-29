import { cleanHandle, useLocal } from "@/lib/store";
import { places } from "@/lib/data";

export const serviceOptions = ["غذا", "آب", "استراحت", "اسکان", "درمانی", "شارژ"];
export type Mawkib = {
  id: string;
  name: string;
  address: string;
  handle: string;
  hours: string;
  description: string;
  services: string[];
  local: boolean;
};
export const sampleMawkibs: Mawkib[] = places
  .filter((p) => p.name.startsWith("موکب"))
  .map((p) => ({
    id: p.id,
    name: p.name,
    address: "کربلا · محدوده حرم (موقعیت نمونه)",
    handle: p.id === "p1" ? "khodam_isfahan" : "alzahra",
    hours: p.hours,
    description: p.desc,
    services: p.cat === "food" ? ["غذا", "آب"] : ["استراحت", "اسکان"],
    local: false,
  }));
export const useMawkibs = () => useLocal<Mawkib[]>("ah.mawkibs", []);
export function validateMawkib(m: Mawkib): string | null {
  if (!m.name.trim()) return "نام موکب را وارد کنید.";
  if (!m.address.trim()) return "نشانی موکب را وارد کنید.";
  if (!cleanHandle(m.handle)) return "شناسه معتبر وارد کنید.";
  if (!m.services.length) return "حداقل یک خدمت انتخاب کنید.";
  return null;
}
export function saveMawkib(records: Mawkib[], draft: Mawkib): Mawkib[] {
  if (!draft.local || validateMawkib(draft)) return records;
  const item = {
    ...draft,
    name: draft.name.trim(),
    address: draft.address.trim(),
    handle: cleanHandle(draft.handle),
    description: draft.description.trim(),
  };
  return records.some((m) => m.id === item.id)
    ? records.map((m) => (m.id === item.id ? item : m))
    : [...records, item];
}
export type LocalMessage = {
  id: string;
  address: string;
  body: string;
  createdAt: string;
  status: "local";
};
export const useMessages = () => useLocal<LocalMessage[]>("ah.messages", []);
export function normalizeAddress(value: string): string | null {
  const raw = value.trim().replace(/^@/, "");
  if (!/^[a-zA-Z0-9_.]{1,20}$/.test(raw)) return null;
  return raw.toLowerCase();
}
export function createLocalMessage(address: string, body: string): LocalMessage | null {
  const normalized = normalizeAddress(address);
  if (!normalized || !body.trim()) return null;
  return {
    id: crypto.randomUUID(),
    address: normalized,
    body: body.trim(),
    createdAt: new Date().toISOString(),
    status: "local",
  };
}
export const pageHead = (title: string, description: string) => ({
  meta: [
    { title: `${title} | عاشقان حرم` },
    { name: "description", content: description },
    { property: "og:title", content: `${title} | عاشقان حرم` },
    { property: "og:description", content: description },
    { property: "og:type", content: "website" },
    { name: "twitter:card", content: "summary" },
  ],
});