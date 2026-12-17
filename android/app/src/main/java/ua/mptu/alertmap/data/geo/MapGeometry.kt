package ua.mptu.alertmap.data.geo

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import ua.mptu.alertmap.domain.model.RegionShape
import ua.mptu.alertmap.domain.model.UkraineMapGeometry

@Serializable
private data class GeoFile(val width: Float, val height: Float, val regions: List<GeoRegion>)

@Serializable
private data class GeoRegion(val id: String, val name: String, val points: List<Float>, val label: List<Float>)

private val geoJson = Json { ignoreUnknownKeys = true }

/** Парсинг assets/regions.json (контури областей, спрощені з OpenStreetMap). */
fun parseMapGeometry(text: String): UkraineMapGeometry {
    val f = geoJson.decodeFromString(GeoFile.serializer(), text)
    return UkraineMapGeometry(
        width = f.width,
        height = f.height,
        regions = f.regions.map { r ->
            RegionShape(r.id, r.name, r.points.toFloatArray(), r.label[0], r.label[1])
        },
    )
}

fun loadMapGeometry(context: Context): UkraineMapGeometry =
    context.assets.open("regions.json").bufferedReader(Charsets.UTF_8).use { parseMapGeometry(it.readText()) }

/** Ray casting: чи лежить точка (x, y) всередині багатокутника points = [x0, y0, x1, y1, ...]. */
fun pointInPolygon(x: Float, y: Float, points: FloatArray): Boolean {
    var inside = false
    val n = points.size / 2
    var j = n - 1
    for (i in 0 until n) {
        val xi = points[2 * i]; val yi = points[2 * i + 1]
        val xj = points[2 * j]; val yj = points[2 * j + 1]
        if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
        j = i
    }
    return inside
}

/** Пошук регіону за точкою на мапі. Останні в списку (м. Київ) мають пріоритет — вони намальовані зверху. */
fun UkraineMapGeometry.regionAt(x: Float, y: Float): RegionShape? =
    regions.lastOrNull { pointInPolygon(x, y, it.points) }
