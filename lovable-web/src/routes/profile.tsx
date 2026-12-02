import { createFileRoute, Link } from "@tanstack/react-router";
import { useState, type PointerEvent } from "react";
import { MessageCircle, Tent, ArrowLeft, Copy } from "lucide-react";
import { toast } from "sonner";
import cover from "@/assets/shrine-2.jpg";
import { places } from "@/lib/data";
import { Btn, Page, Sheet } from "@/components/ui-kit";
import { cleanHandle, useProfile, useSettings, useToggleList, type Profile } from "@/lib/store";
import { useMawkibs, useMessages } from "@/lib/pilgrim";

export const Route = createFileRoute("/profile")({
  head: () => ({
    meta: [
      { title: "پروفایل | عاشقان حرم" },
      { name: "description", content: "پروفایل زائر، مکان‌های ذخیره‌شده و دسترسی به تنظیمات" },
      { property: "og:title", content: "پروفایل | عاشقان حرم" },
      {
        property: "og:description",
        content: "پروفایل زائر، مکان‌های ذخیره‌شده و دسترسی به تنظیمات",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: ProfilePage,
});

function ProfilePage() {
  const [pr, setPr] = useProfile();
  const [st] = useSettings();
  const saved = useToggleList("ah.saved");
  const fav = useToggleList("ah.fav");
  const [mawkibs] = useMawkibs();
  const [messages] = useMessages();
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState<Profile>(pr);
  const [tilt, setTilt] = useState({ x: 0, y: 0 });
  const onMove = (e: PointerEvent<HTMLDivElement>) => {
    if (st.reduceMotion || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    const r = e.currentTarget.getBoundingClientRect();
    setTilt({
      x: ((e.clientY - r.top) / r.height - 0.5) * -6,
      y: ((e.clientX - r.left) / r.width - 0.5) * 6,
    });
  };
  const savedPlaces = places.filter((p) => saved.has(p.id));

  return (
    <Page>
      <div
        className="relative"
        style={{ perspective: 800 }}
        onPointerMove={onMove}
        onPointerLeave={() => setTilt({ x: 0, y: 0 })}
      >
        <div
          className="tilt3d h-44 overflow-hidden"
          style={{ transform: `rotateX(${tilt.x}deg) rotateY(${tilt.y}deg)` }}
        >
          <img
            src={cover}
            alt="نمای شبانه حرم"
            className="h-full w-full scale-110 object-cover"
            width={1088}
            height={1360}
          />
          <div className="absolute inset-0 bg-gradient-to-b from-transparent to-background" />
        </div>
        <Link
          to="/settings"
          aria-label="تنظیمات"
          className="press absolute left-4 top-4 grid h-10 w-10 place-items-center rounded-full glass text-gold"
        >
          <svg viewBox="0 0 24 24" width="20" height="20" fill="currentColor" aria-hidden>
            <path d="M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm9 4-2.1-.7.4-2.2-1.9-1.1-1.6 1.5-2-.9L13.4 6h-2.8l-.4 2.2-2 .9-1.6-1.5-1.9 1.1.4 2.2L3 12l1.1 2.4 2.1.3-.4 2.2 1.9 1.1 1.6-1.5 2 .9.3 2.6h2.8l.4-2.2 2-.9 1.6 1.5 1.9-1.1-.4-2.2 2.1-.7z" />
          </svg>
        </Link>
      </div>
      <div className="relative -mt-12 flex flex-col items-center px-4 text-center">
        <div
          className="rise grid h-24 w-24 place-items-center rounded-full border-4 border-background bg-secondary text-muted-foreground shadow-glow"
          aria-hidden
        >
          <svg viewBox="0 0 24 24" width="48" height="48" fill="currentColor">
            <path d="M12 12a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9zm-8 9a8 8 0 0 1 16 0z" />
          </svg>
        </div>
        <p className="mt-3 text-[10px] text-teal">پروفایل زائر · محلی</p>
        <h1
          className="rise mt-2 max-w-full break-words text-2xl font-bold gold-text"
          style={{ animationDelay: ".08s" }}
        >
          {pr.name}
        </h1>
        <p
          className="rise text-sm text-muted-foreground"
          dir="ltr"
          style={{ animationDelay: ".14s" }}
        >
          @{pr.handle}
        </p>
        <Btn
          variant="ghost"
          className="mt-2 flex items-center gap-2 px-3 py-2 text-xs"
          aria-label="کپی شناسه زائر"
          onClick={async () => {
            try {
              await navigator.clipboard.writeText(`@${pr.handle}`);
              toast.success("شناسه کپی شد");
            } catch {
              toast.error("کپی شناسه در این مرورگر ممکن نیست");
            }
          }}
        >
          <Copy size={13} />
          شناسه زائر
        </Btn>
        {pr.bio && (
          <p className="rise mt-2 max-w-xs text-sm leading-6" style={{ animationDelay: ".2s" }}>
            {pr.bio}
          </p>
        )}
        <Btn
          variant="ghost"
          className="rise mt-4 w-full"
          style={{ animationDelay: ".26s" }}
          onClick={() => {
            setDraft(pr);
            setOpen(true);
          }}
        >
          ویرایش پروفایل
        </Btn>
        <p className="mt-2 text-[11px] text-muted-foreground">
          پروفایل فقط روی همین دستگاه ذخیره می‌شود؛ حساب کاربری آنلاین وجود ندارد.
        </p>
      </div>

      <div className="mx-4 mt-5 grid grid-cols-3 gap-2">
        {[
          { n: saved.list.length, l: "مکان ذخیره‌شده" },
          { n: fav.list.length, l: "تصویر محبوب" },
          { n: mawkibs.length, l: "موکب من" },
        ].map((s, i) => (
          <div
            key={s.l}
            className="rise rounded-lg border bg-card px-2 py-4 text-center"
            style={{ animationDelay: `${0.3 + i * 0.08}s` }}
          >
            <p className="text-2xl font-bold gold-text">{s.n.toLocaleString("fa-IR")}</p>
            <p className="text-xs text-muted-foreground">{s.l}</p>
          </div>
        ))}
      </div>

      <section className="mt-6 border-y px-4 py-2">
        <Link to="/messages" className="flex items-center gap-3 py-4">
          <MessageCircle size={23} className="text-gold" />
          <div className="flex-1 text-right">
            <h2 className="text-sm font-bold">پیام‌های آفلاین</h2>
            <p className="mt-1 text-[11px] text-muted-foreground">
              {messages.length.toLocaleString("fa-IR")} پیام محلی · ارسال نشده
            </p>
          </div>
          <ArrowLeft size={18} className="text-muted-foreground" />
        </Link>
        <Link to="/mawkibs" className="flex items-center gap-3 border-t py-4">
          <Tent size={23} className="text-gold" />
          <div className="flex-1 text-right">
            <h2 className="text-sm font-bold">موکب‌ها</h2>
            <p className="mt-1 text-[11px] text-muted-foreground">خدمات و نشانی موکب‌های نمونه</p>
          </div>
          <ArrowLeft size={18} className="text-muted-foreground" />
        </Link>
      </section>

      <section className="mt-5 px-4">
        <div className="flex items-center justify-between">
          <h2 className="text-sm font-bold gold-text">موکب‌های من</h2>
          <Link to="/mawkib-editor" className="text-xs text-gold">
            ثبت موکب +
          </Link>
        </div>
        {mawkibs.length ? (
          <ul className="mt-3 divide-y">
            {mawkibs.map((m) => (
              <li key={m.id}>
                <Link
                  to="/mawkibs/$id"
                  params={{ id: m.id }}
                  className="flex items-center justify-between gap-2 py-3 text-sm"
                >
                  <span className="min-w-0 break-words">{m.name}</span>
                  <ArrowLeft size={16} className="shrink-0 text-gold" />
                </Link>
              </li>
            ))}
          </ul>
        ) : (
          <p className="mt-3 text-xs text-muted-foreground">هنوز موکبی روی این دستگاه ثبت نشده.</p>
        )}
      </section>

      <section className="rise mt-5 border-t px-4 py-4 text-sm" style={{ animationDelay: ".46s" }}>
        <p className="font-bold gold-text">مکان‌های ذخیره‌شده</p>
        {savedPlaces.length ? (
          savedPlaces.map((p) => (
            <p key={p.id} className="py-1">
              ★ {p.name}
            </p>
          ))
        ) : (
          <p className="py-1 text-muted-foreground">هنوز مکانی ذخیره نشده.</p>
        )}
      </section>
      <section
        className="rise mt-3 grid gap-3 border-t px-4 py-4 text-sm"
        style={{ animationDelay: ".54s" }}
      >
        <Link to="/settings" className="text-gold">
          تنظیمات برنامه ←
        </Link>
        <Link to="/sos" className="text-gold">
          مخاطبان اضطراری (نمونه) ←
        </Link>
      </section>

      <Sheet open={open} onClose={() => setOpen(false)}>
        <form
          onSubmit={(e) => {
            e.preventDefault();
            setPr({
              name: draft.name.trim() || "زائر مهمان",
              handle: cleanHandle(draft.handle) || "zaer",
              bio: draft.bio.trim().slice(0, 120),
            });
            setOpen(false);
          }}
          className="grid gap-3 text-sm"
        >
          <h2 className="text-lg font-bold gold-text">ویرایش پروفایل</h2>
          <label className="grid gap-1">
            نام نمایشی
            <input
              value={draft.name}
              maxLength={40}
              onChange={(e) => setDraft({ ...draft, name: e.target.value })}
              className="rounded-xl border bg-input/20 px-3 py-2"
            />
          </label>
          <label className="grid gap-1">
            شناسه
            <input
              value={draft.handle}
              dir="ltr"
              onChange={(e) => setDraft({ ...draft, handle: cleanHandle(e.target.value) })}
              className="rounded-xl border bg-input/20 px-3 py-2 text-left"
            />
          </label>
          <label className="grid gap-1">
            درباره من (اختیاری)
            <textarea
              value={draft.bio}
              maxLength={120}
              rows={2}
              onChange={(e) => setDraft({ ...draft, bio: e.target.value })}
              className="rounded-xl border bg-input/20 px-3 py-2"
            />
          </label>
          <div className="mt-2 grid grid-cols-2 gap-2">
            <Btn type="submit">ذخیره</Btn>
            <Btn type="button" variant="ghost" onClick={() => setOpen(false)}>
              انصراف
            </Btn>
          </div>
        </form>
      </Sheet>
    </Page>
  );
}