package ua.mptu.alertmap.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.RegionAlert
import ua.mptu.alertmap.domain.model.UkraineMapGeometry
import ua.mptu.alertmap.domain.usecase.labelUa
import ua.mptu.alertmap.ui.common.ErrorBlock
import ua.mptu.alertmap.ui.common.LoadingBlock
import ua.mptu.alertmap.ui.common.durationSince
import ua.mptu.alertmap.ui.common.hhmm
import ua.mptu.alertmap.ui.theme.AlertRed
import ua.mptu.alertmap.ui.theme.CalmGreen
import ua.mptu.alertmap.ui.theme.Navy
import ua.mptu.alertmap.ui.theme.PartialOrange
import ua.mptu.alertmap.ui.theme.fill

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    geometry: UkraineMapGeometry,
    onRegionClick: (String) -> Unit,
    onHistoryClick: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Мапа тривог України") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White,
                    actionIconContentColor = Color.White),
                actions = {
                    IconButton(onClick = viewModel::refresh) { Icon(Icons.Filled.Refresh, "Оновити") }
                    IconButton(onClick = onHistoryClick) { Icon(Icons.AutoMirrored.Filled.List, "Історія оцінок") }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                MapUiState.Loading -> LoadingBlock("Завантаження даних про тривоги…")
                is MapUiState.Error -> ErrorBlock(s.message, onRetry = viewModel::refresh)
                is MapUiState.Content -> MapContent(s, geometry, onRegionClick)
            }
        }
    }
}

@Composable
private fun MapContent(s: MapUiState.Content, geometry: UkraineMapGeometry, onRegionClick: (String) -> Unit) {
    val statuses = s.overview.regions.associate { it.id to it.status }
    val sorted = s.overview.regions.sortedWith(
        compareBy<RegionAlert>({ it.id != s.myRegionId }, { it.status == AlertStatus.NONE }, { it.name })
    )
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            if (s.isRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            s.refreshError?.let {
                Text("Не вдалося оновити: $it Показано дані на ${s.overview.updatedAt.hhmm()}.",
                    color = Color.White, modifier = Modifier.fillMaxWidth().background(AlertRed).padding(8.dp),
                    style = MaterialTheme.typography.bodySmall)
            }
            Card(Modifier.padding(12.dp)) {
                UkraineMap(geometry, statuses, s.myRegionId, onRegionClick, Modifier.padding(8.dp))
                Legend()
            }
            Text(
                "Під тривогою: ${s.overview.activeCount} з ${s.overview.regions.size} · оновлено ${s.overview.updatedAt.hhmm()} · джерело: ${sourceLabel(s.overview.source)}",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (s.myRegionId == null) {
                Text("Порада: відкрийте свою область і натисніть «Зробити моїм регіоном», щоб отримувати сповіщення.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
        }
        items(sorted, key = { it.id }) { r ->
            RegionRow(r, isMine = r.id == s.myRegionId, onClick = { onRegionClick(r.id) })
            HorizontalDivider()
        }
    }
}

/** Зрозуміла назва джерела даних для користувача. */
fun sourceLabel(code: String): String = when (code) {
    "ukrainealarm" -> "офіційна мапа тривог (ukrainealarm.com)"
    "alerts_in_ua" -> "alerts.in.ua"
    "ubilling" -> "ubilling.net.ua (реальні дані)"
    "simulated" -> "СИМУЛЯЦІЯ — не реальні дані"
    else -> code
}

@Composable
private fun Legend() {
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        LegendItem(AlertRed, "Тривога")
        LegendItem(PartialOrange, "Частково")
        LegendItem(AlertStatus.NONE.fill(), "Немає")
    }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Text(" $text", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RegionRow(r: RegionAlert, isMine: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(14.dp).background(if (r.status == AlertStatus.NONE) CalmGreen else r.status.fill(), CircleShape))
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text((if (isMine) "★ " else "") + r.name, fontWeight = if (isMine) FontWeight.Bold else FontWeight.Normal)
            val details = r.since?.let { " · ${durationSince(it)}" } ?: ""
            Text(r.status.labelUa() + details, style = MaterialTheme.typography.bodySmall,
                color = if (r.status == AlertStatus.NONE) MaterialTheme.colorScheme.onSurfaceVariant else AlertRed)
        }
    }
}
