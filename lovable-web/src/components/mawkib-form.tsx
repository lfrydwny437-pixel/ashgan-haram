import { useEffect, useState, type ReactNode } from "react";
import { Btn } from "@/components/ui-kit";
import { cleanHandle, useLocal } from "@/lib/store";
import {
  serviceOptions,
  statusLabels,
  validateMawkib,
  type Mawkib,
  type MawkibStatus,
} from "@/lib/pilgrim";
import { checkImageFile, resizeImage } from "@/lib/images";
import { useSavedLocation } from "@/lib/demo";

const input = "rounded-lg border bg-card px-3 py-3 outline-none focus:ring-2 focus:ring-ring";

function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
  return (
    <label className="grid gap-2 text-sm">
      {label}
      {children}
      {hint && <span className="text-[11px] text-muted-foreground">{hint}</span>}
    </label>
  );
}
const numOrNull = (v: string) => (v.trim() === "" ? null : Number(v));

export function MawkibForm({
  initial,
  onSave,
  onCancel,
}: {
  initial: Mawkib;
  onSave: (m: Mawkib) => void;
  onCancel: () => void;
}) {
  const isNew = !initial.id;
  const [stored, setStored] = useLocal<Mawkib | null>("ah.mawkibDraft", null);
  const [draft, setDraft] = useState(initial);
  const [restored, setRestored] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [imgError, setImgError] = useState<string | null>(null);
  const [myLoc] = useSavedLocation();
  useEffect(() => {
    if (isNew && stored && !restored && stored.name) {
      setDraft({ ...initial, ...stored, id: "" });
      setRestored(true);
    }
  }, [isNew, stored, restored, initial]);
  const update = (patch: Partial<Mawkib>) => {
    const next = { ...draft, ...patch };
    setDraft(next);
    if (isNew) setStored(next);
  };
  const pickLogo = async (file: File | undefined) => {
    if (!file) return;
    const issue = checkImageFile(file);
    if (issue) return setImgError(issue);
    try {
      update({ logo: await resizeImage(file, 400, 160_000) });
      setImgError(null);
    } catch {
      setImgError("پردازش تصویر ممکن نشد؛ تصویر دیگری انتخاب کنید.");
    }
  };
  return (
    <form
      className="grid gap-5 px-4 py-5"
      noValidate
      onSubmit={(e) => {
        e.preventDefault();
        const issue = validateMawkib(draft);
        setError(issue);
        if (!issue) {
          if (isNew) setStored(null);
          onSave(draft);
        }
      }}
    >
      <p className="rounded-lg border border-teal/40 bg-navy p-3 text-xs leading-6 text-muted-foreground">
        فقط روی این دستگاه ذخیره می‌شود؛ منتشر یا با کسی به اشتراک گذاشته نمی‌شود و «تأیید نشده» نمایش
        داده می‌شود. {isNew && "پیش‌نویس به‌طور خودکار نگه داشته می‌شود."}
      </p>
      {restored && <p className="text-xs text-teal">پیش‌نویس قبلی بازیابی شد.</p>}

      <fieldset className="grid gap-4">
        <legend className="mb-2 font-bold text-gold">مشخصات</legend>
        <Field label="نام موکب *">
          <input maxLength={80} value={draft.name} onChange={(e) => update({ name: e.target.value })} className={input} />
        </Field>
        <Field label="شناسه موکب *" hint="حروف انگلیسی، عدد، نقطه یا زیرخط">
          <input dir="ltr" maxLength={20} value={draft.handle} onChange={(e) => update({ handle: cleanHandle(e.target.value) })} className={input} />
        </Field>
        <Field label="درباره موکب">
          <textarea maxLength={600} rows={3} value={draft.description} onChange={(e) => update({ description: e.target.value })} className={input} />
        </Field>
        <div className="flex items-center gap-3">
          <span className="grid h-16 w-16 shrink-0 place-items-center overflow-hidden rounded-lg border bg-card text-2xl">
            {draft.logo ? <img src={draft.logo} alt="پیش‌نمایش لوگو" className="h-full w-full object-cover" /> : "⛺"}
          </span>
          <div className="grid gap-2 text-sm">
            <label className="press cursor-pointer rounded-lg border px-3 py-2 text-gold focus-within:ring-2 focus-within:ring-ring">
              انتخاب عکس / لوگو
              <input type="file" accept="image/jpeg,image/png,image/webp" className="sr-only" onChange={(e) => void pickLogo(e.target.files?.[0])} />
            </label>
            {draft.logo && (
              <button type="button" className="text-xs text-destructive" onClick={() => update({ logo: null })}>
                حذف عکس
              </button>
            )}
          </div>
        </div>
        {imgError && <p role="alert" className="text-xs text-gold">{imgError}</p>}
        <div className="grid grid-cols-2 gap-3">
          <Field label="مسئول (اختیاری)">
            <input maxLength={60} value={draft.owner} onChange={(e) => update({ owner: e.target.value })} className={input} />
          </Field>
          <Field label="تماس (اختیاری)">
            <input dir="ltr" inputMode="tel" maxLength={18} value={draft.contact} onChange={(e) => update({ contact: e.target.value })} className={input} />
          </Field>
        </div>
      </fieldset>

      <fieldset className="grid gap-4">
        <legend className="mb-2 font-bold text-gold">مکان</legend>
        <Field label="نشانی *">
          <input maxLength={200} value={draft.address} onChange={(e) => update({ address: e.target.value })} className={input} />
        </Field>
        <Field label="نشانه نزدیک (اختیاری)" hint="مثلاً عمود شماره…">
          <input maxLength={100} value={draft.landmark} onChange={(e) => update({ landmark: e.target.value })} className={input} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="عرض جغرافیایی">
            <input dir="ltr" inputMode="decimal" value={draft.lat ?? ""} onChange={(e) => update({ lat: numOrNull(e.target.value) })} className={input} />
          </Field>
          <Field label="طول جغرافیایی">
            <input dir="ltr" inputMode="decimal" value={draft.lng ?? ""} onChange={(e) => update({ lng: numOrNull(e.target.value) })} className={input} />
          </Field>
        </div>
        <div className="flex flex-wrap gap-2">
          <Btn type="button" variant="ghost" disabled={!myLoc} onClick={() => myLoc && update({ lat: myLoc.lat, lng: myLoc.lng })}>
            استفاده از موقعیت ذخیره‌شده من
          </Btn>
          {draft.lat !== null && (
            <Btn type="button" variant="ghost" onClick={() => update({ lat: null, lng: null })}>بدون موقعیت</Btn>
          )}
        </div>
        {!myLoc && <p className="text-[11px] text-muted-foreground">برای پر کردن خودکار، ابتدا در صفحه نقشه موقعیت خود را تأیید و ذخیره کنید.</p>}
      </fieldset>

      <fieldset className="grid gap-4">
        <legend className="mb-2 font-bold text-gold">خدمت‌رسانی</legend>
        <div className="grid grid-cols-2 gap-3">
          <Field label="ساعات خدمت">
            <input maxLength={60} value={draft.hours} onChange={(e) => update({ hours: e.target.value })} className={input} />
          </Field>
          <Field label="وضعیت فعلی">
            <select value={draft.status} onChange={(e) => update({ status: e.target.value as MawkibStatus })} className={input}>
              {Object.entries(statusLabels).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
            </select>
          </Field>
          <Field label="ظرفیت (نفر)">
            <input dir="ltr" inputMode="numeric" value={draft.capacity ?? ""} onChange={(e) => update({ capacity: numOrNull(e.target.value) })} className={input} />
          </Field>
          <Field label="حاضرین فعلی">
            <input dir="ltr" inputMode="numeric" value={draft.occupancy ?? ""} onChange={(e) => update({ occupancy: numOrNull(e.target.value) })} className={input} />
          </Field>
        </div>
        <Field label="زبان‌ها">
          <input maxLength={80} placeholder="فارسی، عربی…" value={draft.languages} onChange={(e) => update({ languages: e.target.value })} className={input} />
        </Field>
        <Field label="دسترسی‌پذیری">
          <input maxLength={160} placeholder="رمپ، ویلچر، کمک سالمند…" value={draft.accessibility} onChange={(e) => update({ accessibility: e.target.value })} className={input} />
        </Field>
        <Field label="امکانات">
          <input maxLength={160} value={draft.facilities} onChange={(e) => update({ facilities: e.target.value })} className={input} />
        </Field>
      </fieldset>

      <fieldset>
        <legend className="mb-3 font-bold text-gold">خدمات موکب *</legend>
        <div className="grid grid-cols-2 gap-2">
          {serviceOptions.map((s) => (
            <label key={s} className="flex min-h-11 items-center gap-2 rounded-lg border px-3 text-sm">
              <input
                type="checkbox"
                checked={draft.services.includes(s)}
                onChange={(e) =>
                  update({ services: e.target.checked ? [...draft.services, s] : draft.services.filter((x) => x !== s) })
                }
                className="accent-primary"
              />
              {s}
            </label>
          ))}
        </div>
      </fieldset>
      {error && <p role="alert" className="text-sm text-gold">{error}</p>}
      <div className="grid grid-cols-2 gap-2">
        <Btn type="submit">ذخیره روی دستگاه</Btn>
        <Btn
          type="button"
          variant="ghost"
          onClick={() => {
            if (isNew) setStored(null);
            onCancel();
          }}
        >
          انصراف
        </Btn>
      </div>
    </form>
  );
}