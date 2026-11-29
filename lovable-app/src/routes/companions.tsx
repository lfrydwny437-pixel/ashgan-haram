import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { Btn, DemoTag, Page, PageHeader } from "@/components/ui-kit";
import { useLocal } from "@/lib/store";

export const Route = createFileRoute("/companions")({
  head: () => ({
    meta: [
      { title: "همراهان | عاشقان حرم" },
      { name: "description", content: "گروه‌های نمایشی همراهان زیارت و وضعیت اعضا" },
      { property: "og:title", content: "همراهان | عاشقان حرم" },
      { property: "og:description", content: "گروه‌های نمایشی همراهان زیارت و وضعیت اعضا" },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Companions,
});

type M = { id: string; name: string; status: string; x: number; y: number };
const seed: M[] = [
  { id: "m1", name: "علی", status: "در صحن", x: 30, y: 40 },
  { id: "m2", name: "زهرا", status: "بین‌الحرمین", x: 55, y: 50 },
  { id: "m3", name: "حسن", status: "موکب", x: 70, y: 30 },
];
const names = ["فاطمه", "محمد", "مریم", "رضا", "سکینه"];

function Companions() {
  const [members, setMembers] = useLocal<M[]>("ah.members", seed);
  const [sel, setSel] = useState<string | null>(null);
  const add = () => {
    const n = names[members.length % names.length]!;
    setMembers([
      ...members,
      {
        id: "m" + Date.now(),
        name: n,
        status: "تازه اضافه شد",
        x: 20 + ((members.length * 17) % 60),
        y: 25 + ((members.length * 23) % 50),
      },
    ]);
    toast(`${n} (نمونه) اضافه شد`);
  };
  return (
    <Page>
      <PageHeader title="همراهان" sub="کاروان نمونه — فقط روی همین دستگاه" action={<DemoTag />} />
      <div className="relative mx-4 mt-3 h-52 overflow-hidden rounded-3xl border bg-card">
        <p className="absolute top-2 right-3 text-[10px] text-muted-foreground">
          نقشه شبیه‌سازی‌شده
        </p>
        {members.map((m) => (
          <button
            key={m.id}
            onClick={() => setSel(m.id)}
            className={`absolute -translate-x-1/2 -translate-y-1/2 grid h-9 w-9 place-items-center rounded-full border bg-popover text-xs ${sel === m.id ? "ring-2 ring-gold" : ""}`}
            style={{ left: `${m.x}%`, top: `${m.y}%` }}
          >
            {m.name[0]}
          </button>
        ))}
      </div>
      <ul className="mt-3 grid gap-2 px-4">
        {members.map((m) => (
          <li
            key={m.id}
            onClick={() => setSel(m.id)}
            className={`flex items-center gap-3 rounded-2xl border bg-card p-3 ${sel === m.id ? "border-gold" : ""}`}
          >
            <span className="grid h-10 w-10 place-items-center rounded-full bg-gold-gradient font-bold text-primary-foreground">
              {m.name[0]}
            </span>
            <span className="flex-1 text-sm font-bold">{m.name}</span>
            <span className="text-xs text-success">● {m.status}</span>
          </li>
        ))}
      </ul>
      <div className="grid grid-cols-2 gap-2 p-4">
        <Btn onClick={add}>+ افزودن عضو نمونه</Btn>
        <Btn variant="ghost" onClick={() => setMembers(seed)}>
          بازنشانی
        </Btn>
      </div>
    </Page>
  );
}