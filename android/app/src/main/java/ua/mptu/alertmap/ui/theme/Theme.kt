package ua.mptu.alertmap.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.RiskLevel

val Navy = Color(0xFF14213D)
val AlertRed = Color(0xFFD62828)
val PartialOrange = Color(0xFFF77F00)
val CalmGreen = Color(0xFF2A9D8F)
val CalmFill = Color(0xFFCFE8E4)
val Yellow = Color(0xFFFFD500)

fun AlertStatus.fill(): Color = when (this) {
    AlertStatus.ACTIVE -> AlertRed
    AlertStatus.PARTIAL -> PartialOrange
    AlertStatus.NONE -> CalmFill
}

fun RiskLevel.color(): Color = when (this) {
    RiskLevel.HIGH -> AlertRed
    RiskLevel.MEDIUM -> PartialOrange
    RiskLevel.LOW -> CalmGreen
    RiskLevel.UNKNOWN -> Color(0xFF8D99AE)
}

fun RiskLevel.labelUa(): String = when (this) {
    RiskLevel.HIGH -> "Високий ризик"
    RiskLevel.MEDIUM -> "Середній ризик"
    RiskLevel.LOW -> "Низький ризик"
    RiskLevel.UNKNOWN -> "Недостатньо даних"
}

@Composable
fun AlertMapTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Yellow, onPrimary = Navy, secondary = CalmGreen, error = AlertRed)
    } else {
        lightColorScheme(primary = Navy, onPrimary = Color.White, secondary = CalmGreen, error = AlertRed,
            primaryContainer = Color(0xFFE3E7F1))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
