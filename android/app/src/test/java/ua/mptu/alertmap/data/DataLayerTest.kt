package ua.mptu.alertmap.data

import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import ua.mptu.alertmap.core.AppError
import ua.mptu.alertmap.data.geo.parseMapGeometry
import ua.mptu.alertmap.data.geo.pointInPolygon
import ua.mptu.alertmap.data.geo.regionAt
import ua.mptu.alertmap.data.remote.AlertsDto
import ua.mptu.alertmap.data.remote.RegionAlertDto
import ua.mptu.alertmap.data.remote.toDomain
import ua.mptu.alertmap.data.repository.mapError
import ua.mptu.alertmap.domain.model.AlertStatus
import java.io.IOException
import java.time.Instant

class MapperTest {
    @Test
    fun alertsDto_mapsStatusesAndDates() {
        val dto = AlertsDto("ubilling", "2026-11-20T12:00:00.123456Z", 2, listOf(
            RegionAlertDto("UA-46", "Львівська область", "active", "2026-11-20T13:00:00+02:00"),
            RegionAlertDto("UA-12", "Дніпропетровська область", "partial"),
            RegionAlertDto("UA-07", "Волинська область", "something_new"),
        ))
        val o = dto.toDomain()
        assertEquals(AlertStatus.ACTIVE, o.regions[0].status)
        assertEquals(Instant.parse("2026-11-20T11:00:00Z"), o.regions[0].since)
        assertEquals(AlertStatus.PARTIAL, o.regions[1].status)
        assertEquals(AlertStatus.NONE, o.regions[2].status) // невідомий статус не ламає застосунок
    }

    @Test(expected = AppError.InvalidResponse::class)
    fun brokenDate_isInvalidResponse() {
        AlertsDto("x", "not-a-date", 0, emptyList()).toDomain()
    }

    @Test
    fun technicalErrors_areMappedToCategories() {
        fun http(code: Int) = HttpException(Response.error<Any>(code, "{}".toResponseBody()))
        assertTrue(mapError(http(503)) is AppError.SourceUnavailable)
        assertTrue(mapError(http(404)) is AppError.NotFound)
        assertTrue(mapError(http(500)) is AppError.Server)
        assertTrue(mapError(IOException("timeout")) is AppError.Network)
        assertTrue(mapError(IllegalStateException()) is AppError.Unknown)
    }
}

class MapGeometryTest {
    private val square = floatArrayOf(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)

    @Test
    fun pointInPolygon_works() {
        assertTrue(pointInPolygon(5f, 5f, square))
        assertFalse(pointInPolygon(15f, 5f, square))
    }

    @Test
    fun regionAt_prefersLastDrawn() {
        val json = """{"width":100,"height":50,"regions":[
            {"id":"UA-32","name":"Київська область","points":[0,0,50,0,50,50,0,50],"label":[25,25],"neighbors":[]},
            {"id":"UA-30","name":"м. Київ","points":[20,20,30,20,30,30,20,30],"label":[25,25],"neighbors":[]}]}"""
        val g = parseMapGeometry(json)
        assertEquals("UA-30", g.regionAt(25f, 25f)?.id)
        assertEquals("UA-32", g.regionAt(5f, 5f)?.id)
        assertNull(g.regionAt(90f, 10f))
    }
}
