package com.anpaiss.poiahead

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The popup's distance line: live, rounded so it is readable, and honest once the fountain is behind. */
class PopupDistanceTest {

    @Test
    fun `distances are rounded to steps a rider can read`() {
        assertEquals(190, PopupDistance.rounded(188.0))
        assertEquals(100, PopupDistance.rounded(101.0))
        assertEquals(95, PopupDistance.rounded(97.0))
        assertEquals(5, PopupDistance.rounded(6.0))
        assertEquals(0, PopupDistance.rounded(2.0))
        assertEquals("190 m", PopupDistance.format(188.0))
        assertEquals("1.2 km", PopupDistance.format(1234.0))
    }

    @Test
    fun `approaching reads as in N metres`() {
        assertEquals("in 190 m", PopupDistance.label(188.0, 188.0))
        assertEquals("in 80 m", PopupDistance.label(80.0, 80.0))
    }

    @Test
    fun `gps wobble at the closest point is not moving away`() {
        assertFalse(PopupDistance.movingAway(32.0, 15.0))     // 17 m past the minimum: still noise
        assertEquals("in 30 m", PopupDistance.label(32.0, 15.0))
    }

    @Test
    fun `past the fountain the line says so`() {
        assertTrue(PopupDistance.movingAway(60.0, 15.0))
        assertEquals("60 m \u00B7 moving away", PopupDistance.label(60.0, 15.0))
    }

    @Test
    fun `feet and miles for the riders who chose them`() {
        assertEquals("490 ft", PopupDistance.format(150.0, imperial = true))
        assertEquals("1.2 mi", PopupDistance.format(2000.0, imperial = true))
        assertEquals("150 m", PopupDistance.format(150.0, imperial = false))
    }

    @Test
    fun `the settings' options in the rider's unit`() {
        assertEquals("400 m", PopupDistance.option(400.0, imperial = false))
        assertEquals("25 km", PopupDistance.option(25_000.0, imperial = false))
        assertEquals("660 ft", PopupDistance.option(200.0, imperial = true))
        assertEquals("1.2 mi", PopupDistance.option(2_000.0, imperial = true))
        assertEquals("16 mi", PopupDistance.option(25_000.0, imperial = true))
    }
}
