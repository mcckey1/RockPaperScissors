package com.colourmatch.app.colour

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ColourLogicTest {

    private val navySuit = 0xFF1F2A44.toInt()
    private val charcoalSuit = 0xFF3A3F45.toInt()

    @Test
    fun hexRoundTrip() {
        assertEquals("#1F2A44", ColourMath.toHex(navySuit))
        assertEquals(navySuit, ColourMath.parseHex("#1f2a44"))
        assertEquals(null, ColourMath.parseHex("nope"))
    }

    @Test
    fun hslRoundTrip() {
        for (c in listOf(navySuit, 0xFF6D1A2A.toInt(), 0xFFC9A227.toInt(), 0xFF808080.toInt())) {
            val h = ColourMath.toHsl(c)
            assertTrue(ColourMath.deltaE(c, ColourMath.fromHsl(h.h, h.s, h.l)) < 1.0)
        }
    }

    @Test
    fun labOfWhiteAndBlack() {
        val white = ColourMath.toLab(0xFFFFFFFF.toInt())
        assertEquals(100.0, white.l, 0.1)
        assertEquals(0.0, white.chroma, 0.5)
        assertEquals(0.0, ColourMath.toLab(0xFF000000.toInt()).l, 0.1)
    }

    @Test
    fun deltaE2000KnownPair() {
        // Reference pair from Sharma, Wu & Dalal (2005), test data row 1.
        val d = ColourMath.deltaE2000(Lab(50.0, 2.6772, -79.7751), Lab(50.0, 0.0, -82.7485))
        assertEquals(2.0425, d, 0.0005)
    }

    @Test
    fun naming() {
        assertEquals("Navy", ColourNames.nameOf(navySuit))
        assertEquals("Burgundy", ColourNames.nameOf(0xFF701B2C.toInt()))
        assertEquals("White", ColourNames.nameOf(0xFFFFFFFF.toInt()))
    }

    @Test
    fun medianIgnoresOutliers() {
        val px = IntArray(100) { navySuit }
        px[0] = 0xFFFFFFFF.toInt()
        px[1] = 0xFF000000.toInt()
        assertEquals(navySuit, ColourMath.medianColour(px))
    }

    @Test
    fun dominantColourFindsGarmentInCentre() {
        val w = 50
        val h = 50
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // White background with a navy "garment" in the middle, plus a little noise.
            if (x in 10..40 && y in 10..40) ColourMath.rgb(0x1F + (i % 3), 0x2A, 0x44 - (i % 2)) else 0xFFFFFFFF.toInt()
        }
        val c = ColourMath.dominantColour(px, w, h)
        assertTrue(ColourMath.deltaE(c, navySuit) < 2)
    }

    @Test
    fun whiteBalanceRemovesWarmCast() {
        // A white card photographed under warm light looks yellowish...
        val warmWhite = ColourMath.rgb(240, 220, 170)
        val corrected = ColourMath.applyWhiteBalance(warmWhite, warmWhite)
        assertTrue(ColourMath.toLab(corrected).chroma < 1.0)
        // ...and a grey under the same light should come back much more neutral.
        val warmGrey = ColourMath.rgb(120, 110, 85)
        assertTrue(
            ColourMath.toLab(ColourMath.applyWhiteBalance(warmGrey, warmWhite)).chroma <
                ColourMath.toLab(warmGrey).chroma / 3,
        )
        // Neutral light changes nothing.
        assertEquals(navySuit, ColourMath.applyWhiteBalance(navySuit, ColourMath.rgb(200, 200, 200)))
    }

    @Test
    fun sameColourTieIsRejected() {
        val r = TieAdvisor.evaluate(navySuit, 0xFF202B46.toInt())
        assertEquals(Verdict.AVOID, r.verdict)
    }

    @Test
    fun classicNavyCombinationsScoreWell() {
        val burgundy = TieAdvisor.evaluate(navySuit, 0xFF6D1A2A.toInt())
        val gold = TieAdvisor.evaluate(navySuit, 0xFFC9A227.toInt())
        assertTrue("burgundy ${burgundy.score}", burgundy.score >= 60)
        assertTrue("gold ${gold.score}", gold.score >= 60)
    }

    @Test
    fun greySuitAcceptsColour() {
        val r = TieAdvisor.evaluate(charcoalSuit, 0xFF5E2A84.toInt())
        assertTrue(r.score >= 70)
    }

    @Test
    fun suggestionsAreDistinctFromSuit() {
        for (suit in listOf(navySuit, charcoalSuit, 0xFF7B5236.toInt(), 0xFFC8C8C8.toInt())) {
            val s = TieAdvisor.suggestionsFor(suit)
            assertTrue(s.size >= 4)
            s.forEach { assertTrue(ColourMath.deltaE(it.colour, suit) >= 15) }
            // Every suggestion should itself be rated at least "good".
            s.forEach {
                val r = TieAdvisor.evaluate(suit, it.colour)
                assertNotNull(r)
                assertTrue("${it.name} on ${ColourMath.toHex(suit)} scored ${r.score}", r.score >= 60)
            }
        }
    }
}
