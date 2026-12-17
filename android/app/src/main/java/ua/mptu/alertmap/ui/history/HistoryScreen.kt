package ua.mptu.alertmap.ui.history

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ua.mptu.alertmap.domain.model.HistoryRecord
import ua.mptu.alertmap.domain.repository.HistoryRepository
import ua.mptu.alertmap.ui.common.dateTime
import ua.mptu.alertmap.ui.theme.Navy
import ua.mptu.alertmap.ui.theme.color
import ua.mptu.alertmap.ui.theme.labelUa

/** null — ще завантажується; порожній список — порожня історія. */
class HistoryViewModel(private val repository: HistoryRepository) : ViewModel() {
    val records: StateFlow<List<HistoryRecord>?> = repository.observeAll()
        .map<List<HistoryRecord>, List<HistoryRecord>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(id: Long) = viewModelScope.launch { repository.delete(id) }
    fun clear() = viewModelScope.launch { repository.clear() }
}

private sealed interface Confirm {
    data class DeleteOne(val record: HistoryRecord) : Confirm
    data object ClearAll : Confirm
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onBack: () -> Unit) {
    val records by viewModel.records.collectAsStateWithLifecycle()
    var details by remember { mutableStateOf<HistoryRecord?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Історія оцінок") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
            actions = {
                if (!records.isNullOrEmpty()) {
                    TextButton(onClick = { confirm = Confirm.ClearAll }) { Text("Очистити", color = Color.White) }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White,
                navigationIconContentColor = Color.White),
        )
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val list = records
            when {
                list == null -> Unit
                list.isEmpty() -> Text(
                    "Історія порожня.\nВідкрийте регіон і натисніть «Оцінити ризик» — результат з'явиться тут.",
                    textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
                else -> LazyColumn {
                    items(list, key = { it.id }) { r ->
                        Row(
                            Modifier.fillMaxWidth().clickable { details = r }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(14.dp).background(r.level.color(), CircleShape))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(r.regionName, fontWeight = FontWeight.SemiBold)
                                Text("${r.level.labelUa()} · ${r.createdAt.dateTime()}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { confirm = Confirm.DeleteOne(r) }) { Icon(Icons.Filled.Delete, "Видалити запис") }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    details?.let { r ->
        AlertDialog(
            onDismissRequest = { details = null },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Закрити") } },
            title = { Text(r.regionName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Час: ${r.createdAt.dateTime()}")
                    Text("Вхідні дані: ${r.inputSummary}")
                    Text("Результат: ${r.level.labelUa()}" + (r.score?.let { " (${(it * 100).toInt()}%)" } ?: ""),
                        fontWeight = FontWeight.Bold)
                    Text(r.recommendation)
                    if (r.factorsSummary.isNotBlank()) Text("Фактори: ${r.factorsSummary}", style = MaterialTheme.typography.bodySmall)
                    Text("Модель ${r.modelVersion} · статус: ${r.status}", style = MaterialTheme.typography.labelSmall)
                }
            },
        )
    }

    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (c is Confirm.ClearAll) "Очистити історію?" else "Видалити запис?") },
            text = { Text("Цю дію не можна скасувати.") },
            confirmButton = {
                TextButton(onClick = {
                    when (c) {
                        is Confirm.DeleteOne -> viewModel.delete(c.record.id)
                        Confirm.ClearAll -> viewModel.clear()
                    }
                    confirm = null
                }) { Text("Видалити") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Скасувати") } },
        )
    }
}
