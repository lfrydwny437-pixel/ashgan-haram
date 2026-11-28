const DIACRITICS = /[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED]/g;
const FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹";
const AR_DIGITS = "٠١٢٣٤٥٦٧٨٩";

/** Search-key normalization only. Never mutate Quran, Ziyarat or canonical source text. */
export function normalizeSearchKey(value = "") {
  return String(value).normalize("NFKC")
    .replace(/[يى]/g, "ی").replace(/ك/g, "ک").replace(/ة/g, "ه")
    .replace(/[أإٱ]/g, "ا").replace(/ـ/g, "").replace(DIACRITICS, "")
    .replace(/[٠-٩]/g, (d) => FA_DIGITS[AR_DIGITS.indexOf(d)])
    .replace(/[\u200B-\u200F\uFEFF]/g, "").replace(/[\u200C]/g, " ")
    .replace(/[\p{P}\p{S}]+/gu, " ").replace(/\s+/g, " ").trim().toLocaleLowerCase("fa");
}

function editDistanceWithin(a, b, max = 2) {
  if (Math.abs(a.length - b.length) > max) return max + 1;
  let prev = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const next = [i]; let min = i;
    for (let j = 1; j <= b.length; j++) {
      next[j] = Math.min(next[j-1]+1, prev[j]+1, prev[j-1]+(a[i-1] === b[j-1] ? 0 : 1));
      min = Math.min(min, next[j]);
    }
    if (min > max) return max + 1;
    prev = next;
  }
  return prev[b.length];
}

export function scoreSearchMatch(text, query) {
  const value = normalizeSearchKey(text), q = normalizeSearchKey(query);
  if (!q || !value) return 0;
  if (value === q) return 100;
  if (value.startsWith(q)) return 85;
  if (value.includes(q)) return 70;
  let score = 0;
  for (const token of q.split(" ")) {
    if (!token) continue;
    const words = value.split(" ");
    if (words.some((word) => word.startsWith(token))) score += 20;
    else if (token.length >= 3 && words.some((word) => editDistanceWithin(token, word.slice(0, token.length + 1)) <= 2)) score += 8;
  }
  return score;
}

export function searchServicePoints(points, query, { limit = 50 } = {}) {
  if (!Array.isArray(points)) throw new TypeError("Service points must be an array");
  if (!Number.isInteger(limit) || limit < 1 || limit > 500) throw new RangeError("Invalid result limit");
  return points.map((point) => ({
    point,
    score: Math.max(
      scoreSearchMatch(point.nameFa, query),
      scoreSearchMatch(point.nameAr, query),
      scoreSearchMatch(point.descriptionFa, query),
      ...(point.serviceTags ?? []).map((tag) => scoreSearchMatch(tag, query))
    )
  })).filter((item) => item.score > 0).sort((a,b) => b.score-a.score).slice(0,limit);
}
