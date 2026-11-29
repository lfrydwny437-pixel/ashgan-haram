import { useState } from "react";
import { Btn } from "@/components/ui-kit";
import { cleanHandle } from "@/lib/store";
import { serviceOptions, validateMawkib, type Mawkib } from "@/lib/pilgrim";

export function MawkibForm({ initial, onSave }: { initial: Mawkib; onSave: (m: Mawkib) => void }) {
  const [draft, setDraft] = useState(initial);
  const [error, setError] = useState<string | null>(null);
  return (
    <form
      className="grid gap-5 px-4 py-5"
      onSubmit={(e) => {
        e.preventDefault();
        const issue = validateMawkib(draft);
        setError(issue);
        if (!issue) onSave(draft);
      }}
    >
      <p className="text-xs text-muted-foreground">
        ثبت محلی · این اطلاعات در فهرست عمومی منتشر نمی‌شود.
      </p>
      {(
        [
          { key: "name", label: "نام موکب", max: 80 },
          { key: "handle", label: "شناسه موکب", max: 20 },
          { key: "address", label: "نشانی", max: 200 },
          { key: "hours", label: "ساعات خدمت", max: 60 },
        ] as const
      ).map((field) => (
        <label key={field.key} className="grid gap-2 text-sm">
          {field.label}
          <input
            required={field.key !== "hours"}
            maxLength={field.max}
            dir={field.key === "handle" ? "ltr" : "rtl"}
            value={draft[field.key]}
            onChange={(e) =>
              setDraft({
                ...draft,
                [field.key]: field.key === "handle" ? cleanHandle(e.target.value) : e.target.value,
              })
            }
            className="rounded-lg border bg-card px-3 py-3 outline-none focus:ring-2 focus:ring-ring"
          />
        </label>
      ))}
      <fieldset>
        <legend className="mb-3 text-sm font-bold">خدمات موکب</legend>
        <div className="grid grid-cols-3 gap-3">
          {serviceOptions.map((s) => (
            <label key={s} className="flex items-center gap-2 text-sm">
              <input
                type="checkbox"
                checked={draft.services.includes(s)}
                onChange={(e) =>
                  setDraft({
                    ...draft,
                    services: e.target.checked
                      ? [...draft.services, s]
                      : draft.services.filter((x) => x !== s),
                  })
                }
                className="accent-primary"
              />
              {s}
            </label>
          ))}
        </div>
      </fieldset>
      <label className="grid gap-2 text-sm">
        درباره موکب
        <textarea
          maxLength={600}
          rows={4}
          value={draft.description}
          onChange={(e) => setDraft({ ...draft, description: e.target.value })}
          className="rounded-lg border bg-card px-3 py-3 outline-none focus:ring-2 focus:ring-ring"
        />
      </label>
      {error && (
        <p role="alert" className="text-sm text-gold">
          {error}
        </p>
      )}
      <Btn type="submit">ذخیره موکب روی دستگاه</Btn>
    </form>
  );
}