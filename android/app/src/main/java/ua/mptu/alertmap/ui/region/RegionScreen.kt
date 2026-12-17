package ua.mptu.alertmap.ui.region

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.RiskAssessment
import ua.mptu.alertmap.domain.usecase.labelUa
import ua.mptu.alertmap.ui.common.ErrorBlock
import ua.mptu.alertmap.ui.common.LoadingBlock
import ua.mptu.alertmap.ui.common.durationSince
import ua.mptu.alertmap.ui.common.hhmm
import ua.mptu.alertmap.ui.theme.AlertRed
import ua.mptu.alertmap.ui.theme.CalmGreen
import ua.mptu.alertmap.ui.theme.Navy
import ua.mptu.alertmap.ui.theme.color
import ua.mptu.alertmap.ui.theme.labelUa

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegionScreen(
    viewModel: RegionViewModel,
    onBack: () -> Unit,
    onMineChanged: (Boolean) -> Unit,
    onTestNotification: (String) -> Unit,
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s.regionName) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White,
                navigationIconContentColor = Color.White),
        )
    }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(s)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.toggleMine(); onMineChanged(!s.isMine) }) {
                    Text(if (s.isMine) "★ Мій регіон (вимкнути)" else "☆ Зробити моїм регіоном")
                }
                if (s.isMine) {
                    OutlinedButton(onClick = { onTestNotification(s.regionName) }) { Text("🔔 Тест звуку") }
                }
            }
            Text("AI-оцінка ризику", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Модель враховує тривогу в регіоні, у сусідніх областях, по країні, тривалість та час доби. " +
                "Це допоміжна оцінка, а не прогноз атак — завжди дійте за офіційним сигналом тривоги.",
                style = MaterialTheme.typography.bodySmall)
            when (val r = s.risk) {
                RiskUiState.Idle -> Button(onClick = viewModel::assess, modifier = Modifier.fillMaxWidth()) {
                    Text("Оцінити ризик")
                }
                RiskUiState.Loading -> LoadingBlock("AI аналізує ситуацію…")
                is RiskUiState.Error -> ErrorBlock(r.message, onRetry = viewModel::assess)
                is RiskUiState.NoResult -> {
                    RiskCard(r.assessment)
                    Button(onClick = viewModel::assess, modifier = Modifier.fillMaxWidth()) { Text("Спробувати ще раз") }
                }
                is RiskUiState.Success -> {
                    RiskCard(r.assessment)
                    Text("Результат збережено в історії.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = viewModel::assess, modifier = Modifier.fillMaxWidth()) { Text("Оновити оцінку") }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(s: RegionUiState) {
    val alert = s.alert
    val active = alert != null && alert.status != AlertStatus.NONE
    Card(colors = CardDefaults.cardColors(containerColor = if (active) AlertRed else CalmGreen)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            when {
                alert != null -> {
                    Text(if (active) "🚨 ${alert.status.labelUa().replaceFirstChar { it.uppercase() }}" else "✅ Тривоги немає",
                        color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    alert.since?.let {
                        Text("з ${it.hhmm()} (${durationSince(it)})", color = Color.White)
                    }
                }
                s.alertError != null -> Text(s.alertError, color = Color.White)
                else -> Text("Завантаження статусу…", color = Color.White)
            }
        }
    }
}

@Composable
fun RiskCard(a: RiskAssessment) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                a.level.labelUa() + (a.score?.let { " · ${(it * 100).toInt()}%" } ?: ""),
                color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(a.level.color(), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Text(a.recommendation)
            if (a.factors.isNotEmpty()) {
                Text("Ключові фактори:", fontWeight = FontWeight.SemiBold)
                a.factors.forEach { Text("• ${it.title}", style = MaterialTheme.typography.bodySmall) }
            }
            Text("Модель ${a.modelVersion} · пояснення: ${a.explanationSource} · дані ${a.dataAgeSec.toInt()} с тому",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
