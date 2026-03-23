package com.dglab.coyotev3.data

import android.content.Context

class AppSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getFavoriteDevices(): Set<String> = prefs.getStringSet(KEY_FAVORITE_DEVICES, emptySet())?.toSet() ?: emptySet()

    fun setFavoriteDevices(addresses: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITE_DEVICES, addresses.toSet()).apply()
    }

    fun isAutoStartEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_START_ENABLED, false)

    fun setAutoStartEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_START_ENABLED, enabled).apply()
    }

    fun isOutputEnabled(): Boolean = prefs.getBoolean(KEY_OUTPUT_ENABLED, false)

    fun setOutputEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OUTPUT_ENABLED, enabled).apply()
    }

    fun isExternalIntentEnabled(): Boolean = prefs.getBoolean(KEY_EXTERNAL_INTENT_ENABLED, false)

    fun setExternalIntentEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXTERNAL_INTENT_ENABLED, enabled).apply()
    }

    fun isExternalWsEnabled(): Boolean = prefs.getBoolean(KEY_EXTERNAL_WS_ENABLED, false)

    fun setExternalWsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXTERNAL_WS_ENABLED, enabled).apply()
    }

    fun getExternalToken(): String? = prefs.getString(KEY_EXTERNAL_TOKEN, null)

    fun setExternalToken(token: String?) {
        prefs.edit().putString(KEY_EXTERNAL_TOKEN, token).apply()
    }

    fun getGlobalMaxA(): Int = prefs.getInt(KEY_GLOBAL_MAX_A, DEFAULT_GLOBAL_MAX)

    fun getGlobalMaxB(): Int = prefs.getInt(KEY_GLOBAL_MAX_B, DEFAULT_GLOBAL_MAX)

    fun setGlobalMax(maxA: Int, maxB: Int) {
        prefs.edit()
            .putInt(KEY_GLOBAL_MAX_A, maxA)
            .putInt(KEY_GLOBAL_MAX_B, maxB)
            .apply()
    }

    fun getFreqBalanceA(): Int = prefs.getInt(KEY_FREQ_BALANCE_A, DEFAULT_FREQ_BALANCE)

    fun getFreqBalanceB(): Int = prefs.getInt(KEY_FREQ_BALANCE_B, DEFAULT_FREQ_BALANCE)

    fun setFreqBalance(a: Int, b: Int) {
        prefs.edit()
            .putInt(KEY_FREQ_BALANCE_A, a)
            .putInt(KEY_FREQ_BALANCE_B, b)
            .apply()
    }

    fun getStrengthBalanceA(): Int = prefs.getInt(KEY_STRENGTH_BALANCE_A, DEFAULT_STRENGTH_BALANCE)

    fun getStrengthBalanceB(): Int = prefs.getInt(KEY_STRENGTH_BALANCE_B, DEFAULT_STRENGTH_BALANCE)

    fun setStrengthBalance(a: Int, b: Int) {
        prefs.edit()
            .putInt(KEY_STRENGTH_BALANCE_A, a)
            .putInt(KEY_STRENGTH_BALANCE_B, b)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "app_settings"
        private const val KEY_FAVORITE_DEVICES = "favorite_devices"
        private const val KEY_AUTO_START_ENABLED = "auto_start_enabled"
        private const val KEY_OUTPUT_ENABLED = "output_enabled"
        private const val KEY_EXTERNAL_INTENT_ENABLED = "external_intent_enabled"
        private const val KEY_EXTERNAL_WS_ENABLED = "external_ws_enabled"
        private const val KEY_EXTERNAL_TOKEN = "external_token"
        private const val KEY_GLOBAL_MAX_A = "global_max_a"
        private const val KEY_GLOBAL_MAX_B = "global_max_b"
        private const val KEY_FREQ_BALANCE_A = "freq_balance_a"
        private const val KEY_FREQ_BALANCE_B = "freq_balance_b"
        private const val KEY_STRENGTH_BALANCE_A = "strength_balance_a"
        private const val KEY_STRENGTH_BALANCE_B = "strength_balance_b"

        private const val DEFAULT_GLOBAL_MAX = 120
        private const val DEFAULT_FREQ_BALANCE = 160
        private const val DEFAULT_STRENGTH_BALANCE = 0
    }
}
