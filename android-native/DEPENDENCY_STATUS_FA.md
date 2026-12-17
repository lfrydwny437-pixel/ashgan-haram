# وضعیت وابستگی‌های Android بومی (شاخهٔ app/compose-v1)

این فهرست وابستگی‌هایی است که واقعاً در کد استفاده می‌شوند. وضعیت ساخت فقط با اجرای موفق GitHub Actions تأیید می‌شود.

| مورد | نسخه | هدف |
|---|---:|---|
| Gradle (wrapper) | 8.14.3 | ساخت |
| Android Gradle Plugin | 8.13.2 | ساخت اپ |
| Kotlin + Compose compiler plugin | 2.2.21 | کد بومی و Compose |
| KSP | 2.2.21-2.0.4 | پردازش Room |
| Compose BOM | 2025.10.01 | رابط کاربری Material 3 |
| activity-compose | 1.11.0 | میزبان Compose |
| lifecycle (runtime/viewmodel compose) | 2.9.4 | چرخهٔ عمر |
| core-ktx | 1.17.0 | APIهای پایه |
| Room | 2.8.4 | صف پایدار پیام آفلاین |
| kotlinx-coroutines-android | 1.10.2 | کارهای پس‌زمینه |
| MapLibre Native Android | 11.13.5 | نقشهٔ برداری آفلاین (MBTiles) |
| play-services-nearby | 19.3.0 | شبکهٔ آفلاین (Nearby Connections) |
| tink-android | 1.24.0 | X25519 و HKDF برای رمزنگاری سرتاسری کاروان‌ها (Apache-2.0) |
| zxing core | 3.5.4 | ساخت QR کد ورود کاروان (Apache-2.0) |
| profileinstaller | 1.4.1 | نصب baseline profile برای اجرای سریع‌تر در نصب دستی APK |
| work-runtime-ktx | 2.10.5 | بررسی و دریافت خودکار نسخهٔ جدید (فقط وقتی کاربر روشن کند) |
| junit (فقط تست) | 4.13.2 | تست‌های واحد |
| org.json (فقط تست) | 20240303 | اجرای org.json واقعی در تست‌های JVM |

## حذف‌شده نسبت به اسکلت قبلی
- Mapsforge: با MapLibre جایگزین شد (دادهٔ نقشه MBTiles/Shortbread است).
- CameraX، ML Kit Barcode، ZXing، WorkManager: در کد مرحلهٔ ۱ استفاده نمی‌شوند؛ طبق قاعدهٔ «فقط وابستگی مورد استفاده» حذف شدند.

## APIهای سیستم
- GPS: LocationManager اندروید (بدون Google Location)
- امضای پیام: Android Keystore، EC P-256 / SHA256withECDSA
