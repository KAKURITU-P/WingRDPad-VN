package com.kakuritu.wingrdpad.vn

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * WingRDPad VN - ビジュアルノベル専用カスタムInputアプリ。
 * LG Wingセカンドスクリーン向けに、VN操作・マウス・設定の3モードを提供。
 */
class MainActivity : Activity() {

    private lateinit var statusText: TextView
    private lateinit var rootFrame: FrameLayout
    private lateinit var mainColumn: LinearLayout
    private lateinit var statusBar: LinearLayout
    private lateinit var contentArea: FrameLayout
    private lateinit var vnModeLayout: LinearLayout
    private lateinit var mousePadView: MousePadView
    private lateinit var settingsScreen: SettingsScreen

    private lateinit var btnSettings: Button
    private lateinit var btnSave: HoldProgressButton
    private lateinit var btnLoad: HoldProgressButton
    private lateinit var btnMouse: Button
    private lateinit var btnAuto: VnActionButton
    private lateinit var btnBacklog: BacklogButton
    private lateinit var btnForward: VnActionButton

    @Volatile private var mouseMode = false
    @Volatile private var settingsVisible = false
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        const val PREFS_KEY = "key_mappings"
        private const val PREFS_NAME = "settings"
        private const val TAG = "WingRDPad-VN/MainActivity"
        private const val REQUEST_IMPORT_JSON = 1001
    }

    private lateinit var padClient: PadClient
    private val actionMappings = mutableMapOf<KeyEntry.Action, ActionMapping>()

    // ==================== Lifecycle ====================

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        loadMappings()

        rootFrame = FrameLayout(this)

        mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        buildStatusBar()
        buildContentArea()

        settingsScreen = SettingsScreen(this).apply {
            visibility = View.GONE
            listener = object : SettingsScreen.Listener {
                override fun onDismiss() = setSettingsVisible(false)

                override fun onMappingChanged(action: KeyEntry.Action, mapping: ActionMapping) {
                    actionMappings[action] = mapping
                    saveMappings()
                    updateMappingLabels()
                }

                override fun onAllMappingsUpdated() {
                    actionMappings.clear()
                    actionMappings.putAll(settingsScreen.getAllMappings())
                    saveMappings()
                    updateMappingLabels()
                }

                override fun onExportJson(json: String) = showExportDialog(json)

                override fun onImportJsonRequested() = pickImportFile()
            }
            setAllMappings(actionMappings)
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
                statusText.text = when (state) {
                    PadClient.ConnectionState.CONNECTED -> getString(R.string.status_connected)
                    PadClient.ConnectionState.RETRYING -> getString(R.string.status_disconnected)
                    else -> getString(R.string.status_connecting)
                }
                statusText.setTextColor(color(
                    when (state) {
                        PadClient.ConnectionState.CONNECTED -> R.color.success
                        PadClient.ConnectionState.RETRYING -> R.color.error
                        else -> R.color.text_muted
                    }
                ))
            }
        })
        padClient.start()

        updateMappingLabels()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        if (::padClient.isInitialized) padClient.stop()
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

        statusText = TextView(this).apply {
            text = getString(R.string.status_connecting)
            textSize = 11f
            setTextColor(color(R.color.text_muted))
            maxLines = 1
            setPadding(dp(10), 0, dp(4), 0)
        }

        btnSettings = Button(this).apply {
            text = getString(R.string.btn_settings)
            styleKeyButton(this)
            setOnClickListener { setSettingsVisible(!settingsVisible) }
        }

        btnSave = HoldProgressButton(this).apply {
            label = getString(R.string.btn_save)
            labelTextSizeSp = 15f
            hint = getString(R.string.hold_hint)
            fillStartColor = color(R.color.btn_save_progress)
            fillEndColor = color(R.color.btn_save_progress_end)
            onComplete = { sendKeySequence(KeyEntry.Action.SAVE) }
        }

        btnLoad = HoldProgressButton(this).apply {
            label = getString(R.string.btn_load)
            labelTextSizeSp = 15f
            hint = getString(R.string.hold_hint)
            fillStartColor = color(R.color.btn_load_progress)
            fillEndColor = color(R.color.btn_load_progress_end)
            onComplete = { sendKeySequence(KeyEntry.Action.LOAD) }
        }

        btnMouse = Button(this).apply {
            text = getString(R.string.btn_mouse)
            styleKeyButton(this)
            setOnClickListener { setMouseMode(!mouseMode) }
        }

        statusBar.addView(statusText, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 0.32f
        ))
        statusBar.addView(btnSettings, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ))
        statusBar.addView(btnSave, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ).apply { marginStart = dp(3); marginEnd = dp(3); topMargin = dp(4); bottomMargin = dp(4) })
        statusBar.addView(btnLoad, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ).apply { marginStart = dp(3); marginEnd = dp(3); topMargin = dp(4); bottomMargin = dp(4) })
        statusBar.addView(btnMouse, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f
        ))

        mainColumn.addView(statusBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.18f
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

        btnAuto = VnActionButton(this).apply {
            label = getString(R.string.btn_auto)
            labelTextSizeSp = 26f
            accentColor = color(R.color.accent_auto)
            onTrigger = { sendKeySequence(KeyEntry.Action.AUTO) }
        }

        btnBacklog = BacklogButton(this).apply {
            label = getString(R.string.btn_backlog)
            labelTextSizeSp = 26f
            accentColor = color(R.color.accent_backlog)
            onTrigger = { sendKeySequence(KeyEntry.Action.BACKLOG) }
            onScroll = { dy -> padClient.send(EventJson.scroll(0, dy)) }
        }

        leftColumn.addView(btnAuto, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { setMargins(dp(5), dp(5), dp(3), dp(3)) })
        leftColumn.addView(btnBacklog, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { setMargins(dp(5), dp(3), dp(3), dp(5)) })

        btnForward = VnActionButton(this).apply {
            label = getString(R.string.btn_forward)
            labelTextSizeSp = 40f
            accentColor = color(R.color.accent_forward)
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
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.82f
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
    private fun sendKeySequence(action: KeyEntry.Action) {
        val mapping = actionMappings[action] ?: return
        val entries = mapping.entries.filterNot { it.isNone }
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
                val obj = org.json.JSONObject(json)
                for (action in KeyEntry.Action.values()) {
                    val actionObj = obj.optJSONObject(action.key())
                    actionMappings[action] = if (actionObj != null) {
                        ActionMapping.fromJson(actionObj)
                    } else {
                        ActionMapping.defaultFor(action)
                    }
                }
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
        val obj = org.json.JSONObject()
        for (action in KeyEntry.Action.values()) {
            val mapping = actionMappings[action] ?: ActionMapping.defaultFor(action)
            obj.put(action.key(), ActionMapping.toJson(mapping))
        }
        prefs.edit().putString(PREFS_KEY, obj.toString()).apply()
    }

    // ==================== JSON Export/Import ====================

    private fun showExportDialog(json: String) {
        AlertDialog.Builder(this)
            .setTitle("JSONエクスポート")
            .setPositiveButton("すべてコピー") { _, _ ->
                val clipboard =
                    getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val clip = android.content.ClipData.newPlainText(
                    "WingRDPad-VN Mappings", json
                )
                clipboard.setPrimaryClip(clip)
                Toast.makeText(this, "クリップボードにコピーしました", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("ファイル保存") { _, _ -> saveJsonToFile(json) }
            .setNegativeButton("キャンセル", null)
            .show()
    }

    private fun saveJsonToFile(json: String) {
        val file = exportToJsonFile(json)
        if (file != null) {
            Toast.makeText(this, "保存完了: ${file.name}", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "保存に失敗しました", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportToJsonFile(json: String): java.io.File? {
        return try {
            java.io.File(cacheDir, "wingrdpad_mappings_${System.currentTimeMillis()}.json")
                .apply { writeText(json) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to write export file", e)
            null
        }
    }

    private fun pickImportFile() {
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "application/json"
            addCategory(Intent.CATEGORY_OPENABLE)
        }.also { intent ->
            startActivityForResult(intent, REQUEST_IMPORT_JSON)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMPORT_JSON && resultCode == Activity.RESULT_OK) {
            val uri: Uri? = data?.data
            if (uri != null) {
                try {
                    val json = contentResolver.openInputStream(uri)?.use {
                        it.readBytes().decodeToString()
                    } ?: throw IllegalStateException("Could not read file")
                    if (settingsScreen.importFromJsonString(json)) {
                        actionMappings.clear()
                        actionMappings.putAll(settingsScreen.getAllMappings())
                        saveMappings()
                        updateMappingLabels()
                        Toast.makeText(this, "JSONを読み込みました", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "JSONの形式が不正です", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to import JSON", e)
                    Toast.makeText(this, "ファイル読み込み失敗: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // ==================== Helpers ====================

    private fun color(resId: Int): Int = ContextCompat.getColor(this, resId)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun dpF(value: Int): Float = value * resources.displayMetrics.density

    /** WingRDP Input 風のフラットなキー外観を適用する。 */
    private fun styleKeyButton(button: Button, textSizeSp: Float = 13f) {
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
