package com.happypuppy.taximeter.domain.models

/** Granular Android 12+ location permission state reported by the host Activity. */
enum class LocationPermissionLevel {
    /** Neither fine nor coarse location is granted. */
    NONE,

    /** Only ACCESS_COARSE_LOCATION (Approximate) is granted; fixes >50m cannot measure distance. */
    COARSE_ONLY,

    /** ACCESS_FINE_LOCATION (Precise) is granted. */
    FINE
}

/** Action to take when the rider taps the location-permission banner CTA. */
enum class LocationPermissionAction {
    REQUEST_PERMISSION,
    OPEN_APP_SETTINGS
}

/**
 * Pure decision helper for the location-permission banner CTA. On Android 11+, after permanent
 * denial the runtime permission launcher returns false silently without showing a dialog, so we
 * fall back to App Settings instead of trapping the rider on a no-op button.
 */
fun resolveLocationPermissionAction(
    permissionLevel: LocationPermissionLevel,
    hasRequestedPermission: Boolean,
    shouldShowFineRationale: Boolean,
    shouldShowCoarseRationale: Boolean
): LocationPermissionAction {
    if (permissionLevel == LocationPermissionLevel.FINE) {
        return LocationPermissionAction.REQUEST_PERMISSION
    }
    if (!hasRequestedPermission) {
        return LocationPermissionAction.REQUEST_PERMISSION
    }
    val canShowDialog = when (permissionLevel) {
        LocationPermissionLevel.NONE -> shouldShowFineRationale || shouldShowCoarseRationale
        LocationPermissionLevel.COARSE_ONLY -> shouldShowFineRationale
        LocationPermissionLevel.FINE -> false
    }
    return if (canShowDialog) {
        LocationPermissionAction.REQUEST_PERMISSION
    } else {
        LocationPermissionAction.OPEN_APP_SETTINGS
    }
}
