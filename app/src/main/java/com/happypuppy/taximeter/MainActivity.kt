package com.happypuppy.taximeter

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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

    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            awaitingPermissionResult = false
            viewModel.onLocationPermissionResult(results.values.any { it })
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
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    TaxiMeterScreen(
                        modifier = Modifier.padding(innerPadding),
                        onRequestLocationPermission = ::requestLocationPermission
                    )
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

    private fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }
}
