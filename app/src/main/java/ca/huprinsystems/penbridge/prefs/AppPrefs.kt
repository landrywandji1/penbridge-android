package ca.huprinsystems.penbridge.prefs

import android.content.Context
import android.content.SharedPreferences

/**
 * Thin wrapper over SharedPreferences for the handful of settings PenBridge persists:
 * the last paired PC (address + code), reconnect preference, and pen handling options.
 */
class AppPrefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("penbridge", Context.MODE_PRIVATE)

    var lastAddress: String
        get() = sp.getString(KEY_ADDR, "") ?: ""
        set(v) = sp.edit().putString(KEY_ADDR, v).apply()

    var lastCode: String
        get() = sp.getString(KEY_CODE, "") ?: ""
        set(v) = sp.edit().putString(KEY_CODE, v).apply()

    var lastPcName: String
        get() = sp.getString(KEY_PC, "") ?: ""
        set(v) = sp.edit().putString(KEY_PC, v).apply()

    var reconnectAutomatically: Boolean
        get() = sp.getBoolean(KEY_RECONNECT, true)
        set(v) = sp.edit().putBoolean(KEY_RECONNECT, v).apply()

    var palmRejection: Boolean
        get() = sp.getBoolean(KEY_PALM, true)
        set(v) = sp.edit().putBoolean(KEY_PALM, v).apply()

    /** Pressure response curve exponent (1.0 = linear). Stored as a float. */
    var pressureCurve: Float
        get() = sp.getFloat(KEY_CURVE, 1.0f)
        set(v) = sp.edit().putFloat(KEY_CURVE, v).apply()

    private companion object {
        const val KEY_ADDR = "last_address"
        const val KEY_CODE = "last_code"
        const val KEY_PC = "last_pc"
        const val KEY_RECONNECT = "reconnect_auto"
        const val KEY_PALM = "palm_rejection"
        const val KEY_CURVE = "pressure_curve"
    }
}
