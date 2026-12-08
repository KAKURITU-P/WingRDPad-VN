package com.kakuritu.wingrdpad.vn

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * WingRDPad VN - ビジュアルノベル専用カスタムInputアプリ。
 * LG Wingセカンドスクリーン向けに、VN操作・マウス・設定の3モードを提供。
 */
class MainActivity : Activity() {

    private lateinit var statusDot: ConnectionDot
    private lateinit var rootFrame: FrameLayout
    private lateinit var mainColumn: LinearLayout
    private lateinit var statusBar: LinearLayout
    private lateinit var contentArea: FrameLayout
    private lateinit var vnModeLayout: LinearLayout
    private lateinit var mousePadView: MousePadView
    private lateinit var settingsScreen: SettingsScreen

    private lateinit var btnPreset: Button
    private lateinit var btnSettings: Button
    private lateinit var btnSave: HoldProgressButton
    private lateinit var btnLoad: HoldProgressButton
    private lateinit var btnMouse: Button
    private lateinit var btnEsc: VnActionButton
    private lateinit var btnAuto: VnActionButton
    private lateinit var btnBacklog: BacklogButton
    private lateinit var btnForward: VnActionButton

    @Volatile private var mouseMode = false
    @Volatile private var settingsVisible = false
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val PREFS_KEY = "key_mappings"
        private const val PREFS_KEY_PRESETS = "key_presets"
        private const val PREFS_KEY_ACTIVE_PRESET = "active_preset"
        private const val PREFS_KEY_BUILTIN_SEEDED = "builtin_presets_seeded_v1"
        private const val PREFS_KEY_BUILTIN_VERSION = "builtin_presets_version"
        private const val PREFS_KEY_DISTRIBUTION_DEFAULT_VERSION = "distribution_default_version"
        private const val DEFAULT_PRESET_NAME = "既定"
        private const val PREFS_NAME = "settings"
        private const val TAG = "WingRDPad-VN/MainActivity"
        private const val REQUEST_IMPORT_JSON = 1001
        private const val REQUEST_EXPORT_JSON = 1002
    }

    private lateinit var padClient: PadClient
    private val actionMappings = mutableMapOf<KeyEntry.Action, ActionMapping>()
    private var pendingExportJson: String? = null

    /** 名前付きプリセット（登録順を保持する）。 */
    private val presets = LinkedHashMap<String, Map<KeyEntry.Action, ActionMapping>>()
    private var activePreset: String = DEFAULT_PRESET_NAME

    // ==================== Lifecycle ====================

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadMappings()
        loadPresets()

        rootFrame = FrameLayout(this)

        mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        buildStatusBar()
        buildPresetBar()
        buildContentArea()

        settingsScreen = SettingsScreen(this).apply {
            visibility = View.GONE
            listener = object : SettingsScreen.Listener {
                override fun onDismiss() = setSettingsVisible(false)

                override fun onMappingChanged(action: KeyEntry.Action, mapping: ActionMapping) {
                    actionMappings[action] = mapping
                    saveMappings()
                    saveActivePreset()
                    updateMappingLabels()
                }

                override fun onAllMappingsUpdated() {
                    actionMappings.clear()
                    actionMappings.putAll(settingsScreen.getAllMappings())
                    saveMappings()
                    saveActivePreset()
                    updateMappingLabels()
                }

                override fun onExportJsonRequested() = showExportDialog(exportSettingsJson())

                override fun onImportJsonRequested() = pickImportFile()

                override fun onPresetSelected(name: String) = selectPreset(name)

                override fun onPresetCreateRequested() = showCreatePresetDialog()

                override fun onPresetRenameRequested() = showRenamePresetDialog()

                override fun onPresetDeleteRequested() = confirmDeletePreset()
            }
            setAllMappings(actionMappings)
            setPresets(presets.keys.toList(), activePreset)
        }

        rootFrame.addView(mainColumn, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        rootFrame.addView(settingsScreen, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        setContentView(rootFrame)

        padClient = PadClient(this, onStateChange = { state ->
            Log.d(TAG, "Connection state changed: $state")
            runOnUiThread {
                statusDot.setState(
                    color(
                        when (state) {
                            PadClient.ConnectionState.CONNECTED -> R.color.success
                            PadClient.ConnectionState.RETRYING -> R.color.error
                            else -> R.color.text_hint
                        }
                    ),
                    when (state) {
                        PadClient.ConnectionState.CONNECTED -> getString(R.string.status_connected)
                        PadClient.ConnectionState.RETRYING -> getString(R.string.status_disconnected)
                        else -> getString(R.string.status_connecting)
                    },
                )
            }
        }, onConfig = { json -> applyConfig(json) })
        padClient.start()

        updateMappingLabels()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        if (::padClient.isInitialized) padClient.stop()
    }

    /** Applies language and touchpad settings received from WingRDP Display. */
    private fun applyConfig(json: String) {
        try {
            val event = org.json.JSONObject(json)
            if (event.optString("t") != "config") return
            val language = LocaleHelper.normalize(
                event.optString("uiLanguage", LocaleHelper.FOLLOW_SYSTEM)
            )
            val languageChanged = language != LocaleHelper.uiLanguage(this)
            LocaleHelper.setUiLanguage(this, language)

            val cursorSpeed = event.optDouble("cursorSpeed", 1.0).toFloat()
            val scrollSpeed = event.optDouble("scrollSpeed", 1.0).toFloat()
            val naturalScroll = event.optBoolean("naturalScroll", false)

            runOnUiThread {
                if (::mousePadView.isInitialized) {
                    mousePadView.sensitivity = cursorSpeed.coerceIn(0.5f, 3.0f)
                    mousePadView.scrollFactor = 1.5f * scrollSpeed.coerceIn(0.5f, 3.0f)
                    mousePadView.naturalScroll = naturalScroll
                }
                if (languageChanged) recreate()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse config: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (settingsVisible) {
            setSettingsVisible(false)
            return
        }
        if (mouseMode) {
            setMouseMode(false)
            return
        }
        super.onBackPressed()
    }

    // ==================== UI construction ====================

    private fun buildStatusBar() {
        statusBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(color(R.color.status_bar_bg))
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        statusDot = ConnectionDot(this).apply {
            setState(
                color(R.color.text_hint),
                getString(R.string.status_connecting),
            )
        }

        btnSettings = Button(this).apply {
            text = getString(R.string.btn_settings)
            styleKeyButton(this)
            setOnClickListener { setSettingsVisible(!settingsVisible) }
        }

        btnSave = HoldProgressButton(this).apply {
            label = getString(R.string.btn_save)
            labelTextSizeSp = 15f
            fillStartColor = color(R.color.btn_save_progress)
            fillEndColor = color(R.color.btn_save_progress_end)
            onComplete = { sendKeySequence(KeyEntry.Action.SAVE) }
        }

        btnLoad = HoldProgressButton(this).apply {
            label = getString(R.string.btn_load)
            labelTextSizeSp = 15f
            fillStartColor = color(R.color.btn_load_progress)
            fillEndColor = color(R.color.btn_load_progress_end)
            onComplete = { sendKeySequence(KeyEntry.Action.LOAD) }
        }

        btnMouse = Button(this).apply {
            text = getString(R.string.btn_mouse)
            styleKeyButton(this)
            setOnClickListener { setMouseMode(!mouseMode) }
        }

        val buttonParams = {
            LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
            ).apply {
                marginStart = dp(3)
                marginEnd = dp(3)
                topMargin = dp(4)
                bottomMargin = dp(4)
            }
        }
        statusBar.addView(statusDot, LinearLayout.LayoutParams(
            dp(32), ViewGroup.LayoutParams.MATCH_PARENT
        ))
        statusBar.addView(btnSettings, buttonParams())
        statusBar.addView(btnSave, buttonParams())
        statusBar.addView(btnLoad, buttonParams())
        statusBar.addView(btnMouse, buttonParams())

        mainColumn.addView(statusBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.14f
        ))
    }

    /** ステータスバーの下段にプリセット切替を配置する。 */
    private fun buildPresetBar() {
        val presetBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(color(R.color.status_bar_bg))
            gravity = android.view.Gravity.CENTER_VERTICAL
        }

        btnPreset = Button(this).apply {
            styleKeyButton(this, textSizeSp = 12f)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setOnClickListener { showPresetPicker() }
        }
        updatePresetButtonLabel()

        presetBar.addView(btnPreset, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ).apply { setMargins(dp(5), dp(3), dp(5), dp(3)) })

        mainColumn.addView(presetBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(34)
        ))
    }

    private fun buildContentArea() {
        contentArea = FrameLayout(this).apply {
            setBackgroundColor(color(R.color.content_bg))
        }

        vnModeLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val leftColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        btnEsc = VnActionButton(this).apply {
            label = getString(R.string.btn_esc)
            labelTextSizeSp = 18f
            onTrigger = { sendEsc() }
        }

        btnAuto = VnActionButton(this).apply {
            label = getString(R.string.btn_auto)
            labelTextSizeSp = 26f
            onTrigger = { sendKeySequence(KeyEntry.Action.AUTO) }
        }

        btnBacklog = BacklogButton(this).apply {
            label = getString(R.string.btn_backlog)
            labelTextSizeSp = 26f
            onTrigger = { sendKeySequence(KeyEntry.Action.BACKLOG) }
            onScroll = { dy -> padClient.send(EventJson.scroll(0, dy)) }
            onFlick = { up -> sendBacklogPageKey(up) }
        }

        // ESC とオートは縦幅を半分にし、バックログを残りの領域に広げる
        leftColumn.addView(btnEsc, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.5f
        ).apply { setMargins(dp(5), dp(5), dp(3), dp(2)) })
        leftColumn.addView(btnAuto, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.5f
        ).apply { setMargins(dp(5), dp(2), dp(3), dp(3)) })
        leftColumn.addView(btnBacklog, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { setMargins(dp(5), dp(3), dp(3), dp(5)) })

        btnForward = VnActionButton(this).apply {
            label = getString(R.string.btn_forward)
            labelTextSizeSp = 40f
            onTrigger = { sendKeySequence(KeyEntry.Action.FORWARD) }
        }

        vnModeLayout.addView(leftColumn, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 0.38f
        ))
        vnModeLayout.addView(btnForward, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 0.62f
        ).apply { setMargins(dp(3), dp(5), dp(5), dp(5)) })

        mousePadView = MousePadView(this).apply {
            visibility = View.GONE
            sensitivity = 1.5f
            scrollFactor = 1.5f
            naturalScroll = false
            listener = object : MousePadView.Listener {
                override fun onMove(dx: Int, dy: Int) {
                    padClient.send(EventJson.mouse(dx, dy))
                }

                override fun onTap(btn: String) {
                    padClient.send(EventJson.tap(btn))
                }

                override fun onButton(btn: String, down: Boolean) {
                    padClient.send(EventJson.button(btn, down))
                }

                override fun onScroll(dx: Int, dy: Int) {
                    padClient.send(EventJson.scroll(dx, dy))
                }
            }
        }

        contentArea.addView(vnModeLayout, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        contentArea.addView(mousePadView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        ))

        mainColumn.addView(contentArea, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.86f
        ))
    }

    private fun updateMappingLabels() {
        if (!::btnAuto.isInitialized) return
        btnAuto.mappingText = KeyCatalog.mappingSummary(
            this, actionMappings[KeyEntry.Action.AUTO]
        )
        btnBacklog.mappingText = KeyCatalog.mappingSummary(
            this, actionMappings[KeyEntry.Action.BACKLOG]
        )
        val backlogHasPageKey = actionMappings[KeyEntry.Action.BACKLOG]
            ?.entries
            ?.any { it.isExtended && (it.systemKeyCode == 0x49 || it.systemKeyCode == 0x51) }
            ?: false
        val sanobaPreset = builtinPresets()["サノバウィッチ"]
        val isSanobaAssignments = sanobaPreset != null &&
            KeyEntry.Action.values().all { actionMappings[it] == sanobaPreset[it] }
        btnBacklog.flickMode =
            isSanobaAssignments || activePreset in setOf("サノバウィッチ", "天神乱漫") || backlogHasPageKey
        btnForward.mappingText = KeyCatalog.mappingSummary(
            this, actionMappings[KeyEntry.Action.FORWARD]
        )
    }

    // ==================== Mode toggles ====================

    private fun setSettingsVisible(visible: Boolean) {
        settingsVisible = visible
        settingsScreen.visibility = if (visible) View.VISIBLE else View.GONE
        setToggleButtonActive(btnSettings, visible)
    }

    private fun setMouseMode(enabled: Boolean) {
        mouseMode = enabled
        vnModeLayout.visibility = if (enabled) View.GONE else View.VISIBLE
        mousePadView.visibility = if (enabled) View.VISIBLE else View.GONE
        setToggleButtonActive(btnMouse, enabled)
    }

    // ==================== Key sending ====================

    /**
     * アクションに割り当てられた入力シーケンスを送信する。
     *
     * 同時押しはプロトコル仕様に従い、
     * 修飾キー down → 通常キー down/up → 修飾キー up の順で送る。
     * 通常キーには修飾フラグを付けず、明示的な down/up で保持する。
     */
    /** バックログ内移動用の PageUp（上フリック）／PageDown（下フリック）を1回送る。 */
    private fun sendBacklogPageKey(up: Boolean) {
        val sc = if (up) 0x49 else 0x51 // PageUp / PageDown (E0 extended)
        padClient.send(EventJson.key(sc = sc, down = true, ext = true))
        padClient.send(EventJson.key(sc = sc, down = false, ext = true))
    }

    private fun sendKeySequence(action: KeyEntry.Action) {
        val mapping = actionMappings[action] ?: return
        // PageUp / PageDown はバックログ内移動（フリック用）として扱い、タップ送信には含めない
        val entries = mapping.entries
            .filterNot { it.isNone }
            .filterNot { entry ->
                action == KeyEntry.Action.BACKLOG && entry.isExtended &&
                    (entry.systemKeyCode == 0x49 || entry.systemKeyCode == 0x51)
            }
        if (entries.isEmpty()) return

        val modifiers = entries.filter { it.isModifier }
        val ordinary = entries.filterNot { it.isModifier }

        for (modifier in modifiers) {
            padClient.send(EventJson.key(
                sc = modifier.systemKeyCode,
                down = true,
                ext = modifier.isExtended,
            ))
        }

        if (ordinary.isEmpty()) {
            for (modifier in modifiers.asReversed()) {
                padClient.send(EventJson.key(
                    sc = modifier.systemKeyCode,
                    down = false,
                    ext = modifier.isExtended,
                ))
            }
            return
        }

        for (entry in ordinary) {
            when {
                entry.textKey != null -> {
                    val sc = KeyEntry.scanCodeForChar(entry.textKey[0])
                    if (sc > 0) {
                        padClient.send(EventJson.key(sc, down = true))
                        padClient.send(EventJson.key(sc, down = false))
                    }
                }
                entry.mouseAction != KeyEntry.MouseAction.NONE -> {
                    sendMouseAction(entry.mouseAction)
                }
                entry.systemKeyCode > 0 -> {
                    padClient.send(EventJson.key(
                        sc = entry.systemKeyCode,
                        down = true,
                        ext = entry.isExtended,
                    ))
                    padClient.send(EventJson.key(
                        sc = entry.systemKeyCode,
                        down = false,
                        ext = entry.isExtended,
                    ))
                }
            }
        }

        for (modifier in modifiers.asReversed()) {
            padClient.send(EventJson.key(
                sc = modifier.systemKeyCode,
                down = false,
                ext = modifier.isExtended,
            ))
        }
    }

    /** Esc キー（Set-1 スキャンコード 0x01）を単発送信する。 */
    private fun sendEsc() {
        padClient.send(EventJson.key(sc = 0x01, down = true))
        padClient.send(EventJson.key(sc = 0x01, down = false))
    }

    private fun sendMouseAction(action: KeyEntry.MouseAction) {
        when (action) {
            KeyEntry.MouseAction.LEFT_CLICK -> padClient.send(EventJson.tap("left"))
            KeyEntry.MouseAction.RIGHT_CLICK -> padClient.send(EventJson.tap("right"))
            KeyEntry.MouseAction.WHEEL_UP -> padClient.send(EventJson.scroll(0, 120))
            KeyEntry.MouseAction.WHEEL_DOWN -> padClient.send(EventJson.scroll(0, -120))
            KeyEntry.MouseAction.NONE -> Unit
        }
    }

    // ==================== Persistence ====================

    private fun loadMappings() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(PREFS_KEY, null)
        if (json != null) {
            try {
                actionMappings.putAll(parseMappings(org.json.JSONObject(json)))
                return
            } catch (_: Exception) {
                Log.w(TAG, "Failed to parse saved mappings; using defaults")
            }
        }
        for (action in KeyEntry.Action.values()) {
            actionMappings[action] = ActionMapping.defaultFor(action)
        }
    }

    private fun saveMappings() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(PREFS_KEY, mappingsToJson(actionMappings).toString()).apply()
    }

    private fun mappingsToJson(
        mappings: Map<KeyEntry.Action, ActionMapping>,
    ): org.json.JSONObject {
        val obj = org.json.JSONObject()
        for (action in KeyEntry.Action.values()) {
            val mapping = mappings[action] ?: ActionMapping.defaultFor(action)
            obj.put(action.key(), ActionMapping.toJson(mapping))
        }
        return obj
    }

    private fun parseMappings(obj: org.json.JSONObject): Map<KeyEntry.Action, ActionMapping> {
        val result = LinkedHashMap<KeyEntry.Action, ActionMapping>()
        for (action in KeyEntry.Action.values()) {
            val actionObj = obj.optJSONObject(action.key())
            result[action] = if (actionObj != null) {
                ActionMapping.fromJson(actionObj)
            } else {
                ActionMapping.defaultFor(action)
            }
        }
        return result
    }

    // ==================== Presets ====================

    /**
     * 保存済みプリセットを読み込み、選択中プリセットの割り当てを適用する。
     * 旧バージョン（プリセット未保存）は現在の割り当てを「既定」として登録する。
     */
    private fun loadPresets() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(PREFS_KEY_PRESETS, null)
        if (raw != null) {
            try {
                val obj = org.json.JSONObject(raw)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    val presetObj = obj.optJSONObject(name) ?: continue
                    presets[name] = parseMappings(presetObj)
                }
            } catch (_: Exception) {
                Log.w(TAG, "Failed to parse presets; using current mappings")
            }
        }
        val localizedDefault = getString(R.string.preset_default_label)
        var renamedFrom: String? = null
        if (!presets.containsKey(localizedDefault)) {
            val oldName = listOf(DEFAULT_PRESET_NAME, "Default")
                .distinct()
                .firstOrNull { it != localizedDefault && presets.containsKey(it) }
            if (oldName != null) {
                val rebuilt =
                    LinkedHashMap<String, Map<KeyEntry.Action, ActionMapping>>()
                for ((key, value) in presets) {
                    rebuilt[if (key == oldName) localizedDefault else key] = value
                }
                presets.clear()
                presets.putAll(rebuilt)
                renamedFrom = oldName
            }
        }
        if (presets.isEmpty()) {
            // 配布時の既定プリセットはサノバウィッチの内容にする（名前は既定/Defaultのまま）
            presets[localizedDefault] =
                builtinPresets()["サノバウィッチ"] ?: actionMappings.toMap()
        }
        seedBuiltinPresets(prefs)
        applyDistributionDefault(prefs, localizedDefault)
        val savedActiveRaw = prefs.getString(PREFS_KEY_ACTIVE_PRESET, null)
        val savedActive =
            if (savedActiveRaw != null && savedActiveRaw == renamedFrom) {
                localizedDefault
            } else {
                savedActiveRaw
            }
        activePreset = if (savedActive != null && presets.containsKey(savedActive)) {
            savedActive
        } else {
            presets.keys.first()
        }
        presets[activePreset]?.let {
            actionMappings.clear()
            actionMappings.putAll(it)
        }
        persistPresets()
        saveMappings()
        Log.d(TAG, "Loaded ${presets.size} preset(s); active=$activePreset")
    }

    /**
     * 作品名付きビルトインプリセットは配布しない。
     * 既存インストールに残っている未編集の作品名プリセットだけを取り除く
     * （既定プリセットの中身はサノバウィッチ参考の割り当てのまま）。
     */
    private fun seedBuiltinPresets(prefs: SharedPreferences) {
        val storedVersion = maxOf(
            prefs.getInt(PREFS_KEY_BUILTIN_VERSION, 0),
            if (prefs.getBoolean(PREFS_KEY_BUILTIN_SEEDED, false)) 1 else 0,
        )
        if (storedVersion >= 3) return
        if (storedVersion >= 1) {
            val singles = builtinPresets()
            val olds = oldBuiltinPresets()
            for ((name, single) in singles) {
                val current = presets[name] ?: continue
                if (current == single || current == olds[name]) {
                    presets.remove(name)
                }
            }
            if (activePreset in singles.keys && !presets.containsKey(activePreset)) {
                activePreset = presets.keys.firstOrNull() ?: activePreset
            }
        }
        prefs.edit()
            .putInt(PREFS_KEY_BUILTIN_VERSION, 3)
            .putBoolean(PREFS_KEY_BUILTIN_SEEDED, true)
            .apply()
    }

    /** 配布時の既定プリセットをサノバウィッチの内容にする（工場出荷時の既定値の場合のみ差し替え）。 */
    private fun applyDistributionDefault(prefs: SharedPreferences, localizedDefault: String) {
        if (prefs.getInt(PREFS_KEY_DISTRIBUTION_DEFAULT_VERSION, 0) >= 1) return
        val sanoba = builtinPresets()["サノバウィッチ"]
        if (sanoba != null) {
            val current = presets[localizedDefault]
            val factoryDefault =
                KeyEntry.Action.values().associateWith { ActionMapping.defaultFor(it) }
            if (current == null || current == factoryDefault) {
                presets[localizedDefault] = sanoba
            }
        }
        prefs.edit().putInt(PREFS_KEY_DISTRIBUTION_DEFAULT_VERSION, 1).apply()
    }

    private fun builtinPresets(): Map<String, Map<KeyEntry.Action, ActionMapping>> {
        fun text(value: String) = KeyEntry(textKey = value)
        fun system(sc: Int, ext: Boolean = false) =
            KeyEntry(systemKeyCode = sc, isExtended = ext)
        fun mouse(action: KeyEntry.MouseAction) = KeyEntry(mouseAction = action)
        fun mapping(vararg entries: KeyEntry) = ActionMapping(entries.toList())

        val enter = system(0x1C)
        val f1 = system(0x3B)
        val f4 = system(0x41)
        val leftClick = mouse(KeyEntry.MouseAction.LEFT_CLICK)
        val wheelUp = mouse(KeyEntry.MouseAction.WHEEL_UP)

        // 各アクションは代表キー1つだけにする（資料の「/」は両押しではなく選択肢）
        return linkedMapOf(
            "サノバウィッチ" to mapOf(
                KeyEntry.Action.SAVE to mapping(text("S")),
                KeyEntry.Action.LOAD to mapping(text("L")),
                KeyEntry.Action.AUTO to mapping(text("A")),
                KeyEntry.Action.BACKLOG to mapping(text("R")),
                KeyEntry.Action.FORWARD to mapping(enter),
            ),
            "天神乱漫" to mapOf(
                KeyEntry.Action.SAVE to mapping(text("S")),
                KeyEntry.Action.LOAD to mapping(text("L")),
                KeyEntry.Action.AUTO to mapping(text("A")),
                KeyEntry.Action.BACKLOG to mapping(text("R")),
                KeyEntry.Action.FORWARD to mapping(leftClick),
            ),
            "ティンクル☆くるせいだーす" to mapOf(
                KeyEntry.Action.SAVE to mapping(f1),
                KeyEntry.Action.LOAD to mapping(f4),
                KeyEntry.Action.AUTO to mapping(),
                KeyEntry.Action.BACKLOG to mapping(wheelUp),
                KeyEntry.Action.FORWARD to mapping(leftClick),
            ),
        )
    }

    /** V1.0.1 の複数キー割り当て（移行判定用に保持）。 */
    private fun oldBuiltinPresets(): Map<String, Map<KeyEntry.Action, ActionMapping>> {
        fun text(value: String) = KeyEntry(textKey = value)
        fun system(sc: Int, ext: Boolean = false) =
            KeyEntry(systemKeyCode = sc, isExtended = ext)
        fun mouse(action: KeyEntry.MouseAction) = KeyEntry(mouseAction = action)
        fun mapping(vararg entries: KeyEntry) = ActionMapping(entries.toList())

        val enter = system(0x1C)
        val space = system(0x39)
        val pageUp = system(0x49, ext = true)
        val f1 = system(0x3B)
        val f2 = system(0x3C)
        val f3 = system(0x3D)
        val f4 = system(0x41)
        val f5 = system(0x3F)
        val f6 = system(0x40)
        val leftClick = mouse(KeyEntry.MouseAction.LEFT_CLICK)
        val rightClick = mouse(KeyEntry.MouseAction.RIGHT_CLICK)
        val wheelUp = mouse(KeyEntry.MouseAction.WHEEL_UP)
        val wheelDown = mouse(KeyEntry.MouseAction.WHEEL_DOWN)

        return linkedMapOf(
            "サノバウィッチ" to mapOf(
                KeyEntry.Action.SAVE to mapping(text("S"), f2),
                KeyEntry.Action.LOAD to mapping(text("L"), f3),
                KeyEntry.Action.AUTO to mapping(text("A"), f6),
                KeyEntry.Action.BACKLOG to mapping(text("R"), f5, pageUp),
                KeyEntry.Action.FORWARD to mapping(enter, space),
            ),
            "天神乱漫" to mapOf(
                KeyEntry.Action.SAVE to mapping(text("S"), f2),
                KeyEntry.Action.LOAD to mapping(text("L"), f3),
                KeyEntry.Action.AUTO to mapping(text("A"), f6),
                KeyEntry.Action.BACKLOG to mapping(text("R"), f5, pageUp),
                KeyEntry.Action.FORWARD to mapping(leftClick),
            ),
            "ティンクル☆くるせいだーす" to mapOf(
                KeyEntry.Action.SAVE to mapping(f1, rightClick),
                KeyEntry.Action.LOAD to mapping(f4),
                KeyEntry.Action.AUTO to mapping(),
                KeyEntry.Action.BACKLOG to mapping(wheelUp),
                KeyEntry.Action.FORWARD to mapping(leftClick, wheelDown),
            ),
        )
    }

    /** プリセット一覧と選択中プリセット名を永続化する。 */
    private fun persistPresets() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val obj = org.json.JSONObject()
        for ((name, mappings) in presets) {
            obj.put(name, mappingsToJson(mappings))
        }
        prefs.edit()
            .putString(PREFS_KEY_PRESETS, obj.toString())
            .putString(PREFS_KEY_ACTIVE_PRESET, activePreset)
            .apply()
    }

    /** 現在の割り当てを選択中プリセットへ自動保存する。 */
    private fun saveActivePreset() {
        presets[activePreset] = actionMappings.toMap()
        persistPresets()
    }

    /** ステータスバーのプリセットボタンへ現在のプリセット名を表示する。 */
    private fun updatePresetButtonLabel() {
        if (!::btnPreset.isInitialized) return
        btnPreset.text = getString(R.string.settings_presets) + ": " + activePreset + " ▾"
        btnPreset.contentDescription =
            getString(R.string.settings_presets) + ": " + activePreset
    }

    /** プリセットをその場で切り替えるダイアログを表示する。 */
    private fun showPresetPicker() {
        val names = presets.keys.toList()
        if (names.isEmpty()) return
        val checked = names.indexOf(activePreset).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_presets)
            .setSingleChoiceItems(names.toTypedArray(), checked) { dialog, which ->
                selectPreset(names[which])
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun selectPreset(name: String) {
        val mappings = presets[name] ?: return
        if (name == activePreset) return
        activePreset = name
        actionMappings.clear()
        actionMappings.putAll(mappings)
        saveMappings()
        persistPresets()
        updateMappingLabels()
        updatePresetButtonLabel()
        settingsScreen.setAllMappings(actionMappings)
        settingsScreen.setPresets(presets.keys.toList(), activePreset)
        Toast.makeText(this, getString(R.string.preset_applied, name), Toast.LENGTH_SHORT).show()
    }

    private fun showCreatePresetDialog() {
        val input = EditText(this).apply {
            hint = getString(R.string.settings_preset_name_hint)
            setText(defaultPresetName())
            setSelection(text.length)
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_preset_new_title)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                when {
                    name.isEmpty() -> toast(getString(R.string.settings_preset_name_required))
                    presets.containsKey(name) -> toast(getString(R.string.settings_preset_name_exists))
                    else -> {
                        // 現在の割り当てを複製して新規プリセットにする
                        presets[name] = actionMappings.toMap()
                        activePreset = name
                        persistPresets()
                        saveMappings()
                        settingsScreen.setPresets(presets.keys.toList(), activePreset)
                        updatePresetButtonLabel()
                        toast(getString(R.string.settings_preset_created, name))
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showRenamePresetDialog() {
        val current = activePreset
        val input = EditText(this).apply {
            hint = getString(R.string.settings_preset_name_hint)
            setText(current)
            setSelection(text.length)
            setSingleLine()
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_preset_rename_title)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                when {
                    name.isEmpty() -> toast(getString(R.string.settings_preset_name_required))
                    name == current -> Unit
                    presets.containsKey(name) -> toast(getString(R.string.settings_preset_name_exists))
                    else -> {
                        // 登録順を保ったまま名前を差し替える
                        val rebuilt =
                            LinkedHashMap<String, Map<KeyEntry.Action, ActionMapping>>()
                        for ((key, value) in presets) {
                            rebuilt[if (key == current) name else key] = value
                        }
                        presets.clear()
                        presets.putAll(rebuilt)
                        activePreset = name
                        persistPresets()
                        settingsScreen.setPresets(presets.keys.toList(), activePreset)
                        updatePresetButtonLabel()
                        toast(getString(R.string.settings_preset_renamed))
                    }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmDeletePreset() {
        if (presets.size <= 1) {
            toast(getString(R.string.settings_preset_last))
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_preset_delete_title)
            .setMessage(getString(R.string.settings_preset_delete_confirm, activePreset))
            .setPositiveButton(R.string.settings_preset_delete) { _, _ -> deleteActivePreset() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun deleteActivePreset() {
        presets.remove(activePreset)
        activePreset = presets.keys.first()
        val mappings = presets[activePreset] ?: return
        actionMappings.clear()
        actionMappings.putAll(mappings)
        saveMappings()
        persistPresets()
        updateMappingLabels()
        settingsScreen.setAllMappings(actionMappings)
        settingsScreen.setPresets(presets.keys.toList(), activePreset)
        updatePresetButtonLabel()
        toast(getString(R.string.settings_preset_deleted))
    }

    /** 重複しない既定のプリセット名を生成する。 */
    private fun defaultPresetName(): String {
        var index = presets.size + 1
        var name: String
        do {
            name = getString(R.string.settings_preset_default_name, index)
            index++
        } while (presets.containsKey(name))
        return name
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // ==================== JSON Export/Import ====================

    /** プリセットを含む設定全体をエクスポート用 JSON に変換する。 */
    private fun exportSettingsJson(): String {
        // 編集中の割り当てを選択中プリセットへ反映してから書き出す
        presets[activePreset] = actionMappings.toMap()
        val presetsObj = org.json.JSONObject()
        for ((name, mappings) in presets) {
            presetsObj.put(name, mappingsToJson(mappings))
        }
        val root = org.json.JSONObject().apply {
            put("app", "WingRDPad-VN")
            put("version", 2)
            put("activePreset", activePreset)
            put("presets", presetsObj)
        }
        return root.toString(2)
    }

    private fun showExportDialog(json: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.export_title)
            .setPositiveButton(R.string.export_copy_all) { _, _ ->
                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val clip = android.content.ClipData.newPlainText(
                    "WingRDPad-VN Settings", json
                )
                clipboard.setPrimaryClip(clip)
                Toast.makeText(this, R.string.export_copied, Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton(R.string.export_save) { _, _ -> pickExportFile(json) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 保存先をユーザーに選ばせて JSON を書き出す。 */
    private fun pickExportFile(json: String) {
        pendingExportJson = json
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "wingrdpad-vn-settings.json")
        }.also { intent ->
            startActivityForResult(intent, REQUEST_EXPORT_JSON)
        }
    }

    private fun pickImportFile() {
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // .json を application/octet-stream で返すファイルアプリもあるため幅広く許可する
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/json", "text/plain", "application/octet-stream"),
            )
        }.also { intent ->
            startActivityForResult(intent, REQUEST_IMPORT_JSON)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_IMPORT_JSON -> {
                if (resultCode != Activity.RESULT_OK) return
                val uri: Uri = data?.data ?: return
                try {
                    val json = contentResolver.openInputStream(uri)?.use {
                        it.readBytes().decodeToString()
                    } ?: throw IllegalStateException("Could not read file")
                    if (importSettingsJson(json)) {
                        Toast.makeText(this, R.string.import_loaded, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, R.string.import_invalid, Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to import JSON", e)
                    Toast.makeText(this, getString(R.string.import_read_failed, e.message), Toast.LENGTH_LONG).show()
                }
            }
            REQUEST_EXPORT_JSON -> {
                val json = pendingExportJson
                pendingExportJson = null
                if (resultCode != Activity.RESULT_OK || json == null) return
                val uri: Uri = data?.data ?: return
                try {
                    contentResolver.openOutputStream(uri)?.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Could not open output file")
                    Toast.makeText(this, R.string.export_saved, Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to export JSON", e)
                    Toast.makeText(this, getString(R.string.export_save_failed, e.message), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /**
     * 設定 JSON を読み込む。
     *
     * 新形式（presets を含む）はプリセットごと置き換え、
     * 旧形式（アクション割り当てのフラットな JSON）は現在のプリセットへ適用する。
     */
    private fun importSettingsJson(json: String): Boolean {
        return try {
            val root = org.json.JSONObject(json)
            val presetsObj = root.optJSONObject("presets")
            if (presetsObj != null) {
                val loaded = LinkedHashMap<String, Map<KeyEntry.Action, ActionMapping>>()
                val names = presetsObj.keys()
                while (names.hasNext()) {
                    val rawName = names.next()
                    val name = rawName.trim()
                    val presetObj = presetsObj.optJSONObject(rawName) ?: continue
                    if (name.isEmpty()) continue
                    loaded[name] = parseMappingsValidated(presetObj) ?: return false
                }
                if (loaded.isEmpty()) return false
                val requested = root.optString("activePreset", "")
                val newActive =
                    if (loaded.containsKey(requested)) requested else loaded.keys.first()
                presets.clear()
                presets.putAll(loaded)
                activePreset = newActive
                actionMappings.clear()
                actionMappings.putAll(loaded.getValue(newActive))
            } else {
                val imported = parseMappingsValidated(root) ?: return false
                actionMappings.clear()
                actionMappings.putAll(imported)
                presets[activePreset] = actionMappings.toMap()
            }
            saveMappings()
            persistPresets()
            updateMappingLabels()
            updatePresetButtonLabel()
            settingsScreen.setAllMappings(actionMappings)
            settingsScreen.setPresets(presets.keys.toList(), activePreset)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse settings JSON", e)
            false
        }
    }

    /** 既知のアクションが1つ以上含まれる場合のみ割り当てを取り出す。 */
    private fun parseMappingsValidated(
        obj: org.json.JSONObject,
    ): Map<KeyEntry.Action, ActionMapping>? {
        var found = false
        val result = LinkedHashMap<KeyEntry.Action, ActionMapping>()
        for (action in KeyEntry.Action.values()) {
            val actionObj = obj.optJSONObject(action.key())
            if (actionObj != null) {
                found = true
                result[action] = ActionMapping.fromJson(actionObj)
            }
        }
        if (!found) return null
        for (action in KeyEntry.Action.values()) {
            if (result[action] == null) result[action] = ActionMapping.defaultFor(action)
        }
        return result
    }

    // ==================== Helpers ====================

    private fun color(resId: Int): Int = ContextCompat.getColor(this, resId)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun dpF(value: Int): Float = value * resources.displayMetrics.density

    /** WingRDP Input 風のフラットなキー外観を適用する。 */
    private fun styleKeyButton(button: Button, textSizeSp: Float = 15f) {
        button.isAllCaps = false
        button.textSize = textSizeSp
        button.setTextColor(color(R.color.key_text))
        button.minWidth = 0
        button.minHeight = 0
        button.stateListAnimator = null
        button.backgroundTintList = null
        button.setPadding(dp(6), dp(4), dp(6), dp(4))
        button.background = keyBackground(active = false)
    }

    private fun setToggleButtonActive(button: Button, active: Boolean) {
        button.background = keyBackground(active)
        button.setTextColor(color(R.color.key_text))
    }

    private fun keyBackground(active: Boolean): Drawable {
        val normalFill = color(if (active) R.color.toggle_on else R.color.key)
        val pressedFill = color(if (active) R.color.accent else R.color.key_pressed)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), keySurface(pressedFill))
            addState(intArrayOf(), keySurface(normalFill))
        }
    }

    private fun keySurface(fillColor: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = dpF(4)
            setStroke(dp(1), color(R.color.key_border))
        }
}
