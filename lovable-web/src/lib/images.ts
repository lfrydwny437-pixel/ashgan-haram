export const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"] as const;
export const MAX_IMAGE_INPUT_BYTES = 8 * 1024 * 1024;

/** Returns a Persian error message when a picked file cannot be used as an image. */
export function checkImageFile(file: { type: string; size: number }): string | null {
  if (!(IMAGE_TYPES as readonly string[]).includes(file.type))
    return "فقط تصویر JPG، PNG یا WebP قابل انتخاب است.";
  if (file.size > MAX_IMAGE_INPUT_BYTES) return "حجم تصویر باید کمتر از ۸ مگابایت باشد.";
  return null;
}

/** Shrinks an image on the device and returns a JPEG data URL (nothing is uploaded). */
export async function resizeImage(file: File, maxSide: number, maxChars = 450_000): Promise<string> {
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, maxSide / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("canvas");
  ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  let quality = 0.85;
  let out = canvas.toDataURL("image/jpeg", quality);
  while (out.length > maxChars && quality > 0.4) {
    quality -= 0.1;
    out = canvas.toDataURL("image/jpeg", quality);
  }
  if (out.length > maxChars) throw new Error("too-large");
  return out;
}