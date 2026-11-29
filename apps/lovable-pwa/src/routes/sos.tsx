import { createFileRoute } from "@tanstack/react-router";
import { useState } from "react";
import { toast } from "sonner";
import { Btn, Page, PageHeader, Sheet } from "@/components/ui-kit";
import { useLocal } from "@/lib/store";

export const Route = createFileRoute("/sos")({
  head: () => ({
    meta: [
      { title: "کمک اضطراری | عاشقان حرم" },
      { name: "description", content: "دکمه اضطراری نمایشی، مختصات و نکات ایمنی برای زائران" },
      { property: "og:title", content: "کمک اضطراری | عاشقان حرم" },
      {
        property: "og:description",
        content: "دکمه اضطراری نمایشی، مختصات و نکات ایمنی برای زائران",
      },
      { property: "og:type", content: "website" },
      { name: "twitter:card", content: "summary" },
    ],
  }),
  component: Sos,
});

export const defaultContacts = [
  { id: "c1", name: "همسر (نمونه)", phone: "۰۹۱۲۰۰۰۰۰۰۰" },
  { id: "c2", name: "سرپرست کاروان (نمونه)", phone: "۰۹۳۵۰۰۰۰۰۰۰" },
  { id: "c3", name: "هلال احمر (نمونه)", phone: "۱۱۲" },
];
const COORDS = "32.6160, 44.0324";

function Sos() {
  const [step, setStep] = useState<"idle" | "confirm" | "done">("idle");
  const [contacts] = useLocal("ah.contacts", defaultContacts);
  const [who, setWho] = useState("c1");
  const [act, setAct] = useState<null | "call" | "sms">(null);
  const c = contacts.find((x) => x.id === who) ?? contacts[0];
  return (
    <Page>
      <PageHeader title="کمک اضطراری" sub="همه عملکردها نمایشی هستند" />
      <p className="mx-4 mt-3 rounded-2xl border border-destructive/40 bg-destructive/10 p-3 text-xs">
        ⚠️ نسخه نمایشی: هیچ پیامی واقعاً ارسال نمی‌شود. در خطر واقعی با ۱۱۲ / اورژانس محلی تماس
        بگیرید.
      </p>
      <div className="grid place-items-center py-8">
        <button
          onClick={() => setStep("confirm")}
          aria-label="درخواست کمک اضطراری"
          className="press pulse-ring relative grid h-44 w-44 place-items-center rounded-full bg-destructive text-destructive-foreground text-4xl font-bold text-destructive"
        >
          <span className="text-destructive-foreground">SOS</span>
        </button>
        <p className="mt-4 text-sm text-muted-foreground">
          {step === "done" ? "✓ هشدار نمایشی ثبت شد" : "برای درخواست کمک لمس کنید"}
        </p>
      </div>
      <section className="mx-4 rounded-2xl border bg-card p-4">
        <p className="text-xs text-muted-foreground">مختصات نمایشی شما</p>
        <div className="mt-1 flex items-center justify-between">
          <code dir="ltr" className="text-gold">
            {COORDS}
          </code>
          <Btn
            variant="ghost"
            className="py-2"
            onClick={async () => {
              try {
                await navigator.clipboard.writeText(COORDS);
                toast("مختصات کپی شد");
              } catch {
                toast("کپی ممکن نشد");
              }
            }}
          >
            کپی
          </Btn>
        </div>
      </section>
      <section className="mx-4 mt-3 rounded-2xl border bg-card p-4">
        <p className="mb-2 text-sm font-bold">مخاطب اضطراری</p>
        <div className="grid gap-2">
          {contacts.map((x) => (
            <label
              key={x.id}
              className={`flex items-center gap-3 rounded-xl border p-3 text-sm ${who === x.id ? "bg-gold-soft" : ""}`}
            >
              <input
                type="radio"
                name="c"
                checked={who === x.id}
                onChange={() => setWho(x.id)}
                className="accent-[var(--gold)]"
              />
              <span className="flex-1">{x.name}</span>
              <span className="text-xs text-muted-foreground">{x.phone}</span>
            </label>
          ))}
        </div>
        <div className="mt-3 grid grid-cols-2 gap-2">
          <Btn onClick={() => setAct("call")}>📞 تماس</Btn>
          <Btn variant="ghost" onClick={() => setAct("sms")}>
            ✉️ پیام موقعیت
          </Btn>
        </div>
      </section>
      <section className="mx-4 mt-3 rounded-2xl border bg-card p-4 text-sm leading-7">
        <p className="font-bold gold-text">نکات اضطراری</p>
        <ul className="list-disc pr-5 text-muted-foreground">
          <li>در صورت گم شدن، به نزدیک‌ترین موکب یا دفتر گمشدگان بروید.</li>
          <li>آب کافی بنوشید و در گرما زیر سایه استراحت کنید.</li>
          <li>محل قرار با همراهان را از قبل تعیین کنید.</li>
          <li>کارت شناسایی و شماره کاروان همراه داشته باشید.</li>
        </ul>
      </section>
      <Sheet open={step === "confirm"} onClose={() => setStep("idle")}>
        <h2 className="text-lg font-bold">ارسال هشدار اضطراری؟</h2>
        <p className="mt-2 text-sm text-muted-foreground">
          در این نسخه نمایشی، هشدار فقط روی دستگاه شما ثبت می‌شود و برای کسی ارسال نمی‌شود.
        </p>
        <div className="mt-4 grid grid-cols-2 gap-2">
          <Btn
            variant="sos"
            onClick={() => {
              setStep("done");
              toast("هشدار نمایشی ثبت شد (ارسال نشد)");
            }}
          >
            تأیید
          </Btn>
          <Btn variant="ghost" onClick={() => setStep("idle")}>
            انصراف
          </Btn>
        </div>
      </Sheet>
      <Sheet open={!!act} onClose={() => setAct(null)}>
        <h2 className="text-lg font-bold">
          {act === "call" ? "تماس با" : "ارسال موقعیت به"} {c?.name}
        </h2>
        <p className="mt-2 text-sm text-muted-foreground">
          {act === "call"
            ? "تماس واقعی برقرار نمی‌شود (نمایشی)."
            : `متن نمونه: «به کمک نیاز دارم. موقعیت: ${COORDS}» — ارسال نمی‌شود.`}
        </p>
        <div className="mt-4 grid grid-cols-2 gap-2">
          <Btn
            onClick={() => {
              setAct(null);
              toast("شبیه‌سازی انجام شد — چیزی ارسال نشد");
            }}
          >
            شبیه‌سازی
          </Btn>
          <Btn variant="ghost" onClick={() => setAct(null)}>
            انصراف
          </Btn>
        </div>
      </Sheet>
    </Page>
  );
}