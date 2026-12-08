package com.kakuritu.wingrdpad.vn

import org.json.JSONArray
import org.json.JSONObject

/**
 * 1つのキー割り当てエントリ。
 *
 * - [textKey]: 英数字1文字（大文字に正規化済み）。null なら文字入力ではない。
 * - [systemKeyCode]: Windows Set-1 スキャンコード。0 は「なし」またはマウス操作。
 * - [isExtended]: E0 拡張スキャンコード（Delete / 矢印キーなど）。
 * - [mouseAction]: マウス操作。NONE 以外ならキーボード操作ではない。
 */
data class KeyEntry(
    val textKey: String? = null,
    val systemKeyCode: Int = 0,
    val isExtended: Boolean = false,
    val mouseAction: MouseAction = MouseAction.NONE,
) {
    enum class MouseAction {
        NONE, LEFT_CLICK, RIGHT_CLICK, WHEEL_UP, WHEEL_DOWN;
    }

    val isNone: Boolean
        get() = textKey == null && systemKeyCode <= 0 && mouseAction == MouseAction.NONE

    val isModifier: Boolean
        get() = mouseAction == MouseAction.NONE &&
            (systemKeyCode == 0x1D || systemKeyCode == 0x2A || systemKeyCode == 0x38)

    val isMouse: Boolean
        get() = mouseAction != MouseAction.NONE

    val isKeyboard: Boolean
        get() = !isMouse && (textKey != null || systemKeyCode > 0)

    companion object {
        /** 半角英数字 -> Windows Set-1 スキャンコード */
        private val textScanCodes = mapOf(
            'A' to 0x1E, 'B' to 0x30, 'C' to 0x2E, 'D' to 0x20, 'E' to 0x12,
            'F' to 0x21, 'G' to 0x22, 'H' to 0x23, 'I' to 0x17, 'J' to 0x24,
            'K' to 0x25, 'L' to 0x26, 'M' to 0x32, 'N' to 0x31, 'O' to 0x18,
            'P' to 0x19, 'Q' to 0x10, 'R' to 0x13, 'S' to 0x1F, 'T' to 0x14,
            'U' to 0x16, 'V' to 0x2F, 'W' to 0x11, 'X' to 0x2D, 'Y' to 0x15,
            'Z' to 0x2C,
            '1' to 0x02, '2' to 0x03, '3' to 0x04, '4' to 0x05, '5' to 0x06,
            '6' to 0x07, '7' to 0x08, '8' to 0x09, '9' to 0x0A, '0' to 0x0B,
        )

        fun scanCodeForChar(c: Char): Int =
            textScanCodes[c.uppercaseChar()] ?: 0

        fun fromJson(obj: JSONObject): KeyEntry {
            val text = obj.optString("text", "").trim()
            if (text.isNotEmpty()) {
                return KeyEntry(textKey = text.first().uppercaseChar().toString())
            }
            val mouse = when (obj.optString("mouse", "none").lowercase()) {
                "left" -> MouseAction.LEFT_CLICK
                "right" -> MouseAction.RIGHT_CLICK
                "wheel_up" -> MouseAction.WHEEL_UP
                "wheel_down" -> MouseAction.WHEEL_DOWN
                else -> MouseAction.NONE
            }
            return KeyEntry(
                systemKeyCode = obj.optInt("sc", 0),
                isExtended = obj.optBoolean("ext", false),
                mouseAction = mouse,
            )
        }

        fun toJson(entry: KeyEntry): JSONObject = JSONObject().apply {
            if (entry.textKey != null) {
                put("text", entry.textKey)
            } else {
                put("sc", entry.systemKeyCode)
                put("ext", entry.isExtended)
                put("mouse", when (entry.mouseAction) {
                    MouseAction.NONE -> "none"
                    MouseAction.LEFT_CLICK -> "left"
                    MouseAction.RIGHT_CLICK -> "right"
                    MouseAction.WHEEL_UP -> "wheel_up"
                    MouseAction.WHEEL_DOWN -> "wheel_down"
                })
            }
        }

        fun defaultFor(action: Action): List<KeyEntry> = when (action) {
            // 既定値: 送り=E, バックログ=ホイール上, オート=A, セーブ=F5, ロード=F7
            Action.FORWARD -> listOf(KeyEntry(textKey = "E"))
            Action.BACKLOG -> listOf(KeyEntry(mouseAction = MouseAction.WHEEL_UP))
            Action.AUTO -> listOf(KeyEntry(textKey = "A"))
            Action.SAVE -> listOf(KeyEntry(systemKeyCode = 0x3F)) // F5
            Action.LOAD -> listOf(KeyEntry(systemKeyCode = 0x41)) // F7
        }
    }

    enum class Action {
        SAVE, LOAD, AUTO, BACKLOG, FORWARD;

        fun key(): String = name.lowercase()
    }
}

/** アクションごとのキー割り当て（最大3スロット） */
data class ActionMapping(
    val entries: List<KeyEntry> = emptyList(),
) {
    companion object {
        fun fromJson(obj: JSONObject): ActionMapping {
            val arr = obj.optJSONArray("entries") ?: JSONArray()
            val count = minOf(arr.length(), MAX_SLOTS)
            val entries = (0 until count).map { i ->
                KeyEntry.fromJson(arr.getJSONObject(i))
            }
            return ActionMapping(entries)
        }

        fun toJson(mapping: ActionMapping): JSONObject {
            val obj = JSONObject()
            val arr = JSONArray()
            for (entry in mapping.entries.take(MAX_SLOTS)) {
                arr.put(KeyEntry.toJson(entry))
            }
            obj.put("entries", arr)
            return obj
        }

        fun defaultFor(action: KeyEntry.Action): ActionMapping =
            ActionMapping(KeyEntry.defaultFor(action))

        const val MAX_SLOTS = 3
    }
}
