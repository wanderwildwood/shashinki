package com.wanderwildwood.shashinki.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class PrintPreviewTest {

    // ---- sizing ----

    @Test
    fun aFourByThreePhotoFillsThePreview() {
        assertArrayEquals(intArrayOf(0, 0, 160, 120), PrintPreview.fit(4000, 3000))
    }

    @Test
    fun aWidePhotoGetsBarsAboveAndBelow() {
        assertArrayEquals(intArrayOf(0, 15, 160, 90), PrintPreview.fit(1920, 1080))
    }

    @Test
    fun anUprightPhotoGetsBarsAtTheSides() {
        assertArrayEquals(intArrayOf(35, 0, 90, 120), PrintPreview.fit(3000, 4000))
    }

    @Test
    fun aSquarePhotoIsCentred() {
        assertArrayEquals(intArrayOf(20, 0, 120, 120), PrintPreview.fit(2448, 2448))
    }

    @Test
    fun thePreviewIsTheStandardSize() {
        assertEquals(160, PrintPreview.WIDTH)
        assertEquals(120, PrintPreview.HEIGHT)
    }

    @Test
    fun `decoding steps down as far as the preview allows`() {
        assertEquals(16, PrintPreview.sampleSize(4000, 3000)) // 250 x 187
        assertEquals(16, PrintPreview.sampleSize(3264, 2448)) // 204 x 153
        assertEquals(16, PrintPreview.sampleSize(3000, 4000)) // 187 x 250
        assertEquals(2, PrintPreview.sampleSize(320, 240))
        assertEquals(1, PrintPreview.sampleSize(160, 120))
        assertEquals(1, PrintPreview.sampleSize(100, 80))
    }

    // ---- bytes ----

    /** A JPEG-shaped file: SOI, maybe JFIF, an Exif block with one tag, a table, the scan, EOI. */
    private fun photo(little: Boolean = true, exif: Boolean = true, jfif: Boolean = false, nextIfd: Int = 0): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
        if (jfif) out.write(segment(0xE0, "JFIF\u0000\u0001\u0001".toByteArray(Charsets.ISO_8859_1)))
        if (exif) {
            val tiff = ByteArrayOutputStream()
            fun w16(v: Int) = if (little) { tiff.write(v and 0xFF); tiff.write(v ushr 8 and 0xFF) } else { tiff.write(v ushr 8 and 0xFF); tiff.write(v and 0xFF) }
            fun w32(v: Int) = if (little) { for (i in 0..3) tiff.write(v ushr (8 * i) and 0xFF) } else { for (i in 3 downTo 0) tiff.write(v ushr (8 * i) and 0xFF) }
            tiff.write(if (little) "II".toByteArray() else "MM".toByteArray())
            w16(42); w32(8)
            w16(1) // one entry: Orientation = 1
            w16(0x0112); w16(3); w32(1); w16(1); w16(0)
            w32(nextIfd)
            tiff.write(byteArrayOf(1, 2, 3)) // something after the IFD, odd length on purpose
            out.write(segment(0xE1, "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1) + tiff.toByteArray()))
        }
        out.write(segment(0xDB, ByteArray(65) { it.toByte() }))
        out.write(byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0, 4, 9, 9, 0x11, 0x22, 0x33))
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    private fun segment(marker: Int, payload: ByteArray): ByteArray {
        val len = payload.size + 2
        return byteArrayOf(0xFF.toByte(), marker.toByte(), (len ushr 8).toByte(), len.toByte()) + payload
    }

    private val preview = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4, 5, 0xFF.toByte(), 0xD9.toByte())

    @Test
    fun aPhotoWithExifAndNoPreviewCanTakeOne() {
        assertTrue(PrintPreview.canTake(photo()))
        assertTrue(PrintPreview.canTake(photo(little = false)))
    }

    @Test
    fun thePreviewGoesInAndReadsBack() {
        for (little in listOf(true, false)) {
            val before = photo(little = little)
            val after = PrintPreview.embed(before, preview)!!
            assertArrayEquals(preview, PrintPreview.thumbnailOf(after))
            assertFalse(PrintPreview.canTake(after))
        }
    }

    @Test
    fun everythingAfterTheExifBlockIsUntouched() {
        val before = photo()
        val after = PrintPreview.embed(before, preview)!!
        val tail = 69 + 9 + 2 // the table, the scan, the end
        assertArrayEquals(before.copyOfRange(before.size - tail, before.size), after.copyOfRange(after.size - tail, after.size))
    }

    @Test
    fun theExifBlockLengthGrowsByWhatWasAdded() {
        val before = photo()
        val after = PrintPreview.embed(before, preview)!!
        val lenBefore = ((before[4].toInt() and 0xFF) shl 8) or (before[5].toInt() and 0xFF)
        val lenAfter = ((after[4].toInt() and 0xFF) shl 8) or (after[5].toInt() and 0xFF)
        assertEquals(after.size - before.size, lenAfter - lenBefore)
    }

    @Test
    fun theFirstTagIsKept() {
        val after = PrintPreview.embed(photo(), preview)!!
        // TIFF header at 12; IFD0 at 8 after it: one entry, Orientation.
        assertEquals(1, after[12 + 8].toInt())
        assertEquals(0x12, after[12 + 10].toInt())
        assertEquals(0x01, after[12 + 11].toInt())
    }

    @Test
    fun aPhotoWithoutExifIsLeftAlone() {
        assertNull(PrintPreview.embed(photo(exif = false), preview))
        assertFalse(PrintPreview.canTake(photo(exif = false)))
    }

    @Test
    fun aPhotoThatHasAPreviewKeepsItsOwn() {
        val once = PrintPreview.embed(photo(), preview)!!
        assertNull(PrintPreview.embed(once, preview))
        assertFalse(PrintPreview.canTake(photo(nextIfd = 100)))
    }

    @Test
    fun `a preview too large for the EXIF block is not added`() {
        val before = photo()
        val room = PrintPreview.room(before)
        assertTrue(room in 60_000..65_535)
        val fits = ByteArray(room)
        val tooBig = ByteArray(room + 1)
        assertTrue(PrintPreview.embed(before, fits) != null)
        assertNull(PrintPreview.embed(before, tooBig))
    }

    @Test
    fun notAJpegIsLeftAlone() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertFalse(PrintPreview.canTake(png))
        assertNull(PrintPreview.embed(png, preview))
        assertNull(PrintPreview.stripAppSegments(png))
        assertEquals(0, PrintPreview.room(png))
    }

    @Test
    fun theEncodersHeaderIsTakenOffThePreview() {
        val withJfif = photo(exif = false, jfif = true)
        val bare = PrintPreview.stripAppSegments(withJfif)!!
        assertArrayEquals(photo(exif = false, jfif = false), bare)
    }

    @Test
    fun theJfifHeaderBeforeExifIsSteppedOver() {
        val after = PrintPreview.embed(photo(jfif = true), preview)!!
        assertArrayEquals(preview, PrintPreview.thumbnailOf(after))
    }
}
