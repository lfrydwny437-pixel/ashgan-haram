package ir.ashganharam.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** Image helpers: downsampled decoding, square/circle crop, small WebP encoding, and a tiny bitmap cache. */
object ImageUtils {
    /** Decodes a picked image at roughly [maxPx] on its long side, honouring EXIF rotation. */
    fun decodeUri(c: Context, uri: Uri, maxPx: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(c.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { d, info, _ ->
                val w = info.size.width; val h = info.size.height
                val s = max(1f, max(w, h) / maxPx.toFloat())
                d.setTargetSize((w / s).toInt().coerceAtLeast(1), (h / s).toInt().coerceAtLeast(1))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
            val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: return null
            val rot = c.contentResolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f
                }
            } ?: 0f
            if (rot == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot) }, true)
        }
    }.getOrNull()

    /** Centre square crop scaled to [size], optionally zoomed (1 = whole short side) and offset (-1..1). */
    fun squareCrop(src: Bitmap, size: Int, zoom: Float = 1f, dx: Float = 0f, dy: Float = 0f): Bitmap {
        val side = (min(src.width, src.height) / zoom.coerceIn(1f, 4f)).toInt()
        val maxX = src.width - side; val maxY = src.height - side
        val x = ((maxX / 2f) * (1 + dx.coerceIn(-1f, 1f))).toInt().coerceIn(0, maxX)
        val y = ((maxY / 2f) * (1 + dy.coerceIn(-1f, 1f))).toInt().coerceIn(0, maxY)
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(src, x, y, side, side), size, size, true)
    }

    /** Circle-masked copy (transparent outside). */
    fun circle(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val path = Path().apply { addCircle(src.width / 2f, src.height / 2f, min(src.width, src.height) / 2f, Path.Direction.CW) }
        cv.clipPath(path)
        cv.drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** Cover-crop to w×h. */
    fun coverCrop(src: Bitmap, w: Int, h: Int): Bitmap {
        val s = max(w / src.width.toFloat(), h / src.height.toFloat())
        val sw = (w / s).toInt().coerceAtMost(src.width); val sh = (h / s).toInt().coerceAtMost(src.height)
        val x = (src.width - sw) / 2; val y = (src.height - sh) / 2
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(src, x, y, sw, sh), w, h, true)
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    /** Encodes as WebP, lowering quality until it fits in [maxBytes]. */
    fun webpUnder(b: Bitmap, maxBytes: Int, startQuality: Int = 80): ByteArray {
        var q = startQuality
        while (true) {
            val bos = ByteArrayOutputStream()
            b.compress(webpFormat(), q, bos)
            if (bos.size() <= maxBytes || q <= 20) return bos.toByteArray()
            q -= 10
        }
    }

    fun b64(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private val cache = object : LruCache<String, ImageBitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Decodes small base64 images (avatars, mawkib photos) once and caches them. */
    fun fromB64(b64: String?): ImageBitmap? {
        if (b64.isNullOrBlank() || b64.length > 200_000) return null
        val key = b64.hashCode().toString() + ":" + b64.length
        cache.get(key)?.let { return it }
        return runCatching {
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()?.also { cache.put(key, it) }
    }

    /** Decodes a drawable resource downsampled to about [maxPx] wide, cached (for large photos). */
    fun resource(c: Context, res: Int, maxPx: Int): ImageBitmap? {
        val key = "r$res@$maxPx"
        cache.get(key)?.let { return it }
        return runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(c.resources, res, o)
            var sample = 1
            while (o.outWidth / (sample * 2) >= maxPx) sample *= 2
            BitmapFactory.decodeResource(c.resources, res, BitmapFactory.Options().apply { inSampleSize = sample })?.let { b ->
                (if (b.width > maxPx * 1.2) Bitmap.createScaledBitmap(b, maxPx, (b.height * maxPx / b.width.toFloat()).toInt(), true) else b).asImageBitmap()
            }
        }.getOrNull()?.also { cache.put(key, it) }
    }
}
