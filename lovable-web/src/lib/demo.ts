import { useLocal } from "@/lib/store";

/* ---------------- Geolocation (opt-in, device only) ---------------- */
export type GeoFix = { lat: number; lng: number; accuracy: number; at: string; source: "gps" | "manual" };
export type GeoErrorKind = "denied" | "unavailable" | "timeout" | "unsupported";
export const geoErrorText: Record<GeoErrorKind, string> = {
  denied: "اجازه دسترسی به موقعیت داده نشد. می‌توانید از تنظیمات مرورگر اجازه دهید یا نشانگر را دستی جابجا کنید.",
  unavailable: "موقعیت در دسترس نیست (GPS خاموش یا سیگنال ضعیف). دوباره تلاش کنید.",
  timeout: "دریافت موقعیت بیش از حد طول کشید. در فضای باز دوباره تلاش کنید.",
  unsupported: "این مرورگر از تعیین موقعیت پشتیبانی نمی‌کند.",
};
/** Maps GeolocationPositionError.code (1/2/3) to our kinds. */
export const geoErrorKind = (code: number): GeoErrorKind =>
  code === 1 ? "denied" : code === 3 ? "timeout" : "unavailable";
export const useSavedLocation = () => useLocal<GeoFix | null>("ah.myLocation", null);

/* ---------------- Notifications (local, never remote push) ---------------- */
export type NoticeKind = "sos" | "caravan" | "message";
export type Notice = { id: string; kind: NoticeKind; text: string; at: string; read: boolean; to: string };
export const useNotices = () => useLocal<Notice[]>("ah.notices", []);
export const makeNotice = (kind: NoticeKind, text: string, to: string): Notice => ({
  id: crypto.randomUUID(),
  kind,
  text,
  to,
  at: new Date().toISOString(),
  read: false,
});
/** Newest first, bounded so storage never grows without limit. */
export const addNotice = (list: Notice[], n: Notice) => [n, ...list].slice(0, 100);
export const markAllRead = (list: Notice[]) => list.map((n) => ({ ...n, read: true }));
export const unreadCount = (list: Notice[]) => list.filter((n) => !n.read).length;

/* ---------------- Lost person / help request state machine ---------------- */
export type HelpState =
  | "registered"
  | "waiting"
  | "accepted"
  | "not_found"
  | "mawkib"
  | "closed"
  | "cancelled";
export const helpLabels: Record<HelpState, string> = {
  registered: "ثبت روی این دستگاه",
  waiting: "در انتظار امدادگر نمونه",
  accepted: "امدادگر نمونه پذیرفت",
  not_found: "پیدا نشد · ارجاع به امدادگر نمونه بعدی",
  mawkib: "ارجاع به موکب نمونه",
  closed: "پیدا شد · بسته شد",
  cancelled: "لغو شد",
};
export const helpNext: Record<HelpState, HelpState[]> = {
  registered: ["waiting", "cancelled"],
  waiting: ["accepted", "cancelled"],
  accepted: ["closed", "not_found", "mawkib", "cancelled"],
  not_found: ["accepted", "mawkib", "cancelled"],
  mawkib: ["closed", "cancelled"],
  closed: [],
  cancelled: [],
};
export type HelpEvent = { state: HelpState; at: string; note: string };
export type HelpRequest = {
  id: string;
  kind: "lost" | "help";
  name: string;
  description: string;
  location: GeoFix | null;
  helper: number;
  state: HelpState;
  history: HelpEvent[];
  createdAt: string;
};
export const sampleHelpers = ["امدادگر نمونه ۱", "امدادگر نمونه ۲", "امدادگر نمونه ۳"];
export const useHelpRequest = () => useLocal<HelpRequest | null>("ah.helpRequest", null);

export function createHelpRequest(
  kind: HelpRequest["kind"],
  name: string,
  description: string,
  location: GeoFix | null,
): HelpRequest {
  const at = new Date().toISOString();
  return {
    id: crypto.randomUUID(),
    kind,
    name: name.trim().slice(0, 60),
    description: description.trim().slice(0, 300),
    location,
    helper: 0,
    state: "registered",
    history: [{ state: "registered", at, note: "فقط روی این دستگاه ثبت شد؛ برای کسی ارسال نشد." }],
    createdAt: at,
  };
}
/** Returns the advanced request, or the same object when the move is not allowed. */
export function advanceHelp(r: HelpRequest, to: HelpState): HelpRequest {
  if (!helpNext[r.state].includes(to)) return r;
  const helper = to === "not_found" ? Math.min(r.helper + 1, sampleHelpers.length - 1) : r.helper;
  const note =
    to === "accepted" || to === "not_found"
      ? `${sampleHelpers[helper]} (شبیه‌سازی)`
      : to === "mawkib"
        ? "ارجاع نمایشی به نزدیک‌ترین موکب نمونه"
        : "";
  return {
    ...r,
    state: to,
    helper,
    history: [...r.history, { state: to, at: new Date().toISOString(), note }],
  };
}
export const isHelpOpen = (r: HelpRequest | null) => !!r && r.state !== "closed" && r.state !== "cancelled";

/* ---------------- Caravan (local) ---------------- */
export type Role = "leader" | "member";
export type Member = { id: string; name: string; status: string; x: number; y: number; role?: Role; phone?: string; note?: string };
export type Caravan = { name: string; city: string; departure: string; description: string };
export const defaultCaravan: Caravan = { name: "کاروان نمونه", city: "", departure: "", description: "" };
export const useCaravan = () => useLocal<Caravan>("ah.caravan", defaultCaravan);
export const roleOf = (m: Member): Role => m.role ?? "member";
export function validateMember(m: Member): string | null {
  if (!m.name.trim()) return "نام عضو را وارد کنید.";
  if (m.phone && !/^\+?[\d\s۰-۹-]{6,18}$/.test(m.phone.trim())) return "شماره تماس معتبر نیست.";
  return null;
}
/** A caravan always keeps at least one leader while it has members. */
export function canChangeRole(list: Member[], id: string, to: Role): boolean {
  if (to === "leader") return true;
  return list.filter((m) => m.id !== id && roleOf(m) === "leader").length > 0;
}
export const canRemove = (list: Member[], id: string) => {
  const m = list.find((x) => x.id === id);
  return !!m && (roleOf(m) !== "leader" || canChangeRole(list, id, "member"));
};