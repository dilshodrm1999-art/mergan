package uz.mergan.textile.color

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * CIELAB rang fazosidagi nuqta.
 */
data class Lab(val l: Double, val a: Double, val b: Double)

/**
 * sRGB rang (0..255).
 */
data class Rgb(val r: Int, val g: Int, val b: Int) {
    fun toHex(): String = String.format("#%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    companion object {
        fun fromHex(hex: String): Rgb {
            val clean = hex.trim().removePrefix("#")
            val r = clean.substring(0, 2).toInt(16)
            val g = clean.substring(2, 4).toInt(16)
            val b = clean.substring(4, 6).toInt(16)
            return Rgb(r, g, b)
        }
    }
}

/**
 * Rang fani uchun yordamchi funksiyalar to'plami.
 *
 * - sRGB -> XYZ -> CIELAB (D65 standart yorug'lik manbasi, 2 daraja kuzatuvchi)
 * - CIEDE2000 (deltaE2000) - inson ko'zi sezishiga eng yaqin rang farqi metrikasi
 * - O'xshashlik foizi - deltaE qiymatini foydalanuvchiga tushunarli foizga aylantiradi
 */
object ColorScience {

    // D65 standart yorug'lik manbasi uchun oq nuqta (2 daraja kuzatuvchi)
    private const val XN = 95.047
    private const val YN = 100.000
    private const val ZN = 108.883

    /** 8-bit sRGB kanalini chiziqli qiymatga aylantiradi (gamma korreksiyasi). */
    private fun srgbToLinear(channel8: Int): Double {
        val c = channel8.coerceIn(0, 255) / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    /** sRGB rangni CIELAB ga aylantiradi. */
    fun rgbToLab(rgb: Rgb): Lab {
        val rLin = srgbToLinear(rgb.r)
        val gLin = srgbToLinear(rgb.g)
        val bLin = srgbToLinear(rgb.b)

        // chiziqli sRGB -> XYZ (D65)
        val x = (rLin * 0.4124564 + gLin * 0.3575761 + bLin * 0.1804375) * 100.0
        val y = (rLin * 0.2126729 + gLin * 0.7151522 + bLin * 0.0721750) * 100.0
        val z = (rLin * 0.0193339 + gLin * 0.1191920 + bLin * 0.9503041) * 100.0

        val fx = labF(x / XN)
        val fy = labF(y / YN)
        val fz = labF(z / ZN)

        val l = 116.0 * fy - 16.0
        val a = 500.0 * (fx - fy)
        val b = 200.0 * (fy - fz)
        return Lab(l, a, b)
    }

    private fun labF(t: Double): Double {
        val epsilon = 216.0 / 24389.0
        val kappa = 24389.0 / 27.0
        return if (t > epsilon) t.pow(1.0 / 3.0) else (kappa * t + 16.0) / 116.0
    }

    /**
     * CIEDE2000 rang farqi. 0 = bir xil, qiymat oshgani sayin farq katta.
     * Manba: Sharma, Wu, Dalal (2005) - rephrased implementatsiya.
     */
    fun deltaE2000(lab1: Lab, lab2: Lab): Double {
        val kL = 1.0
        val kC = 1.0
        val kH = 1.0

        val l1 = lab1.l; val a1 = lab1.a; val b1 = lab1.b
        val l2 = lab2.l; val a2 = lab2.a; val b2 = lab2.b

        val c1 = sqrt(a1 * a1 + b1 * b1)
        val c2 = sqrt(a2 * a2 + b2 * b2)
        val cBar = (c1 + c2) / 2.0

        val cBar7 = cBar.pow(7.0)
        val g = 0.5 * (1.0 - sqrt(cBar7 / (cBar7 + 25.0.pow(7.0))))

        val a1p = (1.0 + g) * a1
        val a2p = (1.0 + g) * a2

        val c1p = sqrt(a1p * a1p + b1 * b1)
        val c2p = sqrt(a2p * a2p + b2 * b2)

        val h1p = hueAngle(b1, a1p)
        val h2p = hueAngle(b2, a2p)

        val dLp = l2 - l1
        val dCp = c2p - c1p

        val dhp: Double = when {
            c1p * c2p == 0.0 -> 0.0
            kotlin.math.abs(h2p - h1p) <= 180.0 -> h2p - h1p
            h2p - h1p > 180.0 -> h2p - h1p - 360.0
            else -> h2p - h1p + 360.0
        }
        val dHp = 2.0 * sqrt(c1p * c2p) * sin(Math.toRadians(dhp / 2.0))

        val lBarP = (l1 + l2) / 2.0
        val cBarP = (c1p + c2p) / 2.0

        val hBarP: Double = when {
            c1p * c2p == 0.0 -> h1p + h2p
            kotlin.math.abs(h1p - h2p) <= 180.0 -> (h1p + h2p) / 2.0
            h1p + h2p < 360.0 -> (h1p + h2p + 360.0) / 2.0
            else -> (h1p + h2p - 360.0) / 2.0
        }

        val t = 1.0 -
            0.17 * cos(Math.toRadians(hBarP - 30.0)) +
            0.24 * cos(Math.toRadians(2.0 * hBarP)) +
            0.32 * cos(Math.toRadians(3.0 * hBarP + 6.0)) -
            0.20 * cos(Math.toRadians(4.0 * hBarP - 63.0))

        val deltaTheta = 30.0 * exp(-((hBarP - 275.0) / 25.0).pow(2.0))
        val cBarP7 = cBarP.pow(7.0)
        val rc = 2.0 * sqrt(cBarP7 / (cBarP7 + 25.0.pow(7.0)))
        val sl = 1.0 + (0.015 * (lBarP - 50.0).pow(2.0)) / sqrt(20.0 + (lBarP - 50.0).pow(2.0))
        val sc = 1.0 + 0.045 * cBarP
        val sh = 1.0 + 0.015 * cBarP * t
        val rt = -sin(Math.toRadians(2.0 * deltaTheta)) * rc

        val termL = dLp / (kL * sl)
        val termC = dCp / (kC * sc)
        val termH = dHp / (kH * sh)

        return sqrt(
            termL * termL +
                termC * termC +
                termH * termH +
                rt * termC * termH
        )
    }

    private fun hueAngle(b: Double, ap: Double): Double {
        if (ap == 0.0 && b == 0.0) return 0.0
        var angle = Math.toDegrees(atan2(b, ap))
        if (angle < 0) angle += 360.0
        return angle
    }

    /** RGB juftligi uchun to'g'ridan-to'g'ri deltaE2000. */
    fun deltaE2000(rgb1: Rgb, rgb2: Rgb): Double = deltaE2000(rgbToLab(rgb1), rgbToLab(rgb2))

    /**
     * deltaE qiymatini 0..100% o'xshashlik darajasiga aylantiradi.
     * Perseptual eksponensial xaritalash: dE=0 -> 100%, dE oshgani sayin tez tushadi.
     * d0 - sezilarli farq ko'lami (textile uchun ~22 yaxshi natija beradi).
     */
    fun similarityPercent(deltaE: Double, d0: Double = 22.0): Double {
        val s = 100.0 * exp(-deltaE / d0)
        return s.coerceIn(0.0, 100.0)
    }

    /** O'xshashlik darajasini sifat bahosiga aylantiradi. */
    fun matchGrade(deltaE: Double): MatchGrade = when {
        deltaE < 1.0 -> MatchGrade.IDENTICAL
        deltaE < 2.0 -> MatchGrade.EXCELLENT
        deltaE < 3.5 -> MatchGrade.VERY_GOOD
        deltaE < 5.0 -> MatchGrade.GOOD
        deltaE < 10.0 -> MatchGrade.NOTICEABLE
        else -> MatchGrade.DIFFERENT
    }
}

enum class MatchGrade(val labelUz: String) {
    IDENTICAL("Bir xil"),
    EXCELLENT("A'lo mos"),
    VERY_GOOD("Juda yaxshi"),
    GOOD("Yaxshi"),
    NOTICEABLE("Sezilarli farq"),
    DIFFERENT("Farqli")
}
