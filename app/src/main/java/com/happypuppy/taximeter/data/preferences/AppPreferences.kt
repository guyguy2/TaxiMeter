package com.happypuppy.taximeter.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Small key-value preferences for dataset version, initial city selection, disclaimer ack, screen awake, and sound effects. */
interface AppPreferences {
    var appliedRatesDataVersion: Int
    var hasSelectedInitialCity: Boolean
    var hasAcknowledgedDisclaimer: Boolean
    var hasRequestedLocationPermission: Boolean
    var keepScreenOn: Boolean
    var soundEffectsEnabled: Boolean
}

@Singleton
class SharedPrefsAppPreferences @Inject constructor(
    @ApplicationContext context: Context
) : AppPreferences {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override var appliedRatesDataVersion: Int
        get() = prefs.getInt(KEY_RATES_DATA_VERSION, 0)
        set(value) {
            prefs.edit { putInt(KEY_RATES_DATA_VERSION, value) }
        }

    override var hasSelectedInitialCity: Boolean
        get() = prefs.getBoolean(KEY_INITIAL_CITY_SELECTED, false)
        set(value) {
            prefs.edit { putBoolean(KEY_INITIAL_CITY_SELECTED, value) }
        }

    override var hasAcknowledgedDisclaimer: Boolean
        get() = prefs.getBoolean(KEY_DISCLAIMER_ACK, false)
        set(value) {
            prefs.edit { putBoolean(KEY_DISCLAIMER_ACK, value) }
        }

    override var hasRequestedLocationPermission: Boolean
        get() = prefs.getBoolean(KEY_HAS_REQUESTED_LOCATION_PERMISSION, false)
        set(value) {
            prefs.edit { putBoolean(KEY_HAS_REQUESTED_LOCATION_PERMISSION, value) }
        }

    override var keepScreenOn: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SCREEN_ON, false)
        set(value) {
            prefs.edit { putBoolean(KEY_KEEP_SCREEN_ON, value) }
        }

    override var soundEffectsEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_EFFECTS_ENABLED, false)
        set(value) {
            prefs.edit { putBoolean(KEY_SOUND_EFFECTS_ENABLED, value) }
        }

    private companion object {
        const val PREFS_NAME = "taximeter_prefs"
        const val KEY_RATES_DATA_VERSION = "applied_rates_data_version"
        const val KEY_INITIAL_CITY_SELECTED = "has_selected_initial_city"
        const val KEY_DISCLAIMER_ACK = "has_acknowledged_disclaimer"
        const val KEY_HAS_REQUESTED_LOCATION_PERMISSION = "has_requested_location_permission"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_SOUND_EFFECTS_ENABLED = "sound_effects_enabled"
    }
}
