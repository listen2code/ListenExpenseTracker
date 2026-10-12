package com.listen.expensetracker.data.pref

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.listen.arch.data.pref.BaseDataStoreManager
import com.listen.arch.data.pref.archDataStore
import com.listen.expensetracker.core.i18n.AppLanguage
import com.listen.expensetracker.core.security.SecurityPreferences
import com.listen.expensetracker.data.engine.defaultCurrencySymbolForLanguage
import com.listen.expensetracker.data.model.CategoryBudgetConfig
import com.listen.uicomponent.theme.AccentColor
import com.listen.uicomponent.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * DataStore Preferences Manager specifically tailored for ListenExpenseTracker.
 * Inherits common system preferences from BaseDataStoreManager (language, theme, accent, auth)
 * and extends ledger-specific preferences (currency symbol, monthly budget, auto backup).
 */
class ExpenseDataStoreManager(context: Context) : BaseDataStoreManager(context.applicationContext) {

    private val appContext = context.applicationContext

    companion object {
        @Volatile
        private var instance: ExpenseDataStoreManager? = null

        fun getInstance(context: Context): ExpenseDataStoreManager {
            return instance ?: synchronized(this) {
                instance ?: ExpenseDataStoreManager(context.applicationContext).also { instance = it }
            }
        }

        /** 结算货币符号 (如 "￥", "$", "€") */
        val KEY_CURRENCY_SYMBOL = stringPreferencesKey("expense_currency_symbol")
        /** 每月全局预算总额 */
        val KEY_MONTHLY_BUDGET = doublePreferencesKey("expense_monthly_budget")
        /** 自定义资产账户列表的 JSON 序列化字符串 */
        val KEY_CUSTOM_ACCOUNTS = stringPreferencesKey("expense_custom_accounts")
        /** 是否开启 Google Drive 云端自动备份功能 */
        val KEY_AUTO_BACKUP_DRIVE = booleanPreferencesKey("expense_auto_backup_drive")
        /** 是否仅在 Wi-Fi 网络连接时执行自动云端备份 */
        val KEY_AUTO_BACKUP_WIFI_ONLY = booleanPreferencesKey("expense_auto_backup_wifi_only")
        /** 上次成功备份的数据哈希校验码 (用于云端备份静默脏检查与防抖) */
        val KEY_LAST_BACKUP_HASH = stringPreferencesKey("expense_last_backup_hash")
        /** 是否开启开发者/高级运维模式 */
        val KEY_DEVELOPER_MODE = booleanPreferencesKey("expense_developer_mode")
        /** 是否隐藏/遮罩金额明细 (全局防窥隐额模式) */
        val KEY_HIDE_BALANCE = booleanPreferencesKey("expense_hide_balance")
        /** 各分类预算占总预算的分配比例序列化字符串 (格式："cat1:0.3,cat2:0.2") */
        val KEY_CATEGORY_BUDGETS = stringPreferencesKey("expense_category_budgets")
        /** 是否开启生物识别 (指纹/面容) 或系统凭据应用安全锁 */
        val KEY_BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("expense_biometric_lock_enabled")
        /** 应用退入后台后自动锁定等待超时时间 (单位：秒，0 表示立即锁定) */
        val KEY_LOCK_TIMEOUT_SECONDS = intPreferencesKey("expense_lock_timeout_seconds")
        /** 是否在多任务最近应用预览列表中启用安全防窥保护遮罩 */
        val KEY_RECENT_APPS_SHIELD_ENABLED = booleanPreferencesKey("expense_recent_apps_shield_enabled")
        /** 是否开启手势/摇一摇快速隐藏金额防窥功能 */
        val KEY_SHAKE_TO_HIDE_BALANCE_ENABLED = booleanPreferencesKey("expense_shake_to_hide_balance_enabled")
        /** 是否开启 APM 性能与日志监控悬浮窗 */
        val KEY_APM_FLOATING_WINDOW_ENABLED = booleanPreferencesKey("expense_apm_floating_enabled")
        /** 深色模式下是否开启 AMOLED 纯黑背景节能模式 */
        val KEY_PURE_BLACK_DARK = booleanPreferencesKey("expense_pure_black_dark")
    }

    val preferencesFlow: Flow<ExpensePreferences> = appContext.archDataStore.data.map { prefs ->
        val lang = prefs[KEY_LANGUAGE] ?: "zh"
        AppLanguage.update(lang)
        ExpensePreferences(
            language = lang,
            themeMode = try {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: "SYSTEM")
            } catch (_: Exception) {
                ThemeMode.SYSTEM
            },
            accentColor = try {
                AccentColor.valueOf(prefs[KEY_ACCENT_COLOR] ?: "EMERALD")
            } catch (_: Exception) {
                AccentColor.EMERALD
            },
            currencySymbol = prefs[KEY_CURRENCY_SYMBOL] ?: defaultCurrencySymbolForLanguage(prefs[KEY_LANGUAGE] ?: "zh"),
            monthlyBudget = prefs[KEY_MONTHLY_BUDGET] ?: 5000.0,
            categoryBudgetRatios = parseCategoryRatios(prefs[KEY_CATEGORY_BUDGETS]),
            customAccounts = prefs[KEY_CUSTOM_ACCOUNTS] ?: "",
            autoBackupDrive = prefs[KEY_AUTO_BACKUP_DRIVE] ?: true,
            autoBackupWifiOnly = prefs[KEY_AUTO_BACKUP_WIFI_ONLY] ?: false,
            isDeveloperMode = prefs[KEY_DEVELOPER_MODE] ?: false,
            hideBalance = prefs[KEY_HIDE_BALANCE] ?: false,
            biometricLockEnabled = (prefs[KEY_BIOMETRIC_LOCK_ENABLED] ?: false).also {
                SecurityPreferences.setBiometricEnabled(appContext, it)
            },
            lockTimeoutSeconds = (prefs[KEY_LOCK_TIMEOUT_SECONDS] ?: 0).also {
                SecurityPreferences.setLockTimeoutSeconds(appContext, it)
            },
            recentAppsShieldEnabled = prefs[KEY_RECENT_APPS_SHIELD_ENABLED] ?: true,
            shakeToHideBalanceEnabled = prefs[KEY_SHAKE_TO_HIDE_BALANCE_ENABLED] ?: true,
            apmFloatingWindowEnabled = prefs[KEY_APM_FLOATING_WINDOW_ENABLED] ?: false,
            isPureBlackDark = prefs[KEY_PURE_BLACK_DARK] ?: false
        )
    }

    val currencySymbolFlow: Flow<String> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_CURRENCY_SYMBOL] ?: "￥"
    }

    val monthlyBudgetFlow: Flow<Double> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_MONTHLY_BUDGET] ?: 5000.0
    }

    val customAccountsFlow: Flow<String> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_CUSTOM_ACCOUNTS] ?: ""
    }

    val autoBackupDriveFlow: Flow<Boolean> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_AUTO_BACKUP_DRIVE] ?: true
    }

    val autoBackupWifiOnlyFlow: Flow<Boolean> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_AUTO_BACKUP_WIFI_ONLY] ?: false
    }

    val lastBackupHashFlow: Flow<String> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_LAST_BACKUP_HASH] ?: ""
    }

    val isDeveloperModeFlow: Flow<Boolean> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_DEVELOPER_MODE] ?: false
    }

    val hideBalanceFlow: Flow<Boolean> = appContext.archDataStore.data.map { prefs ->
        prefs[KEY_HIDE_BALANCE] ?: false
    }

    suspend fun setCurrencySymbol(symbol: String) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_CURRENCY_SYMBOL] = symbol }
    }

    suspend fun setMonthlyBudget(budget: Double) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_MONTHLY_BUDGET] = budget }
    }

    suspend fun setCustomAccountsJson(json: String) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_CUSTOM_ACCOUNTS] = json }
    }

    suspend fun setAutoBackupDrive(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_AUTO_BACKUP_DRIVE] = enabled }
    }

    suspend fun setAutoBackupWifiOnly(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_AUTO_BACKUP_WIFI_ONLY] = enabled }
    }

    suspend fun setLastBackupHash(hash: String) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_LAST_BACKUP_HASH] = hash }
    }

    suspend fun setDeveloperMode(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_DEVELOPER_MODE] = enabled }
    }

    suspend fun setHideBalance(hide: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_HIDE_BALANCE] = hide }
    }

    suspend fun toggleHideBalance() {
        appContext.archDataStore.edit { prefs ->
            val current = prefs[KEY_HIDE_BALANCE] ?: false
            prefs[KEY_HIDE_BALANCE] = !current
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        SecurityPreferences.setBiometricEnabled(appContext, enabled)
        appContext.archDataStore.edit { prefs -> prefs[KEY_BIOMETRIC_LOCK_ENABLED] = enabled }
    }

    suspend fun setLockTimeoutSeconds(seconds: Int) {
        SecurityPreferences.setLockTimeoutSeconds(appContext, seconds)
        appContext.archDataStore.edit { prefs -> prefs[KEY_LOCK_TIMEOUT_SECONDS] = seconds }
    }

    suspend fun setRecentAppsShieldEnabled(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_RECENT_APPS_SHIELD_ENABLED] = enabled }
    }

    suspend fun setShakeToHideBalanceEnabled(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_SHAKE_TO_HIDE_BALANCE_ENABLED] = enabled }
    }

    suspend fun setApmFloatingWindowEnabled(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_APM_FLOATING_WINDOW_ENABLED] = enabled }
    }

    suspend fun setPureBlackDark(enabled: Boolean) {
        appContext.archDataStore.edit { prefs -> prefs[KEY_PURE_BLACK_DARK] = enabled }
    }

    suspend fun setCategoryBudgetRatios(ratios: Map<String, Float>) {
        val serialized = ratios.entries.joinToString(",") { "${it.key}:${it.value}" }
        appContext.archDataStore.edit { prefs -> prefs[KEY_CATEGORY_BUDGETS] = serialized }
    }

    private fun parseCategoryRatios(raw: String?): Map<String, Float> {
        if (raw.isNullOrBlank()) return CategoryBudgetConfig.defaultRatios
        return try {
            raw.split(",").mapNotNull { part ->
                val kv = part.split(":")
                if (kv.size == 2) kv[0].trim() to (kv[1].trim().toFloatOrNull() ?: return@mapNotNull null) else null
            }.toMap().ifEmpty { CategoryBudgetConfig.defaultRatios }
        } catch (_: Exception) {
            CategoryBudgetConfig.defaultRatios
        }
    }
}
