package com.colourmatch.app.colour

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** CIE L*a*b* colour (D65). L is 0..100. */
data class Lab(val l: Double, val a: Double, val b: Double) {
    val chroma: Double get() = sqrt(a * a + b * b)
}

/** HSL colour. h is 0..360, s and l are 0..1. */
data class Hsl(val h: Float, val s: Float, val l: Float)

/**
 * Colour maths on packed ARGB ints (the same format Android uses for colours),
 * kept free of Android classes so it can be unit-tested on the JVM.
 */
object ColourMath {

    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun toHex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

    fun parseHex(text: String): Int? {
        val t = text.trim().removePrefix("#")
        if (t.length != 6 || !t.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return (0xFF shl 24) or t.toInt(16)
    }

    // ---------------------------------------------------------------- HSL

    fun toHsl(c: Int): Hsl {
        val r = red(c) / 255f
        val g = green(c) / 255f
        val b = blue(c) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val l = (max + min) / 2f
        val d = max - min
        if (d == 0f) return Hsl(0f, 0f, l)
        val s = d / (1f - abs(2f * l - 1f))
        val h = when (max) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }
        return Hsl(normaliseHue(h), s.coerceIn(0f, 1f), l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val hh = normaliseHue(h)
        val ss = s.coerceIn(0f, 1f)
        val ll = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * ll - 1f)) * ss
        val x = c * (1f - abs((hh / 60f) % 2f - 1f))
        val m = ll - c / 2f
        val (r, g, b) = when {
            hh < 60f -> Triple(c, x, 0f)
            hh < 120f -> Triple(x, c, 0f)
            hh < 180f -> Triple(0f, c, x)
            hh < 240f -> Triple(0f, x, c)
            hh < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return rgb(((r + m) * 255f).roundToInt(), ((g + m) * 255f).roundToInt(), ((b + m) * 255f).roundToInt())
    }

    fun normaliseHue(h: Float): Float {
        val r = h % 360f
        return if (r < 0f) r + 360f else r
    }

    /** Smallest angle between two hues, 0..180. */
    fun hueDistance(a: Float, b: Float): Float {
        val d = abs(normaliseHue(a) - normaliseHue(b))
        return if (d > 180f) 360f - d else d
    }

    // ---------------------------------------------------------------- Lab

    private fun linear(channel: Int): Double {
        val v = channel / 255.0
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    fun toLab(c: Int): Lab {
        val r = linear(red(c))
        val g = linear(green(c))
        val b = linear(blue(c))
        // sRGB -> XYZ (D65), normalised by the reference white.
        val x = (r * 0.4124564 + g * 0.3575761 + b * 0.1804375) / 0.95047
        val y = (r * 0.2126729 + g * 0.7151522 + b * 0.0721750) / 1.00000
        val z = (r * 0.0193339 + g * 0.1191920 + b * 0.9503041) / 1.08883
        fun f(t: Double) = if (t > 216.0 / 24389.0) cbrt(t) else (24389.0 / 27.0 * t + 16.0) / 116.0
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return Lab(116.0 * fy - 16.0, 500.0 * (fx - fy), 200.0 * (fy - fz))
    }

    /**
     * CIEDE2000 colour difference. Roughly: < 2 indistinguishable,
     * 2-6 a close match, 6-12 noticeably different shade, > 20 different colour.
     */
    fun deltaE(c1: Int, c2: Int): Double = deltaE2000(toLab(c1), toLab(c2))

    fun deltaE2000(x: Lab, y: Lab): Double {
        val c1 = x.chroma
        val c2 = y.chroma
        val cBar = (c1 + c2) / 2.0
        val cBar7 = cBar.pow(7)
        val g = 0.5 * (1 - sqrt(cBar7 / (cBar7 + 25.0.pow(7))))
        val a1p = (1 + g) * x.a
        val a2p = (1 + g) * y.a
        val c1p = sqrt(a1p * a1p + x.b * x.b)
        val c2p = sqrt(a2p * a2p + y.b * y.b)
        val h1p = hueAngle(x.b, a1p)
        val h2p = hueAngle(y.b, a2p)

        val dLp = y.l - x.l
        val dCp = c2p - c1p
        val dhp = when {
            c1p * c2p == 0.0 -> 0.0
            h2p - h1p > 180 -> h2p - h1p - 360
            h2p - h1p < -180 -> h2p - h1p + 360
            else -> h2p - h1p
        }
        val dHp = 2 * sqrt(c1p * c2p) * sin(Math.toRadians(dhp / 2))

        val lBarP = (x.l + y.l) / 2
        val cBarP = (c1p + c2p) / 2
        val hBarP = when {
            c1p * c2p == 0.0 -> h1p + h2p
            abs(h1p - h2p) <= 180 -> (h1p + h2p) / 2
            h1p + h2p < 360 -> (h1p + h2p + 360) / 2
            else -> (h1p + h2p - 360) / 2
        }
        val t = 1 - 0.17 * cos(Math.toRadians(hBarP - 30)) +
            0.24 * cos(Math.toRadians(2 * hBarP)) +
            0.32 * cos(Math.toRadians(3 * hBarP + 6)) -
            0.20 * cos(Math.toRadians(4 * hBarP - 63))
        val dTheta = 30 * exp(-((hBarP - 275) / 25).pow(2))
        val cBarP7 = cBarP.pow(7)
        val rc = 2 * sqrt(cBarP7 / (cBarP7 + 25.0.pow(7)))
        val sl = 1 + 0.015 * (lBarP - 50).pow(2) / sqrt(20 + (lBarP - 50).pow(2))
        val sc = 1 + 0.045 * cBarP
        val sh = 1 + 0.015 * cBarP * t
        val rt = -sin(Math.toRadians(2 * dTheta)) * rc

        val l = dLp / sl
        val c = dCp / sc
        val h = dHp / sh
        return sqrt(l * l + c * c + h * h + rt * c * h)
    }

    private fun hueAngle(b: Double, a: Double): Double {
        if (a == 0.0 && b == 0.0) return 0.0
        val h = Math.toDegrees(atan2(b, a))
        return if (h < 0) h + 360 else h
    }

    // ---------------------------------------------------------------- lighting

    /**
     * Simple white balance: [whiteRef] is how something white/grey looks under the
     * current lighting. Each channel of [colour] is scaled so that reference would
     * become neutral, removing the yellow/blue cast of shop or indoor lighting.
     * Work is done in linear light so the correction is physically sensible.
     */
    fun applyWhiteBalance(colour: Int, whiteRef: Int): Int {
        val wr = linear(red(whiteRef)).coerceAtLeast(1e-4)
        val wg = linear(green(whiteRef)).coerceAtLeast(1e-4)
        val wb = linear(blue(whiteRef)).coerceAtLeast(1e-4)
        val grey = (wr + wg + wb) / 3.0
        fun fix(channel: Int, w: Double) = encode((linear(channel) * grey / w).coerceIn(0.0, 1.0))
        return rgb(fix(red(colour), wr), fix(green(colour), wg), fix(blue(colour), wb))
    }

    private fun encode(v: Double): Int {
        val s = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
        return (s * 255.0).roundToInt()
    }

    // ---------------------------------------------------------------- sampling

    /**
     * Robust "average" of a patch of pixels: the per-channel median, which ignores
     * stray threads, shadows in creases and specular highlights better than a mean.
     */
    fun medianColour(pixels: IntArray): Int {
        require(pixels.isNotEmpty())
        fun median(channel: (Int) -> Int): Int {
            val counts = IntArray(256)
            pixels.forEach { counts[channel(it)]++ }
            val half = pixels.size / 2
            var seen = 0
            for (v in 0..255) {
                seen += counts[v]
                if (seen > half) return v
            }
            return 255
        }
        return rgb(median(::red), median(::green), median(::blue))
    }

    /**
     * Finds the main colour of a photo of a garment. Only looks at the central
     * region (where people usually frame the item), groups similar colours together
     * and returns the median of the biggest group.
     */
    fun dominantColour(pixels: IntArray, width: Int, height: Int): Int {
        require(pixels.size == width * height && pixels.isNotEmpty())
        val x0 = (width * 0.2).toInt()
        val x1 = maxOf(x0 + 1, (width * 0.8).toInt())
        val y0 = (height * 0.2).toInt()
        val y1 = maxOf(y0 + 1, (height * 0.8).toInt())

        // 3 bits per channel = 512 buckets: coarse enough that fabric texture and
        // gentle shading fall into the same bucket.
        val bucketOf = IntArray(pixels.size) { -1 }
        val counts = IntArray(512)
        for (y in y0 until y1) for (x in x0 until x1) {
            val i = y * width + x
            val p = pixels[i]
            val k = ((red(p) shr 5) shl 6) or ((green(p) shr 5) shl 3) or (blue(p) shr 5)
            bucketOf[i] = k
            counts[k]++
        }
        val best = counts.indices.maxBy { counts[it] }
        val seed = medianColour(pixels.filterIndexed { i, _ -> bucketOf[i] == best }.toIntArray())

        // Buckets have hard edges, so a colour sitting on a boundary gets split in two.
        // Refine by taking every central pixel that is close to the seed colour.
        val near = ArrayList<Int>()
        for (y in y0 until y1) for (x in x0 until x1) {
            val p = pixels[y * width + x]
            val dr = red(p) - red(seed)
            val dg = green(p) - green(seed)
            val db = blue(p) - blue(seed)
            if (dr * dr + dg * dg + db * db <= 32 * 32) near.add(p)
        }
        return if (near.isEmpty()) seed else medianColour(near.toIntArray())
    }
}
