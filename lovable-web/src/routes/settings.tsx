import { createFileRoute } from "@tanstack/react-router";
import { useState, type ReactNode } from "react";
import { toast } from "sonner";
import { Btn, Page, PageHeader, Sheet } from "@/components/ui-kit";
import {
  defaultPrefs,
  defaultSettings,
  faNum,
  LOCAL_KEYS,
  usePrefs,
  useSettings,
} from "@/lib/store";

export const Route = createFileRoute("/settings")({
  head: () => ({
    meta: [
      { title: "تنظیمات | عاشقان حرم" },
      { name: "description", content: "تنظیمات نمایش، زیارت، اعلان‌ها و داده‌های این دستگاه" },
      { property: "og:title", content: "تنظیمات | عاشقان حرم" },
      {
        property: "og:description",
        content: "تنظیمات نمایش، زیارت، اعلان‌ها و داده‌های این دستگاه",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: SettingsPage,
});

function Switch({
  on,
  onChange,
  label,
  hint,
}: {
  on: boolean;
  onChange: (v: boolean) => void;
  label: string;
  hint?: string;
}) {
  return (
    <div className="flex items-center justify-between gap-3 py-3">
      <div>
        <p className="text-sm">{label}</p>
        {hint && <p className="text-[11px] text-muted-foreground">{hint}</p>}
      </div>
      <button
        role="switch"
        aria-checked={on}
        aria-label={label}
        onClick={() => onChange(!on)}
        className={`relative h-7 w-12 shrink-0 rounded-full transition-colors ${on ? "bg-teal" : "bg-muted"}`}
      >
        <span
          className={`absolute top-1 h-5 w-5 rounded-full bg-foreground transition-all ${on ? "right-6" : "right-1"}`}
        />
      </button>
    </div>
  );
}

function Group({ title, children, i }: { title: string; children: ReactNode; i: number }) {
  return (
    <section className="rise mx-4 mt-4" style={{ animationDelay: `${i * 0.07}s` }}>
      <p className="mb-2 px-1 text-xs font-bold text-muted-foreground">{title}</p>
      <div className="divide-y divide-navy-soft rounded-2xl border border-navy-soft bg-navy px-4">
        {children}
      </div>
    </section>
  );
}

function SettingsPage() {
  const [st, setSt] = useSettings();
  const [pf, setPf] = usePrefs();
  const [confirm, setConfirm] = useState<null | "reset" | "wipe">(null);

  const run = () => {
    if (confirm === "reset") {
      setSt(defaultSettings);
      setPf(defaultPrefs);
      toast.success("تنظیمات به حالت پیش‌فرض برگشت");
    }
    if (confirm === "wipe") {
      LOCAL_KEYS.forEach((k) => localStorage.removeItem(k));
      toast.success("داده‌های این دستگاه پاک شد");
      setTimeout(() => location.reload(), 600);
    }
    setConfirm(null);
  };

  return (
    <Page>
      <PageHeader title="تنظیمات" sub="همه تنظیمات فقط روی این دستگاه ذخیره می‌شود" />
      <Group title="نمایش" i={0}>
        <label className="block py-3 text-sm">
          اندازه قلم: {faNum(st.fontScale)}٪
          <input
            type="range"
            min={90}
            max={130}
            step={5}
            value={st.fontScale}
            onChange={(e) => setSt({ ...st, fontScale: +e.target.value })}
            className="mt-2 w-full accent-[var(--teal)]"
          />
        </label>
        <Switch
          label="کنتراست بالا"
          on={st.contrast}
          onChange={(v) => setSt({ ...st, contrast: v })}
        />
        <Switch
          label="کاهش حرکت و انیمیشن"
          on={st.reduceMotion}
          onChange={(v) => setSt({ ...st, reduceMotion: v })}
        />
      </Group>
      <Group title="زیارت" i={1}>
        <Switch
          label="نمایش فاصله تا حرم"
          hint="بر اساس موقعیت شبیه‌سازی‌شده"
          on={pf.showDistance}
          onChange={(v) => setPf({ ...pf, showDistance: v })}
        />
        <Switch
          label="صدای اذان در یادآور نماز"
          on={pf.prayerSound}
          onChange={(v) => setPf({ ...pf, prayerSound: v })}
        />
        <div className="flex items-center justify-between py-3 text-sm">
          زبان متن ادعیه
          <select
            value={pf.language}
            onChange={(e) => setPf({ ...pf, language: e.target.value as "fa" | "ar" })}
            className="rounded-lg border bg-navy-soft px-2 py-1"
          >
            <option value="fa">عربی + ترجمه فارسی</option>
            <option value="ar">فقط عربی</option>
          </select>
        </div>
      </Group>
      <Group title="اعلان‌ها (نمایشی)" i={2}>
        <Switch
          label="یادآور اوقات نماز"
          on={st.notifyPrayer}
          onChange={(v) => setSt({ ...st, notifyPrayer: v })}
        />
        <Switch
          label="پیام‌های کاروان"
          on={st.notifyGroup}
          onChange={(v) => setSt({ ...st, notifyGroup: v })}
        />
        <Switch
          label="اطلاعیه‌های حرم"
          on={st.notifyNews}
          onChange={(v) => setSt({ ...st, notifyNews: v })}
        />
      </Group>
      <Group title="همراهان و آفلاین" i={3}>
        <Switch
          label="نمایش موقعیت من به همراهان"
          hint="نمایشی؛ موقعیتی ارسال نمی‌شود"
          on={pf.groupLocation}
          onChange={(v) => setPf({ ...pf, groupLocation: v })}
        />
        <Switch
          label="آماده‌سازی محتوای آفلاین"
          on={pf.autoDownload}
          onChange={(v) => setPf({ ...pf, autoDownload: v })}
        />
        <Switch
          label="صرفه‌جویی در داده"
          hint="تصاویر سبک‌تر"
          on={pf.dataSaver}
          onChange={(v) => setPf({ ...pf, dataSaver: v })}
        />
      </Group>
      <Group title="داده‌های دستگاه" i={4}>
        <button
          onClick={() => setConfirm("reset")}
          className="block w-full py-3 text-right text-sm text-destructive"
        >
          بازگشت به تنظیمات پیش‌فرض
        </button>
        <button
          onClick={() => setConfirm("wipe")}
          className="block w-full py-3 text-right text-sm font-bold text-destructive"
        >
          پاک کردن همه داده‌های این دستگاه
        </button>
      </Group>
      <p className="mx-4 mt-4 text-center text-[11px] text-muted-foreground">
        عاشقان حرم · نسخه ۰.۲ (نمونه اولیه)
      </p>

      <Sheet open={!!confirm} onClose={() => setConfirm(null)}>
        <p className="font-bold">
          {confirm === "wipe"
            ? "همه مکان‌ها، نشانک‌ها، همراهان، پروفایل، موکب‌های محلی، پیام‌ها، پیش‌نویس‌ها و تنظیمات پاک شود؟"
            : "همه تنظیمات به حالت پیش‌فرض برگردد؟"}
        </p>
        <p className="mt-1 text-xs text-muted-foreground">این کار قابل بازگشت نیست.</p>
        <div className="mt-4 grid grid-cols-2 gap-2">
          <Btn variant="sos" onClick={run}>
            تأیید
          </Btn>
          <Btn variant="ghost" onClick={() => setConfirm(null)}>
            انصراف
          </Btn>
        </div>
      </Sheet>
    </Page>
  );
}