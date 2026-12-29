package com.happypuppy.taximeter

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.happypuppy.taximeter.data.preferences.AppPreferences
import com.happypuppy.taximeter.domain.models.LocationPermissionAction
import com.happypuppy.taximeter.domain.models.LocationPermissionLevel
import com.happypuppy.taximeter.domain.models.TripStatus
import com.happypuppy.taximeter.domain.models.resolveLocationPermissionAction
import com.happypuppy.taximeter.presentation.navigation.TaxiMeterNavHost
import com.happypuppy.taximeter.presentation.viewmodels.TaxiMeterViewModel
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appPreferences: AppPreferences

    // Same instance TaxiMeterScreen gets from hiltViewModel(): both are scoped to this activity.
    private val viewModel: TaxiMeterViewModel by viewModels()

    /** True while the system dialog is up, so onResume does not report a not-yet-answered denial. */
    private var awaitingPermissionResult = false
    /** Request POST_NOTIFICATIONS at most once per Activity session; denial never blocks a trip. */
    private var requestedNotificationPermission = false

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            awaitingPermissionResult = false
            reportLocationPermissionState()
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Trip continues regardless of notification grant; the foreground service stays alive.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (savedInstanceState == null &&
            currentLocationPermissionLevel() == LocationPermissionLevel.NONE &&
            !appPreferences.hasRequestedLocationPermission
        ) {
            requestLocationPermission()
        }
        setContent {
            TaxiMeterTheme {
                val mainUiState by viewModel.uiState.collectAsStateWithLifecycle()
                val isTripActive = mainUiState.tripStatus == TripStatus.IN_PROGRESS ||
                    mainUiState.tripStatus == TripStatus.RECOVERED

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    TaxiMeterNavHost(
                        isTripActive = isTripActive,
                        ratesDataVersion = mainUiState.ratesDataVersion,
                        ratesVerifiedOn = mainUiState.ratesVerifiedOn,
                        onRequestLocationPermission = ::handleLocationPermissionCta,
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                        modifier = Modifier
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                    )
                }
            }
        }
    }

    // Picks up a grant or revoke made in system settings while the app was in the background.
    override fun onResume() {
        super.onResume()
        if (!awaitingPermissionResult) {
            reportLocationPermissionState()
        }
    }

    private fun reportLocationPermissionState() {
        val level = currentLocationPermissionLevel()
        val action = currentLocationPermissionAction(level)
        viewModel.onLocationPermissionResult(level = level, action = action)
    }

    private fun handleLocationPermissionCta() {
        val level = currentLocationPermissionLevel()
        if (level == LocationPermissionLevel.FINE) {
            reportLocationPermissionState()
            return
        }
        when (currentLocationPermissionAction(level)) {
            LocationPermissionAction.REQUEST_PERMISSION -> requestLocationPermission()
            LocationPermissionAction.OPEN_APP_SETTINGS -> openAppSettings()
        }
    }

    private fun requestLocationPermission() {
        appPreferences.hasRequestedLocationPermission = true
        awaitingPermissionResult = true
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Unable to open app settings", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to open app settings", e)
        }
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

    private fun currentLocationPermissionLevel(): LocationPermissionLevel {
        val hasFine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFine) return LocationPermissionLevel.FINE

        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return if (hasCoarse) {
            LocationPermissionLevel.COARSE_ONLY
        } else {
            LocationPermissionLevel.NONE
        }
    }

    private fun currentLocationPermissionAction(
        level: LocationPermissionLevel
    ): LocationPermissionAction = resolveLocationPermissionAction(
        permissionLevel = level,
        hasRequestedPermission = appPreferences.hasRequestedLocationPermission,
        shouldShowFineRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ),
        shouldShowCoarseRationale = ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    )

    private companion object {
        const val TAG = "MainActivity"
    }
}
