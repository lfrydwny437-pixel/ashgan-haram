# نقشه راه

## فاز 0 — آماده‌سازی مخزن
- [x] شاخه setup ایجاد شد
- [x] اسناد محصول و طراحی
- [ ] تعیین نام/لوگوی نهایی

## فاز 1 — نمونه UI در Lovable
- Splash / onboarding
- خانه با hero image مرتبط و carousel
- bottom navigation
- صفحات نقشه، خدمات، قرآن، پروفایل
- گالری، همراهان و SOS demo
- جستجو، علاقه‌مندی، تنظیمات محلی
- responsive mobile preview

## فاز 2 — بازبینی موبایل
- تست در Redmi A3 و گوشی‌های کم‌توان
- بررسی RTL، اندازه فونت، scroll و touch targets
- حذف افکت‌های سنگین و بهینه‌سازی تصاویر
- تست offline / reconnect و حالت‌های خطا

## فاز 3 — معماری Android اصلی در AndroidHarness
- اختيار تقنية/مكتبات خفيفة ومناسبة بعد البحث
- مدل داده آفلاین و storage
- map source و مجوزها/کش آفلاین
- موقعیت، navigation و permission UX
- emergency flow با consent و verification

## فاز 4 — سرویس‌های واقعی (پس از طرح ایمنی)
- منابع نقشه و اطلاعات خدمات قابل اعتبارسنجی
- گروه و همگام‌سازی opt-in
- سیستم درخواست کمک با مکان و زمان، لغو، تأیید دریافت، timeout و fallback
- بررسی سوءاستفاده، حریم خصوصی و خطای مکان

## معیار پذیرش هر فاز
- build/preview قابل اجرا
- مسیرهای اصلی تست شده
- عملیات نمایشی با label مشخص
- بدون secrets در repository
- یادداشت تغییرات و known limitations
