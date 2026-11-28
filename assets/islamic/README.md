# Islamic content assets

These are **source datasets and integration adapters**, not verified Persian religious interpretations or scholarly rulings. Keep source attribution with every dataset and do not alter the Tanzil Quran text.

## Included in this branch
- `quran/arabic-uthmani.json`: 6,236 Uthmani Arabic verses from Tanzil, verbatim, CC BY 3.0; exact pinned upstream blob.
- `quran/surahs.json` and `quran/structure.json`: Surah and Quran structure metadata derived from Tanzil quran-data.xml, CC BY 3.0.
- `quran/quran-reader.js`: lazy reader that uses the local Arabic snapshot and downloads a selected Persian translation chapter from Quran JSON/QuranEnc; validates verse IDs and caches verified pairs.
- `quran/indexeddb-store.js`: IndexedDB adapter for downloaded chapter pairs.
- `quran/manifest.json`: source, edition, license and download policy.
- `adhkar/adhkar.json`: 85 adhkar entries with Arabic, English translation, transliteration, occasion, count and source fields. Its translation is **English**, not Persian.
- `asma/asma.json`: 99 Names dataset with Arabic, transliteration and English meanings. Meaning is **English**, not Persian.

## Runtime guidance
- Load Quran content lazily when the Quran area opens; never block initial app startup on the 1.5 MB Arabic data file.
- Fetch the Persian Rowwad/QuranEnc edition one chapter at a time (edition 1.1.3), pair it to the Arabic chapter by exact verse identifiers, and only then cache it.
- The Persian translation is **not copied as a static full-text file in this repository**. Its per-chapter runtime source and redistribution conditions are documented in `quran/manifest.json` and `THIRD_PARTY_NOTICES.md`.
- Offline reading is available only for successfully downloaded and validated chapters. Do not label an uncached chapter as offline-ready.
- Preserve canonical Arabic and Persian text exactly. Do not strip diacritics, replace characters, silently reformat, spell-correct or paraphrase the source.
- Search indexes may normalize separate derived keys; displayed religious text must remain unmodified.
- Display source, edition, version and license links in the reader's information view.
- The Adhkar/Asma English fields require qualified review before public release. Do not show them under Persian-language labels or create AI translations.
- Ziyarat texts and Persian translations are not bundled until named reliable editions and redistribution rights are verified and qualified review is complete.
