package ua.mptu.alertmap.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface AlertsApi {
    @GET("health")
    suspend fun health(): HealthDto

    @GET("api/v1/alerts")
    suspend fun alerts(): AlertsDto

    @POST("api/v1/risk")
    suspend fun risk(@Body body: RiskRequestDto): RiskDto
}

@Serializable
data class HealthDto(val status: String, val source: String, val version: String)

@Serializable
data class RegionAlertDto(
    val id: String,
    val name: String,
    val status: String,
    val since: String? = null,
)

@Serializable
data class AlertsDto(
    val source: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("active_count") val activeCount: Int,
    val regions: List<RegionAlertDto>,
)

@Serializable
data class RiskRequestDto(
    @SerialName("region_id") val regionId: String,
    @SerialName("model_version") val modelVersion: String = "v2",
)

@Serializable
data class RiskFactorDto(val code: String, val title: String, val weight: Double)

@Serializable
data class RiskDto(
    @SerialName("region_id") val regionId: String,
    @SerialName("region_name") val regionName: String,
    @SerialName("current_status") val currentStatus: String,
    @SerialName("risk_level") val riskLevel: String,
    val score: Double? = null,
    val factors: List<RiskFactorDto> = emptyList(),
    val recommendation: String,
    @SerialName("explanation_source") val explanationSource: String = "template",
    @SerialName("model_version") val modelVersion: String,
    @SerialName("data_age_sec") val dataAgeSec: Double = 0.0,
    @SerialName("generated_at") val generatedAt: String,
)
