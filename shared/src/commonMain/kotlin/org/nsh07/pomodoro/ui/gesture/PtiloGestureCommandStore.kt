package org.nsh07.pomodoro.ui.gesture

import dev.gestureengine.compose.GestureActivationMode
import dev.gestureengine.core.BuiltInGestureTemplates
import dev.gestureengine.core.ClosureRequirement
import dev.gestureengine.core.GestureCommandBinding
import dev.gestureengine.core.GestureEngineCodec
import dev.gestureengine.core.GestureEngineConfig
import dev.gestureengine.core.GestureStroke
import dev.gestureengine.core.GestureTemplate
import dev.gestureengine.core.OrientationMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem

/**
 * Built-in Ptilo actions bindable to any built-in or user-recorded stroke gesture.
 */
enum class PtiloGestureAction(
    val actionId: String,
    val label: String,
    val description: String,
) {
    BOOKMARK_CURRENT(
        actionId = "ptilo.bookmark_current",
        label = "收藏当前作品",
        description = "切换当前选中或预览作品的收藏状态",
    ),
    SCROLL_TO_TOP(
        actionId = "ptilo.scroll_to_top",
        label = "回到顶部",
        description = "平滑滚动当前前台列表回到顶部",
    ),
    WATCH_LATER_CURRENT(
        actionId = "ptilo.watch_later_current",
        label = "稍后再看",
        description = "将当前选中或预览作品加入/移出稍后再看",
    ),
    NAVIGATE_BACK(
        actionId = "ptilo.navigate_back",
        label = "返回上一级",
        description = "关闭当前浮层、详情或返回上一个页面",
    ),
    KEEP_CURRENT(
        actionId = "ptilo.keep_current",
        label = "留存当前作品",
        description = "切换当前选中或预览作品的本地留存（Keep）状态",
    ),
    REFRESH_CURRENT(
        actionId = "ptilo.refresh_current",
        label = "刷新当前页面",
        description = "重新加载当前所在页面的作品列表",
    ),
    OPEN_SEARCH(
        actionId = "ptilo.open_search",
        label = "打开搜索",
        description = "快速跳转到搜索页",
    ),
    OPEN_SETTINGS(
        actionId = "ptilo.open_settings",
        label = "打开设置",
        description = "快速跳转到 Ptilo 设置",
    );

    companion object {
        fun fromActionId(id: String): PtiloGestureAction? = entries.firstOrNull { it.actionId == id }
    }
}

/**
 * User-selectable activation preset mapped to [GestureActivationMode].
 */
@Serializable
enum class PtiloGestureActivationPreset(
    val title: String,
    val subtitle: String,
) {
    CROSS_PLATFORM_DEFAULT(
        title = "智能跨平台（推荐）",
        subtitle = "桌面右键拖拽 / Alt+左键拖拽 · 触屏长按 220ms 后绘制",
    ),
    SECONDARY_MOUSE_ONLY(
        title = "仅鼠标右键拖拽",
        subtitle = "短按仍正常弹出右键菜单，拖拽触发手势",
    ),
    ALT_LEFT_DRAG(
        title = "Alt / Option + 左键拖拽",
        subtitle = "适合 MacBook 触控板，无需右键拖拽",
    ),
    LONG_PRESS_DRAG(
        title = "触屏长按后绘制",
        subtitle = "按住 220ms 震动反馈后直接划出手势，不干扰滚动",
    );

    fun toActivationMode(): GestureActivationMode = when (this) {
        CROSS_PLATFORM_DEFAULT -> GestureActivationMode.CrossPlatformDefault
        SECONDARY_MOUSE_ONLY -> GestureActivationMode.SecondaryMouseDrag
        ALT_LEFT_DRAG -> GestureActivationMode.AltPrimaryDrag
        LONG_PRESS_DRAG -> GestureActivationMode.LongPressThenDrag(220L)
    }
}

@Serializable
data class PtiloGesturePreferences(
    val enabled: Boolean = true,
    val showLiveHud: Boolean = true,
    val activationPreset: PtiloGestureActivationPreset = PtiloGestureActivationPreset.CROSS_PLATFORM_DEFAULT,
    val engineConfig: GestureEngineConfig = defaultGestureEngineConfig(),
)

fun defaultGestureEngineConfig(): GestureEngineConfig = GestureEngineConfig(
    minScoreThreshold = 0.78f,
    bindings = listOf(
        GestureCommandBinding(
            id = "default_circle_bookmark",
            gestureId = BuiltInGestureTemplates.ID_CIRCLE_CW,
            actionId = PtiloGestureAction.BOOKMARK_CURRENT.actionId,
            label = PtiloGestureAction.BOOKMARK_CURRENT.label,
        ),
        GestureCommandBinding(
            id = "default_chevron_right_top",
            gestureId = BuiltInGestureTemplates.ID_CHEVRON_RIGHT,
            actionId = PtiloGestureAction.SCROLL_TO_TOP.actionId,
            label = PtiloGestureAction.SCROLL_TO_TOP.label,
        ),
        GestureCommandBinding(
            id = "default_v_watch_later",
            gestureId = BuiltInGestureTemplates.ID_V_DOWN,
            actionId = PtiloGestureAction.WATCH_LATER_CURRENT.actionId,
            label = PtiloGestureAction.WATCH_LATER_CURRENT.label,
        ),
        GestureCommandBinding(
            id = "default_swipe_left_back",
            gestureId = BuiltInGestureTemplates.ID_SWIPE_LEFT,
            actionId = PtiloGestureAction.NAVIGATE_BACK.actionId,
            label = PtiloGestureAction.NAVIGATE_BACK.label,
        ),
        GestureCommandBinding(
            id = "default_circle_ccw_keep",
            gestureId = BuiltInGestureTemplates.ID_CIRCLE_CCW,
            actionId = PtiloGestureAction.KEEP_CURRENT.actionId,
            label = PtiloGestureAction.KEEP_CURRENT.label,
        ),
        GestureCommandBinding(
            id = "default_check_refresh",
            gestureId = BuiltInGestureTemplates.ID_CHECK,
            actionId = PtiloGestureAction.REFRESH_CURRENT.actionId,
            label = PtiloGestureAction.REFRESH_CURRENT.label,
        ),
        GestureCommandBinding(
            id = "default_l_search",
            gestureId = BuiltInGestureTemplates.ID_L_DOWN_RIGHT,
            actionId = PtiloGestureAction.OPEN_SEARCH.actionId,
            label = PtiloGestureAction.OPEN_SEARCH.label,
        ),
        GestureCommandBinding(
            id = "default_z_settings",
            gestureId = BuiltInGestureTemplates.ID_Z_SHAPE,
            actionId = PtiloGestureAction.OPEN_SETTINGS.actionId,
            label = PtiloGestureAction.OPEN_SETTINGS.label,
        ),
    ),
)

/**
 * Reactive, cross-platform persistence store for Ptilo's Gesture Command preferences,
 * custom templates, and gesture-to-action bindings.
 */
object PtiloGestureCommandStore {
    private const val FILE_NAME = "gesture_commands.json"

    private val _state = MutableStateFlow(loadPersisted())
    val state: StateFlow<PtiloGesturePreferences> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) = update { it.copy(enabled = enabled) }

    fun setShowLiveHud(show: Boolean) = update { it.copy(showLiveHud = show) }

    fun setActivationPreset(preset: PtiloGestureActivationPreset) = update {
        it.copy(activationPreset = preset)
    }

    fun rebindGesture(gestureId: String, action: PtiloGestureAction?) = update { current ->
        val filtered = current.engineConfig.bindings.filterNot {
            it.gestureId == gestureId && it.scope == GestureCommandBinding.SCOPE_GLOBAL
        }
        val nextBindings = if (action == null) {
            filtered
        } else {
            filtered + GestureCommandBinding(
                id = "bind_${gestureId}_${action.actionId}",
                gestureId = gestureId,
                actionId = action.actionId,
                scope = GestureCommandBinding.SCOPE_GLOBAL,
                label = action.label,
            )
        }
        current.copy(engineConfig = current.engineConfig.copy(bindings = nextBindings))
    }

    fun saveCustomTemplate(
        name: String,
        symbol: String,
        stroke: GestureStroke,
        orientationSensitive: Boolean,
        bindAction: PtiloGestureAction?,
    ): GestureTemplate {
        val cleanName = name.trim().ifEmpty { "自定义手势" }
        val cleanSymbol = symbol.trim().ifEmpty { "✦" }
        val id = "custom.${currentTimeMillis()}"
        val template = GestureTemplate(
            id = id,
            displayName = cleanName,
            symbol = cleanSymbol,
            stroke = stroke,
            orientationMode = if (orientationSensitive) OrientationMode.Sensitive(28f) else OrientationMode.Invariant,
            closureRequirement = ClosureRequirement.Any,
            isBuiltIn = false,
        )
        update { current ->
            val nextTemplates = current.engineConfig.customTemplates + template
            val nextBindings = if (bindAction != null) {
                current.engineConfig.bindings + GestureCommandBinding(
                    id = "bind_${id}_${bindAction.actionId}",
                    gestureId = id,
                    actionId = bindAction.actionId,
                    scope = GestureCommandBinding.SCOPE_GLOBAL,
                    label = bindAction.label,
                )
            } else {
                current.engineConfig.bindings
            }
            current.copy(
                engineConfig = current.engineConfig.copy(
                    customTemplates = nextTemplates,
                    bindings = nextBindings,
                ),
            )
        }
        return template
    }

    fun deleteCustomTemplate(templateId: String) = update { current ->
        current.copy(
            engineConfig = current.engineConfig.copy(
                customTemplates = current.engineConfig.customTemplates.filterNot { it.id == templateId },
                bindings = current.engineConfig.bindings.filterNot { it.gestureId == templateId },
            ),
        )
    }

    fun resetDefaults() = update {
        PtiloGesturePreferences(
            enabled = it.enabled,
            showLiveHud = it.showLiveHud,
            activationPreset = it.activationPreset,
            engineConfig = defaultGestureEngineConfig(),
        )
    }

    fun exportJson(): String =
        GestureEngineCodec.json.encodeToString(PtiloGesturePreferences.serializer(), _state.value)

    fun importJson(raw: String): Boolean {
        val decoded = runCatching {
            GestureEngineCodec.json.decodeFromString(PtiloGesturePreferences.serializer(), raw)
        }.getOrNull() ?: return false
        _state.value = decoded
        persist(decoded)
        return true
    }

    fun reloadFromDisk() {
        _state.value = loadPersisted()
    }

    private fun update(transform: (PtiloGesturePreferences) -> PtiloGesturePreferences) {
        val next = transform(_state.value)
        _state.value = next
        persist(next)
    }

    private fun configPath(): String {
        val fs = defaultPlatformFileSystem()
        val dir = fs.ensureDirectory(fs.defaultConfigDir())
        return fs.joinPath(dir, FILE_NAME)
    }

    private fun loadPersisted(): PtiloGesturePreferences {
        return runCatching {
            val fs = defaultPlatformFileSystem()
            val path = configPath()
            if (!fs.exists(path)) return PtiloGesturePreferences()
            GestureEngineCodec.json.decodeFromString(PtiloGesturePreferences.serializer(), fs.readText(path))
        }.getOrElse { PtiloGesturePreferences() }
    }

    private fun persist(prefs: PtiloGesturePreferences) {
        runCatching {
            val fs = defaultPlatformFileSystem()
            val raw = GestureEngineCodec.json.encodeToString(PtiloGesturePreferences.serializer(), prefs)
            fs.writeText(configPath(), raw)
        }
    }
}
