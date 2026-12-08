package com.kakuritu.wingrdpad.vn

import android.app.AlertDialog
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Spanned
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject

/**
 * キー割り当て設定画面（フルスクリーンオーバーレイ）。
 *
 * 各アクションに最大 3 スロット。各スロットは
 * 「A-Z / 0-9 の 1 文字」または「システムキー」のどちらか一方。
 */
class SettingsScreen @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    interface Listener {
        fun onDismiss()
        fun onMappingChanged(action: KeyEntry.Action, mapping: ActionMapping)
        fun onAllMappingsUpdated()
        fun onExportJson(json: String)
        fun onImportJsonRequested()
        fun onPresetSelected(name: String)
        fun onPresetCreateRequested()
        fun onPresetRenameRequested()
        fun onPresetDeleteRequested()
    }

    private class SlotViews(
        val editText: EditText,
        val spinner: Spinner,
    ) {
        var updating = false
        var initialized = false
    }

    var listener: Listener? = null

    private val actionMappings = mutableMapOf<KeyEntry.Action, ActionMapping>()
    private val slotViews = mutableMapOf<KeyEntry.Action, MutableList<SlotViews>>()
    private val systemOptions = KeyCatalog.systemOptions(context)
    private val textModeIndex = 1
    private val spinnerLabels: List<String> = listOf(
        systemOptions.first().label,
        context.getString(R.string.key_type_text),
    ) + systemOptions.drop(1).map { it.label }
    private val density = resources.displayMetrics.density

    private lateinit var presetSpinner: Spinner
    private var presetNames: List<String> = emptyList()
    private var activePresetName: String = ""
    private var presetUpdating = false

    private val cardColor = ContextCompat.getColor(context, R.color.surface)
    private val borderColor = ContextCompat.getColor(context, R.color.border)

    init {
        isClickable = true
        setBackgroundColor(ContextCompat.getColor(context, R.color.settings_bg))
        setOnClickListener { /* consume touches so they never reach the VN controls */ }
        buildUi()
    }

    // ===== 公開 API =====

    /** 初期マッピングを設定（初回表示用）。 */
    fun setActionMapping(action: KeyEntry.Action, mapping: ActionMapping) {
        actionMappings[action] = mapping
        populateAction(action, mapping)
    }

    /** 全マッピングを一括設定（インポート/リセット後）。 */
    fun setAllMappings(mappings: Map<KeyEntry.Action, ActionMapping>) {
        actionMappings.clear()
        actionMappings.putAll(mappings)
        refreshUI()
    }

    /** 現在の全マッピングを取得。 */
    fun getAllMappings(): Map<KeyEntry.Action, ActionMapping> = actionMappings.toMap()

    /** 現在のマッピングで UI を再描画。 */
    fun refreshUI() {
        for (action in KeyEntry.Action.values()) {
            populateAction(action, actionMappings[action] ?: ActionMapping.defaultFor(action))
        }
    }

    /** プリセット一覧と選択中プリセットを反映する。 */
    fun setPresets(names: List<String>, active: String) {
        if (!::presetSpinner.isInitialized) return
        presetUpdating = true
        try {
            presetNames = names
            activePresetName = active
            presetSpinner.adapter = stringAdapter(names)
            val index = names.indexOf(active).coerceAtLeast(0)
            presetSpinner.setSelection(index, false)
        } finally {
            presetUpdating = false
        }
    }

    /** 全マッピングを JSON 文字列にエクスポート。 */
    fun exportToJsonString(): String {
        val obj = JSONObject()
        for (action in KeyEntry.Action.values()) {
            val mapping = actionMappings[action] ?: ActionMapping.defaultFor(action)
            obj.put(action.key(), ActionMapping.toJson(mapping))
        }
        return obj.toString(2)
    }

    /** JSON 文字列からインポート。成功時は UI と MainActivity を更新する。 */
    fun importFromJsonString(json: String): Boolean {
        return try {
            val root = JSONObject(json)
            val imported = mutableMapOf<KeyEntry.Action, ActionMapping>()
            for (action in KeyEntry.Action.values()) {
                val actionObj = root.optJSONObject(action.key())
                imported[action] = if (actionObj != null) {
                    ActionMapping.fromJson(actionObj)
                } else {
                    ActionMapping.defaultFor(action)
                }
            }
            actionMappings.clear()
            actionMappings.putAll(imported)
            refreshUI()
            listener?.onAllMappingsUpdated()
            true
        } catch (_: Exception) {
            false
        }
    }

    // ===== UI 構築 =====

    private fun buildUi() {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        header.addView(TextView(context).apply {
            text = context.getString(R.string.settings_title)
            textSize = 20f
            setTextColor(ContextCompat.getColor(context, R.color.text_strong))
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        header.addView(primaryButton(context.getString(R.string.settings_close)) {
            listener?.onDismiss()
        })
        root.addView(header)

        root.addView(TextView(context).apply {
            text = context.getString(R.string.settings_hint)
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_hint))
            setPadding(0, dp(6), 0, dp(8))
        })

        val scroll = ScrollView(context)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        content.addView(buildPresetCard(), LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        val buttonRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        buttonRow.addView(makeSmallButton(context.getString(R.string.settings_export)) {
            listener?.onExportJson(exportToJsonString())
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(4)
        })
        buttonRow.addView(makeSmallButton(context.getString(R.string.settings_import)) {
            listener?.onImportJsonRequested()
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        })
        buttonRow.addView(makeSmallButton(context.getString(R.string.settings_reset)) {
            confirmReset()
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4)
        })
        content.addView(buttonRow, LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(8) })

        for (action in KeyEntry.Action.values()) {
            content.addView(buildActionCard(action), LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) })
        }

        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f
        ))
        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** プリセットの選択・新規・名前変更・削除。 */
    private fun buildPresetCard(): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = boxBackground(cardColor)
        }

        card.addView(TextView(context).apply {
            text = context.getString(R.string.settings_presets)
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.label))
            setPadding(0, 0, 0, dp(4))
        })

        presetSpinner = Spinner(context, Spinner.MODE_DROPDOWN).apply {
            adapter = stringAdapter(emptyList())
            background = boxBackground()
            setPadding(dp(10), dp(8), dp(24), dp(8))
            minimumHeight = dp(44)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parentView: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long,
                ) {
                    if (presetUpdating) return
                    val name = presetNames.getOrNull(position) ?: return
                    if (name == activePresetName) return
                    activePresetName = name
                    listener?.onPresetSelected(name)
                }

                override fun onNothingSelected(parentView: AdapterView<*>?) {}
            }
        }
        card.addView(presetSpinner, LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        ))

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        buttons.addView(makeSmallButton(context.getString(R.string.settings_preset_new)) {
            listener?.onPresetCreateRequested()
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(4)
        })
        buttons.addView(makeSmallButton(context.getString(R.string.settings_preset_rename)) {
            listener?.onPresetRenameRequested()
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        })
        buttons.addView(makeSmallButton(context.getString(R.string.settings_preset_delete)) {
            listener?.onPresetDeleteRequested()
        }, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4)
        })
        card.addView(buttons)

        card.addView(TextView(context).apply {
            text = context.getString(R.string.settings_preset_hint)
            textSize = 11f
            setTextColor(ContextCompat.getColor(context, R.color.text_hint))
            setPadding(0, dp(6), 0, 0)
        })

        return card
    }

    /** WingRDP 標準のセカンダリボタン。 */
    private fun makeSmallButton(label: String, action: () -> Unit): Button =
        Button(context).apply {
            text = label
            textSize = 13f
            isAllCaps = false
            setTextColor(ContextCompat.getColor(context, R.color.text_strong))
            setBackgroundColor(ContextCompat.getColor(context, R.color.button))
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            backgroundTintList = null
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setOnClickListener { action() }
        }

    /** WingRDP 標準のプライマリボタン（アクセント塗り）。 */
    private fun primaryButton(label: String, action: () -> Unit): Button =
        Button(context).apply {
            text = label
            textSize = 14f
            isAllCaps = false
            setTextColor(ContextCompat.getColor(context, R.color.key_text))
            setBackgroundColor(ContextCompat.getColor(context, R.color.key_modifier_on))
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            backgroundTintList = null
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnClickListener { action() }
        }

    private fun buildActionCard(action: KeyEntry.Action): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = boxBackground(cardColor)
        }

        card.addView(TextView(context).apply {
            text = actionLabel(action)
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.label))
            setPadding(0, 0, 0, dp(4))
        })

        val slots = mutableListOf<SlotViews>()
        for (index in 0 until ActionMapping.MAX_SLOTS) {
            slots.add(buildSlotRow(card, action, index))
        }
        slotViews[action] = slots
        return card
    }

    private fun buildSlotRow(
        parent: LinearLayout,
        action: KeyEntry.Action,
        slotIndex: Int,
    ): SlotViews {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(3), 0, dp(3))
        }

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        row.addView(TextView(context).apply {
            text = "S${slotIndex + 1}"
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.text_hint))
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(dp(34), LayoutParams.WRAP_CONTENT))

        val spinner = Spinner(context, Spinner.MODE_DROPDOWN).apply {
            adapter = stringAdapter(spinnerLabels)
            background = boxBackground()
            setPadding(dp(10), dp(8), dp(24), dp(8))
            minimumHeight = dp(44)
            setSelection(0, false)
        }
        row.addView(spinner, LinearLayout.LayoutParams(
            0, LayoutParams.WRAP_CONTENT, 1f
        ))
        container.addView(row)

        val editText = EditText(context).apply {
            isSingleLine = true
            maxLines = 1
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(1), AlphaNumericFilter())
            textSize = 15f
            setTextColor(ContextCompat.getColor(context, R.color.text_strong))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_hint))
            hint = context.getString(R.string.settings_text_hint)
            gravity = Gravity.CENTER
            background = boxBackground()
            setPadding(dp(10), dp(8), dp(10), dp(8))
            imeOptions = EditorInfo.IME_ACTION_DONE
            visibility = View.GONE
        }
        container.addView(editText, LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT
        ).apply {
            marginStart = dp(34)
            topMargin = dp(4)
        })

        parent.addView(container)

        val slot = SlotViews(editText, spinner)

        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (slot.updating) return
                val raw = s?.toString().orEmpty()
                if (raw.isEmpty()) {
                    // 文字BOXは開いたまま「なし」として保存する
                    selectSpinner(slot, textModeIndex)
                    setTextInputVisible(slot, true)
                    applyEntry(action, slotIndex, KeyEntry())
                    return
                }
                val c = raw.first()
                if (!c.isLetterOrDigit() || c.code >= 128) {
                    slot.updating = true
                    editText.setText("")
                    slot.updating = false
                    applyEntry(action, slotIndex, KeyEntry())
                    return
                }
                val upper = c.uppercaseChar()
                if (raw != upper.toString()) {
                    slot.updating = true
                    editText.setText(upper.toString())
                    editText.setSelection(editText.text.length)
                    slot.updating = false
                }
                selectSpinner(slot, textModeIndex)
                setTextInputVisible(slot, true)
                applyEntry(action, slotIndex, KeyEntry(textKey = upper.toString()))
            }
        })

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parentView: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long,
            ) {
                if (slot.updating) return
                // 初回レイアウト時の通知では、まだ populate 前なので何もしない
                if (!slot.initialized) return
                when {
                    position == textModeIndex -> {
                        setTextInputVisible(slot, true)
                        val current = currentEntry(action, slotIndex)
                        if (current.textKey == null) {
                            // 文字入力待ち。BOXに何か入るまで「なし」
                            clearEditText(slot)
                            applyEntry(action, slotIndex, KeyEntry())
                        }
                    }
                    position <= 0 -> {
                        clearEditText(slot)
                        setTextInputVisible(slot, false)
                        applyEntry(action, slotIndex, KeyEntry())
                    }
                    else -> {
                        clearEditText(slot)
                        setTextInputVisible(slot, false)
                        val option = systemOptions.getOrNull(position - 1)
                            ?: systemOptions.first()
                        applyEntry(action, slotIndex, entryFromOption(option))
                    }
                }
            }

            override fun onNothingSelected(parentView: AdapterView<*>?) {}
        }

        return slot
    }

    // ===== マッピング更新 =====

    private fun currentEntry(action: KeyEntry.Action, slotIndex: Int): KeyEntry =
        actionMappings[action]?.entries?.getOrNull(slotIndex) ?: KeyEntry()

    private fun clearEditText(slot: SlotViews) {
        if (slot.editText.text.isNullOrEmpty()) return
        val wasUpdating = slot.updating
        slot.updating = true
        slot.editText.setText("")
        slot.updating = wasUpdating
    }

    private fun selectSpinner(slot: SlotViews, position: Int) {
        if (slot.spinner.selectedItemPosition == position) return
        val wasUpdating = slot.updating
        slot.updating = true
        slot.spinner.setSelection(position, false)
        slot.updating = wasUpdating
    }

    private fun setTextInputVisible(
        slot: SlotViews,
        visible: Boolean,
    ) {
        slot.editText.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) {
            slot.editText.clearFocus()
            val token = slot.editText.windowToken
            if (token != null) {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE)
                    as? InputMethodManager
                imm?.hideSoftInputFromWindow(token, 0)
            }
        }
    }

    private fun applyEntry(action: KeyEntry.Action, slotIndex: Int, entry: KeyEntry) {
        val current = actionMappings[action] ?: ActionMapping()
        val entries = current.entries.toMutableList()
        while (entries.size <= slotIndex) entries.add(KeyEntry())
        if (entries[slotIndex] == entry) return
        entries[slotIndex] = entry
        val mapping = ActionMapping(entries.take(ActionMapping.MAX_SLOTS))
        actionMappings[action] = mapping
        listener?.onMappingChanged(action, mapping)
    }

    private fun populateAction(action: KeyEntry.Action, mapping: ActionMapping) {
        for (index in 0 until ActionMapping.MAX_SLOTS) {
            val entry = mapping.entries.getOrNull(index) ?: KeyEntry()
            populateSlot(action, index, entry)
        }
    }

    private fun populateSlot(action: KeyEntry.Action, slotIndex: Int, entry: KeyEntry) {
        val slot = slotViews[action]?.getOrNull(slotIndex) ?: return
        slot.updating = true
        try {
            if (entry.textKey != null) {
                setTextInputVisible(slot, true)
                slot.editText.setText(entry.textKey)
                slot.editText.setSelection(slot.editText.text.length)
                slot.spinner.setSelection(textModeIndex, false)
            } else {
                slot.editText.setText("")
                setTextInputVisible(slot, false)
                val index = systemOptions.indexOfFirst {
                    it.scanCode == entry.systemKeyCode &&
                        it.isExtended == entry.isExtended &&
                        it.mouseAction == entry.mouseAction
                }
                slot.spinner.setSelection(if (index > 0) index + 1 else 0, false)
            }
        } finally {
            slot.updating = false
            slot.initialized = true
        }
    }

    private fun entryFromOption(option: KeyCatalog.SystemOption): KeyEntry =
        KeyEntry(
            systemKeyCode = option.scanCode,
            isExtended = option.isExtended,
            mouseAction = option.mouseAction,
        )

    private fun confirmReset() {
        AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.settings_reset))
            .setMessage(context.getString(R.string.settings_reset_confirm))
            .setPositiveButton(context.getString(R.string.settings_reset)) { _, _ ->
                resetToDefaults()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun resetToDefaults() {
        actionMappings.clear()
        for (action in KeyEntry.Action.values()) {
            actionMappings[action] = ActionMapping.defaultFor(action)
        }
        refreshUI()
        listener?.onAllMappingsUpdated()
    }

    private fun actionLabel(action: KeyEntry.Action): String = context.getString(
        when (action) {
            KeyEntry.Action.SAVE -> R.string.action_save
            KeyEntry.Action.LOAD -> R.string.action_load
            KeyEntry.Action.AUTO -> R.string.action_auto
            KeyEntry.Action.BACKLOG -> R.string.action_backlog
            KeyEntry.Action.FORWARD -> R.string.action_forward
        }
    )

    /** WingRDP 標準の角ばった入力 BOX。 */
    private fun boxBackground(
        fillColor: Int = cardColor,
        strokeColor: Int = borderColor,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(fillColor)
        setStroke(dp(1), strokeColor)
        cornerRadius = 0f
    }

    private fun stringAdapter(entries: List<String>) = object : ArrayAdapter<String>(
        context,
        android.R.layout.simple_spinner_item,
        entries,
    ) {
        init {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

        override fun getView(
            position: Int,
            convertView: View?,
            parent: ViewGroup,
        ): View = (super.getView(position, convertView, parent) as TextView).apply {
            text = "${text}  ▾"
            textSize = 14f
            setTextColor(ContextCompat.getColor(context, R.color.text_strong))
            setPadding(dp(4), dp(8), dp(24), dp(8))
        }

        override fun getDropDownView(
            position: Int,
            convertView: View?,
            parent: ViewGroup,
        ): View = (super.getDropDownView(position, convertView, parent) as TextView).apply {
            setBackgroundColor(ContextCompat.getColor(context, R.color.surface))
            setTextColor(ContextCompat.getColor(context, R.color.text_strong))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
    }

    private fun dp(value: Int): Int = (value * density).toInt()

    private class AlphaNumericFilter : InputFilter {
        override fun filter(
            source: CharSequence,
            start: Int,
            end: Int,
            dest: Spanned,
            dstart: Int,
            dend: Int,
        ): CharSequence? {
            if (source.isEmpty()) return null
            for (i in start until end) {
                val c = source[i]
                if (c.isLetterOrDigit() && c.code < 128) {
                    return c.uppercaseChar().toString()
                }
            }
            return ""
        }
    }
}
