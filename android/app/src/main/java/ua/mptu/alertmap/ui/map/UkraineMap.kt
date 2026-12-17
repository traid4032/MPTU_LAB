package ua.mptu.alertmap.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import ua.mptu.alertmap.data.geo.regionAt
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.model.UkraineMapGeometry
import ua.mptu.alertmap.ui.theme.Navy
import ua.mptu.alertmap.ui.theme.Yellow
import ua.mptu.alertmap.ui.theme.fill

/** Мапа України з областями, зафарбованими за статусом тривоги. Тап по області -> onRegionClick. */
@Composable
fun UkraineMap(
    geometry: UkraineMapGeometry,
    statuses: Map<String, AlertStatus>,
    myRegionId: String?,
    onRegionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paths = remember(geometry) {
        geometry.regions.associate { r ->
            r.id to Path().apply {
                val p = r.points
                moveTo(p[0], p[1])
                var i = 2
                while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
                close()
            }
        }
    }
    val activeCount = statuses.values.count { it != AlertStatus.NONE }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(geometry.width / geometry.height)
            .semantics { contentDescription = "Мапа тривог України. Під тривогою регіонів: $activeCount" }
            .pointerInput(geometry) {
                detectTapGestures(onTap = { tap ->
                    val s = minOf(size.width / geometry.width, size.height / geometry.height)
                    val ox = (size.width - geometry.width * s) / 2f
                    val oy = (size.height - geometry.height * s) / 2f
                    geometry.regionAt((tap.x - ox) / s, (tap.y - oy) / s)?.let { onRegionClick(it.id) }
                })
            },
    ) {
        val s = minOf(size.width / geometry.width, size.height / geometry.height)
        val ox = (size.width - geometry.width * s) / 2f
        val oy = (size.height - geometry.height * s) / 2f
        translate(ox, oy) {
            scale(s, s, pivot = Offset.Zero) {
                for (r in geometry.regions) {
                    val path = paths.getValue(r.id)
                    drawPath(path, statuses[r.id]?.fill() ?: Color.LightGray)
                    drawPath(path, Color.White, style = Stroke(width = 2.5f / s))
                }
                myRegionId?.let { id ->
                    geometry.regions.firstOrNull { it.id == id }?.let { r ->
                        drawCircle(Navy, radius = 13f, center = Offset(r.labelX, r.labelY))
                        drawCircle(Yellow, radius = 8f, center = Offset(r.labelX, r.labelY))
                    }
                }
            }
        }
    }
}
