package ua.mptu.alertmap.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ua.mptu.alertmap.domain.model.AlertStatus
import ua.mptu.alertmap.domain.repository.UserPrefs

class SharedPrefsUserPrefs(context: Context) : UserPrefs {
    private val prefs = context.getSharedPreferences("alert_map_prefs", Context.MODE_PRIVATE)
    private val _myRegion = MutableStateFlow(prefs.getString(KEY_MY_REGION, null))
    override val myRegionId: StateFlow<String?> = _myRegion.asStateFlow()

    override fun setMyRegion(id: String?) {
        prefs.edit().putString(KEY_MY_REGION, id).apply()
        _myRegion.value = id
    }

    override fun lastKnownStatus(regionId: String): AlertStatus? =
        prefs.getString("$KEY_LAST_STATUS$regionId", null)?.let { runCatching { AlertStatus.valueOf(it) }.getOrNull() }

    override fun saveLastKnownStatus(regionId: String, status: AlertStatus) {
        prefs.edit().putString("$KEY_LAST_STATUS$regionId", status.name).apply()
    }

    private companion object {
        const val KEY_MY_REGION = "my_region"
        const val KEY_LAST_STATUS = "last_status_"
    }
}
