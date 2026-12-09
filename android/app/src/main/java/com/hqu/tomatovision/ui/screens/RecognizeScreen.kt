package com.hqu.tomatovision.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hqu.tomatovision.R
import com.hqu.tomatovision.data.ClassifyResult
import com.hqu.tomatovision.data.DiseaseResult
import com.hqu.tomatovision.data.DetectedObject
import com.hqu.tomatovision.data.NotImplementedResult
import com.hqu.tomatovision.ui.AppViewModel
import com.hqu.tomatovision.ui.theme.PrimaryGreen
import com.hqu.tomatovision.ui.theme.parseHexColor
import com.hqu.tomatovision.ui.theme.severityColor
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecognizeScreen(
    vm: AppViewModel,
    onBack: () -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.onImagePicked(context, uri)
    }
    val cameraUri = remember { buildCameraUri(context) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) vm.onImagePicked(context, cameraUri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rec_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "返回") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ModeChips(
                current = state.mode,
                onSelect = { vm.setMode(it) }
            )

            if (state.bitmap != null) {
                ImagePreviewCard(
                    bitmap = state.bitmap!!,
                    detail = "${state.bitmap!!.width}×${state.bitmap!!.height}",
                    result = state.disease,
                    onRepick = { galleryLauncher.launch("image/*") },
                    onRemove = { vm.clearImage() }
                )
            } else {
                EmptyPickerCard(
                    onAlbum = { galleryLauncher.launch("image/*") },
                    onCamera = { cameraLauncher.launch(cameraUri) }
                )
            }

            val canAnalyze = state.bitmap != null && state.status != AppViewModel.Status.ANALYZING
            if (canAnalyze) {
                Button(
                    onClick = { vm.analyze() },
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(stringResource(R.string.rec_analyze), fontWeight = FontWeight.Bold)
                }
            }

            when (state.status) {
                AppViewModel.Status.ANALYZING -> AnalyzingBlock()
                AppViewModel.Status.SUCCESS -> {
                    state.disease?.let { DiseaseResultCard(it) }
                    state.classify?.let { ClassifyResultCard(it) }
                }
                AppViewModel.Status.NOT_IMPLEMENTED -> state.notImpl?.let { NotImplCard(it) }
                AppViewModel.Status.ERROR -> ErrorBlock(state.error) { vm.analyze() }
                else -> Unit
            }
        }
    }
}

private fun buildCameraUri(context: Context): android.net.Uri {
    val dir = File(context.cacheDir, "images").apply { mkdirs() }
    val file = File(dir, "capture.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeChips(current: AppViewModel.Mode, onSelect: (AppViewModel.Mode) -> Unit) {
    val modes = listOf(
        AppViewModel.Mode.DETECT to stringResource(R.string.mode_detect),
        AppViewModel.Mode.CLASSIFY to stringResource(R.string.mode_classify),
        AppViewModel.Mode.MATURITY to stringResource(R.string.mode_maturity),
        AppViewModel.Mode.STEM to stringResource(R.string.mode_stem)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        modes.forEach { (mode, label) ->
            FilterChip(
                selected = current == mode,
                onClick = { onSelect(mode) },
                label = { Text(label, fontSize = 13.sp) }
            )
        }
    }
}

@Composable
private fun EmptyPickerCard(onAlbum: () -> Unit, onCamera: () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = PrimaryGreen, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.rec_pick_hint), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(stringResource(R.string.rec_pick_sub), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onAlbum, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.rec_album)) }
                Spacer(modifier = Modifier.width(10.dp))
                Button(onClick = onCamera, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.rec_camera)) }
            }
        }
    }
}

@Composable
private fun ImagePreviewCard(
    bitmap: android.graphics.Bitmap,
    detail: String,
    result: DiseaseResult?,
    onRepick: () -> Unit,
    onRemove: () -> Unit
) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            val ratio = if (bitmap.height > 0 && bitmap.width > 0) bitmap.width.toFloat() / bitmap.height else null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier)
                    .background(Color(0xFF0E1713), RoundedCornerShape(12.dp))
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth(),
                    contentScale = ContentScale.Fit
                )
                if (result != null) DetectionOverlay(result = result)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onRepick) { Text(stringResource(R.string.rec_repick), fontSize = 13.sp) }
                TextButton(onClick = onRemove) { Text(stringResource(R.string.rec_remove), fontSize = 13.sp) }
            }
        }
    }
}

/** 检测框叠加层：基于原图像素坐标，按显示尺寸等比缩放。 */
@Composable
private fun DetectionOverlay(result: DiseaseResult) {
    val w = result.imageWidth
    val h = result.imageHeight
    if (w <= 0 || h <= 0 || result.predictions.isEmpty()) return

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val boxWidth = maxWidth
        val boxHeight = maxHeight
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sx = size.width / w.toFloat()
            val sy = size.height / h.toFloat()
            result.predictions.forEach { obj ->
                val box = obj.bbox
                drawRect(
                    color = parseHexColor(obj.colorHex),
                    topLeft = Offset(box.x1 * sx, box.y1 * sy),
                    size = Size((box.x2 - box.x1) * sx, (box.y2 - box.y1) * sy),
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
        result.predictions.forEach { obj ->
            val box = obj.bbox
            val leftDp = boxWidth * (box.x1 / w.toFloat())
            val rawTopDp = boxHeight * (box.y1 / h.toFloat())
            val topDp = if (rawTopDp - 24.dp < 0.dp) 0.dp else rawTopDp - 24.dp
            Surface(
                color = parseHexColor(obj.colorHex),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.offset(x = leftDp, y = topDp)
            ) {
                Text(
                    text = "${obj.nameZh} ${(obj.confidence * 100).toInt()}%",
                    color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun AnalyzingBlock() {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(stringResource(R.string.rec_analyzing), fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ErrorBlock(message: String?, onRetry: () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.width(8.dp))
                Text(message ?: stringResource(R.string.err_unknown), fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.rec_retry))
            }
        }
    }
}

@Composable
private fun DiseaseResultCard(result: DiseaseResult) {
    val top = result.top
    val percent = ((top?.confidence ?: 0f) * 100).toInt()
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFD7F0E1)) {
                Text(
                    stringResource(R.string.result_mode_local),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    fontSize = 11.sp, color = Color(0xFF0E7A4B)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(top?.nameZh ?: stringResource(R.string.result_none), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(top?.nameEn ?: "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ConfidenceRing(percent = percent)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricCell(stringResource(R.string.result_count), result.count.toString(), Modifier.weight(1f))
                MetricCell(
                    stringResource(R.string.result_severity),
                    top?.severity ?: "-",
                    Modifier.weight(1f),
                    valueColor = severityColor(top?.severity)
                )
                MetricCell(stringResource(R.string.result_cost), "${result.inferenceMs} ms", Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.result_advice), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(top?.advice ?: stringResource(R.string.result_none), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (result.predictions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(stringResource(R.string.result_list), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                result.predictions.forEach { obj -> DetectionRow(obj) }
            }
        }
    }
}

@Composable
private fun ClassifyResultCard(result: ClassifyResult) {
    val percent = (result.confidence * 100).toInt()
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFD7F0E1)) {
                Text(stringResource(R.string.result_mode_local), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 11.sp, color = Color(0xFF0E7A4B))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(result.nameZh, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(result.nameEn, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ConfidenceRing(percent = percent)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.result_advice), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(result.advice, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(10.dp))
            Text(stringResource(R.string.result_no_box), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DetectionRow(obj: DetectedObject) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(parseHexColor(obj.colorHex), RoundedCornerShape(5.dp)))
        Spacer(modifier = Modifier.width(8.dp))
        Text(obj.nameZh, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text("${(obj.confidence * 100).toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NotImplCard(result: NotImplementedResult) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(result.feature, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(result.reason, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ConfidenceRing(percent: Int) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(84.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            drawArc(color = Color(0x22000000), startAngle = -90f, sweepAngle = 360f, useCenter = false, style = Stroke(width = stroke, cap = StrokeCap.Round))
            drawArc(color = PrimaryGreen, startAngle = -90f, sweepAngle = 360f * (percent / 100f), useCenter = false, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$percent%", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(R.string.result_confidence), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = valueColor)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
