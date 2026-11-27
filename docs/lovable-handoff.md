# 🧩 Handoff برای Lovable — ساخت prototype در همین repository

## 🎯 هدف
یک mobile-first Persian RTL web prototype با کیفیت visual بالا و interactions کامل بساز؛ نه صرفاً صفحه‌های تصویری.

## 📦 Repository context
- Repository: lfrydwny437-pixel/ashgan-haram (private)
- Working branch: feature/ashgan-haram
- Project name in UI: عاشقان حرم (نام نهایی پروژه)
- Studio / publisher brand: استودیو آسمان | ASMAN STUDIO
- Use the studio identity as a small, consistent maker credit; do not let it compete visually with the product name.
- Primary use: phone preview, then mobile Android implementation in AndroidHarness

## ⚙️ Build constraints
- Keep dependencies lean and performance-conscious.
- No paid API keys, no required backend, no real contact/message/SOS calls.
- Persist simple settings and favorites locally.
- All primary navigation and buttons must have behavior.
- Every mock location/member/request must be explicitly demo/sample.
- Persian RTL, mobile-first, responsive.
- Reduce motion setting.

## 📱 Screens to build
1. Splash and optional onboarding
2. Home: greeting, date placeholder/localized date, offline badge, high-quality shrine hero, carousel, start-ziyarat CTA, quick access tiles
3. Map: stylized mock map, selectable pins, service categories, saved pin, route preview (clearly demo)
4. Services: search/filter categories, detail panels
5. Quran & Ziyarat: search/list/reader mock, font size control, bookmark
6. Gallery: relevant shrine imagery, fullscreen view, favorites
7. Companions: sample members, sample group, sample positions
8. Emergency: SOS flow with consent review, simulated request, simulated responder accept/decline/status, cancellation
9. Profile/settings: text size, reduce motion, theme (dark default), offline information, saved places
10. Bottom navigation: Home, Map, Services, Quran, Profile

## ✦ Brand identity
- Product name: عاشقان حرم | Ashgan Haram
- Studio credit: استودیو آسمان | ASMAN STUDIO
- Use small line-art mascots and restrained relevant emoji in the welcome/onboarding/credits sections only.
- Keep the in-app icon system coherent and line-based; do not replace core navigation icons with emoji.
- Use the shrine photo in the repository README as inspiration/reference only; keep actual app imagery attributable and properly licensed.

## 🎨 Visual direction
Deep black/charcoal; restrained warm metallic gold; cream Persian typography; green for positive state; red only for emergency. Avoid neon, excessive yellow, emoji-heavy cards, generic template look, cluttered grids. Use custom coherent line icons. Cards should be distinct in hierarchy and density. Hero photography should be relevant, with readable overlay and subtle cinematic motion.

## ✅ Required polish
- Smooth lightweight transitions, staggered entry (not on every scroll), button feedback
- Avoid excessive animation; support Reduce Motion
- Real clickable navigation; no dead CTA
- Search filters sample data
- Favorites and settings persist locally
- Loading/empty/error states
- Correct RTL icon direction and Persian numerals where appropriate
- Mobile browser status/nav safe areas

## 🆘 Emergency concept
Demo only. A request shows requester, timestamp, approximate demo location, help type and state. Simulated responders can accept; UI shows one active responder and prevents double assignment. Never claim any real person has received an alert. Add consent confirmation and cancel action.

## 📦 Deliverable
Commit code to this branch, provide preview link, and summarize known limitations. Don't rename or overwrite repository files unexpectedly. Avoid committing credentials or private user data.

## 👥 تیم پروژه
- **علی فریدونی — مدیر کل پروژه**؛ مدیریت کل، تصمیم‌گیری، هماهنگی و هدایت پروژه
- **امیر عباس عبدی — برنامه‌نویس**
- **امیر علی گودورزی — برنامه‌نویس**
- **امیر علی راهنورد — دیباگ‌گیری و تست پروژه**
