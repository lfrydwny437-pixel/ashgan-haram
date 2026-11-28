export const PMTILES_MAGIC = "PMTiles";
export const PMTILES_V3_HEADER_BYTES = 127;

/** Checks the PMTiles v3 signature and minimum header size; not a full archive validator. */
export async function inspectPmtilesBlob(blob) {
  if (!blob || typeof blob.slice !== "function") throw new TypeError("A File or Blob is required.");
  const bytes = new Uint8Array(await blob.slice(0, PMTILES_V3_HEADER_BYTES).arrayBuffer());
  if (bytes.length < 8) throw new Error("PMTiles archive is truncated.");
  if (String.fromCharCode(...bytes.slice(0, 7)) !== PMTILES_MAGIC) throw new Error("Invalid PMTiles signature.");
  if (bytes[7] !== 3) throw new Error(`Unsupported PMTiles version ${bytes[7]}.`);
  if (bytes.length < PMTILES_V3_HEADER_BYTES) throw new Error("Incomplete PMTiles header.");
  return { version: 3, headerBytes: PMTILES_V3_HEADER_BYTES };
}

export function canMarkOfflineReady(pack) {
  return Boolean(pack && pack.status === "ready" && pack.url && pack.sha256 &&
    Number.isSafeInteger(pack.sizeBytes) && pack.sizeBytes > 0 &&
    pack.attribution && pack.dataLicense && pack.extractDate);
}
