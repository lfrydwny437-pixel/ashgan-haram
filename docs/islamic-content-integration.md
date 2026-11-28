# Quran, Adhkar, Asma, Prayer Times, Qibla, and Ziyarat

## Imported data
Actual licensed files are in `assets/islamic/`; see `assets/islamic/THIRD_PARTY_NOTICES.md`.

- Full Uthmani Arabic Quran text: 6,236 verses, Tanzil CC BY 3.0, verbatim and hash-verified.
- Surah and structure metadata: Tanzil-derived, CC BY 3.0.
- 85 adhkar: Arabic plus English translation/transliteration and source details, MIT source datasets.
- 99 Names: Arabic, transliteration and English meanings, Apache-2.0 source dataset.

## Rendering and offline
- Lazy-load Quran data when the Quran section is opened. Do not put a large Quran JSON import in the initial app shell.
- Preserve every Quran character and diacritic. Search indexes must be derived separately from canonical display text.
- Store bookmarks, last read position and user preferences locally. Keep those private by default.
- Offer optional offline caching after user consent; show the exact download size and progress.
- Do not promise offline recitation audio unless licensed audio is downloaded and verified.

## Persian language restrictions
- The bundled adhkar/asma translations are English. Do not show them under a Persian label and do not machine-translate them as canonical religious content.
- Persian Quran translation is not bundled; choose a named edition only after rights review and qualified review.
- Ziyarat texts and Persian translations are not bundled yet. Acquire them from a named reliable edition, record edition/page/source/rights, and have a qualified reviewer check them before production.
- Tafsir, hadith texts, recitation audio, and reciter recordings each require independent source/licence checks.

## Prayer times and Qibla
Candidate library: `adhan@4.4.6` from https://github.com/batoulapps/adhan-js (MIT).
- Keep coordinates on-device unless the user explicitly chooses otherwise.
- Provide a method selector and explain which calculation settings are in use.
- For Iranian/Shia users, verify the selected method and local convention; do not assume one setting works for every region.
- Use the device timezone and location permission only after user consent. Manual city/coordinate entry must remain available.
- Qibla is a calculated bearing, not GPS tracking. Compass sensor availability and calibration must be explained; provide a static bearing fallback.

## Integrity checks before production
- Quran: 114 surahs, 6,236 ayahs, first and final verse IDs, no missing/duplicate verse IDs, source hash and exact attribution.
- Adhkar: stable IDs, non-empty Arabic/source, valid repeat count, occasion filter and scholar review.
- Asma: exactly 99 entries and required attribution.
- Prayer/Qibla: tests at known coordinates and comparison against a trusted local calendar/method before release.
