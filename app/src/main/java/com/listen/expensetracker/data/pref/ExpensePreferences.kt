package com.listen.expensetracker.data.pref

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.listen.expensetracker.data.model.CategoryBudgetConfig
import com.listen.uicomponent.theme.AccentColor
import com.listen.uicomponent.theme.ThemeMode
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 偏好设置聚合数据类 (ExpensePreferences) 与观察委托扩展。
 *
 * 响应式配置聚合 (Reactive Preference Aggregation)：
 * 1. 传统做法：每个 ViewModel 分别监听 8 个独立 Flow，导致启动大量重复协程且代码冗长。
 * 2. 聚合模式：利用 DataStore 底层单一 `archDataStore.data` 流，通过一次映射为不可变的 [ExpensePreferences] 领域模型。
 * 3. 极简委托：通过 [observeExpensePreferences] 扩展函数，各 ViewModel 只需声明 1 个协程即可响应全量配置变更。
 */
data class ExpensePreferences(
    /** 应用当前语言代码 (如 "zh" 简体中文、"en" 英文、"ja" 日文) */
    val language: String = "zh",
    /** 主题模式 (浅色 LIGHT / 深色 DARK / 跟随系统 SYSTEM) */
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 主题强调色/品牌色 (如 EMERALD 翡翠绿、OCEAN_BLUE 海洋蓝等) */
    val accentColor: AccentColor = AccentColor.EMERALD,
    /** 当前结算货币符号 (如 "￥", "$", "€") */
    val currencySymbol: String = "￥",
    /** 每月全局预算总额 */
    val monthlyBudget: Double = 5000.0,
    /** 各分类预算占总预算的比例映射表 (分类ID -> 比例Float) */
    val categoryBudgetRatios: Map<String, Float> = CategoryBudgetConfig.defaultRatios,
    /** 自定义资产账户列表的 JSON 序列化字符串 */
    val customAccounts: String = "",
    /** 是否开启 Google Drive 云端自动备份功能 */
    val autoBackupDrive: Boolean = true,
    /** 是否仅在 Wi-Fi 网络连接时执行自动云端备份 */
    val autoBackupWifiOnly: Boolean = false,
    /** 是否开启开发者/运维模式 (开启后显示高级工具与 APM 调试入口) */
    val isDeveloperMode: Boolean = false,
    /** 是否隐藏/遮罩明细金额 (防窥模式) */
    val hideBalance: Boolean = false,
    /** 是否开启生物识别 (指纹/面容) 或系统凭据应用安全锁 */
    val biometricLockEnabled: Boolean = false,
    /** 应用退入后台后自动锁定等待超时时间 (单位：秒，0 表示切后台立即锁定) */
    val lockTimeoutSeconds: Int = 0,
    /** 是否在多任务最近应用预览列表中启用安全防窥保护遮罩 */
    val recentAppsShieldEnabled: Boolean = true,
    /** 是否开启手势/摇一摇快速隐藏金额遮罩功能 */
    val shakeToHideBalanceEnabled: Boolean = true,
    /** 是否开启 APM 性能与日志监控悬浮窗 */
    val apmFloatingWindowEnabled: Boolean = false,
    /** 深色模式下是否开启 AMOLED 纯黑背景节能模式 */
    val isPureBlackDark: Boolean = false
)

/**
 * ViewModel 统一偏好设置观察委托扩展。
 * 在 [viewModelScope] 中启动单一协程监听配置变更，避免在各 ViewModel 中编写重复的协程启动模板代码。
 */
fun ViewModel.observeExpensePreferences(
    prefManager: ExpenseDataStoreManager,
    onChanged: suspend (ExpensePreferences) -> Unit
) {
    viewModelScope.launch {
        prefManager.preferencesFlow.collectLatest { prefs ->
            onChanged(prefs)
        }
    }
}
