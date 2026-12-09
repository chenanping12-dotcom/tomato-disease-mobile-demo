package com.hqu.tomatovision.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hqu.tomatovision.R
import com.hqu.tomatovision.ai.ModelState
import com.hqu.tomatovision.data.HistoryStore
import com.hqu.tomatovision.ui.AppViewModel
import com.hqu.tomatovision.ui.theme.PrimaryGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: AppViewModel,
    onStart: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val modelState by vm.modelState.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.reloadHistory() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) }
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
            HeroCard(onStart)
            ModelStatusCard(modelState)
            FeatureSection()
            RecentSection(history.take(3), vm, onOpenHistory)
        }
    }
}

@Composable
private fun HeroCard(onStart: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = PrimaryGreen)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(stringResource(R.string.home_hero_title), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.home_hero_sub), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onStart,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = PrimaryGreen)
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.home_start), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ModelStatusCard(state: ModelState) {
    val (tint, bg, labelRes) = when (state) {
        ModelState.MODEL_READY, ModelState.INFERENCE_SUCCESS, ModelState.INFERENCE_FAILED ->
            Triple(Color(0xFF26A269), Color(0xFFD7F0E1), R.string.model_ready)
        ModelState.MODEL_LOADING ->
            Triple(Color(0xFFE09F3E), Color(0xFFF6E6C8), R.string.model_loading)
        ModelState.MODEL_ERROR ->
            Triple(Color(0xFFD94F4F), Color(0xFFF3D6D6), R.string.model_error)
        else ->
            Triple(Color(0xFF9AA5A0), Color(0xFFE7EFEA), R.string.model_init)
    }
    val icon = when (state) {
        ModelState.MODEL_READY, ModelState.INFERENCE_SUCCESS, ModelState.INFERENCE_FAILED -> Icons.Default.CheckCircle
        ModelState.MODEL_LOADING -> Icons.Default.HourglassEmpty
        ModelState.MODEL_ERROR -> Icons.Default.Warning
        else -> Icons.Default.CloudOff
    }
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = bg)) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(labelRes), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = tint)
            }
        }
    }
}

@Composable
private fun FeatureSection() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.home_feature_title), fontWeight = FontWeight.Bold, fontSize = 15.sp)
        FeatureRow(
            title = stringResource(R.string.feat_disease),
            desc = stringResource(R.string.feat_disease_desc),
            badge = stringResource(R.string.status_ready),
            ready = true
        )
        FeatureRow(
            title = stringResource(R.string.feat_ripeness),
            desc = stringResource(R.string.feat_ripeness_desc),
            badge = stringResource(R.string.status_planned),
            ready = false
        )
        FeatureRow(
            title = stringResource(R.string.feat_stem),
            desc = stringResource(R.string.feat_stem_desc),
            badge = stringResource(R.string.status_planned),
            ready = false
        )
    }
}

@Composable
private fun FeatureRow(title: String, desc: String, badge: String, ready: Boolean) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(desc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = RoundedCornerShape(10.dp), color = if (ready) Color(0xFFD7F0E1) else Color(0xFFECEFF0)) {
                Text(
                    badge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    fontSize = 11.sp,
                    color = if (ready) Color(0xFF0E7A4B) else Color(0xFF6B7772)
                )
            }
        }
    }
}

@Composable
private fun RecentSection(items: List<HistoryStore.Record>, vm: AppViewModel, onOpenHistory: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.home_recent), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (items.isNotEmpty()) {
                TextButton(onClick = onOpenHistory) {
                    Text(stringResource(R.string.home_recent_more), fontSize = 13.sp)
                }
            }
        }
        if (items.isEmpty()) {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(
                    stringResource(R.string.home_recent_empty),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items.forEach { item ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.summary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                "${vm.formatTime(item.createdAt)} · ${if (item.mode == "detect") "检测" else "分类"} · ${item.count} 项",
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
