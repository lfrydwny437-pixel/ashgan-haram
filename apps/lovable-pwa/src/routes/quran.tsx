import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { surahs, surahText, ziyarat } from "@/lib/data";
import { Btn, DemoTag, Page, PageHeader } from "@/components/ui-kit";
import { faNum, useLocal } from "@/lib/store";

export const Route = createFileRoute("/quran")({
  validateSearch: (s: Record<string, unknown>): { tab?: "ziyarat" } =>
    s["tab"] === "ziyarat" ? { tab: "ziyarat" } : {},
  head: () => ({
    meta: [
      { title: "قرآن و زیارت | عاشقان حرم" },
      {
        name: "description",
        content: "قرائت قرآن و زیارت‌نامه‌ها: عاشورا، اربعین، وارث و دعای فرج",
      },
      { property: "og:title", content: "قرآن و زیارت | عاشقان حرم" },
      {
        property: "og:description",
        content: "قرائت قرآن و زیارت‌نامه‌ها: عاشورا، اربعین، وارث و دعای فرج",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Quran,
});

function Quran() {
  const { tab } = Route.useSearch();
  const [mode, setMode] = useState<"quran" | "ziyarat">(tab ?? "quran");
  const [q, setQ] = useState("");
  const [open, setOpen] = useState<number | null>(null);
  const [zi, setZi] = useState("ashura");
  const [size, setSize] = useLocal("ah.qsize", 26);
  const [marks, setMarks] = useLocal<number[]>("ah.qmarks", []);
  const [last, setLast] = useLocal<number | null>("ah.qlast", null);
  const s = surahs.find((x) => x.n === open);
  const z = ziyarat.find((x) => x.id === zi)!;
  const openS = (n: number) => {
    setOpen(n);
    setLast(n);
  };

  return (
    <Page>
      <PageHeader title="قرآن و زیارت" action={<DemoTag>متن نمونه</DemoTag>} />
      <div className="mx-4 mt-3 grid grid-cols-2 rounded-2xl border p-1">
        {(["quran", "ziyarat"] as const).map((m) => (
          <button
            key={m}
            onClick={() => {
              setMode(m);
              setOpen(null);
            }}
            className={`press rounded-xl py-2 text-sm ${mode === m ? "bg-gold-gradient text-primary-foreground font-bold" : "text-muted-foreground"}`}
          >
            {m === "quran" ? "قرآن کریم" : "زیارت و ادعیه"}
          </button>
        ))}
      </div>
      <div className="mx-4 mt-3 flex items-center justify-between rounded-2xl border bg-card px-3 py-2 text-sm">
        <span className="text-muted-foreground">اندازه متن</span>
        <div className="flex items-center gap-2">
          <Btn
            variant="ghost"
            className="py-1"
            onClick={() => setSize(Math.max(18, size - 2))}
            aria-label="کوچک‌تر"
          >
            −
          </Btn>
          <span>{faNum(size)}</span>
          <Btn
            variant="ghost"
            className="py-1"
            onClick={() => setSize(Math.min(40, size + 2))}
            aria-label="بزرگ‌تر"
          >
            +
          </Btn>
        </div>
      </div>

      {mode === "quran" && !s && (
        <div className="px-4 pt-3">
          {last && (
            <button
              onClick={() => openS(last)}
              className="press mb-3 w-full rounded-2xl border border-gold/50 bg-gold-soft p-3 text-right text-sm"
            >
              ادامه از آخرین قرائت: سوره {surahs.find((x) => x.n === last)?.name}
            </button>
          )}
          <input
            value={q}
            onChange={(e) => setQ(e.target.value)}
            placeholder="جستجوی سوره…"
            aria-label="جستجوی سوره"
            className="w-full rounded-2xl border bg-card px-4 py-3 text-sm outline-none focus:ring-2 focus:ring-ring"
          />
          <ul className="mt-3 grid gap-2">
            {surahs
              .filter((x) => x.name.includes(q.trim()))
              .map((x) => (
                <li key={x.n}>
                  <button
                    onClick={() => openS(x.n)}
                    className="press flex w-full items-center gap-3 rounded-2xl border bg-card p-3 text-right"
                  >
                    <span className="grid h-10 w-10 place-items-center rounded-full border border-gold/50 text-xs text-gold">
                      {faNum(x.n)}
                    </span>
                    <span className="flex-1 font-bold">{x.name}</span>
                    <span className="text-[11px] text-muted-foreground">
                      {x.type} · {faNum(x.ayat)} آیه
                    </span>
                    {marks.includes(x.n) && <span className="text-gold">🔖</span>}
                  </button>
                </li>
              ))}
          </ul>
        </div>
      )}

      {mode === "quran" && s && (
        <article className="mx-4 mt-3 rounded-3xl border bg-card p-5 rise">
          <div className="flex items-center justify-between">
            <button onClick={() => setOpen(null)} className="text-sm text-gold">
              → فهرست
            </button>
            <h2 className="font-display text-2xl gold-text">سوره {s.name}</h2>
            <button
              onClick={() => {
                setMarks(marks.includes(s.n) ? marks.filter((m) => m !== s.n) : [...marks, s.n]);
                toast("نشانک به‌روز شد");
              }}
              aria-label="نشانک"
              className="text-xl"
            >
              {marks.includes(s.n) ? "🔖" : "📑"}
            </button>
          </div>
          {surahText[s.n] ? (
            <div
              className="mt-5 space-y-4 text-center leading-[2.2]"
              style={{ fontSize: size, fontFamily: "Amiri, serif" }}
              lang="ar"
            >
              {surahText[s.n]!.map((a, k) => (
                <p key={k}>
                  {a} {k > 0 && <span className="text-gold text-base">﴿{faNum(k)}﴾</span>}
                </p>
              ))}
            </div>
          ) : (
            <p className="mt-6 rounded-2xl border border-dashed p-4 text-center text-sm text-muted-foreground">
              متن کامل این سوره در نسخه نمایشی گنجانده نشده است. (فقط الفاتحه و الاخلاص موجود است)
            </p>
          )}
        </article>
      )}

      {mode === "ziyarat" && (
        <div className="px-4 pt-3">
          <div className="flex gap-2 overflow-x-auto pb-1">
            {ziyarat.map((x) => (
              <button
                key={x.id}
                onClick={() => setZi(x.id)}
                className={`press shrink-0 rounded-full border px-3 py-1.5 text-xs ${zi === x.id ? "bg-gold-soft text-gold" : "text-muted-foreground"}`}
              >
                {x.name}
              </button>
            ))}
          </div>
          <article className="mt-3 rounded-3xl border bg-card p-5 text-center rise" key={z.id}>
            <h2 className="font-display text-3xl gold-text">{z.name}</h2>
            <p className="mt-5 leading-[2.3]" style={{ fontSize: size }} lang="ar">
              {z.excerpt} …
            </p>
            <p className="mt-5 rounded-xl border border-dashed p-3 text-xs text-muted-foreground">
              فقط بخش آغازین به‌عنوان نمونه نمایش داده شده است. متن کامل را از منابع معتبر
              (مفاتیح‌الجنان) قرائت کنید.
            </p>
          </article>
        </div>
      )}
    </Page>
  );
}