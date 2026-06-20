package uz.mergan.textile.camera

import android.graphics.Bitmap
import uz.mergan.textile.color.Rgb
import kotlin.math.pow

/**
 * Bitmapdan rang namunasini oluvchi yordamchi.
 *
 * Matoning markaziy hududidan piksellarni o'qib, chiziqli (linear) RGB
 * fazosida o'rtachalaydi. Chiziqli fazoda o'rtachalash gamma tufayli
 * yuzaga keladigan xatoni kamaytiradi va haqiqiy o'rtacha rangni beradi.
 *
 * Outlier (chetga chiqqan) piksellarni kamaytirish uchun avval dastlabki
 * o'rtacha hisoblanadi, so'ng undan juda uzoq piksellar tashlab yuborilib,
 * qayta o'rtachalanadi (trimmed mean).
 */
object ColorSampler {

    /**
     * @param bitmap manba rasm
     * @param centerFraction markaziy kvadrat hududning kenglik/balandlik ulushi (0..1)
     */
    fun sampleCenter(bitmap: Bitmap, centerFraction: Float = 0.35f): Rgb {
        val w = bitmap.width
        val h = bitmap.height
        if (w == 0 || h == 0) return Rgb(0, 0, 0)

        val frac = centerFraction.coerceIn(0.05f, 1.0f)
        val regionW = (w * frac).toInt().coerceAtLeast(1)
        val regionH = (h * frac).toInt().coerceAtLeast(1)
        val startX = (w - regionW) / 2
        val startY = (h - regionH) / 2

        // Tezlik uchun namunaviy qadam (har bir pikselni emas, bir nechtasini olamiz)
        val maxSamples = 4000
        val totalPixels = regionW * regionH
        val step = (Math.sqrt(totalPixels.toDouble() / maxSamples)).toInt().coerceAtLeast(1)

        val pixels = ArrayList<Triple<Double, Double, Double>>()
        var sumR = 0.0; var sumG = 0.0; var sumB = 0.0
        var y = startY
        while (y < startY + regionH) {
            var x = startX
            while (x < startX + regionW) {
                val p = bitmap.getPixel(x, y)
                val lr = srgbToLinear((p shr 16) and 0xFF)
                val lg = srgbToLinear((p shr 8) and 0xFF)
                val lb = srgbToLinear(p and 0xFF)
                pixels.add(Triple(lr, lg, lb))
                sumR += lr; sumG += lg; sumB += lb
                x += step
            }
            y += step
        }

        val count = pixels.size
        if (count == 0) return Rgb(0, 0, 0)

        var meanR = sumR / count
        var meanG = sumG / count
        var meanB = sumB / count

        // Trimmed mean: dastlabki o'rtachadan eng uzoq 15% pikselni tashlaymiz
        val withDist = pixels.map { (r, g, b) ->
            val d = (r - meanR).pow(2) + (g - meanG).pow(2) + (b - meanB).pow(2)
            Pair(d, Triple(r, g, b))
        }.sortedBy { it.first }
        val keep = (count * 0.85).toInt().coerceAtLeast(1)

        sumR = 0.0; sumG = 0.0; sumB = 0.0
        for (i in 0 until keep) {
            val (r, g, b) = withDist[i].second
            sumR += r; sumG += g; sumB += b
        }
        meanR = sumR / keep
        meanG = sumG / keep
        meanB = sumB / keep

        return Rgb(
            linearToSrgb(meanR),
            linearToSrgb(meanG),
            linearToSrgb(meanB)
        )
    }

    private fun srgbToLinear(c8: Int): Double {
        val c = c8 / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun linearToSrgb(c: Double): Int {
        val v = if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1.0 / 2.4) - 0.055
        return (v * 255.0).toInt().coerceIn(0, 255)
    }
}
