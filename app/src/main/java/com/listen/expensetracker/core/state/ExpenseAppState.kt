package com.listen.expensetracker.core.state

import android.app.Application
import android.content.Intent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.listen.expensetracker.data.pref.ExpenseDataStoreManager
import com.listen.expensetracker.features.transactions.viewmodel.TransactionsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Sealed definition of all Global App-Level Overlays (Modals, Floating Bubbles, HUDs).
 */
sealed interface AppOverlay {
    data object ApmInspector : AppOverlay
}

/**
 * 全局应用 UI 状态与导航持有者 (ExpenseAppState)。
 * 纯粹负责 UI 导航状态机 (当前 Tab、SnackbarHostState、意图管道与置顶事件流)。
 * 不再充当全量 ViewModel 容器，实现 Screen 与 ViewModel 生命周期对齐。
 */
class ExpenseAppState(
    val transactionsViewModel: TransactionsViewModel,
    val snackbarHostState: SnackbarHostState,
    private val prefManager: ExpenseDataStoreManager,
    private val coroutineScope: CoroutineScope
) {
    /**
     * 系统级意图管道 (Intent Channel)。
     * 用于捕获外部触发的行为（如：小组件点击、DeepLink 唤起）。
     */
    private val _intentChannel = Channel<Intent>(capacity = Channel.CONFLATED)
    val intentChannel = _intentChannel

    fun sendIntent(intent: Intent) {
        _intentChannel.trySend(intent)
    }

    /**
     * 首屏就绪标记。
     * 主要用于控制 Android 系统启动页 (SplashScreen) 的保持时间。
     */
    var isInitialReady by mutableStateOf(false)
        private set

    fun markReady() {
        if (!isInitialReady) isInitialReady = true
    }

    /**
     * 手势/摇一摇切换全局防窥余额遮罩。
     * 在 DataStore 事务中原子化反转当前状态，无缝广播至全应用。
     */
    fun toggleHideBalance() {
        coroutineScope.launch {
            prefManager.toggleHideBalance()
        }
    }

    /**
     * 等待首屏基础数据 (DataStore 偏好设置) 加载完成并标记应用状态就绪。
     *
     * 【可靠性与原理分析】：
     * 1. 绝对可靠：Jetpack DataStore 的 Flow 保证在冷启动时，只要完成首次磁盘读取，就会立即发射首个元素。
     *    Kotlin 的 [first] 挂起函数会安全等待这第一次发射，并在拿到数据后瞬间解除挂起，绝不会死锁或永久挂起。
     * 2. 防卡死兜底：相比于监听复杂的 ViewModel MVI 状态（如等待数据库计算），DataStore 的读取通常在 10-30ms 内完成。
     *    即便磁盘读取异常，DataStore 内部也会捕获并返回默认配置对象，确保 SplashScreen 永远能顺畅消退。
     * 3. 彻底解耦：去除了对 TransactionsViewModel 的强依赖，实现了启动控制与业务逻辑的解耦。
     */
    suspend fun awaitInitialDataReady() {
        prefManager.preferencesFlow.first()
        markReady()
    }

    /**
     * 【当前活跃 Tab】
     * 驱动 MainApp 渲染对应界面的单一事实来源。
     */
    var currentTab by mutableStateOf(NavTab.TRANSACTIONS)
        internal set

    /**
     * 最后的业务上下文 Tab（用于保持导航连贯性）。
     */
    internal var lastTimeTab: NavTab = NavTab.TRANSACTIONS

    /**
     * 待触发检查更新的版本号（从 DeepLink 传入后在进入设置页时消费）。
     */
    var targetUpdateVersion by mutableStateOf<String?>(null)

    /**
     * 当前活跃的月份偏移量（默认 0 表示当前月）。
     */
    var activeMonthOffset by mutableIntStateOf(0)

    /**
     * 当前活跃的年份偏移量（默认 0 表示当前年）。
     */
    var activeYearOffset by mutableIntStateOf(0)

    /**
     * 切换底部导航 Tab。
     */
    fun switchTab(tab: NavTab) {
        if (tab != currentTab) {
            if (tab != NavTab.SETTINGS) lastTimeTab = tab
            currentTab = tab
        }
    }

    /**
     * 全局覆盖物状态。
     */
    var activeOverlay by mutableStateOf<AppOverlay?>(null)
        private set

    fun openOverlay(overlay: AppOverlay) { activeOverlay = overlay }
    fun dismissOverlay() { activeOverlay = null }

    /**
     * 回到顶部事件流。
     * 当用户双击底部 Tab 时触发，各 Screen 的 Effects 通过监听 scrollToTopEvents 独立响应 UI 滚动。
     */
    private val _scrollToTopEvents = MutableSharedFlow<NavTab>(replay = 0, extraBufferCapacity = 1)
    val scrollToTopEvents = _scrollToTopEvents.asSharedFlow()

    fun triggerScrollToTop(tab: NavTab) {
        _scrollToTopEvents.tryEmit(tab)
    }
}

/**
 * 在 Composable 函数中创建并记住整个应用的全局状态实例。
 */
@Composable
fun rememberExpenseAppState(
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    coroutineScope: CoroutineScope = rememberCoroutineScope()
): ExpenseAppState {
    val app = LocalContext.current.applicationContext as Application
    val prefManager = remember { ExpenseDataStoreManager.getInstance(app) }
    val transactionsViewModel: TransactionsViewModel = viewModel(factory = TransactionsViewModel.Factory(app))

    return remember(transactionsViewModel, snackbarHostState, prefManager, coroutineScope) {
        ExpenseAppState(transactionsViewModel, snackbarHostState, prefManager, coroutineScope)
    }
}
