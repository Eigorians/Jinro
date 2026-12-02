package com.eastcompany.eastsub.jinro.manager.utils

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor

/**
 * 羊皮紙色（役職説明の画像と同じ）の背景のディスプレイ用に、文字の色を濃い色へ置き換える。
 * ・チャット用の明るい色（白・黄・水色など）は、白背景だと読めないので濃い同系色にする
 * ・役職アイコンなど独自フォントの画像は、色で塗られると見た目が変わるので元の色のまま
 */
object LightPanelColors {

    private val NAMED: Map<NamedTextColor, TextColor> = mapOf(
        NamedTextColor.WHITE to TextColor.color(0x3B2A1A),
        NamedTextColor.GRAY to TextColor.color(0x6B5843),
        NamedTextColor.DARK_GRAY to TextColor.color(0x8A7760),
        NamedTextColor.BLACK to TextColor.color(0x000000),
        NamedTextColor.GOLD to TextColor.color(0xB35C00),
        NamedTextColor.YELLOW to TextColor.color(0x9A7400),
        NamedTextColor.GREEN to TextColor.color(0x1E8A1E),
        NamedTextColor.DARK_GREEN to TextColor.color(0x0E5E0E),
        NamedTextColor.AQUA to TextColor.color(0x00788A),
        NamedTextColor.DARK_AQUA to TextColor.color(0x005F6B),
        NamedTextColor.RED to TextColor.color(0xC02020),
        NamedTextColor.DARK_RED to TextColor.color(0x8B0000),
        NamedTextColor.LIGHT_PURPLE to TextColor.color(0xA03CA0),
        NamedTextColor.DARK_PURPLE to TextColor.color(0x6A1B9A),
        NamedTextColor.BLUE to TextColor.color(0x2244CC),
        NamedTextColor.DARK_BLUE to TextColor.color(0x1A237E),
    )

    /** 文字の色（何も指定がないときは白扱い）を、白背景で読める色にする */
    fun darken(color: TextColor?): TextColor {
        val c = color ?: NamedTextColor.WHITE
        NAMED[NamedTextColor.namedColor(c.value()) ?: c]?.let { return it }
        // 名前のない色：明るすぎれば同じ色味のまま暗くする
        val r = c.red(); val g = c.green(); val b = c.blue()
        val lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        if (lum <= 0.45) return c
        val k = 0.45 / lum
        return TextColor.color((r * k).toInt(), (g * k).toInt(), (b * k).toInt())
    }

    /** 部品をたどって色を置き換える（親から受け継いだ色も考える） */
    fun convert(component: Component, inherited: TextColor? = null): Component {
        val own = component.color()
        val effective = own ?: inherited
        val customFont = component.font() != null && component.font()?.asString() != "minecraft:default"
        val newColor = if (customFont) (effective ?: NamedTextColor.WHITE) else darken(effective)
        return component
            .color(newColor)
            .children(component.children().map { convert(it, effective) })
    }
}
