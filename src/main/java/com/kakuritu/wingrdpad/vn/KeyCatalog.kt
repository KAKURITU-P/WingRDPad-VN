package com.kakuritu.wingrdpad.vn

import android.content.Context

/**
 * 設定画面の「システムキー」選択肢と、そのスキャンコード定義。
 *
 * 画面の選択肢配列 ([R.array.system_key_options]) と 1:1 で対応する。
 * 選択肢の表示名はリソースで切り替わるため、定義はラベルではなく
 * 配列のインデックスで対応付ける。F キーや矢印キーは
 * Windows Set-1 の正しい値を使う。
 */
object KeyCatalog {

    data class SystemOption(
        val label: String,
        val scanCode: Int = 0,
        val isExtended: Boolean = false,
        val mouseAction: KeyEntry.MouseAction = KeyEntry.MouseAction.NONE,
    )

    private data class Definition(
        val scanCode: Int = 0,
        val isExtended: Boolean = false,
        val mouseAction: KeyEntry.MouseAction = KeyEntry.MouseAction.NONE,
    )

    // R.array.system_key_options の並び順と一致させる
    private val definitions = listOf(
        Definition(), // なし（未設定）
        Definition(0x1C), // Enter
        Definition(0x39), // Space
        Definition(0x1D), // Ctrl
        Definition(0x2A), // Shift
        Definition(0x38), // Alt
        Definition(0x01), // Esc
        Definition(0x0F), // Tab
        Definition(0x0E), // Backspace
        Definition(0x53, isExtended = true), // Delete
        Definition(0x3B), // F1
        Definition(0x3C), // F2
        Definition(0x3D), // F3
        Definition(0x3E), // F4
        Definition(0x3F), // F5
        Definition(0x40), // F6
        Definition(0x41), // F7
        Definition(0x42), // F8
        Definition(0x43), // F9
        Definition(0x44), // F10
        Definition(0x57), // F11
        Definition(0x58), // F12
        Definition(0x48, isExtended = true), // 上矢印
        Definition(0x50, isExtended = true), // 下矢印
        Definition(0x4B, isExtended = true), // 左矢印
        Definition(0x4D, isExtended = true), // 右矢印
        Definition(0x49, isExtended = true), // PageUp
        Definition(0x51, isExtended = true), // PageDown
        Definition(0x47, isExtended = true), // Home
        Definition(0x4F, isExtended = true), // End
        Definition(mouseAction = KeyEntry.MouseAction.LEFT_CLICK),
        Definition(mouseAction = KeyEntry.MouseAction.RIGHT_CLICK),
        Definition(mouseAction = KeyEntry.MouseAction.WHEEL_UP),
        Definition(mouseAction = KeyEntry.MouseAction.WHEEL_DOWN),
    )

    fun systemOptions(context: Context): List<SystemOption> {
        val labels = context.resources.getStringArray(R.array.system_key_options)
        return labels.mapIndexed { index, label ->
            val def = definitions.getOrElse(index) { Definition() }
            SystemOption(
                label = label,
                scanCode = def.scanCode,
                isExtended = def.isExtended,
                mouseAction = def.mouseAction,
            )
        }
    }

    fun labelFor(context: Context, entry: KeyEntry): String {
        entry.textKey?.let { return it }
        if (entry.mouseAction != KeyEntry.MouseAction.NONE) {
            return systemOptions(context).firstOrNull {
                it.mouseAction == entry.mouseAction
            }?.label ?: context.getString(R.string.slot_none)
        }
        return systemOptions(context).firstOrNull {
            it.scanCode == entry.systemKeyCode &&
                it.isExtended == entry.isExtended &&
                it.mouseAction == entry.mouseAction
        }?.label ?: context.getString(R.string.slot_none)
    }

    fun mappingSummary(context: Context, mapping: ActionMapping?): String {
        val entries = mapping?.entries.orEmpty().filterNot { it.isNone }
        if (entries.isEmpty()) return context.getString(R.string.slot_none)
        return entries.joinToString(" + ") { labelFor(context, it) }
    }
}
