# وضعیت وابستگی‌های Android بومی

این فهرست، وابستگی‌های انتخاب‌شده و پیکربندی‌شده در فایل‌های Gradle است؛ قرار گرفتن در Version Catalog به‌تنهایی به معنی دانلود/نصب موفق نیست. نصب واقعی فقط پس از Gradle Sync در محیط AndroidHarness تأیید می‌شود.

| مورد | نسخهٔ قفل‌شده | هدف |
|---|---:|---|
| Android Gradle Plugin | 8.13.2 | ساخت اپ |
| Kotlin Android | 2.2.21 | کد بومی |
| KSP | 2.2.21-2.0.4 | پردازش Room |
| AndroidX Room | 2.8.5 | پایگاه دادهٔ محلی |
| WorkManager | 2.12.0 | کارهای پس‌زمینهٔ پایدار |
| Mapsforge | 0.31.0 | رندر نقشهٔ برداری آفلاین |
| AndroidX Core KTX | 1.17.0 | APIهای پایه |
| AndroidX Activity KTX | 1.12.3 | activity |
| CameraX | 1.4.2 | پیش‌نمایش و دریافت فریم دوربین |
| ML Kit Barcode | 17.3.0 | خواندن QR/بارکد |
| ZXing Core | 3.5.3 | جایگزین QR؛ فعلاً به APK اضافه نشده |

## APIهای سیستم؛ بدون dependency جدا
- GNSS/location: Android Location APIs
- BLE: Android Bluetooth LE APIs
- Wi-Fi Direct: Android Wi-Fi P2P APIs
- شتاب‌سنج، ژیروسکوپ و قطب‌نما: Android SensorManager
- NFC: Android NFC APIs
- ذخیره امن کلید: Android Keystore
- صف و ارسال مجدد: Room + WorkManager؛ منطق Mesh Relay هنوز باید پیاده‌سازی شود.

## موارد اختیاری یا نیازمند تصمیم جدا
- Google Nearby Connections: اختیاری و وابسته به Google Play services؛ در dependency فعال نشده تا نسخهٔ بدون GMS نیز قابل ساخت بماند.
- libsodium/SQLCipher: تا تعیین نیاز رمزنگاری و بررسی ABI اضافه نشده‌اند.
- ZXing: فقط fallback؛ برای جلوگیری از افزایش بی‌دلیل حجم، هم‌زمان با ML Kit بسته‌بندی نشده است.
- Meshtastic: نیازمند سخت‌افزار جدا؛ جزو نسخهٔ صرفاً گوشی نیست.

## داده‌ها و دارایی‌های جداگانه
- فایل‌های واقعی نقشهٔ ایران/عراق و گراف مسیر پیاده: هنوز باید تهیه و مجوزشان بررسی شود.
- ترجمهٔ فارسی قرآن، دعا و زیارت: فقط با نسخهٔ مرجع و مجوز روشن.
- Mapsforge صرفاً renderer است و خودش نقشه یا مسیر واقعی فراهم نمی‌کند.

## پیش‌نیاز ساخت
- AGP 8.13.x به Gradle 8.13 یا بالاترِ سازگار نیاز دارد؛ JDK 17 و Android SDK با API 36 نیز لازم‌اند.
- این مخزن در حال حاضر wrapper کامل (اسکریپت‌ها و JAR) را تضمین نمی‌کند؛ اگر AndroidHarness Gradle سیستمی ندارد، باید Gradle Wrapper در محیط واقعی ساخته/تأمین شود.
- minSdk فعلی 24 یک نقطهٔ شروع است؛ ABI و RAM دستگاه‌های هدف باید جداگانه بررسی شوند.

## وضعیت واقعی
- فایل‌های نسخه و dependency declarations در Git ثبت شده‌اند.
- هنوز هیچ Gradle Sync، دانلود dependency، build یا نصب APK از این گفتگو اجرا نشده است؛ بنابراین وضعیت نصب «تأییدنشده» است.
