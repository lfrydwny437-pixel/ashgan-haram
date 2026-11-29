import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { cats, catOf, places, type Place } from "@/lib/data";
import { Btn, DemoTag, Page, PageHeader, Sheet } from "@/components/ui-kit";
import { useToggleList } from "@/lib/store";

export const Route = createFileRoute("/services")({
  head: () => ({
    meta: [
      { title: "خدمات | عاشقان حرم" },
      {
        name: "description",
        content: "فهرست خدمات زائران: غذا، آب، درمان، اسکان، گمشدگان و کمک به سالمندان",
      },
      { property: "og:title", content: "خدمات | عاشقان حرم" },
      {
        property: "og:description",
        content: "فهرست خدمات زائران: غذا، آب، درمان، اسکان، گمشدگان و کمک به سالمندان",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Services,
});

function Services() {
  const [q, setQ] = useState("");
  const [cat, setCat] = useState<string>("all");
  const [sel, setSel] = useState<Place | null>(null);
  const saved = useToggleList("ah.saved");
  const list = places.filter(
    (p) =>
      p.cat !== "shrine" &&
      (cat === "all" || (cat === "saved" ? saved.has(p.id) : p.cat === cat)) &&
      (p.name + p.desc).includes(q.trim()),
  );
  return (
    <Page>
      <PageHeader
        title="خدمات زائران"
        sub="فهرست نمونه — اطلاعات واقعی نیست"
        action={<DemoTag />}
      />
      <div className="px-4 pt-3">
        <input
          value={q}
          onChange={(e) => setQ(e.target.value)}
          placeholder="جستجوی خدمات…"
          aria-label="جستجو"
          className="w-full rounded-2xl border bg-card px-4 py-3 text-sm outline-none focus:ring-2 focus:ring-ring"
        />
      </div>
      <div className="flex gap-2 overflow-x-auto px-4 py-3">
        {[
          { id: "all", label: "همه", icon: "✦" },
          { id: "saved", label: "ذخیره‌ها", icon: "★" },
          ...cats,
        ].map((c) => (
          <button
            key={c.id}
            onClick={() => setCat(c.id)}
            className={`press shrink-0 rounded-full border px-3 py-1.5 text-xs ${cat === c.id ? "bg-gold-soft text-gold" : "text-muted-foreground"}`}
          >
            {c.icon} {c.label}
          </button>
        ))}
      </div>
      <ul className="grid gap-2 px-4">
        {list.map((p, k) => (
          <li key={p.id} className="rise" style={{ animationDelay: `${k * 0.04}s` }}>
            <button
              onClick={() => setSel(p)}
              className="press flex w-full items-center gap-3 rounded-2xl border bg-card p-3 text-right"
            >
              <span className="grid h-12 w-12 place-items-center rounded-xl bg-accent text-2xl">
                {catOf(p.cat).icon}
              </span>
              <span className="flex-1">
                <span className="block text-sm font-bold">{p.name}</span>
                <span className="block text-[11px] text-muted-foreground">
                  {catOf(p.cat).label} · {p.dist}
                </span>
              </span>
              <span className="text-gold">{saved.has(p.id) ? "★" : "‹"}</span>
            </button>
          </li>
        ))}
        {!list.length && (
          <p className="py-10 text-center text-sm text-muted-foreground">موردی یافت نشد.</p>
        )}
      </ul>
      <Sheet open={!!sel} onClose={() => setSel(null)}>
        {sel && (
          <div>
            <h2 className="text-lg font-bold">
              {catOf(sel.cat).icon} {sel.name}
            </h2>
            <p className="mt-2 text-sm text-muted-foreground">{sel.desc}</p>
            <dl className="mt-3 grid grid-cols-2 gap-2 text-xs">
              <div className="rounded-xl border p-2">
                <dt className="text-muted-foreground">فاصله</dt>
                <dd>{sel.dist}</dd>
              </div>
              <div className="rounded-xl border p-2">
                <dt className="text-muted-foreground">ساعات</dt>
                <dd>{sel.hours}</dd>
              </div>
            </dl>
            <Btn
              className="mt-4 w-full"
              onClick={() => {
                saved.toggle(sel.id);
                toast(saved.has(sel.id) ? "از ذخیره‌ها حذف شد" : "ذخیره شد");
              }}
            >
              {saved.has(sel.id) ? "★ حذف از ذخیره‌ها" : "☆ ذخیره"}
            </Btn>
          </div>
        )}
      </Sheet>
    </Page>
  );
}