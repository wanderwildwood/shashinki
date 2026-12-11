package com.wanderwildwood.shashinki.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * A small copy of each photo kept inside it, in the place cameras keep one (the Exif
 * thumbnail), for photo printers and cameras that show it before printing or in their own
 * lists rather than open the whole picture.
 *
 * 160 × 120, as the camera-file standard (DCF) has it, with black bars when the photo is not
 * 4:3, and well under the 64 KB the photo's Exif block can hold. Added as the last step of
 * saving, after every tag is written; a photo that already has one keeps its own. If anything
 * goes wrong, the photo is left exactly as it was saved.
 */
object PrintPreview {

    private const val TAG = "PrintPreview"
    private const val KEY = "shashinki_print_preview"

    const val WIDTH = 160
    const val HEIGHT = 120

    fun on(context: Context): Boolean = Defaults.prefs(context).getBoolean(KEY, true)

    fun set(context: Context, on: Boolean) {
        Defaults.prefs(context).edit().putBoolean(KEY, on).apply()
    }

    /**
     * Adds the preview to the photo just saved, to [file] or else to [uri]. [picture], when the
     * photo was made from one, is drawn from rather than decoding the file again. Never throws:
     * a photo without a preview is still the photo.
     */
    @JvmStatic
    fun addTo(context: Context, file: File?, uri: Uri?, picture: Bitmap?) {
        if (!on(context)) return
        val resolver = context.contentResolver
        val saved = try {
            when {
                file != null -> file.readBytes()
                uri != null -> resolver.openInputStream(uri)?.use { it.readBytes() }
                else -> null
            }
        } catch (e: Exception) {
            null
        } ?: return
        val withPreview = try {
            if (!canTake(saved)) return
            val preview = preview(saved, picture) ?: return
            embed(saved, preview) ?: return
        } catch (e: Exception) {
            Log.w(TAG, "no preview: ${e.javaClass.simpleName}")
            return
        } catch (e: OutOfMemoryError) {
            return
        }
        if (!write(context, file, uri, withPreview)) {
            // Half written is worse than none: put the photo back as it was.
            if (!write(context, file, uri, saved)) Log.e(TAG, "photo could not be put back")
        }
    }

    private fun write(context: Context, file: File?, uri: Uri?, bytes: ByteArray): Boolean = try {
        if (file != null) {
            file.writeBytes(bytes)
        } else {
            val out = context.contentResolver.openOutputStream(uri!!, "wt") ?: throw java.io.IOException()
            out.use { it.write(bytes) }
        }
        true
    } catch (e: Exception) {
        false
    }

    /** The preview as JPEG bytes, from [picture] or the saved photo; null when it cannot be made. */
    private fun preview(saved: ByteArray, picture: Bitmap?): ByteArray? {
        val source = picture ?: run {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(saved, 0, saved.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
            }
            BitmapFactory.decodeByteArray(saved, 0, saved.size, options) ?: return null
        }
        try {
            val (x, y, w, h) = fit(source.width, source.height)
            val small = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            Canvas(small).apply {
                drawColor(Color.BLACK)
                drawBitmap(source, null, Rect(x, y, x + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val room = room(saved)
            for (quality in intArrayOf(85, 60, 40)) {
                val out = ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, quality, out)
                val bytes = stripAppSegments(out.toByteArray()) ?: return null
                if (bytes.size <= room) {
                    small.recycle()
                    return bytes
                }
            }
            small.recycle()
            return null
        } finally {
            if (source !== picture) source.recycle()
        }
    }

    // ---- The parts that are only arithmetic and bytes, tested on their own. ----

    /**
     * Where a [w] × [h] picture sits inside the preview, its shape kept: x, y, width, height.
     * A 4:3 picture fills it; any other shape is centred between black bars.
     */
    internal fun fit(w: Int, h: Int, boxW: Int = WIDTH, boxH: Int = HEIGHT): IntArray {
        if (w <= 0 || h <= 0) return intArrayOf(0, 0, boxW, boxH)
        return if (w.toLong() * boxH >= h.toLong() * boxW) {
            val fh = ((h.toLong() * boxW + w / 2) / w).toInt().coerceIn(1, boxH)
            intArrayOf(0, (boxH - fh) / 2, boxW, fh)
        } else {
            val fw = ((w.toLong() * boxH + h / 2) / h).toInt().coerceIn(1, boxW)
            intArrayOf((boxW - fw) / 2, 0, fw, boxH)
        }
    }

    /**
     * The largest power-of-two step for decoding a [w] × [h] photo that still leaves at least
     * the preview's size: 16 for 4000 × 3000 (250 × 187), so the decode reads a fraction of it.
     */
    internal fun sampleSize(w: Int, h: Int, boxW: Int = WIDTH, boxH: Int = HEIGHT): Int {
        var s = 1
        while (w / (s * 2) >= boxW && h / (s * 2) >= boxH) s *= 2
        return s
    }

    private const val SOI = 0xD8
    private const val SOS = 0xDA
    private const val EOI = 0xD9
    private const val APP1 = 0xE1
    private val EXIF = byteArrayOf(0x45, 0x78, 0x69, 0x66, 0, 0) // "Exif\0\0"

    /** Bytes the preview's IFD adds to the Exif block before the preview itself, with padding. */
    private const val IFD1_SIZE = 2 + 6 * 12 + 4 + 16 + 1

    /** Where the photo's Exif block is: its marker's offset and its length field; null if none. */
    private fun exifSegment(jpeg: ByteArray): Pair<Int, Int>? {
        if (jpeg.size < 4 || u8(jpeg, 0) != 0xFF || u8(jpeg, 1) != SOI) return null
        var pos = 2
        while (pos + 4 <= jpeg.size) {
            if (u8(jpeg, pos) != 0xFF) return null
            val marker = u8(jpeg, pos + 1)
            if (marker == 0xFF) { pos++; continue } // fill byte
            if (marker == SOS || marker == EOI) return null
            val len = (u8(jpeg, pos + 2) shl 8) or u8(jpeg, pos + 3)
            if (len < 2 || pos + 2 + len > jpeg.size) return null
            if (marker == APP1 && len >= 2 + EXIF.size + 8 &&
                (EXIF.indices).all { jpeg[pos + 4 + it] == EXIF[it] }
            ) return pos to len
            pos += 2 + len
        }
        return null
    }

    /** How large a preview the photo's Exif block still has room for; 0 when none fits. */
    internal fun room(jpeg: ByteArray): Int {
        val (_, len) = exifSegment(jpeg) ?: return 0
        return (0xFFFF - len - IFD1_SIZE).coerceAtLeast(0)
    }

    /** True when the photo is a JPEG with an Exif block and no preview (no second IFD) yet. */
    internal fun canTake(jpeg: ByteArray): Boolean = tiff(jpeg)?.let { it.nextIfdOffset == 0L } == true

    private class Tiff(val start: Int, val end: Int, val little: Boolean, val nextPointer: Int, val nextIfdOffset: Long, val segment: Int)

    private fun tiff(jpeg: ByteArray): Tiff? {
        val (seg, len) = exifSegment(jpeg) ?: return null
        val start = seg + 4 + EXIF.size
        val end = seg + 2 + len
        val little = when {
            u8(jpeg, start) == 0x49 && u8(jpeg, start + 1) == 0x49 -> true
            u8(jpeg, start) == 0x4D && u8(jpeg, start + 1) == 0x4D -> false
            else -> return null
        }
        if (u16(jpeg, start + 2, little) != 42) return null
        val ifd0 = u32(jpeg, start + 4, little)
        if (ifd0 < 8 || start + ifd0 + 2 > end) return null
        val count = u16(jpeg, start + ifd0.toInt(), little)
        val nextPointer = start + ifd0.toInt() + 2 + 12 * count
        if (nextPointer + 4 > end) return null
        return Tiff(start, end, little, nextPointer, u32(jpeg, nextPointer, little), seg)
    }

    /**
     * The photo with [preview] (a bare JPEG) added as its Exif thumbnail: a second IFD at the
     * end of the Exif block, saying where the preview is and how long, then the preview. Null
     * when the photo has no Exif block, already has a second IFD, or has no room for it.
     */
    internal fun embed(jpeg: ByteArray, preview: ByteArray): ByteArray? {
        val t = tiff(jpeg) ?: return null
        if (t.nextIfdOffset != 0L) return null
        val little = t.little
        val pad = (t.end - t.start) and 1
        val ifd1 = (t.end - t.start) + pad // offsets count from the TIFF header
        val rationals = ifd1 + 2 + 6 * 12 + 4
        val thumbAt = rationals + 16

        val block = java.io.ByteArrayOutputStream()
        repeat(pad) { block.write(0) }
        fun w16(v: Int) = if (little) { block.write(v and 0xFF); block.write(v ushr 8 and 0xFF) } else { block.write(v ushr 8 and 0xFF); block.write(v and 0xFF) }
        fun w32(v: Int) = if (little) { for (i in 0..3) block.write(v ushr (8 * i) and 0xFF) } else { for (i in 3 downTo 0) block.write(v ushr (8 * i) and 0xFF) }
        fun short(tag: Int, v: Int) { w16(tag); w16(3); w32(1); w16(v); w16(0) }
        fun long(tag: Int, v: Int) { w16(tag); w16(4); w32(1); w32(v) }
        fun rational(tag: Int, at: Int) { w16(tag); w16(5); w32(1); w32(at) }
        w16(6)
        short(0x0103, 6) // Compression: JPEG
        rational(0x011A, rationals) // XResolution
        rational(0x011B, rationals + 8) // YResolution
        short(0x0128, 2) // ResolutionUnit: inches
        long(0x0201, thumbAt) // JPEGInterchangeFormat
        long(0x0202, preview.size) // JPEGInterchangeFormatLength
        w32(0) // no further IFD
        w32(72); w32(1); w32(72); w32(1)
        block.write(preview)
        val added = block.toByteArray()

        val newLen = (t.end - t.segment - 2) + added.size
        if (newLen > 0xFFFF) return null

        val out = ByteArray(jpeg.size + added.size)
        System.arraycopy(jpeg, 0, out, 0, t.end)
        System.arraycopy(added, 0, out, t.end, added.size)
        System.arraycopy(jpeg, t.end, out, t.end + added.size, jpeg.size - t.end)
        out[t.segment + 2] = (newLen ushr 8).toByte()
        out[t.segment + 3] = newLen.toByte()
        val p = t.nextPointer
        if (little) for (i in 0..3) out[p + i] = (ifd1 ushr (8 * i)).toByte()
        else for (i in 0..3) out[p + i] = (ifd1 ushr (8 * (3 - i))).toByte()
        return out
    }

    /**
     * The JPEG without its APPn blocks (the JFIF header the encoder writes): the Exif standard
     * wants a preview that is the bare picture. Null when it is not a JPEG.
     */
    internal fun stripAppSegments(jpeg: ByteArray): ByteArray? {
        if (jpeg.size < 4 || u8(jpeg, 0) != 0xFF || u8(jpeg, 1) != SOI) return null
        val out = java.io.ByteArrayOutputStream(jpeg.size)
        out.write(jpeg, 0, 2)
        var pos = 2
        while (pos + 4 <= jpeg.size) {
            if (u8(jpeg, pos) != 0xFF) return null
            val marker = u8(jpeg, pos + 1)
            if (marker == SOS) break
            val len = (u8(jpeg, pos + 2) shl 8) or u8(jpeg, pos + 3)
            if (len < 2 || pos + 2 + len > jpeg.size) return null
            if (marker !in 0xE0..0xEF) out.write(jpeg, pos, 2 + len)
            pos += 2 + len
        }
        out.write(jpeg, pos, jpeg.size - pos)
        return out.toByteArray()
    }

    /** The preview inside [jpeg], when it has one: the bytes its second IFD points at. */
    internal fun thumbnailOf(jpeg: ByteArray): ByteArray? {
        val t = tiff(jpeg) ?: return null
        val ifd1 = t.nextIfdOffset.toInt()
        if (ifd1 == 0 || t.start + ifd1 + 2 > t.end) return null
        val count = u16(jpeg, t.start + ifd1, t.little)
        var at = -1L
        var length = -1L
        for (i in 0 until count) {
            val e = t.start + ifd1 + 2 + 12 * i
            if (e + 12 > t.end) return null
            when (u16(jpeg, e, t.little)) {
                0x0201 -> at = u32(jpeg, e + 8, t.little)
                0x0202 -> length = u32(jpeg, e + 8, t.little)
            }
        }
        if (at < 0 || length <= 0 || t.start + at + length > t.end) return null
        return jpeg.copyOfRange((t.start + at).toInt(), (t.start + at + length).toInt())
    }

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun u16(b: ByteArray, i: Int, little: Boolean) =
        if (little) u8(b, i) or (u8(b, i + 1) shl 8) else (u8(b, i) shl 8) or u8(b, i + 1)
    private fun u32(b: ByteArray, i: Int, little: Boolean): Long =
        if (little) (u16(b, i, true).toLong() or (u16(b, i + 2, true).toLong() shl 16))
        else ((u16(b, i, false).toLong() shl 16) or u16(b, i + 2, false).toLong())
}
