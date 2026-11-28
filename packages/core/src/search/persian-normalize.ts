const PERSIAN_DIGITS = "۰۱۲۳۴۵۶۷۸۹";
const ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩";
const LATIN_DIGITS = "0123456789";
const DIACRITICS = /[\u064B-\u065F\u0670\u06D6-\u06ED]/g;

/** Normalizes a separate search key; never use this to modify canonical Quran or display text. */
export function normalizePersianSearchText(input: string): string {
  let value = input.normalize("NFKC").toLocaleLowerCase("fa");

  value = value
    .replace(DIACRITICS, "")
    .replace(/ـ/g, "")
    .replace(/[يى]/g, "ی")
    .replace(/ك/g, "ک")
    .replace(/[\u200c\u200d]/g, " ");

  value = value.replace(/[۰-۹]/g, (digit) => LATIN_DIGITS[PERSIAN_DIGITS.indexOf(digit)]!);
  value = value.replace(/[٠-٩]/g, (digit) => LATIN_DIGITS[ARABIC_DIGITS.indexOf(digit)]!);

  return value.replace(/\s+/g, " ").trim();
}

export function matchesPersianSearch(text: string, query: string): boolean {
  const normalizedQuery = normalizePersianSearchText(query);
  if (!normalizedQuery) return true;
  return normalizePersianSearchText(text).includes(normalizedQuery);
}
