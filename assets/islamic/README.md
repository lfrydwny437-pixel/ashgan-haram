# Islamic content assets

These are **source datasets**, not verified Persian translations or scholarly rulings. Keep source attribution with the data and do not alter the Tanzil Quran text.

## Included
- `quran/arabic-uthmani.json`: 6,236 Uthmani Arabic verses from Tanzil, verbatim, CC BY 3.0. The imported Git blob is byte-identical to the pinned upstream file.
- `quran/surahs.json` and `quran/structure.json`: Surah and Quran structure metadata derived from Tanzil quran-data.xml, CC BY 3.0.
- `adhkar/adhkar.json`: 85 adhkar entries with Arabic, English translation, transliteration, occasion, count, and source fields. Sources are two MIT repositories. The English translation is **not Persian**; do not display it as Persian.
- `asma/asma.json`: 99 Names dataset with Arabic, transliteration and English meaning, sourced from my-prayers/muslim-data-flutter under Apache-2.0. The meaning field is **English**, not Persian.

## Runtime guidance
- Load Quran content lazily when the Quran area is opened; do not block initial app startup on the 1.5 MB JSON file.
- Use the existing route-level code splitting. For offline availability, cache the Quran dataset after the user opens the section or explicitly chooses an offline pack; show storage/download state.
- Preserve Arabic text exactly. Do not strip diacritics, replace characters, or silently reformat the canonical text.
- Search indexes may normalize a separate derived key, but the original displayed text must remain untouched.
- Display source and license links from `THIRD_PARTY_NOTICES.md`.
- Mark adhkar/meaning/source presentation as requiring qualified religious review before production. Do not invent Persian translations.
- No Persian Quran translation or Ziyarat text is bundled yet because a specific redistribution permission and reviewed source have not been approved.
