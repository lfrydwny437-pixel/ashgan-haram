import { createFileRoute, Link, useNavigate } from "@tanstack/react-router";
import { useState } from "react";
import { ArrowLeft, MessageCircle, Plus, Search } from "lucide-react";
import { Btn, Page, PageHeader, Sheet } from "@/components/ui-kit";
import { normalizeAddress, pageHead, useMessages } from "@/lib/pilgrim";
import { faNum } from "@/lib/store";

export const Route = createFileRoute("/messages")({
  head: () =>
    pageHead("پیام‌های آفلاین", "گفتگوهای نشانی‌دار محلی زائر؛ بدون ارسال یا دریافت واقعی"),
  component: Messages,
});
function Messages() {
  const [messages] = useMessages();
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [address, setAddress] = useState("");
  const [error, setError] = useState("");
  const navigate = useNavigate();
  const threads = [...new Set(messages.map((m) => m.address))]
    .map((a) => ({ address: a, items: messages.filter((m) => m.address === a) }))
    .reverse()
    .filter(
      (t) =>
        t.address.includes(query.toLowerCase().replace(/^@/, "")) ||
        t.items.some((m) => m.body.includes(query)),
    );
  return (
    <Page>
      <PageHeader
        title="پیام‌های آفلاین"
        sub="صندوق محلی این دستگاه"
        action={
          <Btn
            variant="ghost"
            className="p-2"
            aria-label="گفتگوی جدید"
            onClick={() => setOpen(true)}
          >
            <Plus size={20} />
          </Btn>
        }
      />
      <div className="border-b px-4 py-4">
        <p className="text-xs leading-6 text-muted-foreground">
          هیچ پیامی ارسال یا دریافت نمی‌شود؛ پیام‌ها فقط روی این دستگاه می‌مانند، حتی هنگام اتصال به
          اینترنت.
        </p>
        <label className="mt-4 flex items-center gap-2 rounded-lg border bg-card px-3">
          <Search size={18} className="text-muted-foreground" />
          <input
            aria-label="جستجوی گفتگو"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="جستجو در پیام‌ها…"
            className="min-w-0 flex-1 bg-transparent py-3 text-sm outline-none"
          />
        </label>
      </div>
      <ul className="divide-y px-4">
        {threads.map((t) => (
          <li key={t.address}>
            <Link
              to="/chat/$address"
              params={{ address: t.address }}
              className="flex items-center gap-3 py-5"
            >
              <span className="grid h-12 w-12 shrink-0 place-items-center rounded-lg border bg-card text-gold">
                <MessageCircle size={22} />
              </span>
              <div className="min-w-0 flex-1">
                <h2 dir="ltr" className="truncate text-right text-sm font-bold">
                  @{t.address}
                </h2>
                <p className="mt-1 truncate text-xs text-muted-foreground">
                  {t.items.at(-1)?.body}
                </p>
                <p className="mt-1 text-[10px] text-teal">
                  {faNum(t.items.length)} پیام محلی · ارسال نشده
                </p>
              </div>
              <ArrowLeft size={18} className="text-muted-foreground" />
            </Link>
          </li>
        ))}
      </ul>
      {!threads.length && (
        <div className="px-6 py-16 text-center">
          <MessageCircle size={44} className="mx-auto text-gold" />
          <h2 className="mt-5 font-bold">{query ? "گفتگویی یافت نشد" : "هنوز گفتگویی ندارید"}</h2>
          <Btn className="mt-6" onClick={() => setOpen(true)}>
            گفتگوی جدید
          </Btn>
        </div>
      )}
      <Sheet open={open} onClose={() => setOpen(false)}>
        <form
          className="grid gap-4"
          onSubmit={(e) => {
            e.preventDefault();
            const a = normalizeAddress(address);
            if (!a) {
              setError("شناسه شامل حروف انگلیسی، عدد، نقطه یا زیرخط؛ حداکثر ۲۰ نویسه.");
              return;
            }
            void navigate({ to: "/chat/$address", params: { address: a } });
          }}
        >
          <h2 className="font-bold">گفتگوی نشانی‌دار</h2>
          <label className="grid gap-2 text-sm">
            شناسه گیرنده
            <input
              value={address}
              onChange={(e) => setAddress(e.target.value)}
              required
              dir="ltr"
              placeholder="@zaer"
              className="rounded-lg border bg-card px-3 py-3"
            />
          </label>
          <p className="text-xs text-muted-foreground">
            شناسه محلی است؛ هویت گیرنده تأیید نمی‌شود.
          </p>
          {error && (
            <p role="alert" className="text-xs text-gold">
              {error}
            </p>
          )}
          <Btn type="submit">باز کردن گفتگو</Btn>
          <Btn type="button" variant="ghost" onClick={() => setOpen(false)}>
            انصراف
          </Btn>
        </form>
      </Sheet>
    </Page>
  );
}