package uz.mergan.textile.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import uz.mergan.textile.camera.CameraCaptureController
import uz.mergan.textile.camera.CameraPreview
import uz.mergan.textile.color.PantoneMatch
import uz.mergan.textile.color.Rgb
import uz.mergan.textile.dye.DyeRecipe
import kotlin.math.roundToInt

private fun Rgb.toComposeColor(): Color = Color(r, g, b)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Mergan", fontWeight = FontWeight.Bold)
                        Text(
                            "Mato rangi tahlili \u00B7 Pantone TCX \u00B7 Reaktiv bo'yoq",
                            fontSize = 11.sp
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.clearAll() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Tozalash")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            if (hasCameraPermission) {
                CameraSection(viewModel)
            } else {
                PermissionRequest { permissionLauncher.launch(Manifest.permission.CAMERA) }
            }

            viewModel.errorMessage?.let { msg ->
                Spacer(Modifier.height(8.dp))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        msg,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (viewModel.processing) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Spacer(Modifier.height(12.dp))
            SplitResults(viewModel)

            viewModel.comparison?.let { cmp ->
                Spacer(Modifier.height(12.dp))
                ComparisonCard(cmp)
            }

            Spacer(Modifier.height(12.dp))
            RecipeSection(viewModel)

            Spacer(Modifier.height(24.dp))
            Text(
                "Eslatma: Natijalar telefon kamerasi va yorug'likka bog'liq. " +
                    "Aniq laboratoriya o'lchovi uchun spektrofotometr tavsiya etiladi.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PermissionRequest(onRequest: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Mato rangini o'lchash uchun kameraga ruxsat kerak.",
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRequest) { Text("Kameraga ruxsat berish") }
        }
    }
}

@Composable
private fun CameraSection(viewModel: MainViewModel) {
    val context = LocalContext.current
    val controller = remember { CameraCaptureController() }
    val executor = remember { ContextCompat.getMainExecutor(context) }

    fun capture(slot: Slot) {
        controller.capture(
            executor = executor,
            onResult = { bmp -> viewModel.analyzeCapture(bmp, slot) },
            onError = { t -> viewModel.reportError("Kamera xatosi: ${t.message}") }
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "Matoni markazdagi kvadratga to'g'irlang va bo'lakni tanlab suratga oling",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                CameraPreview(
                    controller = controller,
                    modifier = Modifier.fillMaxWidth()
                )
                // Markaziy namuna hududi (reticle)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.35f)
                        .aspectRatio(1f)
                        .border(
                            BorderStroke(2.dp, Color.White),
                            RoundedCornerShape(8.dp)
                        )
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { capture(Slot.A) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("A bo'lak")
                }
                Button(
                    onClick = { capture(Slot.B) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("B bo'lak")
                }
            }
        }
    }
}

@Composable
private fun SplitResults(viewModel: MainViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FabricPanel(
            title = "A bo'lak",
            sample = viewModel.sampleA,
            modifier = Modifier.weight(1f)
        )
        FabricPanel(
            title = "B bo'lak",
            sample = viewModel.sampleB,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FabricPanel(
    title: String,
    sample: FabricSample?,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            if (sample == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Hali olinmagan",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(sample.rgb.toComposeColor())
                        .border(
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            RoundedCornerShape(8.dp)
                        )
                )
                Spacer(Modifier.height(6.dp))
                Text("HEX: ${sample.rgb.toHex()}", fontSize = 12.sp)
                Text(
                    "RGB: ${sample.rgb.r}, ${sample.rgb.g}, ${sample.rgb.b}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Divider()
                Spacer(Modifier.height(6.dp))
                Text("Eng yaqin Pantone TCX:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                PantoneRow(sample.pantone, primary = true)
                sample.alternatives.take(2).forEach { PantoneRow(it, primary = false) }
            }
        }
    }
}

@Composable
private fun PantoneRow(match: PantoneMatch, primary: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(if (primary) 22.dp else 16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(match.color.rgb.toComposeColor())
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.width(6.dp))
        Column {
            Text(
                match.color.code,
                fontSize = if (primary) 12.sp else 10.sp,
                fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal
            )
            Text(
                "${match.color.name} \u00B7 \u0394E ${fmt(match.deltaE, 1)}",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ComparisonCard(cmp: ComparisonResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "A va B o'xshashligi",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${cmp.similarity.roundToInt()}%",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "Baho: ${cmp.grade.labelUz}",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        "Rang farqi \u0394E2000 = ${fmt(cmp.deltaE, 2)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((cmp.similarity / 100.0).toFloat().coerceIn(0f, 1f))
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
private fun RecipeSection(viewModel: MainViewModel) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Science,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text("Reaktiv bo'yoq retsepti", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Tanlangan bo'lak rangini oq paxta matoda taxminan tayyorlash uchun " +
                    "qaysi bo'yoqdan qancha kerakligini hisoblaydi.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { viewModel.computeRecipe(Slot.A) },
                    modifier = Modifier.weight(1f)
                ) { Text("A uchun retsept") }
                OutlinedButton(
                    onClick = { viewModel.computeRecipe(Slot.B) },
                    modifier = Modifier.weight(1f)
                ) { Text("B uchun retsept") }
            }

            viewModel.recipe?.let { state ->
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(10.dp))
                RecipeResult(slot = state.target, recipe = state.recipe)
            }
        }
    }
}

@Composable
private fun RecipeResult(slot: Slot, recipe: DyeRecipe) {
    Text(
        "${slot.name} bo'lak uchun retsept",
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(8.dp))

    recipe.components.forEach { comp ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(comp.dye.fullShade.toComposeColor())
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(comp.dye.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(
                    "C.I. ${comp.dye.colorIndex}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${fmt(comp.sharePercent, 1)}%", fontWeight = FontWeight.Bold)
                Text(
                    "${fmt(comp.owfPercent, 2)}% o.w.f.",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    Divider()
    Spacer(Modifier.height(10.dp))

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Statistik baho", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Text(
                "Mos kelish ehtimoli: ${recipe.similarity.roundToInt()}%",
                fontSize = 12.sp
            )
            Text(
                "Rang farqi \u0394E2000 = ${fmt(recipe.deltaE, 2)}",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Umumiy quyuqlik \u2248 ${fmt(recipe.totalDepthOwf, 2)}% o.w.f.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Bashorat", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(recipe.predicted.toComposeColor())
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(8.dp))
            )
            Text(recipe.predicted.toHex(), fontSize = 9.sp)
        }
    }
}

private fun fmt(value: Double, decimals: Int): String {
    return String.format("%.${decimals}f", value)
}
