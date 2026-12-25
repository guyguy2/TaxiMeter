package com.happypuppy.taximeter.domain.models

import org.junit.Assert.assertEquals
import org.junit.Test

class LocationPermissionActionTest {

    @Test
    fun `first launch before any request always returns REQUEST_PERMISSION`() {
        assertEquals(
            LocationPermissionAction.REQUEST_PERMISSION,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.NONE,
                hasRequestedPermission = false,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = false
            )
        )
        assertEquals(
            LocationPermissionAction.REQUEST_PERMISSION,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.COARSE_ONLY,
                hasRequestedPermission = false,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = false
            )
        )
    }

    @Test
    fun `denied once with rationale returns REQUEST_PERMISSION`() {
        assertEquals(
            LocationPermissionAction.REQUEST_PERMISSION,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.NONE,
                hasRequestedPermission = true,
                shouldShowFineRationale = true,
                shouldShowCoarseRationale = false
            )
        )
        assertEquals(
            LocationPermissionAction.REQUEST_PERMISSION,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.NONE,
                hasRequestedPermission = true,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = true
            )
        )
    }

    @Test
    fun `permanently denied with both rationales false returns OPEN_APP_SETTINGS`() {
        assertEquals(
            LocationPermissionAction.OPEN_APP_SETTINGS,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.NONE,
                hasRequestedPermission = true,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = false
            )
        )
    }

    @Test
    fun `coarse only with fine rationale true returns REQUEST_PERMISSION`() {
        assertEquals(
            LocationPermissionAction.REQUEST_PERMISSION,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.COARSE_ONLY,
                hasRequestedPermission = true,
                shouldShowFineRationale = true,
                shouldShowCoarseRationale = false
            )
        )
    }

    @Test
    fun `coarse only with fine rationale false after prior request returns OPEN_APP_SETTINGS`() {
        assertEquals(
            LocationPermissionAction.OPEN_APP_SETTINGS,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.COARSE_ONLY,
                hasRequestedPermission = true,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = true
            )
        )
    }

    @Test
    fun `fine permission returns REQUEST_PERMISSION`() {
        assertEquals(
            LocationPermissionAction.REQUEST_PERMISSION,
            resolveLocationPermissionAction(
                permissionLevel = LocationPermissionLevel.FINE,
                hasRequestedPermission = true,
                shouldShowFineRationale = false,
                shouldShowCoarseRationale = false
            )
        )
    }
}
