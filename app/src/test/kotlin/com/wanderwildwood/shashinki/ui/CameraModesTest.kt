package com.wanderwildwood.shashinki.ui

import net.sourceforge.opencamera.MyApplicationInterface.PhotoMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraModesTest {

    @Test
    fun `a camera with everything lists all six modes, photo modes first`() {
        assertEquals(
            listOf(CameraMode.PHOTO, CameraMode.SHADOWS, CameraMode.HDR, CameraMode.NIGHT, CameraMode.VIDEO, CameraMode.CODE),
            CameraMode.available(dro = true, hdr = true, night = true, code = true),
        )
    }

    @Test
    fun `a mode the camera does not have is not listed`() {
        assertEquals(
            listOf(CameraMode.PHOTO, CameraMode.SHADOWS, CameraMode.VIDEO, CameraMode.CODE),
            CameraMode.available(dro = true, hdr = false, night = false, code = true),
        )
    }

    @Test
    fun `a photo asked for by another app is offered photo and video only`() {
        assertEquals(
            listOf(CameraMode.PHOTO, CameraMode.VIDEO),
            CameraMode.available(dro = false, hdr = false, night = false, code = false),
        )
    }

    @Test
    fun `the mode in use is read from the photo mode`() {
        assertEquals(CameraMode.PHOTO, CameraMode.current(video = false, codes = false, photoMode = PhotoMode.Standard))
        assertEquals(CameraMode.SHADOWS, CameraMode.current(video = false, codes = false, photoMode = PhotoMode.DRO))
        assertEquals(CameraMode.HDR, CameraMode.current(video = false, codes = false, photoMode = PhotoMode.HDR))
        assertEquals(CameraMode.NIGHT, CameraMode.current(video = false, codes = false, photoMode = PhotoMode.NoiseReduction))
    }

    @Test
    fun `video is video whatever photo mode was left behind`() {
        assertEquals(CameraMode.VIDEO, CameraMode.current(video = true, codes = false, photoMode = PhotoMode.HDR))
        assertEquals(CameraMode.VIDEO, CameraMode.current(video = true, codes = true, photoMode = PhotoMode.Standard))
    }

    @Test
    fun `reading codes is its own mode`() {
        assertEquals(CameraMode.CODE, CameraMode.current(video = false, codes = true, photoMode = PhotoMode.Standard))
    }

    @Test
    fun `a photo mode this app does not offer reads as a plain photo`() {
        assertEquals(CameraMode.PHOTO, CameraMode.current(video = false, codes = false, photoMode = PhotoMode.Panorama))
        assertEquals(CameraMode.PHOTO, CameraMode.current(video = false, codes = false, photoMode = null))
    }

    @Test
    fun `each mode puts the camera in the photo mode it is read back from`() {
        for (mode in listOf(CameraMode.PHOTO, CameraMode.SHADOWS, CameraMode.HDR, CameraMode.NIGHT)) {
            assertEquals(mode, CameraMode.current(video = false, codes = false, photoMode = mode.photoMode))
        }
        assertEquals(PhotoMode.Standard, CameraMode.VIDEO.photoMode)
        assertEquals(PhotoMode.Standard, CameraMode.CODE.photoMode)
    }

    @Test
    fun `only the modes that join frames ask to be held still`() {
        assertTrue(CameraMode.HDR.severalFrames)
        assertTrue(CameraMode.NIGHT.severalFrames)
        assertFalse(CameraMode.PHOTO.severalFrames)
        assertFalse(CameraMode.SHADOWS.severalFrames)
        assertFalse(CameraMode.VIDEO.severalFrames)
        assertFalse(CameraMode.CODE.severalFrames)
    }
}
