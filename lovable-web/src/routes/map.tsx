import { createFileRoute, Link } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { catOf, places, type Place } from "@/lib/data";
import { Btn, DemoTag, Page, PageHeader, Sheet } from "@/components/ui-kit";
import { faNum, useToggleList } from "@/lib/store";
import { fromMapXY, inBounds, statusLabels, toMapXY, useAllMawkibs, type Mawkib } from "@/lib/pilgrim";
import { geoErrorKind, geoErrorText, useSavedLocation, type GeoErrorKind, type GeoFix } from "@/lib/demo";

export const Route = createFileRoute("/map")({
  head: () => ({
    meta: [
      { title: "نقشه | عاشقان حرم" },
      {
        name: "description",
        content: "نقشه نمایشی اطراف حرم با مکان‌های غذا، آب، استراحت و درمان",
      },
      { property: "og:title", content: "نقشه | عاشقان حرم" },
      {
        property: "og:description",
        content: "نقشه نمایشی اطراف حرم با مکان‌های غذا، آب، استراحت و درمان",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: MapPage,
});

const filters = ["shrine", "food", "water", "rest", "medical", "toilet", "charging"] as const;

function MapPage() {
  const [on, setOn] = useState<string[]>([...filters]);
  const [sel, setSel] = useState<Place | null>(null);
  const [view, setView] = useState({ x: 0, y: 0 });
  const saved = useToggleList("ah.saved");
  const mawkibs = useAllMawkibs().filter((m) => m.lat !== null && m.lng !== null);
  const [showMawkibs, setShowMawkibs] = useState(true);
  const [selM, setSelM] = useState<Mawkib | null>(null);
  const [myLoc, setMyLoc] = useSavedLocation();
  const [fix, setFix] = useState<GeoFix | null>(null);
  const [geoState, setGeoState] = useState<"idle" | "asking" | GeoErrorKind>("idle");
  const [adjust, setAdjust] = useState(false);
  const pending = fix ?? null;
  const shown = pending ?? myLoc;
  const shownXY = shown && inBounds(shown.lat, shown.lng) ? toMapXY(shown.lat, shown.lng) : null;
  const locate = () => {
    if (!("geolocation" in navigator)) return setGeoState("unsupported");
    setGeoState("asking");
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setGeoState("idle");
        setFix({
          lat: Math.round(pos.coords.latitude * 1e5) / 1e5,
          lng: Math.round(pos.coords.longitude * 1e5) / 1e5,
          accuracy: Math.round(pos.coords.accuracy),
          at: new Date(pos.timestamp).toISOString(),
          source: "gps",
        });
      },
      (err) => setGeoState(geoErrorKind(err.code)),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 },
    );
  };
  const pickOnMap = (e: React.MouseEvent<HTMLDivElement>) => {
    if (!adjust) return;
    const r = e.currentTarget.getBoundingClientRect();
    const c = fromMapXY(((e.clientX - r.left) / r.width) * 100, ((e.clientY - r.top) / r.height) * 100);
    setFix({ ...c, accuracy: fix?.accuracy ?? 0, at: new Date().toISOString(), source: "manual" });
  };
  const show = places.filter((p) => on.includes(p.cat) || !filters.includes(p.cat as never));
  const toggle = (c: string) =>
    setOn((l) => (l.includes(c) ? l.filter((x) => x !== c) : [...l, c]));

  return (
    <Page>
      <PageHeader
        title="نقشه اطراف حرم"
        sub="موقعیت‌ها شبیه‌سازی‌شده‌اند"
        action={<DemoTag>نقشه نمایشی</DemoTag>}
      />
      <div className="flex gap-2 overflow-x-auto px-4 py-3">
        {filters.map((f) => {
          const c = catOf(f as never);
          return (
            <button
              key={f}
              onClick={() => toggle(f)}
              aria-pressed={on.includes(f)}
              className={`press shrink-0 rounded-full border px-3 py-1.5 text-xs ${on.includes(f) ? "bg-gold-soft text-gold" : "text-muted-foreground"}`}
            >
              {c.icon} {c.label}
            </button>
          );
        })}
        <button
          onClick={() => setShowMawkibs(!showMawkibs)}
          aria-pressed={showMawkibs}
          className={`press shrink-0 rounded-full border px-3 py-1.5 text-xs ${showMawkibs ? "bg-teal/15 text-teal" : "text-muted-foreground"}`}
        >
          ⛺ موکب‌ها
        </button>
      </div>
      <div className="relative mx-4 h-[60vh] overflow-hidden rounded-3xl border bg-card">
        <div
          className={`absolute inset-0 transition-transform duration-500 ${adjust ? "cursor-crosshair" : ""}`}
          onClick={pickOnMap}
          style={{ transform: `translate(${view.x}px,${view.y}px)` }}
        >
          <svg className="absolute inset-0 h-full w-full opacity-60" aria-hidden>
            <defs>
              <pattern id="grid" width="28" height="28" patternUnits="userSpaceOnUse">
                <path d="M28 0H0V28" fill="none" stroke="var(--border)" />
              </pattern>
            </defs>
            <rect width="100%" height="100%" fill="url(#grid)" />
            <line
              x1="30%"
              y1="45%"
              x2="72%"
              y2="45%"
              stroke="var(--gold)"
              strokeWidth="14"
              strokeOpacity=".15"
              strokeLinecap="round"
            />
            <line
              x1="10%"
              y1="80%"
              x2="90%"
              y2="20%"
              stroke="var(--muted-foreground)"
              strokeWidth="6"
              strokeOpacity=".2"
            />
            <line
              x1="50%"
              y1="0"
              x2="50%"
              y2="100%"
              stroke="var(--muted-foreground)"
              strokeWidth="4"
              strokeOpacity=".15"
            />
          </svg>
          <p className="absolute text-[10px] text-gold/70" style={{ left: "44%", top: "40%" }}>
            بین‌الحرمین
          </p>
          {show.map((p) => (
            <button
              key={p.id}
              onClick={() => setSel(p)}
              aria-label={p.name}
              className={`press absolute -translate-x-1/2 -translate-y-1/2 grid place-items-center rounded-full border bg-popover ${p.cat === "shrine" ? "h-12 w-12 text-2xl border-gold shadow-glow" : "h-9 w-9 text-base"} ${sel?.id === p.id ? "ring-2 ring-gold" : ""}`}
              style={{ left: `${p.x}%`, top: `${p.y}%` }}
            >
              {catOf(p.cat).icon}
            </button>
          ))}
          {showMawkibs &&
            mawkibs.map((m) => {
              const xy = toMapXY(m.lat!, m.lng!);
              return (
                <button
                  key={m.id}
                  onClick={(e) => {
                    e.stopPropagation();
                    setSelM(m);
                  }}
                  aria-label={`موکب ${m.name}`}
                  className="press absolute grid h-9 w-9 -translate-x-1/2 -translate-y-1/2 place-items-center rounded-lg border border-teal bg-popover text-base"
                  style={{ left: `${xy.x}%`, top: `${xy.y}%` }}
                >
                  ⛺
                </button>
              );
            })}
          {shownXY ? (
            <div
              className="pointer-events-none absolute -translate-x-1/2 -translate-y-1/2"
              style={{ left: `${shownXY.x}%`, top: `${shownXY.y}%` }}
              aria-label={pending ? "موقعیت انتخاب‌شده (ذخیره نشده)" : "موقعیت ذخیره‌شده شما"}
            >
              <span className={`pulse-ring relative block h-5 w-5 rounded-full border-2 border-foreground ${pending ? "bg-gold" : "bg-success"}`} />
            </div>
          ) : (
            !shown && (
              <div
                className="absolute -translate-x-1/2 -translate-y-1/2 text-success"
                style={{ left: "52%", top: "58%" }}
                aria-label="موقعیت شما (شبیه‌سازی)"
              >
                <span className="pulse-ring relative block h-4 w-4 rounded-full border-2 border-foreground bg-success" />
              </div>
            )
          )}
        </div>
        <div className="absolute bottom-3 left-3 flex flex-col gap-2">
          <button
            aria-label="مرکز نقشه"
            onClick={() => {
              setView({ x: 0, y: 0 });
              toast("نقشه روی موقعیت نمایشی شما متمرکز شد");
            }}
            className="press grid h-11 w-11 place-items-center rounded-full glass text-gold"
          >
            ◎
          </button>
          <button
            aria-label="جابجایی"
            onClick={() => setView((v) => ({ x: v.x + 30, y: v.y }))}
            className="press grid h-11 w-11 place-items-center rounded-full glass text-gold"
          >
            ⇠
          </button>
        </div>
        <p className="absolute top-3 right-3 rounded-full glass px-2 py-1 text-[10px] text-muted-foreground">
          {adjust ? "برای جابجایی نشانگر روی نقشه بزنید" : shown ? "نقشه تصویری · مقیاس تقریبی" : "موقعیت شما: شبیه‌سازی‌شده"}
        </p>
      </div>
      <section className="mx-4 mt-3 rounded-2xl border bg-navy p-4" aria-live="polite">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-sm font-bold">موقعیت من</h2>
          <span className="text-[10px] text-muted-foreground">فقط روی این دستگاه · با اجازه شما</span>
        </div>
        {geoState === "asking" && <p className="mt-2 text-xs text-muted-foreground">در حال دریافت موقعیت از دستگاه…</p>}
        {geoState !== "idle" && geoState !== "asking" && (
          <p role="alert" className="mt-2 text-xs leading-6 text-gold">{geoErrorText[geoState]}</p>
        )}
        {shown ? (
          <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
            <div><dt className="text-muted-foreground">مختصات</dt><dd dir="ltr" className="text-right text-gold">{shown.lat}, {shown.lng}</dd></div>
            <div><dt className="text-muted-foreground">دقت</dt><dd>{shown.source === "manual" ? "انتخاب دستی" : `حدود ${faNum(shown.accuracy)} متر`}</dd></div>
            <div className="col-span-2"><dt className="text-muted-foreground">زمان</dt><dd>{new Date(shown.at).toLocaleString("fa-IR")} · {pending ? "ذخیره نشده" : "ذخیره‌شده"}</dd></div>
            {!shownXY && <p className="col-span-2 text-[11px] text-muted-foreground">این نقطه بیرون از محدوده نقشه تصویری است و روی آن نشان داده نمی‌شود.</p>}
          </dl>
        ) : (
          <p className="mt-2 text-xs leading-6 text-muted-foreground">تا وقتی دکمه زیر را نزنید موقعیتی خوانده نمی‌شود. نشانی و مسیریابی واقعی در این نسخه وجود ندارد.</p>
        )}
        <div className="mt-3 grid grid-cols-2 gap-2">
          <Btn onClick={locate} disabled={geoState === "asking"} className="min-h-11">📍 دریافت موقعیت</Btn>
          <Btn variant="ghost" aria-pressed={adjust} onClick={() => setAdjust(!adjust)} className="min-h-11">
            {adjust ? "پایان جابجایی" : "جابجایی دستی"}
          </Btn>
          {pending && (
            <>
              <Btn onClick={() => { setMyLoc(pending); setFix(null); setAdjust(false); toast.success("موقعیت روی این دستگاه ذخیره شد"); }}>تأیید و ذخیره</Btn>
              <Btn variant="ghost" onClick={() => { setFix(null); setAdjust(false); }}>کنار گذاشتن</Btn>
            </>
          )}
          {!pending && myLoc && (
            <Btn variant="ghost" className="col-span-2 text-destructive" onClick={() => { setMyLoc(null); toast("موقعیت ذخیره‌شده پاک شد"); }}>پاک کردن موقعیت ذخیره‌شده</Btn>
          )}
        </div>
      </section>
      <Sheet open={!!selM} onClose={() => setSelM(null)}>
        {selM && (
          <div>
            <h2 className="text-lg font-bold">⛺ {selM.name}</h2>
            <p className="mt-1 text-xs text-teal">{selM.local ? "ثبت روی این دستگاه · تأیید نشده" : "موکب نمونه"} · {statusLabels[selM.status]}</p>
            <p className="mt-2 text-sm text-muted-foreground">{selM.services.join(" · ")}</p>
            <Link to="/mawkibs/$id" params={{ id: selM.id }} className="mt-4 block rounded-2xl bg-gold-gradient py-3 text-center text-sm font-bold text-primary-foreground">مشاهده پروفایل موکب</Link>
          </div>
        )}
      </Sheet>
      <Sheet open={!!sel} onClose={() => setSel(null)}>
        {sel && (
          <div>
            <div className="flex items-center gap-3">
              <span className="text-3xl">{catOf(sel.cat).icon}</span>
              <div>
                <h2 className="font-bold text-lg">{sel.name}</h2>
                <p className="text-xs text-muted-foreground">
                  {catOf(sel.cat).label} · {sel.dist} · {sel.hours}
                </p>
              </div>
            </div>
            <p className="mt-3 text-sm text-muted-foreground">{sel.desc}</p>
            <p className="mt-1 text-[11px] text-gold">اطلاعات و موقعیت نمونه است.</p>
            <div className="mt-4 grid grid-cols-2 gap-2">
              <Btn
                onClick={() => {
                  saved.toggle(sel.id);
                  toast(saved.has(sel.id) ? "از ذخیره‌ها حذف شد" : "ذخیره شد");
                }}
              >
                {saved.has(sel.id) ? "★ ذخیره‌شده" : "☆ ذخیره مکان"}
              </Btn>
              <Btn variant="ghost" onClick={() => toast("مسیریابی در نسخه نمایشی فعال نیست")}>
                مسیریابی
              </Btn>
            </div>
          </div>
        )}
      </Sheet>
    </Page>
  );
}