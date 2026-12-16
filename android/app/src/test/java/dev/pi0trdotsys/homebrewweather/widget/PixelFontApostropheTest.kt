package dev.pi0trdotsys.homebrewweather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelFontApostropheTest {
    @Test
    fun `an apostrophe is drawn, not a missing-glyph box`() {
        assertTrue(PixelFont.covers('\''))
        assertEquals("today's boss fight", PixelFont.sanitize("today's boss fight"))
    }

    @Test
    fun `curly apostrophes become the straight one`() {
        assertEquals("it's", PixelFont.sanitize("it’s"))
        assertEquals("'x", PixelFont.sanitize("‘x"))
    }
}
