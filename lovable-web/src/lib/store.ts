import { useCallback, useEffect, useState } from "react";
import { toast } from "sonner";

const listeners = new Set<() => void>();

export function useLocal<T>(key: string, initial: T) {
  const [val, setVal] = useState<T>(initial);
  useEffect(() => {
    const read = () => {
      try {
        const raw = localStorage.getItem(key);
        setVal(raw ? (JSON.parse(raw) as T) : initial);
      } catch {
        /* ignore */
      }
    };
    read();
    listeners.add(read);
    return () => {
      listeners.delete(read);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [key]);
  const set = useCallback(
    (next: T | ((p: T) => T)) => {
      setVal((prev) => {
        const v = typeof next === "function" ? (next as (p: T) => T)(prev) : next;
        try {
          localStorage.setItem(key, JSON.stringify(v));
        } catch {
          queueMicrotask(() =>
            toast.error("فضای ذخیره دستگاه پر است؛ تغییر ذخیره نشد. تصویر کوچک‌تری انتخاب کنید."),
          );
          return prev;
        }
        queueMicrotask(() => listeners.forEach((l) => l()));
        return v;
      });
    },
    [key],
  );
  return [val, set] as const;
}

export function useToggleList(key: string) {
  const [list, setList] = useLocal<string[]>(key, []);
  const toggle = (id: string) =>
    setList((l) => (l.includes(id) ? l.filter((x) => x !== id) : [...l, id]));
  return { list, toggle, has: (id: string) => list.includes(id) };
}

export type Settings = {
  fontScale: number;
  contrast: boolean;
  reduceMotion: boolean;
  notifyPrayer: boolean;
  notifyGroup: boolean;
  notifyNews: boolean;
};
export const defaultSettings: Settings = {
  fontScale: 100,
  contrast: false,
  reduceMotion: false,
  notifyPrayer: true,
  notifyGroup: true,
  notifyNews: false,
};
export const useSettings = () => useLocal<Settings>("ah.settings", defaultSettings);

export const faNum = (n: number | string) => String(n).replace(/\d/g, (d) => "۰۱۲۳۴۵۶۷۸۹"[+d] ?? d);
export const persianDate = () =>
  new Intl.DateTimeFormat("fa-IR-u-ca-persian", {
    weekday: "long",
    day: "numeric",
    month: "long",
    year: "numeric",
  }).format(new Date());

export function useOnline() {
  const [on, setOn] = useState(true);
  useEffect(() => {
    const u = () => setOn(navigator.onLine);
    u();
    addEventListener("online", u);
    addEventListener("offline", u);
    return () => {
      removeEventListener("online", u);
      removeEventListener("offline", u);
    };
  }, []);
  return on;
}

export type Profile = { name: string; handle: string; bio: string };
export const defaultProfile: Profile = { name: "زائر مهمان", handle: "zaer", bio: "" };
export const useProfile = () => useLocal<Profile>("ah.profile", defaultProfile);

export type PilgrimPrefs = {
  autoDownload: boolean;
  prayerSound: boolean;
  showDistance: boolean;
  groupLocation: boolean;
  dataSaver: boolean;
  language: "fa" | "ar";
};
export const defaultPrefs: PilgrimPrefs = {
  autoDownload: true,
  prayerSound: true,
  showDistance: true,
  groupLocation: false,
  dataSaver: false,
  language: "fa",
};
export const usePrefs = () => useLocal<PilgrimPrefs>("ah.prefs", defaultPrefs);

/** Local-only keys that belong to the app on this device. */
export const LOCAL_KEYS = [
  "ah.saved",
  "ah.fav",
  "ah.contacts",
  "ah.qsize",
  "ah.members",
  "ah.qmarks",
  "ah.qlast",
  "ah.profile",
  "ah.prefs",
  "ah.settings",
  "ah.mawkibs",
  "ah.mawkibSaved",
  "ah.messages",
  "ah.messageDrafts",
  "ah.mawkibReports",
  "ah.mawkibDraft",
  "ah.identity",
  "ah.peers",
  "ah.groups",
  "ah.outbox",
  "ah.msgSetup",
];

/** Normalises a handle: lowercase latin letters, digits, underscore, dot; max 20. */
export const cleanHandle = (h: string) =>
  h
    .toLowerCase()
    .replace(/[^a-z0-9_.]/g, "")
    .slice(0, 20);
LOCAL_KEYS.push("ah.myLocation", "ah.notices", "ah.helpRequest", "ah.caravan", "ah.chatGroups", "ah.archived");