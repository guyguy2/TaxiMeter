package com.happypuppy.taximeter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.presentation.rates.RatesEditorScreen
import com.happypuppy.taximeter.presentation.screens.TaxiMeterScreen
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // Same instance TaxiMeterScreen gets from hiltViewModel(): both are scoped to this activity.
    private val viewModel: TaxiMeterViewModel by viewModels()

    /** True while the system dialog is up, so onResume does not report a not-yet-answered denial. */
    private var awaitingPermissionResult = false
    /** Request POST_NOTIFICATIONS at most once per Activity session; denial never blocks a trip. */
    private var requestedNotificationPermission = false

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            awaitingPermissionResult = false
            viewModel.onLocationPermissionResult(hasLocationPermission())
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Trip continues regardless of notification grant; the foreground service stays alive.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null && !hasLocationPermission()) {
            requestLocationPermission()
        }
        setContent {
            TaxiMeterTheme {
                val mainUiState by viewModel.uiState.collectAsStateWithLifecycle()
                val isTripActive = mainUiState.tripStatus == TripStatus.IN_PROGRESS ||
                    mainUiState.tripStatus == TripStatus.RECOVERED
                var editingCityId by rememberSaveable { mutableStateOf<Int?>(null) }

                BackHandler(enabled = editingCityId != null) {
                    editingCityId = null
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    val targetCityId = editingCityId
                    if (targetCityId != null) {
                        RatesEditorScreen(
                            cityId = targetCityId,
                            isTripActive = isTripActive,
                            onBack = { editingCityId = null },
                            modifier = Modifier.padding(innerPadding)
                        )
                    } else {
                        TaxiMeterScreen(
                            modifier = Modifier.padding(innerPadding),
                            onRequestLocationPermission = ::requestLocationPermission,
                            onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                            onOpenRatesEditor = { cityId, _ ->
                                editingCityId = cityId
                            }
                        )
                    }
                }
            }
        }
    }

    // Picks up a grant or revoke made in system settings while the app was in the background.
    override fun onResume() {
        super.onResume()
        if (!awaitingPermissionResult) {
            viewModel.onLocationPermissionResult(hasLocationPermission())
        }
    }

    private fun requestLocationPermission() {
        awaitingPermissionResult = true
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (requestedNotificationPermission) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }
}
