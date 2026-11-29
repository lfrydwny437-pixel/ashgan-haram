import { Link, useRouterState } from "@tanstack/react-router";
import type { ReactNode } from "react";
import { useOnline } from "@/lib/store";

export function Emblem({ size = 72 }: { size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      aria-hidden
      className="drop-shadow-[0_0_18px_var(--gold-soft)]"
    >
      <defs>
        <linearGradient id="eg" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="oklch(0.92 0.09 90)" />
          <stop offset=".5" stopColor="oklch(0.78 0.14 78)" />
          <stop offset="1" stopColor="oklch(0.58 0.12 62)" />
        </linearGradient>
      </defs>
      <circle cx="50" cy="50" r="47" fill="none" stroke="url(#eg)" strokeWidth="1.5" />
      <circle
        cx="50"
        cy="50"
        r="42"
        fill="none"
        stroke="url(#eg)"
        strokeWidth=".6"
        strokeDasharray="2 3"
      />
      <g fill="url(#eg)">
        <rect x="20" y="30" width="6" height="44" rx="2" />
        <path d="M23 18 l4 10 h-8z" />
        <circle cx="23" cy="16" r="1.6" />
        <rect x="74" y="30" width="6" height="44" rx="2" />
        <path d="M77 18 l4 10 h-8z" />
        <circle cx="77" cy="16" r="1.6" />
        <path d="M32 62 C32 42 42 36 50 30 C58 36 68 42 68 62 Z" />
        <rect x="49.3" y="20" width="1.4" height="10" />
        <circle cx="50" cy="19" r="1.8" />
        <rect x="28" y="62" width="44" height="12" rx="1" />
      </g>
      <path d="M45 74 v-7 a5 5 0 0 1 10 0 v7z" fill="var(--background)" />
    </svg>
  );
}

export function Wordmark({ small }: { small?: boolean }) {
  return (
    <div className="text-center leading-tight">
      <div className={`font-display gold-text ${small ? "text-2xl" : "text-5xl"}`}>عاشقان حرم</div>
      <div
        className={`text-muted-foreground tracking-wide ${small ? "text-[10px]" : "text-sm mt-1"}`}
      >
        عتبات و زیارت
      </div>
    </div>
  );
}

export function OfflineBadge() {
  const on = useOnline();
  return (
    <span className="inline-flex items-center gap-1.5 rounded-full glass px-2.5 py-1 text-[11px]">
      <span className={`h-2 w-2 rounded-full ${on ? "bg-success" : "bg-muted-foreground"}`} />
      {on ? "آنلاین · آماده آفلاین" : "حالت آفلاین"}
    </span>
  );
}

export function DemoTag({ children = "داده نمایشی" }: { children?: ReactNode }) {
  return (
    <span className="rounded-full border border-gold/40 px-2 py-0.5 text-[10px] text-gold">
      {children}
    </span>
  );
}

export function PageHeader({
  title,
  sub,
  back = true,
  action,
}: {
  title: string;
  sub?: string;
  back?: boolean;
  action?: ReactNode;
}) {
  return (
    <header className="sticky top-0 z-30 glass border-x-0 border-t-0 px-4 py-3 flex items-center gap-3">
      {back && (
        <Link
          to="/home"
          aria-label="بازگشت"
          className="press grid h-9 w-9 place-items-center rounded-full border text-gold"
        >
          →
        </Link>
      )}
      <div className="flex-1">
        <h1 className="text-lg font-bold gold-text">{title}</h1>
        {sub && <p className="text-xs text-muted-foreground">{sub}</p>}
      </div>
      {action}
    </header>
  );
}

const tabs = [
  { to: "/home", label: "خانه", icon: "M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z" },
  {
    to: "/map",
    label: "نقشه",
    icon: "M12 2a7 7 0 0 0-7 7c0 5 7 13 7 13s7-8 7-13a7 7 0 0 0-7-7zm0 9.5a2.5 2.5 0 1 1 0-5 2.5 2.5 0 0 1 0 5z",
  },
  { to: "/services", label: "خدمات", icon: "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z" },
  {
    to: "/quran",
    label: "قرآن",
    icon: "M4 4h6a3 3 0 0 1 2 1 3 3 0 0 1 2-1h6v15h-6a2 2 0 0 0-2 2 2 2 0 0 0-2-2H4z",
  },
  {
    to: "/profile",
    label: "پروفایل",
    icon: "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm-8 9a8 8 0 0 1 16 0z",
  },
] as const;

export function BottomNav() {
  const path = useRouterState({ select: (s) => s.location.pathname });
  if (path === "/") return null;
  return (
    <nav
      aria-label="ناوبری اصلی"
      className="fixed bottom-0 inset-x-0 z-40 mx-auto max-w-md glass border-x-0 border-b-0 rounded-t-3xl px-2 pb-[max(env(safe-area-inset-bottom),8px)] pt-2"
    >
      <ul className="grid grid-cols-5">
        {tabs.map((t) => {
          const active = path.startsWith(t.to) || (t.to === "/profile" && path === "/settings");
          return (
            <li key={t.to}>
              <Link
                to={t.to}
                className={`press flex flex-col items-center gap-1 py-1 text-[11px] ${active ? "text-gold" : "text-muted-foreground"}`}
              >
                <span
                  className={`grid h-9 w-12 place-items-center rounded-2xl ${active ? "bg-gold-soft shadow-glow" : ""}`}
                >
                  <svg viewBox="0 0 24 24" width="22" height="22" fill="currentColor" aria-hidden>
                    <path d={t.icon} />
                  </svg>
                </span>
                {t.label}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

export function Sheet({
  open,
  onClose,
  children,
}: {
  open: boolean;
  onClose: () => void;
  children: ReactNode;
}) {
  if (!open) return null;
  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-background/70"
      onClick={onClose}
      role="dialog"
      aria-modal
    >
      <div
        className="w-full max-w-md rounded-t-3xl border bg-popover p-5 pb-8 rise"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="mx-auto mb-4 h-1 w-10 rounded-full bg-muted-foreground/40" />
        {children}
      </div>
    </div>
  );
}

export function Btn({
  variant = "gold",
  className = "",
  ...p
}: React.ButtonHTMLAttributes<HTMLButtonElement> & { variant?: "gold" | "ghost" | "sos" }) {
  const v = {
    gold: "bg-gold-gradient text-primary-foreground font-bold shadow-glow",
    ghost: "border text-gold bg-card/60",
    sos: "bg-destructive text-destructive-foreground font-bold",
  }[variant];
  return (
    <button
      {...p}
      className={`press rounded-2xl px-4 py-3 text-sm disabled:opacity-50 ${v} ${className}`}
    />
  );
}

export function Page({ children }: { children: ReactNode }) {
  return <main className="mx-auto min-h-screen max-w-md pb-28">{children}</main>;
}