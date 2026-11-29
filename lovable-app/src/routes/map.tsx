import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { catOf, places, type Place } from "@/lib/data";
import { Btn, DemoTag, Page, PageHeader, Sheet } from "@/components/ui-kit";
import { useToggleList } from "@/lib/store";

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
      </div>
      <div className="relative mx-4 h-[60vh] overflow-hidden rounded-3xl border bg-card">
        <div
          className="absolute inset-0 transition-transform duration-500"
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
          <div
            className="absolute -translate-x-1/2 -translate-y-1/2 text-success"
            style={{ left: "52%", top: "58%" }}
            aria-label="موقعیت شما (شبیه‌سازی)"
          >
            <span className="pulse-ring relative block h-4 w-4 rounded-full bg-success border-2 border-foreground" />
          </div>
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
          موقعیت شما: شبیه‌سازی‌شده
        </p>
      </div>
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