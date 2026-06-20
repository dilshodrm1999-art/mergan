package uz.mergan.textile.color

import android.content.Context
import org.json.JSONArray

/**
 * Bitta Pantone TCX rang yozuvi.
 */
data class PantoneColor(
    val code: String,
    val name: String,
    val rgb: Rgb
) {
    val lab: Lab by lazy { ColorScience.rgbToLab(rgb) }
}

/**
 * Eng yaqin moslik natijasi.
 */
data class PantoneMatch(
    val color: PantoneColor,
    val deltaE: Double,
    val similarity: Double
)

/**
 * Pantone TCX kutubxonasini assets/pantone_tcx.json dan yuklaydi va
 * berilgan rangga eng yaqin TCX kodlarini topadi.
 *
 * Eslatma: Birgalikda kelgan dataset rasmiy Pantone TCX kutubxonasining
 * keng tarqalgan ranglardan iborat tanlangan qismidir. To'liq aniqlik uchun
 * assets/pantone_tcx.json faylini rasmiy ro'yxat bilan almashtirish kifoya
 * (format bir xil: {"code","name","hex"}).
 */
class PantoneRepository private constructor(val colors: List<PantoneColor>) {

    /** Berilgan rangga eng yaqin bitta TCX rangni qaytaradi. */
    fun nearest(target: Rgb): PantoneMatch {
        val targetLab = ColorScience.rgbToLab(target)
        var best: PantoneColor = colors.first()
        var bestDe = Double.MAX_VALUE
        for (c in colors) {
            val de = ColorScience.deltaE2000(targetLab, c.lab)
            if (de < bestDe) {
                bestDe = de
                best = c
            }
        }
        return PantoneMatch(best, bestDe, ColorScience.similarityPercent(bestDe))
    }

    /** Eng yaqin N ta TCX rangni tartibida qaytaradi. */
    fun nearestN(target: Rgb, n: Int = 5): List<PantoneMatch> {
        val targetLab = ColorScience.rgbToLab(target)
        return colors
            .map { c ->
                val de = ColorScience.deltaE2000(targetLab, c.lab)
                PantoneMatch(c, de, ColorScience.similarityPercent(de))
            }
            .sortedBy { it.deltaE }
            .take(n)
    }

    companion object {
        @Volatile
        private var instance: PantoneRepository? = null

        /** Singleton - assets dan bir marta yuklab, keshlanadi. */
        fun get(context: Context): PantoneRepository {
            return instance ?: synchronized(this) {
                instance ?: load(context).also { instance = it }
            }
        }

        private fun load(context: Context): PantoneRepository {
            val json = context.assets.open("pantone_tcx.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(json)
            val list = ArrayList<PantoneColor>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val hex = o.getString("hex")
                list.add(
                    PantoneColor(
                        code = o.getString("code"),
                        name = o.optString("name", o.getString("code")),
                        rgb = Rgb.fromHex(hex)
                    )
                )
            }
            return PantoneRepository(list)
        }
    }
}
