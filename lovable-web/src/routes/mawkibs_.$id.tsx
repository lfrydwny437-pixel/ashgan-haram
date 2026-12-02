import { createFileRoute, Link } from "@tanstack/react-router";
import { Bookmark, Clock, MapPin, Tent, MessageCircle } from "lucide-react";
import cover from "@/assets/shrine-2.jpg";
import { Btn, Page, PageHeader } from "@/components/ui-kit";
import { pageHead, sampleMawkibs, useMawkibs } from "@/lib/pilgrim";
import { useToggleList } from "@/lib/store";

export const Route = createFileRoute("/mawkibs_/$id")({
  head: () => pageHead("پروفایل موکب", "نشانی، خدمات و پیام محلی به موکب در عاشقان حرم"),
  component: MawkibProfile,
});
function MawkibProfile() {
  const { id } = Route.useParams();
  const [local] = useMawkibs();
  const saved = useToggleList("ah.mawkibSaved");
  const m = [...local, ...sampleMawkibs].find((x) => x.id === id);
  if (!m)
    return (
      <Page>
        <PageHeader title="موکب" />
        <p className="p-6 text-sm">موکب پیدا نشد یا از این دستگاه حذف شده است.</p>
        <Link to="/mawkibs" className="px-6 text-gold">
          بازگشت به موکب‌ها ←
        </Link>
      </Page>
    );
  return (
    <Page>
      <PageHeader title="پروفایل موکب" />
      <div className="relative h-40 overflow-hidden">
        <img
          src={cover}
          alt="تصویر تزئینی بین‌الحرمین؛ عکس موکب نیست"
          className="h-full w-full object-cover"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-background to-transparent" />
        <span className="absolute bottom-3 left-4 text-[10px] text-muted-foreground">
          تصویر بین‌الحرمین · نه عکس موکب
        </span>
      </div>
      <section className="relative -mt-8 px-4">
        <div className="grid h-16 w-16 place-items-center rounded-lg border bg-card text-gold">
          <Tent size={32} />
        </div>
        <p className="mt-4 text-xs text-teal">
          {m.local ? "ثبت محلی · منتشر نشده" : "داده نمایشی · تأیید نشده"}
        </p>
        <h1 className="mt-2 text-2xl font-bold leading-10">{m.name}</h1>
        <p dir="ltr" className="text-right text-sm text-muted-foreground">
          @{m.handle}
        </p>
        <div className="mt-5 flex gap-2">
          <Link
            to="/chat/$address"
            params={{ address: m.handle }}
            className="flex flex-1 items-center justify-center gap-2 rounded-lg bg-gold-gradient px-3 py-3 text-sm font-bold text-primary-foreground"
          >
            <MessageCircle size={18} />
            پیام آفلاین
          </Link>
          <Btn
            variant="ghost"
            aria-label="ذخیره موکب"
            aria-pressed={saved.has(m.id)}
            onClick={() => saved.toggle(m.id)}
          >
            <Bookmark size={18} fill={saved.has(m.id) ? "currentColor" : "none"} />
          </Btn>
        </div>
        {m.local && (
          <Link
            to="/mawkib-editor"
            search={{ id: m.id }}
            className="mt-3 block text-center text-sm text-gold"
          >
            ویرایش موکب
          </Link>
        )}
      </section>
      <section className="mt-6 border-t px-4 py-5">
        <h2 className="font-bold">خدمات</h2>
        <p className="mt-3 text-sm text-gold">{m.services.join(" · ")}</p>
        <dl className="mt-5 space-y-4 text-sm">
          <div>
            <dt className="flex items-center gap-2 text-muted-foreground">
              <MapPin size={16} />
              نشانی
            </dt>
            <dd className="mt-1 leading-7">{m.address}</dd>
          </div>
          <div>
            <dt className="flex items-center gap-2 text-muted-foreground">
              <Clock size={16} />
              ساعات خدمت
            </dt>
            <dd className="mt-1">{m.hours || "ثبت نشده"}</dd>
          </div>
        </dl>
      </section>
      <section className="border-t px-4 py-5">
        <h2 className="font-bold">درباره موکب</h2>
        <p className="mt-3 whitespace-pre-wrap break-words text-sm leading-7 text-muted-foreground">
          {m.description || "توضیحی ثبت نشده است."}
        </p>
        <Link to="/mawkibs" className="mt-6 block text-sm text-gold">
          همه موکب‌ها ←
        </Link>
      </section>
    </Page>
  );
}