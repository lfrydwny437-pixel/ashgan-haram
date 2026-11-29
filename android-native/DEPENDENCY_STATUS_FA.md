# وضعیت وابستگی‌های Android بومی

این فهرست، وابستگی‌های انتخاب‌شده برای پروژهٔ بومی است؛ قرار گرفتن در فایل Gradle به‌تنهایی به معنی دانلود/نصب موفق نیست. نصب واقعی پس از Gradle Sync در AndroidHarness تأیید می‌شود.

| مورد | نسخهٔ قفل‌شده | هدف |
|---|---:|---|
| Android Gradle Plugin | 8.13.2 | ساخت اپ |
| Kotlin Android | 2.2.21 | کد بومی |
| KSP | 2.2.21-2.0.4 | پردازش Room |
| AndroidX Room | 2.8.5 | پایگاه دادهٔ محلی |
| WorkManager | 2.12.0 | کارهای پس‌زمینهٔ پایدار |
| Mapsforge | 0.31.0 | رندر نقشهٔ برداری آفلاین |
| AndroidX Core KTX | 1.17.0 | APIهای پایه |
| AndroidX Activity KTX | 1.12.3 | lifecycle/activity |

## APIهای سیستم؛ بدون dependency جدا
- GNSS/location: Android Location APIs
- BLE: Android Bluetooth LE APIs
- Wi-Fi Direct: Android Wi-Fi P2P APIs
- key storage: Android Keystore

## آگاهانه فعلاً اضافه نشده
- SQLCipher: تا تعیین ABI و نیاز رمزگذاری در سطح فایل دیتابیس.
- libp2p/Nostr/SDKهای mesh عمومی: با نیاز offline store-and-forward و تحویل قابل‌تأیید ما یکی نیستند.
- فایل نقشه: کتابخانهٔ renderer دادهٔ نقشه نیست.
- محتوای دعای/زیارت: نیازمند متن مرجع و مجوز جداگانه است.

## سازگاری
minSdk فعلی 24 یک نقطهٔ شروع محافظه‌کارانه برای AndroidX است، اما ABI دستگاه‌ها و نسخهٔ AndroidHarness باید جداگانه بررسی شوند. اگر محیط توسعهٔ واقعی نسخهٔ دیگری از AGP/Kotlin را لازم بداند، این نسخه‌ها پیش از sync اصلاح می‌شوند.
