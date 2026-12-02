import { cleanHandle, defaultProfile, useLocal, type Profile } from "@/lib/store";

export const linkKinds = [
  { id: "instagram", label: "اینستاگرام", placeholder: "username" },
  { id: "telegram", label: "تلگرام", placeholder: "username" },
  { id: "whatsapp", label: "واتس‌اپ", placeholder: "+964…" },
  { id: "website", label: "وب‌سایت", placeholder: "https://…" },
  { id: "phone", label: "تلفن", placeholder: "+98…" },
] as const;
export type LinkKind = (typeof linkKinds)[number]["id"];
export const statusOptions = ["", "در سفر زیارتی", "در کربلا هستم", "در مسیر پیاده‌روی", "مزاحم نشوید"];
export const accents = ["gold", "teal", "success"] as const;
export type Accent = (typeof accents)[number];

export type FullProfile = Profile & {
  version: 2;
  status: string;
  visibility: "private" | "trusted";
  links: Partial<Record<LinkKind, string>>;
  avatar: string | null;
  cover: string | null;
  coverFit: "cover" | "contain";
  coverPosY: number;
  accent: Accent;
};

export const defaultFullProfile: FullProfile = {
  ...defaultProfile,
  version: 2,
  status: "",
  visibility: "private",
  links: {},
  avatar: null,
  cover: null,
  coverFit: "cover",
  coverPosY: 50,
  accent: "gold",
};

const str = (v: unknown, fallback = "") => (typeof v === "string" ? v : fallback);

/** Upgrades any older saved profile (v1: name/handle/bio) to the current shape without losing data. */
export function normalizeProfile(raw: unknown): FullProfile {
  const r = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const links: Partial<Record<LinkKind, string>> = {};
  const rawLinks = (r["links"] && typeof r["links"] === "object" ? r["links"] : {}) as Record<
    string,
    unknown
  >;
  for (const k of linkKinds) {
    const v = str(rawLinks[k.id]).trim();
    if (v) links[k.id] = v;
  }
  const accent = accents.includes(r["accent"] as Accent) ? (r["accent"] as Accent) : "gold";
  const pos = typeof r["coverPosY"] === "number" ? r["coverPosY"] : 50;
  return {
    version: 2,
    name: str(r["name"]).trim() || defaultProfile.name,
    handle: cleanHandle(str(r["handle"])) || defaultProfile.handle,
    bio: str(r["bio"]).slice(0, 160),
    status: str(r["status"]).slice(0, 40),
    visibility: r["visibility"] === "trusted" ? "trusted" : "private",
    links,
    avatar: str(r["avatar"]).startsWith("data:image/") ? str(r["avatar"]) : null,
    cover: str(r["cover"]).startsWith("data:image/") ? str(r["cover"]) : null,
    coverFit: r["coverFit"] === "contain" ? "contain" : "cover",
    coverPosY: Math.min(100, Math.max(0, pos)),
    accent,
  };
}

export type ProfileErrors = Partial<Record<"name" | "handle" | "bio" | LinkKind, string>>;

export function validateProfile(p: FullProfile): ProfileErrors {
  const e: ProfileErrors = {};
  if (!p.name.trim()) e.name = "نام نمایشی را وارد کنید.";
  else if (p.name.trim().length > 40) e.name = "نام حداکثر ۴۰ نویسه است.";
  if (p.handle.length < 3 || cleanHandle(p.handle) !== p.handle)
    e.handle = "شناسه: ۳ تا ۲۰ حرف انگلیسی کوچک، عدد، نقطه یا زیرخط.";
  if (p.bio.length > 160) e.bio = "درباره من حداکثر ۱۶۰ نویسه است.";
  for (const k of linkKinds) {
    const v = p.links[k.id];
    if (v && !linkHref(k.id, v)) e[k.id] = `${k.label} معتبر نیست.`;
  }
  return e;
}

/** Builds a safe external link, or null when the value is not valid for that kind. */
export function linkHref(kind: LinkKind, value: string): string | null {
  const v = value.trim();
  if (!v) return null;
  const user = v.replace(/^@/, "");
  const phone = v.replace(/[\s-]/g, "");
  switch (kind) {
    case "instagram":
      return /^[a-zA-Z0-9_.]{1,30}$/.test(user) ? `https://instagram.com/${user}` : null;
    case "telegram":
      return /^[a-zA-Z0-9_]{5,32}$/.test(user) ? `https://t.me/${user}` : null;
    case "whatsapp":
      return /^\+?\d{8,15}$/.test(phone) ? `https://wa.me/${phone.replace("+", "")}` : null;
    case "phone":
      return /^\+?\d{6,15}$/.test(phone) ? `tel:${phone}` : null;
    case "website":
      try {
        const u = new URL(v);
        return u.protocol === "https:" || u.protocol === "http:" ? u.href : null;
      } catch {
        return null;
      }
  }
}

export function useFullProfile() {
  const [raw, setRaw] = useLocal<unknown>("ah.profile", defaultProfile);
  return [normalizeProfile(raw), (p: FullProfile) => setRaw(p)] as const;
}