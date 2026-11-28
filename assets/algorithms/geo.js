/**
 * Lightweight geospatial helpers for Ashgan Haram.
 * Pure functions; no GPS permission, network, or external dependencies.
 * Distances are approximate spherical calculations (mean Earth radius).
 * Do not use as a safety-critical navigation system.
 */
export const KAABA = Object.freeze({ latitude: 21.422487, longitude: 39.826206 });
const EARTH_RADIUS_M = 6371008.8;
const rad = (deg) => (deg * Math.PI) / 180;
const deg = (r) => (r * 180) / Math.PI;
const clamp = (n, lo, hi) => Math.min(hi, Math.max(lo, n));

export function haversineDistanceMeters(a, b) {
  const p1 = rad(a.latitude), p2 = rad(b.latitude);
  const dp = rad(b.latitude - a.latitude), dl = rad(b.longitude - a.longitude);
  const h = Math.sin(dp / 2) ** 2 + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) ** 2;
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(clamp(h, 0, 1)));
}

/** Initial great-circle bearing in degrees clockwise from true north, normalized [0,360). */
export function initialBearingDegrees(from, to) {
  const p1 = rad(from.latitude), p2 = rad(to.latitude), dl = rad(to.longitude - from.longitude);
  const y = Math.sin(dl) * Math.cos(p2);
  const x = Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(dl);
  return (deg(Math.atan2(y, x)) + 360) % 360;
}

/** Approximate Qibla bearing. Compass sensor correction/calibration is a separate concern. */
export function qiblaBearingDegrees(location) {
  return initialBearingDegrees(location, KAABA);
}

/** Sort a list of coordinates by approximate distance from origin; no mutation. */
export function nearestByDistance(origin, points) {
  return points
    .map((point) => ({ point, distanceMeters: haversineDistanceMeters(origin, point) }))
    .sort((a, b) => a.distanceMeters - b.distanceMeters);
}

/**
 * Search-only normalization for Persian/Arabic text.
 * Never apply to canonical Quran/dua/ziyarat text or alter source content.
 */
export function normalizePersianSearchText(value = "") {
  return String(value)
    .replace(/[يى]/g, "ی")
    .replace(/ك/g, "ک")
    .replace(/[\u064B-\u065F\u0670\u06D6-\u06ED]/g, "")
    .replace(/[\u200C\u200D\u200E\u200F]/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .toLowerCase();
}
