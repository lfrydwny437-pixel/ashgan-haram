import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { toast } from "sonner";
import { MawkibForm } from "@/components/mawkib-form";
import { Page, PageHeader } from "@/components/ui-kit";
import { emptyMawkib, pageHead, saveMawkib, useMawkibs, type Mawkib } from "@/lib/pilgrim";

export const Route = createFileRoute("/mawkib-editor")({
  validateSearch: (search: Record<string, unknown>): { id?: string } =>
    typeof search["id"] === "string" ? { id: search["id"] } : {},
  head: () => pageHead("ثبت و ویرایش موکب", "ثبت محلی نشانی و خدمات موکب روی دستگاه زائر"),
  component: Editor,
});
function Editor() {
  const { id } = Route.useSearch();
  const [records, setRecords] = useMawkibs();
  const navigate = useNavigate();
  const found = id ? records.find((m) => m.id === id && m.local) : undefined;
  if (id && !found)
    return (
      <Page>
        <PageHeader title="ویرایش موکب" />
        <p className="p-5 text-sm">فقط موکب‌های ثبت‌شده روی این دستگاه قابل ویرایش‌اند.</p>
        <Link to="/mawkibs" className="px-5 text-gold">
          بازگشت به موکب‌ها
        </Link>
      </Page>
    );
  const initial: Mawkib = found ?? emptyMawkib();
  return (
    <Page>
      <PageHeader title={id ? "ویرایش موکب" : "ثبت موکب"} />
      <MawkibForm
        key={id ?? "new"}
        initial={initial}
        onCancel={() =>
          void (id ? navigate({ to: "/mawkibs/$id", params: { id } }) : navigate({ to: "/mawkibs" }))
        }
        onSave={(draft) => {
          const m = { ...draft, id: draft.id || crypto.randomUUID(), updatedAt: new Date().toISOString() };
          setRecords((prev) => saveMawkib(prev, m));
          toast.success("موکب روی این دستگاه ذخیره شد");
          void navigate({ to: "/mawkibs/$id", params: { id: m.id } });
        }}
      />
    </Page>
  );
}