import { createFileRoute, Link } from "@tanstack/react-router";
import { useEffect, useRef, useState } from "react";
import { ArrowRight, Send, Check, MessageCircle } from "lucide-react";
import { Btn, Page } from "@/components/ui-kit";
import { createLocalMessage, normalizeAddress, pageHead, useMessages } from "@/lib/pilgrim";
import { useLocal } from "@/lib/store";

export const Route = createFileRoute("/chat/$address")({
  head: () =>
    pageHead("گفتگوی آفلاین", "پیام‌های محلی نشانی‌دار؛ ذخیره روی دستگاه بدون تحویل واقعی"),
  component: Chat,
});
function Chat() {
  const { address: raw } = Route.useParams();
  const address = normalizeAddress(raw);
  const [messages, setMessages] = useMessages();
  const [drafts, setDrafts] = useLocal<Record<string, string>>("ah.messageDrafts", {});
  const [error, setError] = useState("");
  const end = useRef<HTMLDivElement>(null);
  const items = messages.filter((m) => m.address === address);
  useEffect(() => {
    end.current?.scrollIntoView({ block: "nearest" });
  }, [messages]);
  if (!address)
    return (
      <Page>
        <p className="p-5">نشانی گفتگو معتبر نیست.</p>
        <Link to="/messages" className="px-5 text-gold">
          بازگشت به پیام‌ها
        </Link>
      </Page>
    );
  const draft = drafts[address] ?? "";
  return (
    <Page>
      <header className="sticky top-0 z-30 flex items-center gap-3 border-b bg-background px-4 py-4">
        <Link
          to="/messages"
          aria-label="بازگشت به پیام‌ها"
          className="grid h-10 w-10 shrink-0 place-items-center rounded-lg border text-gold"
        >
          <ArrowRight size={20} />
        </Link>
        <div className="min-w-0 flex-1">
          <h1 dir="ltr" className="truncate text-right font-bold">
            @{address}
          </h1>
          <p className="mt-1 text-[10px] text-muted-foreground">
            شناسه تأیید نشده · فقط روی این دستگاه
          </p>
        </div>
        <MessageCircle size={24} className="text-gold" />
      </header>
      <p className="border-b px-4 py-3 text-xs leading-6 text-muted-foreground">
        ذخیره آفلاین؛ بدون ارسال، دریافت یا اتصال به گیرنده.
      </p>
      <div className="min-h-64 space-y-3 px-4 py-5">
        {!items.length && (
          <p className="py-12 text-center text-sm text-muted-foreground">
            هنوز پیامی در این گفتگو نیست.
          </p>
        )}
        {items.map((m) => (
          <article key={m.id} className="mr-auto w-fit max-w-[88%] rounded-lg border bg-accent p-3">
            <p className="whitespace-pre-wrap break-words text-sm leading-7 [overflow-wrap:anywhere]">
              {m.body}
            </p>
            <footer className="mt-2 flex flex-wrap items-center gap-2 text-[10px] text-muted-foreground">
              <time dateTime={m.createdAt}>
                {new Date(m.createdAt).toLocaleString("fa-IR", {
                  month: "short",
                  day: "numeric",
                  hour: "2-digit",
                  minute: "2-digit",
                })}
              </time>
              <span className="flex items-center gap-1">
                <Check size={12} />
                ذخیره محلی · ارسال نشده
              </span>
            </footer>
          </article>
        ))}
        <div ref={end} />
      </div>
      <form
        className="sticky bottom-24 mx-4 flex items-end gap-2 rounded-lg border bg-background p-2"
        onSubmit={(e) => {
          e.preventDefault();
          const message = createLocalMessage(address, draft);
          if (!message) {
            setError("متن پیام را وارد کنید.");
            return;
          }
          setMessages((prev) => [...prev, message]);
          setDrafts((prev) => ({ ...prev, [address]: "" }));
          setError("");
        }}
      >
        <textarea
          aria-label="متن پیام"
          placeholder="پیام شما…"
          value={draft}
          rows={2}
          onChange={(e) => setDrafts((prev) => ({ ...prev, [address]: e.target.value }))}
          className="max-h-36 min-w-0 flex-1 resize-y bg-transparent px-2 py-2 text-sm outline-none"
        />
        <Btn type="submit" aria-label="ذخیره پیام آفلاین" disabled={!draft.trim()} className="p-3">
          <Send size={18} />
        </Btn>
      </form>
      {error && (
        <p role="alert" className="px-4 text-xs text-gold">
          {error}
        </p>
      )}
    </Page>
  );
}