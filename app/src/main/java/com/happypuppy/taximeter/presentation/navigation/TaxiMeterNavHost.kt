package com.happypuppy.taximeter.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.happypuppy.taximeter.presentation.about.AboutScreen
import com.happypuppy.taximeter.presentation.history.HistoryScreen
import com.happypuppy.taximeter.presentation.history.TripDetailScreen
import com.happypuppy.taximeter.presentation.rates.RatesEditorScreen
import com.happypuppy.taximeter.presentation.screens.TaxiMeterScreen

object TaxiMeterRoutes {
    const val METER = "meter"
    const val HISTORY = "history"
    const val TRIP_DETAIL = "trip_detail/{tripId}"
    const val RATES = "rates/{cityId}"
    const val ABOUT = "about"

    const val ARG_TRIP_ID = "tripId"
    const val ARG_CITY_ID = "cityId"
    const val NEW_CITY_ID = -1

    fun tripDetail(tripId: Int): String = "trip_detail/$tripId"
    fun rates(cityId: Int): String = "rates/$cityId"
}

@Composable
fun TaxiMeterNavHost(
    isTripActive: Boolean,
    ratesDataVersion: Int?,
    ratesVerifiedOn: String?,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    NavHost(
        navController = navController,
        startDestination = TaxiMeterRoutes.METER,
        modifier = modifier
    ) {
        composable(TaxiMeterRoutes.METER) {
            TaxiMeterScreen(
                onRequestLocationPermission = onRequestLocationPermission,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenRatesEditor = { cityId, _ ->
                    navController.navigate(TaxiMeterRoutes.rates(cityId))
                },
                onOpenHistory = {
                    navController.navigate(TaxiMeterRoutes.HISTORY)
                },
                onOpenAbout = {
                    navController.navigate(TaxiMeterRoutes.ABOUT)
                }
            )
        }

        composable(TaxiMeterRoutes.HISTORY) {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onTripClick = { tripId ->
                    navController.navigate(TaxiMeterRoutes.tripDetail(tripId))
                }
            )
        }

        composable(
            route = TaxiMeterRoutes.TRIP_DETAIL,
            arguments = listOf(navArgument(TaxiMeterRoutes.ARG_TRIP_ID) { type = NavType.IntType })
        ) { backStackEntry ->
            val tripId = backStackEntry.arguments?.getInt(TaxiMeterRoutes.ARG_TRIP_ID) ?: return@composable
            TripDetailScreen(
                tripId = tripId,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = TaxiMeterRoutes.RATES,
            arguments = listOf(navArgument(TaxiMeterRoutes.ARG_CITY_ID) { type = NavType.IntType })
        ) { backStackEntry ->
            val cityId = backStackEntry.arguments?.getInt(TaxiMeterRoutes.ARG_CITY_ID) ?: return@composable
            RatesEditorScreen(
                cityId = cityId,
                isTripActive = isTripActive,
                onBack = { navController.popBackStack() }
            )
        }

        composable(TaxiMeterRoutes.ABOUT) {
            AboutScreen(
                ratesDataVersion = ratesDataVersion,
                ratesVerifiedOn = ratesVerifiedOn,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
