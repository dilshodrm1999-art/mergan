package uz.mergan.textile.dye

import uz.mergan.textile.color.ColorScience
import uz.mergan.textile.color.Rgb
import kotlin.math.ln
import kotlin.math.exp

/**
 * Bitta reaktiv bo'yoq (baza rang) tavsifi.
 *
 * [fullShade] - mazkur bo'yoqning oq paxta matoda to'liq quyuqlikdagi rangi (sRGB).
 */
data class ReactiveDye(
    val name: String,
    val colorIndex: String,
    val fullShade: Rgb
) {
    /** Absorbans vektori (kanal bo'yicha): A = -ln(R). Kubelka-Munk soddalashtirilgan yaqinlashuvi. */
    val absorbance: DoubleArray by lazy {
        doubleArrayOf(
            channelAbsorbance(fullShade.r),
            channelAbsorbance(fullShade.g),
            channelAbsorbance(fullShade.b)
        )
    }

    companion object {
        fun channelAbsorbance(c8: Int): Double {
            // R = reflektans (0..1). 0 ga tushib ketmasligi uchun cheklaymiz.
            val r = (c8.coerceIn(1, 255)) / 255.0
            return -ln(r)
        }
    }
}

/**
 * Retseptdagi bitta bo'yoq komponenti.
 */
data class DyeComponent(
    val dye: ReactiveDye,
    val sharePercent: Double,   // aralashmadagi nisbiy ulush (%)
    val owfPercent: Double      // mato og'irligiga nisbatan taxminiy miqdor (% o.w.f.)
)

/**
 * Retsept hisobi natijasi va statistikasi.
 */
data class DyeRecipe(
    val components: List<DyeComponent>,
    val predicted: Rgb,
    val deltaE: Double,
    val similarity: Double,
    val totalDepthOwf: Double
)

/**
 * Reaktiv bo'yoqlar uchun taxminiy retsept hisoblagichi.
 *
 * Model: oq matodan boshlab subtraktiv (yutilish) aralashtirish.
 * Har bir bo'yoqning absorbans vektori a_i bo'lsa, aralashma absorbansi
 * A = sum(c_i * a_i) deb olinadi (c_i >= 0). Maqsadli rangning absorbansiga
 * eng yaqin c_i lar Lawson-Hanson NNLS (manfiy bo'lmagan eng kichik kvadratlar)
 * usuli bilan topiladi. NNLS tabiiy ravishda kam komponentli (siyrak) yechim beradi,
 * ya'ni real retseptga o'xshab 2-3 ta bo'yoqdan iborat bo'ladi.
 *
 * MUHIM: Bu laboratoriya o'lchovlari (spektrofotometr) o'rnini bosmaydi -
 * dastlabki taxminiy retsept beradi. Aniq natija uchun namuna bo'yab,
 * kalibrlash zarur.
 */
class ReactiveDyeMixer(
    val dyes: List<ReactiveDye> = DEFAULT_DYES,
    /** Absorbans birligini % o.w.f. ga aylantirish koeffitsienti (kalibrlanadi). */
    private val owfPerAbsorbanceUnit: Double = 1.6
) {

    fun computeRecipe(target: Rgb, maxComponents: Int = 3): DyeRecipe {
        val t = doubleArrayOf(
            ReactiveDye.channelAbsorbance(target.r),
            ReactiveDye.channelAbsorbance(target.g),
            ReactiveDye.channelAbsorbance(target.b)
        )

        // A matritsa: 3 (RGB) x N (bo'yoqlar)
        val m = 3
        val n = dyes.size
        val a = Array(m) { row -> DoubleArray(n) { col -> dyes[col].absorbance[row] } }

        var c = nnls(a, t)

        // Eng kuchsiz komponentlarni olib tashlab, faqat maxComponents tasini qoldiramiz
        c = pruneToTopK(a, t, c, maxComponents)

        val total = c.sum()
        val components = ArrayList<DyeComponent>()
        val depthOwf = total * owfPerAbsorbanceUnit
        if (total > 1e-9) {
            for (i in c.indices) {
                if (c[i] > 1e-6) {
                    val share = c[i] / total * 100.0
                    val owf = c[i] * owfPerAbsorbanceUnit
                    components.add(DyeComponent(dyes[i], share, owf))
                }
            }
        }
        components.sortByDescending { it.sharePercent }

        val predicted = reconstruct(a, c)
        val de = ColorScience.deltaE2000(predicted, target)
        val sim = ColorScience.similarityPercent(de)

        return DyeRecipe(
            components = components,
            predicted = predicted,
            deltaE = de,
            similarity = sim,
            totalDepthOwf = depthOwf
        )
    }

    /** c konsentratsiyalaridan natija rangini qayta tiklaydi: R = exp(-A). */
    private fun reconstruct(a: Array<DoubleArray>, c: DoubleArray): Rgb {
        val channels = IntArray(3)
        for (row in 0 until 3) {
            var sum = 0.0
            for (col in c.indices) sum += a[row][col] * c[col]
            val refl = exp(-sum)
            channels[row] = (refl * 255.0).toInt().coerceIn(0, 255)
        }
        return Rgb(channels[0], channels[1], channels[2])
    }

    /** Faqat eng katta k ta komponentni qoldirib, qaytadan NNLS yechadi. */
    private fun pruneToTopK(
        a: Array<DoubleArray>,
        t: DoubleArray,
        c: DoubleArray,
        k: Int
    ): DoubleArray {
        val nonZero = c.indices.filter { c[it] > 1e-6 }
        if (nonZero.size <= k) return c
        val keep = nonZero.sortedByDescending { c[it] }.take(k).toSet()
        // Tanlangan ustunlar bilan kichik masalani qayta yechamiz
        val cols = keep.toIntArray()
        val sub = Array(3) { row -> DoubleArray(cols.size) { j -> a[row][cols[j]] } }
        val subSol = nnls(sub, t)
        val result = DoubleArray(c.size)
        for (j in cols.indices) result[cols[j]] = subSol[j]
        return result
    }

    /**
     * Lawson-Hanson NNLS: min ||A x - b|| shartda x >= 0.
     * A: m x n, b: m. Natija: n o'lchamli manfiy bo'lmagan vektor.
     */
    private fun nnls(a: Array<DoubleArray>, b: DoubleArray, maxIter: Int = 300): DoubleArray {
        val m = a.size
        val n = a[0].size
        val x = DoubleArray(n)
        val passive = BooleanArray(n) // P to'plami
        val tol = 1e-10

        fun computeW(): DoubleArray {
            // w = A^T (b - A x)
            val ax = DoubleArray(m)
            for (i in 0 until m) {
                var s = 0.0
                for (j in 0 until n) s += a[i][j] * x[j]
                ax[i] = s
            }
            val resid = DoubleArray(m) { b[it] - ax[it] }
            val w = DoubleArray(n)
            for (j in 0 until n) {
                var s = 0.0
                for (i in 0 until m) s += a[i][j] * resid[i]
                w[j] = s
            }
            return w
        }

        var iter = 0
        while (iter++ < maxIter) {
            val w = computeW()
            // R to'plamdagi eng katta w ni topamiz
            var jMax = -1
            var wMax = tol
            for (j in 0 until n) {
                if (!passive[j] && w[j] > wMax) {
                    wMax = w[j]
                    jMax = j
                }
            }
            if (jMax == -1) break
            passive[jMax] = true

            var innerGuard = 0
            while (innerGuard++ < maxIter) {
                val z = solvePassiveLeastSquares(a, b, passive)
                // Passive to'plamda manfiy qiymat bormi?
                var minRatio = Double.MAX_VALUE
                var anyNonPositive = false
                for (j in 0 until n) {
                    if (passive[j] && z[j] <= 0.0) {
                        anyNonPositive = true
                        val denom = x[j] - z[j]
                        if (denom > 1e-15) {
                            val ratio = x[j] / denom
                            if (ratio < minRatio) minRatio = ratio
                        }
                    }
                }
                if (!anyNonPositive) {
                    for (j in 0 until n) if (passive[j]) x[j] = z[j]
                    break
                }
                val alpha = if (minRatio == Double.MAX_VALUE) 0.0 else minRatio
                for (j in 0 until n) {
                    if (passive[j]) x[j] += alpha * (z[j] - x[j])
                }
                for (j in 0 until n) {
                    if (passive[j] && x[j] <= tol) {
                        x[j] = 0.0
                        passive[j] = false
                    }
                }
            }
        }
        for (j in 0 until n) if (x[j] < 0.0) x[j] = 0.0
        return x
    }

    /** Passive to'plamdagi ustunlar uchun normal tenglamalar orqali EKK yechimi. */
    private fun solvePassiveLeastSquares(
        a: Array<DoubleArray>,
        b: DoubleArray,
        passive: BooleanArray
    ): DoubleArray {
        val m = a.size
        val n = a[0].size
        val idx = (0 until n).filter { passive[it] }
        val k = idx.size
        val z = DoubleArray(n)
        if (k == 0) return z

        // Normal tenglamalar: (A_P^T A_P) y = A_P^T b
        val ata = Array(k) { DoubleArray(k) }
        val atb = DoubleArray(k)
        for (p in 0 until k) {
            val cp = idx[p]
            for (q in 0 until k) {
                val cq = idx[q]
                var s = 0.0
                for (i in 0 until m) s += a[i][cp] * a[i][cq]
                ata[p][q] = s
            }
            var sb = 0.0
            for (i in 0 until m) sb += a[i][cp] * b[i]
            atb[p] = sb
        }
        val y = gaussianSolve(ata, atb)
        for (p in 0 until k) z[idx[p]] = y[p]
        return z
    }

    /** Kichik chiziqli tizimni qisman pivotlash bilan yechadi (Gauss). */
    private fun gaussianSolve(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray {
        val k = rhs.size
        val a = Array(k) { matrix[it].copyOf() }
        val b = rhs.copyOf()
        for (col in 0 until k) {
            var pivot = col
            var maxVal = kotlin.math.abs(a[col][col])
            for (r in col + 1 until k) {
                if (kotlin.math.abs(a[r][col]) > maxVal) {
                    maxVal = kotlin.math.abs(a[r][col])
                    pivot = r
                }
            }
            if (maxVal < 1e-12) continue // singular bo'lsa o'tkazib yuboramiz
            if (pivot != col) {
                val tmp = a[col]; a[col] = a[pivot]; a[pivot] = tmp
                val tb = b[col]; b[col] = b[pivot]; b[pivot] = tb
            }
            for (r in col + 1 until k) {
                val factor = a[r][col] / a[col][col]
                for (c in col until k) a[r][c] -= factor * a[col][c]
                b[r] -= factor * b[col]
            }
        }
        val x = DoubleArray(k)
        for (row in k - 1 downTo 0) {
            if (kotlin.math.abs(a[row][row]) < 1e-12) { x[row] = 0.0; continue }
            var s = b[row]
            for (c in row + 1 until k) s -= a[row][c] * x[c]
            x[row] = s / a[row][row]
        }
        return x
    }

    companion object {
        /**
         * Standart reaktiv bo'yoqlar to'plami (oq paxtada to'liq quyuqlikdagi taxminiy ranglar).
         * Bu qiymatlar laboratoriya kartasiga ko'ra kalibrlanishi mumkin.
         */
        val DEFAULT_DYES: List<ReactiveDye> = listOf(
            ReactiveDye("Sariq (Reactive Yellow)", "Yellow 145", Rgb(0xF5, 0xC8, 0x00)),
            ReactiveDye("Oltin sariq (Golden Yellow)", "Yellow 95", Rgb(0xF3, 0x92, 0x00)),
            ReactiveDye("To'q sariq (Orange)", "Orange 13", Rgb(0xE8, 0x53, 0x1B)),
            ReactiveDye("Qizil (Red)", "Red 195", Rgb(0xC0, 0x20, 0x3A)),
            ReactiveDye("Yorqin qizil (Brilliant Red)", "Red 245", Rgb(0xD8, 0x1E, 0x3F)),
            ReactiveDye("Magenta", "Red 11", Rgb(0xB8, 0x1E, 0x66)),
            ReactiveDye("Ko'k (Blue)", "Blue 21", Rgb(0x0E, 0x4D, 0xA4)),
            ReactiveDye("Tund ko'k (Navy)", "Blue 19", Rgb(0x1B, 0x3A, 0x78)),
            ReactiveDye("Turkuaz (Turquoise)", "Blue 21t", Rgb(0x00, 0x9C, 0xA6)),
            ReactiveDye("Yashil (Green)", "Green 19", Rgb(0x00, 0x79, 0x4A)),
            ReactiveDye("Jigarrang (Brown)", "Brown 18", Rgb(0x5A, 0x3A, 0x22)),
            ReactiveDye("Qora (Black)", "Black 5", Rgb(0x1E, 0x1B, 0x1A))
        )
    }
}
