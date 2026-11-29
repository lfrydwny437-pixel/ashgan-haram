import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";
import hero from "@/assets/shrine-1.jpg";
import { Emblem, Wordmark } from "@/components/ui-kit";
import { useSettings } from "@/lib/store";

export const Route = createFileRoute("/")({
  head: () => ({
    meta: [
      { title: "خوش آمدید | عاشقان حرم" },
      { name: "description", content: "اپلیکیشن همراه زائران حرم امام حسین (ع) در کربلا" },
      { property: "og:title", content: "خوش آمدید | عاشقان حرم" },
      { property: "og:description", content: "اپلیکیشن همراه زائران حرم امام حسین (ع) در کربلا" },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Intro,
});

const INTRO_MS = 5500;
const particles = Array.from({ length: 14 }, (_, i) => ({
  left: (i * 37) % 100,
  delay: (i * 0.37) % 5,
  size: 2 + (i % 3),
}));

function Dove() {
  return (
    <svg viewBox="0 0 60 40" width="56" height="38" aria-hidden className="text-foreground">
      <g fill="currentColor">
        <path d="M8 24 C18 18 30 18 40 22 L52 18 L46 25 C40 32 22 32 8 24Z" />
        <path className="wing" d="M24 22 C26 10 34 4 42 2 C38 10 34 18 30 22Z" opacity=".9" />
        <circle cx="47" cy="20" r="1" fill="var(--background)" />
      </g>
    </svg>
  );
}

function ShrineLogo() {
  return (
    <div className="relative grid h-56 w-56 place-items-center">
      <div className="backlight absolute inset-0 rounded-full" />
      <div className="absolute inset-6 rounded-full bg-gold-soft blur-2xl" />
      <div className="relative">
        <Emblem size={150} />
        {/* Flag on top of the dome: plain red banner, no text invented */}
        <svg
          viewBox="0 0 40 30"
          width="34"
          height="26"
          aria-hidden
          className="absolute"
          style={{ top: 6, left: 76 }}
        >
          <rect x="0" y="0" width="1.6" height="30" fill="var(--gold)" />
          <path className="flag-wave" d="M1.6 1 H34 L30 8 L34 15 H1.6Z" fill="var(--destructive)" />
        </svg>
      </div>
    </div>
  );
}

function Intro() {
  const [st] = useSettings();
  const [done, setDone] = useState(false);
  useEffect(() => {
    const reduce = st.reduceMotion || matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (reduce) {
      setDone(true);
      return;
    }
    const t = setTimeout(() => setDone(true), INTRO_MS);
    return () => clearTimeout(t);
  }, [st.reduceMotion]);

  return (
    <main className="relative mx-auto flex min-h-screen max-w-md flex-col items-center justify-between overflow-hidden px-6 py-12 text-center">
      <img
        src={hero}
        alt=""
        className="absolute inset-0 -z-10 h-full w-full scale-110 object-cover opacity-30 floaty"
        width={1088}
        height={1360}
      />
      <div className="absolute inset-0 -z-10 bg-gradient-to-b from-background/50 via-background/80 to-background" />
      <div aria-hidden className="pointer-events-none absolute inset-0">
        {particles.map((p, i) => (
          <span
            key={i}
            className="particle absolute bottom-1/4 rounded-full bg-gold"
            style={{
              left: `${p.left}%`,
              width: p.size,
              height: p.size,
              animationDelay: `${p.delay}s`,
            }}
          />
        ))}
      </div>
      {!done && (
        <div aria-hidden className="dove-fly pointer-events-none absolute top-1/4 left-1/2">
          <Dove />
        </div>
      )}

      <div className="h-6" />
      <div className="flex flex-col items-center gap-4">
        <div className="rise" style={{ animationDelay: ".1s" }}>
          <ShrineLogo />
        </div>
        <div className="rise" style={{ animationDelay: ".9s" }}>
          <Wordmark />
        </div>
        <p
          className="rise max-w-xs text-sm leading-7 text-muted-foreground"
          style={{ animationDelay: "1.5s" }}
        >
          همراه شما در مسیر زیارت؛ نقشه، خدمات، قرآن و ادعیه.
        </p>
      </div>

      <div className="w-full" aria-live="polite">
        {done ? (
          <div className="rise">
            <Link
              to="/home"
              className="sweep press block w-full rounded-2xl bg-gold-gradient py-4 font-bold text-primary-foreground shadow-glow"
            >
              ورود به عاشقان حرم
            </Link>
            <p className="mt-3 text-[11px] text-muted-foreground">
              نسخه نمایشی · داده‌ها شبیه‌سازی‌شده هستند
            </p>
          </div>
        ) : (
          <div>
            <div
              className="mx-auto h-1 w-40 overflow-hidden rounded-full bg-muted"
              role="progressbar"
              aria-label="در حال آماده‌سازی"
            >
              <div className="progress-fill h-full bg-gold-gradient" />
            </div>
            <button
              onClick={() => setDone(true)}
              className="mt-4 text-xs text-muted-foreground underline-offset-4 hover:underline"
            >
              رد شدن
            </button>
          </div>
        )}
      </div>
    </main>
  );
}