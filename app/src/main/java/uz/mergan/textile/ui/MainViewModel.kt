package uz.mergan.textile.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.mergan.textile.camera.ColorSampler
import uz.mergan.textile.color.ColorScience
import uz.mergan.textile.color.MatchGrade
import uz.mergan.textile.color.PantoneMatch
import uz.mergan.textile.color.PantoneRepository
import uz.mergan.textile.color.Rgb
import uz.mergan.textile.dye.DyeRecipe
import uz.mergan.textile.dye.ReactiveDyeMixer

/** Ekrandagi ikki bo'lakdan biri. */
enum class Slot { A, B }

/** Bitta mato namunasining tahlil natijasi. */
data class FabricSample(
    val rgb: Rgb,
    val pantone: PantoneMatch,
    val alternatives: List<PantoneMatch>,
    val thumbnail: ImageBitmap?
)

/** Ikki mato o'rtasidagi solishtirish natijasi. */
data class ComparisonResult(
    val deltaE: Double,
    val similarity: Double,
    val grade: MatchGrade
)

/** Reaktiv bo'yoq retsepti natijasi. */
data class RecipeState(
    val target: Slot,
    val recipe: DyeRecipe
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val pantone: PantoneRepository by lazy { PantoneRepository.get(getApplication()) }
    private val mixer = ReactiveDyeMixer()

    var sampleA by mutableStateOf<FabricSample?>(null)
        private set
    var sampleB by mutableStateOf<FabricSample?>(null)
        private set
    var comparison by mutableStateOf<ComparisonResult?>(null)
        private set
    var recipe by mutableStateOf<RecipeState?>(null)
        private set
    var processing by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    /** Suratga olingan rasm uchun rang tahlilini ishga tushiradi. */
    fun analyzeCapture(bitmap: Bitmap, slot: Slot) {
        processing = true
        errorMessage = null
        viewModelScope.launch {
            try {
                val sample = withContext(Dispatchers.Default) {
                    val rgb = ColorSampler.sampleCenter(bitmap)
                    val matches = pantone.nearestN(rgb, 4)
                    val thumb = makeThumbnail(bitmap)
                    FabricSample(
                        rgb = rgb,
                        pantone = matches.first(),
                        alternatives = matches.drop(1),
                        thumbnail = thumb.asImageBitmap()
                    )
                }
                when (slot) {
                    Slot.A -> sampleA = sample
                    Slot.B -> sampleB = sample
                }
                recomputeComparison()
            } catch (t: Throwable) {
                errorMessage = "Tahlilda xatolik: ${t.message}"
            } finally {
                processing = false
            }
        }
    }

    /** Qo'lda kiritilgan HEX rang bilan namunani belgilaydi (kamerasiz test uchun ham). */
    fun setManualColor(hex: String, slot: Slot) {
        try {
            val rgb = Rgb.fromHex(hex)
            val matches = pantone.nearestN(rgb, 4)
            val sample = FabricSample(rgb, matches.first(), matches.drop(1), null)
            when (slot) {
                Slot.A -> sampleA = sample
                Slot.B -> sampleB = sample
            }
            recomputeComparison()
            errorMessage = null
        } catch (t: Throwable) {
            errorMessage = "HEX kod noto'g'ri (masalan #1F5DA0): ${t.message}"
        }
    }

    private fun recomputeComparison() {
        val a = sampleA
        val b = sampleB
        comparison = if (a != null && b != null) {
            val de = ColorScience.deltaE2000(a.rgb, b.rgb)
            ComparisonResult(de, ColorScience.similarityPercent(de), ColorScience.matchGrade(de))
        } else {
            null
        }
    }

    /** Tanlangan bo'lak rangi uchun reaktiv bo'yoq retseptini hisoblaydi. */
    fun computeRecipe(slot: Slot) {
        val sample = when (slot) {
            Slot.A -> sampleA
            Slot.B -> sampleB
        }
        if (sample == null) {
            errorMessage = "Avval ${slot.name} bo'lak rangini oling"
            return
        }
        processing = true
        viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.Default) { mixer.computeRecipe(sample.rgb) }
                recipe = RecipeState(slot, r)
                errorMessage = null
            } catch (t: Throwable) {
                errorMessage = "Retsept hisobida xatolik: ${t.message}"
            } finally {
                processing = false
            }
        }
    }

    fun clearAll() {
        sampleA = null
        sampleB = null
        comparison = null
        recipe = null
        errorMessage = null
    }

    fun reportError(msg: String) {
        errorMessage = msg
    }

    private fun makeThumbnail(bitmap: Bitmap, maxSize: Int = 240): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxSize && h <= maxSize) return bitmap
        val scale = maxSize.toFloat() / maxOf(w, h)
        return Bitmap.createScaledBitmap(bitmap, (w * scale).toInt(), (h * scale).toInt(), true)
    }
}
