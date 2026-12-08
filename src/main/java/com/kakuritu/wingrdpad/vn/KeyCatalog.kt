package com.kakuritu.wingrdpad.vn

import android.content.Context

/**
 * 設定画面の「システムキー」選択肢と、そのスキャンコード定義。
 *
 * 画面の選択肢配列 ([R.array.system_key_options]) と 1:1 で対応する。
 * F キーや矢印キーは Windows Set-1 の正しい値を使う。
 */
object KeyCatalog {

    data class SystemOption(
        val label: String,
        val scanCode: Int = 0,
        val isExtended: Boolean = false,
        val mouseAction: KeyEntry.MouseAction = KeyEntry.MouseAction.NONE,
    )

    fun systemOptions(context: Context): List<SystemOption> {
        val labels = context.resources.getStringArray(R.array.system_key_options)
        return labels.map { label ->
            when (label) {
                "Enter" -> SystemOption(label, 0x1C)
                "Space" -> SystemOption(label, 0x39)
                "Ctrl" -> SystemOption(label, 0x1D)
                "Shift" -> SystemOption(label, 0x2A)
                "Alt" -> SystemOption(label, 0x38)
                "Esc" -> SystemOption(label, 0x01)
                "Tab" -> SystemOption(label, 0x0F)
                "Backspace" -> SystemOption(label, 0x0E)
                "Delete" -> SystemOption(label, 0x53, isExtended = true)
                "F1" -> SystemOption(label, 0x3B)
                "F2" -> SystemOption(label, 0x3C)
                "F3" -> SystemOption(label, 0x3D)
                "F4" -> SystemOption(label, 0x3E)
                "F5" -> SystemOption(label, 0x3F)
                "F6" -> SystemOption(label, 0x40)
                "F7" -> SystemOption(label, 0x41)
                "F8" -> SystemOption(label, 0x42)
                "F9" -> SystemOption(label, 0x43)
                "F10" -> SystemOption(label, 0x44)
                "F11" -> SystemOption(label, 0x57)
                "F12" -> SystemOption(label, 0x58)
                "上矢印" -> SystemOption(label, 0x48, isExtended = true)
                "下矢印" -> SystemOption(label, 0x50, isExtended = true)
                "左矢印" -> SystemOption(label, 0x4B, isExtended = true)
                "右矢印" -> SystemOption(label, 0x4D, isExtended = true)
                "左クリック" -> SystemOption(
                    label, mouseAction = KeyEntry.MouseAction.LEFT_CLICK
                )
                "右クリック" -> SystemOption(
                    label, mouseAction = KeyEntry.MouseAction.RIGHT_CLICK
                )
                "ホイール上" -> SystemOption(
                    label, mouseAction = KeyEntry.MouseAction.WHEEL_UP
                )
                "ホイール下" -> SystemOption(
                    label, mouseAction = KeyEntry.MouseAction.WHEEL_DOWN
                )
                else -> SystemOption(label) // なし（未設定）
            }
        }
    }

    fun labelFor(context: Context, entry: KeyEntry): String {
        entry.textKey?.let { return it }
        if (entry.mouseAction != KeyEntry.MouseAction.NONE) {
            return when (entry.mouseAction) {
                KeyEntry.MouseAction.LEFT_CLICK -> "左クリック"
                KeyEntry.MouseAction.RIGHT_CLICK -> "右クリック"
                KeyEntry.MouseAction.WHEEL_UP -> "ホイール上"
                KeyEntry.MouseAction.WHEEL_DOWN -> "ホイール下"
                KeyEntry.MouseAction.NONE -> "なし"
            }
        }
        return systemOptions(context).firstOrNull {
            it.scanCode == entry.systemKeyCode &&
                it.isExtended == entry.isExtended &&
                it.mouseAction == entry.mouseAction
        }?.label ?: "なし"
    }

    fun mappingSummary(context: Context, mapping: ActionMapping?): String {
        val entries = mapping?.entries.orEmpty().filterNot { it.isNone }
        if (entries.isEmpty()) return "なし"
        return entries.joinToString(" + ") { labelFor(context, it) }
    }
}
