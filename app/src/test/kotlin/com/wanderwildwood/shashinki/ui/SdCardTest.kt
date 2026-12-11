package com.wanderwildwood.shashinki.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SdCardTest {

    private val mb = 1024L * 1024

    @Test
    fun offStaysOnThePhoneWhateverCardIsIn() {
        val c = SdCard.choose(false, listOf("1a2b-3c4d" to 8000 * mb))
        assertEquals(SdCard.PHONE, c.volume)
        assertEquals(SdCard.Fallback.NONE, c.why)
        assertFalse(c.card)
    }

    @Test
    fun onWithARoomyCardGoesToTheCard() {
        val c = SdCard.choose(true, listOf("1a2b-3c4d" to 8000 * mb))
        assertEquals("1a2b-3c4d", c.volume)
        assertEquals(SdCard.Fallback.NONE, c.why)
        assertTrue(c.card)
    }

    @Test
    fun `on with no card falls back to the phone and says missing`() {
        val c = SdCard.choose(true, emptyList())
        assertEquals(SdCard.PHONE, c.volume)
        assertEquals(SdCard.Fallback.MISSING, c.why)
    }

    @Test
    fun `on with a full card falls back to the phone and says full`() {
        val c = SdCard.choose(true, listOf("1a2b-3c4d" to SdCard.MIN_FREE - 1))
        assertEquals(SdCard.PHONE, c.volume)
        assertEquals(SdCard.Fallback.FULL, c.why)
    }

    @Test
    fun exactlyTheMinimumIsEnough() {
        assertEquals("1a2b-3c4d", SdCard.choose(true, listOf("1a2b-3c4d" to SdCard.MIN_FREE)).volume)
    }

    @Test
    fun aCardThatWillNotSayItsRoomIsTried() {
        val c = SdCard.choose(true, listOf("1a2b-3c4d" to -1L))
        assertEquals("1a2b-3c4d", c.volume)
        assertEquals(SdCard.Fallback.NONE, c.why)
    }

    @Test
    fun aFullCardIsPassedOverForARoomyOne() {
        val c = SdCard.choose(true, listOf("aaaa-0001" to 10 * mb, "bbbb-0002" to 4000 * mb))
        assertEquals("bbbb-0002", c.volume)
    }

    @Test
    fun `the phone is the media collection primary volume`() {
        assertEquals("external_primary", SdCard.PHONE)
    }
}
