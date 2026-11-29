import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import { announcements, gallery, places, catOf } from "@/lib/data";
import { Emblem, OfflineBadge, Page, DemoTag } from "@/components/ui-kit";
import { persianDate } from "@/lib/store";
import { MessageCircle, Tent } from "lucide-react";

export const Route = createFileRoute("/home")({
  head: () => ({
    meta: [
      { title: "خانه | عاشقان حرم" },
      { name: "description", content: "صفحه اصلی زائر: زیارت، نقشه، خدمات و اطلاعیه‌ها" },
      { property: "og:title", content: "خانه | عاشقان حرم" },
      { property: "og:description", content: "صفحه اصلی زائر: زیارت، نقشه، خدمات و اطلاعیه‌ها" },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Home,
});

const tiles = [
  { to: "/map", l: "نقشه", i: "🗺️" },
  { to: "/sos", l: "اضطراری", i: "🆘" },
  { to: "/services", l: "خدمات", i: "🤲" },
  { to: "/companions", l: "همراهان", i: "👥" },
  { to: "/quran", l: "قرآن", i: "📖" },
  { to: "/quran", l: "زیارت‌نامه", i: "📿" },
  { to: "/map", l: "مسیرها", i: "🧭" },
  { to: "/gallery", l: "گالری", i: "🕌" },
  { to: "/profile", l: "ذخیره‌ها", i: "⭐" },
  { to: "/services", l: "ضروریات", i: "🎒" },
] as const;

function Home() {
  const [i, setI] = useState(0);
  const [date, setDate] = useState("");
  const [loaded, setLoaded] = useState(false);
  useEffect(() => {
    setDate(persianDate());
    const t = setTimeout(() => setLoaded(true), 500);
    return () => clearTimeout(t);
  }, []);
  useEffect(() => {
    const t = setInterval(() => setI((x) => (x + 1) % gallery.length), 5000);
    return () => clearInterval(t);
  }, []);
  const h = new Date().getHours();
  const greet = h < 12 ? "صبح بخیر" : h < 18 ? "روز بخیر" : "شب بخیر";

  return (
    <Page>
      <header className="flex items-center justify-between px-4 pt-4 rise">
        <div className="flex items-center gap-2">
          <Emblem size={40} />
          <div>
            <p className="text-sm font-bold">{greet}، زائر عزیز</p>
            <p className="text-[11px] text-muted-foreground">{date || "…"}</p>
          </div>
        </div>
        <OfflineBadge />
      </header>

      <section
        className="relative mx-4 mt-4 h-[26rem] overflow-hidden rounded-3xl border shadow-glow rise"
        style={{ animationDelay: ".1s" }}
        aria-roledescription="carousel"
      >
        {gallery.map((g, k) => (
          <img
            key={g.id}
            src={g.src}
            alt={g.title}
            width={1088}
            height={1360}
            loading={k ? "lazy" : "eager"}
            className={`absolute inset-0 h-full w-full object-cover transition-all duration-1000 ${k === i ? "opacity-100 scale-105" : "opacity-0 scale-100"}`}
          />
        ))}
        <div className="absolute inset-0 bg-gradient-to-t from-background via-background/30 to-transparent" />
        <div className="absolute inset-x-0 bottom-0 p-5 text-center">
          <p className="text-[11px] text-gold">{gallery[i]?.title}</p>
          <h2 className="font-display mt-1 text-3xl leading-[1.6] gold-text">
            السلام علیک یا اباعبدالله الحسین (ع)
          </h2>
          <Link
            to="/quran"
            search={{ tab: "ziyarat" }}
            className="sweep press mt-4 inline-block rounded-2xl bg-gold-gradient px-8 py-3 font-bold text-primary-foreground"
          >
            شروع زیارت
          </Link>
          <div className="mt-4 flex justify-center gap-1.5">
            {gallery.map((g, k) => (
              <button
                key={g.id}
                aria-label={`تصویر ${k + 1}`}
                onClick={() => setI(k)}
                className={`h-1.5 rounded-full transition-all ${k === i ? "w-6 bg-gold" : "w-1.5 bg-muted-foreground/50"}`}
              />
            ))}
          </div>
        </div>
      </section>

      <section className="mt-6 grid grid-cols-5 gap-2 px-4">
        {tiles.map((t, k) => (
          <Link
            key={t.l}
            to={t.to}
            className="press rise flex flex-col items-center gap-1.5 rounded-2xl border bg-card/60 py-3 text-[11px]"
            style={{ animationDelay: `${0.2 + k * 0.04}s` }}
          >
            <span
              className={`text-xl ${t.l === "اضطراری" ? "grid h-8 w-8 place-items-center rounded-full bg-destructive/20" : ""}`}
            >
              {t.i}
            </span>
            {t.l}
          </Link>
        ))}
      </section>

      <section className="mt-5 grid grid-cols-2 gap-3 px-4">
        <Link
          to="/mawkibs"
          className="flex items-center gap-2 rounded-lg border bg-card px-3 py-4 text-sm text-gold"
        >
          <Tent size={21} />
          موکب‌ها
        </Link>
        <Link
          to="/messages"
          className="flex items-center gap-2 rounded-lg border bg-card px-3 py-4 text-sm text-gold"
        >
          <MessageCircle size={21} />
          پیام آفلاین
        </Link>
      </section>

      <section className="mt-7 px-4">
        <div className="mb-3 flex items-center justify-between">
          <h3 className="font-bold gold-text">خدمات نزدیک شما</h3>
          <DemoTag />
        </div>
        <div className="-mx-4 flex gap-3 overflow-x-auto px-4 pb-2 snap-x">
          {(loaded ? places.slice(2, 8) : Array.from({ length: 3 })).map((p, k) =>
            p ? (
              <Link
                key={(p as (typeof places)[0]).id}
                to="/services"
                className="press snap-start min-w-40 rounded-2xl border bg-card p-4"
              >
                <div className="text-2xl">{catOf((p as (typeof places)[0]).cat).icon}</div>
                <p className="mt-2 text-sm font-bold">{(p as (typeof places)[0]).name}</p>
                <p className="text-[11px] text-muted-foreground">
                  {(p as (typeof places)[0]).dist} · {(p as (typeof places)[0]).hours}
                </p>
              </Link>
            ) : (
              <div key={k} className="skeleton min-w-40 h-28 rounded-2xl" />
            ),
          )}
        </div>
      </section>

      <section className="mt-6 px-4">
        <Link
          to="/gallery"
          className="press relative block h-36 overflow-hidden rounded-3xl border"
        >
          <img
            src={gallery[1]?.src}
            alt="بین‌الحرمین"
            loading="lazy"
            width={1088}
            height={1360}
            className="h-full w-full object-cover object-[50%_35%]"
          />
          <div className="absolute inset-0 bg-gradient-to-l from-background/90 to-transparent p-5 flex flex-col justify-center">
            <p className="font-display text-2xl gold-text">بین‌الحرمین</p>
            <p className="text-xs text-muted-foreground">گالری تصاویر حرم ←</p>
          </div>
        </Link>
      </section>

      <section className="mt-7 px-4">
        <div className="mb-3 flex items-center justify-between">
          <h3 className="font-bold gold-text">اطلاعیه‌ها</h3>
          <DemoTag />
        </div>
        <ul className="space-y-2">
          {announcements.map((a) => (
            <li key={a.t} className="flex items-center gap-3 rounded-2xl border bg-card/60 p-3">
              <span className="h-2 w-2 shrink-0 rounded-full bg-gold" />
              <p className="flex-1 text-sm">{a.t}</p>
              <span className="text-[10px] text-muted-foreground">{a.d}</span>
            </li>
          ))}
        </ul>
      </section>
    </Page>
  );
}