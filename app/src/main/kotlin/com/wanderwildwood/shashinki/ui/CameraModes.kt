package com.wanderwildwood.shashinki.ui

import net.sourceforge.opencamera.MyApplicationInterface.PhotoMode
import net.sourceforge.opencamera.R

/**
 * What the camera can be set to do, as one choice. Open Camera keeps these in three places
 * (photo or video, a photo mode, and this app's own code reading); on the screen they are one
 * list, so that every mode can be seen at once with a sentence about it, and one press picks it
 * (t/15807: one button pressed through Shadows, HDR and off did not say what was there).
 */
enum class CameraMode(
    /** The name, on the strip and in the list. */
    val title: Int,
    /** One sentence in the list of modes. */
    val note: Int,
    /** A short paragraph on the help page in settings. */
    val help: Int,
) {
    PHOTO(R.string.shashinki_photo, R.string.shashinki_mode_photo_note, R.string.shashinki_mode_photo_help),

    /** Open Camera's DRO: one frame with the dark parts brought up. */
    SHADOWS(R.string.shashinki_hdr, R.string.shashinki_mode_shadows_note, R.string.shashinki_mode_shadows_help),

    /** Open Camera's HDR: three exposures joined. */
    HDR(R.string.shashinki_hdr_plus, R.string.shashinki_mode_hdr_note, R.string.shashinki_mode_hdr_help),

    /** Open Camera's noise reduction: a burst joined. */
    NIGHT(R.string.shashinki_night, R.string.shashinki_mode_night_note, R.string.shashinki_mode_night_help),
    VIDEO(R.string.shashinki_video, R.string.shashinki_mode_video_note, R.string.shashinki_mode_video_help),
    CODE(R.string.shashinki_code, R.string.shashinki_mode_code_note, R.string.shashinki_mode_code_help),
    ;

    /** The photo mode Open Camera is put in; a plain photo for video and for reading codes. */
    val photoMode: PhotoMode
        get() = when (this) {
            SHADOWS -> PhotoMode.DRO
            HDR -> PhotoMode.HDR
            NIGHT -> PhotoMode.NoiseReduction
            else -> PhotoMode.Standard
        }

    /** Takes several frames, so the phone has to be held still while it does. */
    val severalFrames: Boolean get() = this == HDR || this == NIGHT

    companion object {
        /** The mode the camera is in now. Video comes first: codes are not read while filming. */
        fun current(video: Boolean, codes: Boolean, photoMode: PhotoMode?): CameraMode = when {
            video -> VIDEO
            codes -> CODE
            photoMode == PhotoMode.DRO -> SHADOWS
            photoMode == PhotoMode.HDR -> HDR
            photoMode == PhotoMode.NoiseReduction -> NIGHT
            else -> PHOTO
        }

        /**
         * The modes to list, in the order they are listed: the photo modes this camera has,
         * then video, then codes. [code] is false when another app asked for a photo or a scan
         * and wants that one thing back.
         */
        fun available(dro: Boolean, hdr: Boolean, night: Boolean, code: Boolean): List<CameraMode> = buildList {
            add(PHOTO)
            if (dro) add(SHADOWS)
            if (hdr) add(HDR)
            if (night) add(NIGHT)
            add(VIDEO)
            if (code) add(CODE)
        }
    }
}
