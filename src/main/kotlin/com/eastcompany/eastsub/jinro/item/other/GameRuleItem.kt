package com.eastcompany.eastsub.jinro.item.other

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.Role
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/**
 * インベントリのダミー枠の1つに置く「ゲームルール」アイテム。
 * カーソルを合わせると、今回の試合の設定と役職構成が Lore で見られる。
 */
object GameRuleItem {

    /** ダミーで埋めるスロット（9〜35）のうち、ルールアイテムを置く場所（上段の真ん中） */
    const val SLOT = 13

    /**
     * @param assignedRoles 実際に配られた役職（試合の役職構成として表示する）
     */
    fun create(assignedRoles: Collection<Role>): ItemStack {
        val config = Jinro.instance.configManager.gameConfig
        val item = ItemStack(Material.PAPER)
        val meta = item.itemMeta ?: return item

        meta.displayName(plain("ゲームルール", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, true))

        val werewolfText = when (config.fixedWerewolfCount) {
            -1 -> "参加者の1/3"
            0 -> "固定なし"
            else -> "固定なし"
        }

        val lore = mutableListOf<Component>()
        lore += heading("時間")
        lore += entry("初日の昼", "${config.firstDayTime}秒")
        lore += entry("昼", "${config.dayTime}秒")
        lore += entry("夜", "${config.nightTime}秒")
        lore += Component.empty()
        lore += heading("ルール")
        lore += entry("人狼の人数", werewolfText)
        lore += entry("エメラルド", "1人あたり${config.emeraldCount}個（毎日出し直し）")
        lore += entry("マップ", config.selectedMap)
        lore += Component.empty()

        // 役職構成（定義順に並べる）
        val counts = assignedRoles.groupingBy { it }.eachCount()
        lore += heading("役職構成（${assignedRoles.size}人）")
        Role.entries.filter { (counts[it] ?: 0) > 0 }.forEach { role ->
            lore += entry(role.roleName, "${counts[role]}人", role.camp.campName)
        }

        meta.lore(lore)
        // ITEM_TAG を付けておくと、既存の処理で捨てる・動かすができなくなる
        meta.persistentDataContainer.set(JinroKeys.ITEM_TAG, PersistentDataType.STRING, "RULES")
        item.itemMeta = meta
        return item
    }

    private fun plain(text: String, color: NamedTextColor): Component =
        Component.text(text, color).decoration(TextDecoration.ITALIC, false)

    private fun heading(text: String): Component = plain("■ $text", NamedTextColor.YELLOW)

    private fun entry(label: String, value: String, note: String? = null): Component {
        val line = Component.text()
            .append(plain("  $label: ", NamedTextColor.GRAY))
            .append(plain(value, NamedTextColor.WHITE))
        if (note != null) line.append(plain("  $note", NamedTextColor.DARK_GRAY))
        return line.build().decoration(TextDecoration.ITALIC, false)
    }
}
