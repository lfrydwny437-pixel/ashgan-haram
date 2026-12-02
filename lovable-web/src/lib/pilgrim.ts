import { cleanHandle, useLocal } from "@/lib/store";
import { places } from "@/lib/data";

export const serviceOptions = [
  "غذا",
  "آب",
  "استراحت",
  "درمانی",
  "داروخانه",
  "سرویس بهداشتی",
  "شارژ",
  "اسکان",
  "گمشدگان",
  "کمک سالمند و معلول",
  "سایر",
];
export type MawkibStatus = "open" | "busy" | "full" | "closed" | "unknown";
export const statusLabels: Record<MawkibStatus, string> = {
  open: "باز",
  busy: "شلوغ",
  full: "تکمیل ظرفیت",
  closed: "بسته",
  unknown: "وضعیت نامشخص",
};
/**
 * "verified" exists for a future review process; this app never assigns it,
 * so every record shown today is either a sample or self-registered.
 */
export type Verification = "sample" | "self" | "verified";
export const verificationLabels: Record<Verification, string> = {
  sample: "نمونه نمایشی",
  self: "ثبت روی این دستگاه · تأیید نشده",
  verified: "تأییدشده",
};
export type Announcement = { id: string; text: string; at: string };
export type Mawkib = {
  id: string;
  name: string;
  address: string;
  handle: string;
  hours: string;
  description: string;
  services: string[];
  local: boolean;
  owner: string;
  contact: string;
  landmark: string;
  lat: number | null;
  lng: number | null;
  logo: string | null;
  cover: string | null;
  photos: string[];
  capacity: number | null;
  occupancy: number | null;
  status: MawkibStatus;
  languages: string;
  accessibility: string;
  facilities: string;
  announcements: Announcement[];
  updatedAt: string;
  verification: Verification;
};
export const MAX_PHOTOS = 4;

/* Demo map projection around the two shrines (approximate, not survey data). */
const ORIGIN = { x: 30, y: 45, lat: 32.6163, lng: 44.0324 };
const DEG_PER_PCT = 0.0028 / 42;
export const MAP_BOUNDS = { latMin: 32.6, latMax: 32.632, lngMin: 44.02, lngMax: 44.045 };
export function toMapXY(lat: number, lng: number) {
  return {
    x: ORIGIN.x + (lng - ORIGIN.lng) / DEG_PER_PCT,
    y: ORIGIN.y - (lat - ORIGIN.lat) / (DEG_PER_PCT * 0.84),
  };
}
export function fromMapXY(x: number, y: number) {
  const r = (n: number) => Math.round(n * 1e5) / 1e5;
  return {
    lat: r(ORIGIN.lat - (y - ORIGIN.y) * DEG_PER_PCT * 0.84),
    lng: r(ORIGIN.lng + (x - ORIGIN.x) * DEG_PER_PCT),
  };
}
export const inBounds = (lat: number, lng: number) =>
  lat >= MAP_BOUNDS.latMin &&
  lat <= MAP_BOUNDS.latMax &&
  lng >= MAP_BOUNDS.lngMin &&
  lng <= MAP_BOUNDS.lngMax;

export const emptyMawkib = (): Mawkib => ({
  id: "",
  name: "",
  handle: "",
  address: "",
  hours: "",
  description: "",
  services: [],
  local: true,
  owner: "",
  contact: "",
  landmark: "",
  lat: null,
  lng: null,
  logo: null,
  cover: null,
  photos: [],
  capacity: null,
  occupancy: null,
  status: "unknown",
  languages: "",
  accessibility: "",
  facilities: "",
  announcements: [],
  updatedAt: "",
  verification: "self",
});

const s = (v: unknown) => (typeof v === "string" ? v : "");
const n = (v: unknown) => (typeof v === "number" && Number.isFinite(v) ? v : null);
const img = (v: unknown) => (s(v).startsWith("data:image/") ? s(v) : null);

/** Upgrades older local records to the current shape. Local records are never "verified". */
export function normalizeMawkib(raw: unknown): Mawkib {
  const r = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const base = emptyMawkib();
  const status = s(r["status"]) as MawkibStatus;
  return {
    ...base,
    id: s(r["id"]),
    name: s(r["name"]),
    address: s(r["address"]),
    handle: s(r["handle"]),
    hours: s(r["hours"]),
    description: s(r["description"]),
    services: Array.isArray(r["services"]) ? r["services"].filter((x) => typeof x === "string") : [],
    local: r["local"] !== false,
    owner: s(r["owner"]),
    contact: s(r["contact"]),
    landmark: s(r["landmark"]),
    lat: n(r["lat"]),
    lng: n(r["lng"]),
    logo: img(r["logo"]),
    cover: img(r["cover"]),
    photos: Array.isArray(r["photos"])
      ? r["photos"].map(img).filter((x): x is string => !!x).slice(0, MAX_PHOTOS)
      : [],
    capacity: n(r["capacity"]),
    occupancy: n(r["occupancy"]),
    status: status in statusLabels ? status : "unknown",
    languages: s(r["languages"]),
    accessibility: s(r["accessibility"]),
    facilities: s(r["facilities"]),
    announcements: Array.isArray(r["announcements"])
      ? (r["announcements"] as Announcement[]).filter((a) => a && typeof a.text === "string")
      : [],
    updatedAt: s(r["updatedAt"]),
    verification: "self",
  };
}

export const sampleMawkibs: Mawkib[] = places
  .filter((p) => p.name.startsWith("موکب"))
  .map((p) => ({
    ...emptyMawkib(),
    id: p.id,
    name: p.name,
    address: "کربلا · محدوده حرم (موقعیت نمونه)",
    handle: p.id === "p1" ? "khodam_isfahan" : "alzahra",
    hours: p.hours,
    description: p.desc,
    services: p.cat === "food" ? ["غذا", "آب"] : ["استراحت", "اسکان"],
    local: false,
    owner: "نمونه",
    ...fromMapXY(p.x, p.y),
    languages: "فارسی، عربی",
    verification: "sample" as const,
  }));

export function useMawkibs() {
  const [raw, setRaw] = useLocal<unknown[]>("ah.mawkibs", []);
  const list = (Array.isArray(raw) ? raw : []).map(normalizeMawkib);
  return [list, (fn: (prev: Mawkib[]) => Mawkib[]) => setRaw((p) => fn((Array.isArray(p) ? p : []).map(normalizeMawkib)))] as const;
}
export function useAllMawkibs() {
  const [local] = useMawkibs();
  return [...local, ...sampleMawkibs];
}

export function validateMawkib(m: Mawkib): string | null {
  if (!m.name.trim()) return "نام موکب را وارد کنید.";
  if (!m.address.trim()) return "نشانی موکب را وارد کنید.";
  if (!cleanHandle(m.handle)) return "شناسه معتبر وارد کنید.";
  if (!m.services.length) return "حداقل یک خدمت انتخاب کنید.";
  if ((m.lat === null) !== (m.lng === null)) return "عرض و طول جغرافیایی را با هم وارد کنید.";
  if (m.lat !== null && m.lng !== null && !inBounds(m.lat, m.lng))
    return "موقعیت باید در محدوده نقشه کربلا باشد.";
  if (m.capacity !== null && (m.capacity < 1 || !Number.isInteger(m.capacity)))
    return "ظرفیت باید عدد صحیح مثبت باشد.";
  if (m.occupancy !== null && (m.occupancy < 0 || !Number.isInteger(m.occupancy)))
    return "تعداد حاضر باید عدد صحیح باشد.";
  if (m.capacity !== null && m.occupancy !== null && m.occupancy > m.capacity)
    return "تعداد حاضر نمی‌تواند بیشتر از ظرفیت باشد.";
  if (m.contact && !/^\+?[\d\s-]{6,18}$/.test(m.contact.trim()))
    return "شماره تماس معتبر نیست.";
  if (m.photos.length > MAX_PHOTOS) return "حداکثر ۴ عکس مجاز است.";
  return null;
}
export function saveMawkib(records: Mawkib[], draft: Mawkib): Mawkib[] {
  if (!draft.local || validateMawkib(draft)) return records;
  const item: Mawkib = {
    ...draft,
    name: draft.name.trim(),
    address: draft.address.trim(),
    handle: cleanHandle(draft.handle),
    description: draft.description.trim(),
    verification: "self",
  };
  return records.some((m) => m.id === item.id)
    ? records.map((m) => (m.id === item.id ? item : m))
    : [...records, item];
}
export const deleteMawkib = (records: Mawkib[], id: string) =>
  records.filter((m) => !(m.id === id && m.local));

export type MawkibFilter = { q: string; service: string; status: MawkibStatus | "all"; onlyIds?: string[] };
export function filterMawkibs(list: Mawkib[], f: MawkibFilter): Mawkib[] {
  const q = f.q.trim().toLowerCase();
  return list.filter(
    (m) =>
      (!f.onlyIds || f.onlyIds.includes(m.id)) &&
      (f.service === "همه" || m.services.includes(f.service)) &&
      (f.status === "all" || m.status === f.status) &&
      (!q || `${m.name} ${m.address} ${m.handle} ${m.landmark}`.toLowerCase().includes(q)),
  );
}
export const occupancyRatio = (m: Mawkib) =>
  m.capacity && m.occupancy !== null ? Math.min(1, m.occupancy / m.capacity) : null;

export type MawkibReport = { id: string; mawkibId: string; reason: string; note: string; at: string };
export const reportReasons = [
  "اطلاعات نادرست",
  "موقعیت اشتباه",
  "موکب تعطیل شده",
  "محتوای نامناسب",
  "سایر",
];
export const useMawkibReports = () => useLocal<MawkibReport[]>("ah.mawkibReports", []);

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