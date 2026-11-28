# Quran, Adhkar, Asma, Prayer Times, Qibla, and Ziyarat

## Imported data
Actual licensed files are in `assets/islamic/`; see `assets/islamic/THIRD_PARTY_NOTICES.md`.

- Full Uthmani Arabic Quran text: 6,236 verses, Tanzil CC BY 3.0, verbatim and pinned to an upstream blob.
- Surah and structure metadata: 114 surahs, 30 juz, 60 hizb and 604 page markers, Tanzil-derived, CC BY 3.0.
- 85 adhkar: Arabic plus English translation/transliteration and source details, MIT source datasets. English is not Persian and requires qualified review before production.
- 99 Names: Arabic, transliteration and English meanings, Apache-2.0 source dataset. English meanings are not Persian.
- Quran reader: lazy local Arabic chapter loading, per-surah Persian translation fetch, verse-id validation and IndexedDB caching. Tests live in `assets/islamic/quran/test/`.

## Persian Quran translation
The selected runtime edition is QuranEnc `persian_ih`, Persian RTL, Rowwad Translation Center, version 1.1.3.
- Quran JSON CDN path: `https://quran-json.risanb.com/translations/persian-ih/chapters/{surah}.json`.
- Official QuranEnc API and terms: https://quranenc.com/en/home/api
- The translation is not committed as one static full-text file. The reader fetches one surah at a time, matches every verse ID to the local Tanzil Arabic text, and writes the validated pair to IndexedDB.
- All seven QuranEnc re-publication conditions are recorded in `assets/islamic/quran/manifest.json` and `assets/islamic/THIRD_PARTY_NOTICES.md`.
- Do not modify the translation, omit publisher/source credit, conceal edition version, discard transcript notes, or put inappropriate advertising beside it.
- Check the published edition for updates and display a source/version notice.
- This is a human translation of meanings, not the Quran itself or a generated tafsir. Show that distinction in the reader.

## Rendering and offline
- Lazy-load Quran data only when the Quran section is opened; never place the 1.5 MB Arabic JSON in the initial app shell.
- Preserve every Quran character and diacritic. Search indexes must be derived separately from canonical display text.
- Store bookmarks, last-read position and user preferences locally. Keep those private by default.
- Cache a Persian chapter only after successful Arabic/Persian verse-ID and count validation.
- Full offline download is opt-in, sequential, and reports actual progress. If a chapter was not downloaded, show that it is unavailable offline.
- Do not promise offline recitation audio unless licensed audio is downloaded and verified.

## Ziyarat and further Islamic texts
- Ziyarat Ashura, Ziyarat Arbaeen, Dua Kumayl, Dua Tawassul, Dua Faraj and Mafatih al-Jinan texts/translations are not bundled yet.
- Choose a named, reliable edition; record author/compiler, publisher, exact edition/page/source, Arabic and translation rights separately, and the attribution requirements.
- Have a qualified reviewer verify the selected edition before production.
- Do not import from a repository with no explicit redistribution licence. Do not use AI-generated or partial text as canonical.
- Tafsir, hadith texts, recitation audio and reciter recordings each require independent source/licence checks.

## Prayer times and Qibla
Candidate library: `adhan@4.4.6` from https://github.com/batoulapps/adhan-js (MIT).
- Keep coordinates on-device unless the user explicitly chooses otherwise.
- Provide a method selector and explain which calculation settings are in use.
- The `Tehran()` preset is one method, not a universal default for all Shia communities or local authorities.
- Use an explicit IANA timezone for the selected prayer location. Device timezone may differ.
- Use manual city/coordinate entry as well as location permission by consent.
- Check the library's validity flag and handle high-latitude cases.
- Qibla is a calculated true-north bearing, not GPS tracking. Explain compass calibration and provide a static bearing fallback.

## Integrity checks before production
- Quran: 114 surahs, 6,236 ayahs, first and final verse IDs, no missing/duplicate verse IDs, pinned source and exact attribution.
- Persian translation: every one of 114 chapters, verse-ID pairing, exact edition 1.1.3, all QuranEnc conditions, update check.
- Adhkar: stable IDs, non-empty Arabic/source, valid repeat count, occasion filter and qualified review.
- Asma: exactly 99 entries and required attribution.
- Prayer/Qibla: tests at known coordinates and comparison against a trusted local calendar/method before release.
