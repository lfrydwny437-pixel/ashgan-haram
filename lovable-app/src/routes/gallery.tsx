import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { gallery } from "@/lib/data";
import { Page, PageHeader } from "@/components/ui-kit";
import { useToggleList } from "@/lib/store";

export const Route = createFileRoute("/gallery")({
  head: () => ({
    meta: [
      { title: "گالری حرم | عاشقان حرم" },
      { name: "description", content: "تصاویر حرم امام حسین (ع) و بین‌الحرمین" },
      { property: "og:title", content: "گالری حرم | عاشقان حرم" },
      { property: "og:description", content: "تصاویر حرم امام حسین (ع) و بین‌الحرمین" },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Gallery,
});

function Gallery() {
  const [open, setOpen] = useState<number | null>(null);
  const fav = useToggleList("ah.fav");
  const g = open !== null ? gallery[open] : undefined;
  return (
    <Page>
      <PageHeader title="گالری حرم" sub="تصاویر هنری نمایشی" />
      <div className="grid grid-cols-2 gap-3 p-4">
        {gallery.map((x, k) => (
          <div key={x.id} className="relative rise" style={{ animationDelay: `${k * 0.06}s` }}>
            <button
              onClick={() => setOpen(k)}
              className="press block w-full overflow-hidden rounded-2xl border"
            >
              <img
                src={x.src}
                alt={x.title}
                loading="lazy"
                width={1088}
                height={1360}
                className="aspect-[4/5] w-full object-cover"
              />
            </button>
            <button
              onClick={() => fav.toggle(x.id)}
              aria-label="علاقه‌مندی"
              className="absolute top-2 left-2 grid h-8 w-8 place-items-center rounded-full glass text-gold"
            >
              {fav.has(x.id) ? "♥" : "♡"}
            </button>
            <p className="mt-1 text-xs">{x.title}</p>
          </div>
        ))}
      </div>
      {g && (
        <div className="fixed inset-0 z-50 flex flex-col bg-background" role="dialog" aria-modal>
          <div className="flex items-center justify-between p-4">
            <button onClick={() => setOpen(null)} className="text-gold">
              ✕ بستن
            </button>
            <p className="text-sm">{g.title}</p>
            <button onClick={() => fav.toggle(g.id)} className="text-gold text-xl">
              {fav.has(g.id) ? "♥" : "♡"}
            </button>
          </div>
          <img src={g.src} alt={g.title} className="min-h-0 flex-1 object-contain" />
          <div className="flex justify-between p-4">
            <button
              className="press rounded-full border px-4 py-2 text-gold"
              onClick={() => setOpen((open! + gallery.length - 1) % gallery.length)}
            >
              → قبلی
            </button>
            <button
              className="press rounded-full border px-4 py-2 text-gold"
              onClick={() => setOpen((open! + 1) % gallery.length)}
            >
              بعدی ←
            </button>
          </div>
        </div>
      )}
    </Page>
  );
}