package com.colourmatch.app.colour

import kotlin.math.abs
import kotlin.math.roundToInt

enum class Verdict(val label: String) {
    GREAT("Great match"),
    GOOD("Good match"),
    BOLD("Bold choice"),
    AVOID("Not recommended"),
}

data class MatchResult(
    val score: Int,
    val verdict: Verdict,
    val reasons: List<String>,
)

data class Suggestion(val name: String, val colour: Int, val why: String)

/**
 * Menswear colour rules of thumb turned into maths:
 *  - the tie must contrast with the suit (mostly in lightness), or it disappears;
 *  - grey/black suits are neutral and go with almost anything;
 *  - complementary, split-complementary and analogous hues work; hues roughly
 *    a quarter of the way round the wheel tend to clash on bright suits;
 *  - muted suits (navy, brown) are more forgiving than bright ones;
 *  - neon-bright ties read as less formal.
 */
object TieAdvisor {

    /** Lab chroma below this counts as a neutral (grey/black/white-ish). */
    private const val NEUTRAL_CHROMA = 10.0

    fun isNeutral(colour: Int) = ColourMath.toLab(colour).chroma < NEUTRAL_CHROMA

    fun evaluate(suit: Int, tie: Int): MatchResult {
        val suitLab = ColourMath.toLab(suit)
        val tieLab = ColourMath.toLab(tie)
        val dE = ColourMath.deltaE2000(suitLab, tieLab)
        val dL = abs(tieLab.l - suitLab.l)
        val reasons = mutableListOf<String>()

        if (dE < 8) {
            reasons += "The tie is almost the same colour as the suit, so it will disappear against it."
            reasons += "Pick something clearly lighter, darker or a different colour."
            return MatchResult(20, Verdict.AVOID, reasons)
        }

        var score = 65.0

        // Contrast
        when {
            dL >= 25 -> { score += 12; reasons += "Strong light/dark contrast, so the tie will stand out clearly." }
            dL >= 12 -> { score += 6; reasons += "Good light/dark contrast with the suit." }
            dE < 15 -> { score -= 20; reasons += "Low contrast: the tie is a similar shade to the suit and may look washed out." }
            dE < 25 -> { score -= 5; reasons += "Similar depth to the suit, so the contrast comes from colour alone. Subtle rather than striking." }
            else -> reasons += "Similar lightness to the suit, but the colours differ enough to show."
        }

        val suitNeutral = suitLab.chroma < NEUTRAL_CHROMA
        val tieNeutral = tieLab.chroma < NEUTRAL_CHROMA
        val suitHsl = ColourMath.toHsl(suit)
        val tieHsl = ColourMath.toHsl(tie)

        when {
            suitNeutral && tieNeutral -> {
                score += 3
                reasons += "Neutral on neutral: understated and formal, but quite plain."
            }
            suitNeutral -> {
                score += 15
                reasons += "A grey, black or neutral suit goes with almost any tie colour."
            }
            tieNeutral -> {
                score += 8
                reasons += "A neutral tie (black, grey, silver) is a safe, formal choice with any suit."
            }
            else -> {
                val hueGap = ColourMath.hueDistance(suitHsl.h, tieHsl.h)
                // Muted suits (navy, brown, olive) are forgiving: halve hue penalties.
                val forgiving = suitLab.chroma < 30
                when {
                    hueGap <= 15 -> if (dL >= 15) {
                        score += 8
                        reasons += "Tonal match: same colour family in a different shade. Subtle and elegant."
                    } else {
                        score -= 8
                        reasons += "Same colour family and similar shade, so it may look like a near-miss."
                    }
                    hueGap <= 45 -> { score += 10; reasons += "Analogous colours (neighbours on the colour wheel) sit together naturally." }
                    hueGap < 100 -> if (forgiving) {
                        score -= 3
                        reasons += "The hues are not a classic pairing, but a muted suit like this is forgiving."
                    } else {
                        score -= 18
                        reasons += "These hues are about a quarter of the colour wheel apart, which tends to clash."
                    }
                    hueGap < 150 -> { score += 6; reasons += "Split-complementary / triadic colours: interesting but balanced." }
                    else -> { score += 16; reasons += "Complementary colours (opposites on the colour wheel), the classic way to make a tie pop." }
                }
            }
        }

        // Very loud ties
        if (tieLab.chroma > 75) {
            score -= 10
            reasons += "The tie is very bright, which is fun but less formal (fine for weddings and parties)."
        }

        // Nearest classic suggestion
        val nearest = suggestionsFor(suit).minByOrNull { ColourMath.deltaE(it.colour, tie) }
        if (nearest != null && ColourMath.deltaE(nearest.colour, tie) < 12) {
            score += 5
            reasons += "Close to a suggested colour for this suit: ${nearest.name}."
        }

        val s = score.roundToInt().coerceIn(0, 100)
        val verdict = when {
            s >= 80 -> Verdict.GREAT
            s >= 60 -> Verdict.GOOD
            s >= 40 -> Verdict.BOLD
            else -> Verdict.AVOID
        }
        return MatchResult(s, verdict, reasons)
    }

    /** Tie colours that should work with the given suit colour. */
    fun suggestionsFor(suit: Int): List<Suggestion> {
        val lab = ColourMath.toLab(suit)
        val raw = mutableListOf<Suggestion>()

        if (lab.chroma < NEUTRAL_CHROMA) {
            val dark = lab.l < 50
            raw += Suggestion("Burgundy", 0xFF6D1A2A.toInt(), "Classic, works on every grey or black suit.")
            raw += Suggestion("Navy", 0xFF203A72.toInt(), "Smart and safe for business.")
            raw += Suggestion("Purple", 0xFF5E2A84.toInt(), "Rich and a little more distinctive.")
            raw += Suggestion("Forest green", 0xFF2E6B34.toInt(), "Understated, good in autumn and winter.")
            if (dark) {
                raw += Suggestion("Silver", 0xFFB9BCC0.toInt(), "Formal; great for weddings and evening events.")
                raw += Suggestion("Pale pink", 0xFFE7A9B8.toInt(), "Soft contrast that lifts a dark suit.")
                raw += Suggestion("Gold", 0xFFC9A227.toInt(), "Warm accent against cool grey.")
            } else {
                raw += Suggestion("Charcoal", 0xFF36454F.toInt(), "Tonal and sleek on a light grey suit.")
                raw += Suggestion("Teal", 0xFF0F6E70.toInt(), "Fresh, modern contrast.")
            }
        } else {
            val hsl = ColourMath.toHsl(suit)
            val darkSuit = hsl.l < 0.45f
            // Ties should contrast in lightness: lighter on a dark suit, darker on a light one.
            val tieL = if (darkSuit) 0.48f else 0.30f
            val tieS = 0.6f
            fun make(hueOffset: Float, why: String, l: Float = tieL, s: Float = tieS) {
                val hue = ColourMath.normaliseHue(hsl.h + hueOffset)
                // Lime / chartreuse rarely works as a tie colour, so skip it.
                if (hueOffset != 0f && hue in 65f..100f) return
                val c = ColourMath.fromHsl(hue, s, l)
                raw += Suggestion(ColourNames.nameOf(c), c, why)
            }
            make(180f, "Complementary: the opposite of your suit on the colour wheel, so it stands out.")
            make(150f, "Split-complementary: a softer alternative to the opposite colour.")
            make(-150f, "Split-complementary: a softer alternative to the opposite colour.")
            make(35f, "Analogous: a neighbouring colour for a harmonious look.")
            make(
                0f,
                "Tonal: the same colour in a ${if (darkSuit) "lighter" else "darker"} shade. Subtle and elegant.",
                l = if (darkSuit) (hsl.l + 0.3f).coerceAtMost(0.75f) else (hsl.l - 0.3f).coerceAtLeast(0.15f),
                s = hsl.s.coerceIn(0.35f, 0.7f),
            )
            raw += Suggestion("Burgundy", 0xFF6D1A2A.toInt(), "The classic all-rounder tie colour.")
            if (darkSuit) raw += Suggestion("Pale pink", 0xFFE7A9B8.toInt(), "Soft, friendly contrast against a dark suit.")
            raw += Suggestion("Silver", 0xFFB9BCC0.toInt(), "Neutral and formal, safe for any occasion.")
        }

        // Drop suggestions that are too close to the suit or to each other.
        val result = mutableListOf<Suggestion>()
        for (s in raw) {
            if (ColourMath.deltaE(s.colour, suit) < 15) continue
            if (result.any { ColourMath.deltaE(it.colour, s.colour) < 10 }) continue
            result += s
        }
        return result
    }
}
