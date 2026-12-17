package ua.mptu.alertmap

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ua.mptu.alertmap.di.AppContainer
import ua.mptu.alertmap.ui.history.HistoryScreen
import ua.mptu.alertmap.ui.history.HistoryViewModel
import ua.mptu.alertmap.ui.map.MapScreen
import ua.mptu.alertmap.ui.map.MapViewModel
import ua.mptu.alertmap.ui.region.RegionScreen
import ua.mptu.alertmap.ui.region.RegionViewModel
import ua.mptu.alertmap.ui.theme.AlertMapTheme
import ua.mptu.alertmap.worker.AlertCheckWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as AlertMapApp).container
        setContent {
            AlertMapTheme {
                RequestNotificationPermission()
                AppNavigation(container)
            }
        }
    }
}

@Composable
private fun RequestNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
private fun AppNavigation(c: AppContainer) {
    val nav = rememberNavController()
    val mapViewModel: MapViewModel = viewModel(factory = viewModelFactory {
        initializer { MapViewModel(c.getAlerts, c.checkMyRegion, c.userPrefs, onAlertEvent = c.notifier::notifyAlert) }
    })
    // Опитування кожні 30 с лише коли застосунок на екрані
    LifecycleStartEffect(mapViewModel) {
        mapViewModel.startPolling()
        onStopOrDispose { mapViewModel.stopPolling() }
    }

    NavHost(navController = nav, startDestination = "map") {
        composable("map") {
            MapScreen(
                viewModel = mapViewModel,
                geometry = c.mapGeometry,
                onRegionClick = { id -> nav.navigate("region/$id") },
                onHistoryClick = { nav.navigate("history") },
            )
        }
        composable("region/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            val name = c.mapGeometry.regions.firstOrNull { it.id == id }?.name ?: id
            val vm: RegionViewModel = viewModel(key = "region_$id", factory = viewModelFactory {
                initializer { RegionViewModel(id, name, c.getAlerts, c.assessRisk, c.userPrefs) }
            })
            val context = LocalContext.current
            RegionScreen(
                viewModel = vm,
                onBack = { nav.popBackStack() },
                onMineChanged = { mine ->
                    if (mine) AlertCheckWorker.schedule(context) else AlertCheckWorker.cancel(context)
                    mapViewModel.onMyRegionChanged()
                },
                onTestNotification = { regionName -> c.notifier.showTest(regionName) },
            )
        }
        composable("history") {
            val vm: HistoryViewModel = viewModel(factory = viewModelFactory {
                initializer { HistoryViewModel(c.historyRepository) }
            })
            HistoryScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}
