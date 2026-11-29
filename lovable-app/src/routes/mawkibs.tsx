import { createFileRoute, Link } from "@tanstack/react-router";
import { useState } from "react";
import { Bookmark, MapPin, Plus, Search, Tent } from "lucide-react";
import { Btn, Page, PageHeader } from "@/components/ui-kit";
import { pageHead, sampleMawkibs, serviceOptions, useMawkibs } from "@/lib/pilgrim";
import { useToggleList } from "@/lib/store";

export const Route = createFileRoute("/mawkibs")({
  head: () => pageHead("موکب‌ها", "فهرست نمونه موکب‌ها، خدمات و موکب‌های ثبت‌شده روی دستگاه"),
  component: Mawkibs,
});
function Mawkibs() {
  const [local] = useMawkibs();
  const saved = useToggleList("ah.mawkibSaved");
  const [q, setQ] = useState("");
  const [category, setCategory] = useState("همه");
  const [onlySaved, setOnlySaved] = useState(false);
  const list = [...local, ...sampleMawkibs].filter(
    (m) =>
      (!onlySaved || saved.has(m.id)) &&
      (category === "همه" || m.services.includes(category)) &&
      `${m.name} ${m.address} ${m.handle}`.includes(q.trim()),
  );
  return (
    <Page>
      <PageHeader
        title="موکب‌ها"
        sub="خدمت به زائران اباعبدالله"
        action={
          <Link
            to="/mawkib-editor"
            aria-label="ثبت موکب"
            className="grid h-10 w-10 place-items-center rounded-lg border text-gold"
          >
            <Plus size={20} />
          </Link>
        }
      />
      <section className="px-4 py-5">
        <div className="flex items-center gap-3">
          <Tent className="text-gold" size={32} />
          <div>
            <h2 className="text-xl font-bold">در مسیر مهمان‌نوازی</h2>
            <p className="mt-1 text-xs text-muted-foreground">
              اطلاعات نمونه و ثبت‌های محلی؛ تأیید نشده
            </p>
          </div>
        </div>
        <label className="mt-5 flex items-center gap-2 rounded-lg border bg-card px-3">
          <Search size={18} className="text-muted-foreground" />
          <input
            aria-label="جستجوی موکب"
            placeholder="نام موکب یا نشانی…"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            className="min-w-0 flex-1 bg-transparent py-3 text-sm outline-none"
          />
        </label>
        <div className="mt-3 flex items-center gap-3">
          <select
            aria-label="خدمات موکب"
            value={category}
            onChange={(e) => setCategory(e.target.value)}
            className="min-w-0 flex-1 rounded-lg border bg-card p-3 text-sm"
          >
            {["همه", ...serviceOptions].map((s) => (
              <option key={s}>{s}</option>
            ))}
          </select>
          <Btn
            variant="ghost"
            aria-label="موکب‌های ذخیره‌شده"
            aria-pressed={onlySaved}
            onClick={() => setOnlySaved(!onlySaved)}
          >
            <Bookmark size={18} fill={onlySaved ? "currentColor" : "none"} />
          </Btn>
        </div>
      </section>
      <ul className="grid gap-3 px-4">
        {list.map((m) => (
          <li key={m.id} className="rounded-lg border bg-card p-4 rise">
            <div className="flex items-start justify-between gap-2">
              <Link to="/mawkibs/$id" params={{ id: m.id }} className="min-w-0 flex-1">
                <span className="text-[10px] text-teal">{m.local ? "ثبت محلی" : "موکب نمونه"}</span>
                <h3 className="mt-1 break-words text-base font-bold">{m.name}</h3>
              </Link>
              <Btn
                variant="ghost"
                className="p-2"
                aria-label={`ذخیره ${m.name}`}
                aria-pressed={saved.has(m.id)}
                onClick={() => saved.toggle(m.id)}
              >
                <Bookmark size={18} fill={saved.has(m.id) ? "currentColor" : "none"} />
              </Btn>
            </div>
            <p className="mt-3 flex gap-2 text-xs leading-6 text-muted-foreground">
              <MapPin size={15} className="mt-1 shrink-0" />
              {m.address}
            </p>
            <p className="mt-2 text-xs text-gold">{m.services.join(" · ")}</p>
            <Link
              to="/mawkibs/$id"
              params={{ id: m.id }}
              className="mt-4 block border-t pt-3 text-xs text-muted-foreground"
            >
              مشاهده موکب ←
            </Link>
          </li>
        ))}
      </ul>
      {!list.length && (
        <p className="px-4 py-12 text-center text-sm text-muted-foreground">موکبی یافت نشد.</p>
      )}
    </Page>
  );
}