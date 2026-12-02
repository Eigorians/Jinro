package com.eastcompany.eastsub.jinro.item.other

import com.eastcompany.eastsub.jinro.command.ComingOutCommand
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import net.kyori.adventure.inventory.Book
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/**
 * 役職本でパンチ（左クリック）すると開く、試合の情報の本。
 *  ・説明を見る（クリックで役職の説明をチャットに出す）
 *  ・CO する（役職アイコンをクリックすると、その役職で CO する）
 * 右クリックは今までどおり役職本（役職の画像）を開く。
 */
object RoleInfoBook : Listener {

    private val sidebarFont = Key.key("minecraft:role_sidebar")
    /** 本の1行に並べる役職アイコンの数と、1ページの行数 */
    private const val ICONS_PER_ROW = 3
    private const val ROWS_PER_PAGE = 12

    private fun isRoleBook(item: ItemStack?): Boolean =
        item != null && item.hasItemMeta() &&
            item.itemMeta.persistentDataContainer.get(JinroKeys.ITEM_TAG, PersistentDataType.STRING) == "Book"

    // ─── 手に持ったときのアクションバー（スキルアイテムと同じ形） ───

    /** 「役職本  [右] 役職を見る ／ [左] 説明を見る・CO する」 */
    private val actionBar: Component = Component.text()
        .append(Component.text("役職本", com.eastcompany.eastsub.jinro.constant.JinroColors.SKILL).decoration(TextDecoration.BOLD, true))
        .append(Component.text("  "))
        .append(Component.text(" 役職を見る ／  説明を見る・CO する", NamedTextColor.WHITE))
        .build()

    /** 役職本を持っている間、1秒ごとに出し続ける（Jinro の起動時に呼ぶ） */
    fun startActionBarTask(plugin: org.bukkit.plugin.Plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            if (!JinroGameManager.isGameRunning) return@Runnable
            JinroGameManager.gamePlayers.values.mapNotNull { it.player }
                .filter { isRoleBook(it.inventory.itemInMainHand) }
                .filterNot { com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.isNearFlame(it) } // 転移の炎の案内を優先
                .forEach { it.sendActionBar(actionBar) }
        }, 20L, 20L)
    }

    /** 持ち替えた瞬間にも出す。役職本から別の物に持ち替えたら消す */
    @EventHandler
    fun onHeld(event: org.bukkit.event.player.PlayerItemHeldEvent) {
        if (!JinroGameManager.isGameRunning) return
        val inv = event.player.inventory
        if (isRoleBook(inv.getItem(event.newSlot))) event.player.sendActionBar(actionBar)
        // 役職本から別の物に持ち替えたら消す（スキルアイテムに持ち替えたときは、スキルの表示を上書きしないよう消さない）
        else if (isRoleBook(inv.getItem(event.previousSlot)) &&
            inv.getItem(event.newSlot)?.itemMeta?.persistentDataContainer?.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING) != true
        ) event.player.sendActionBar(Component.empty())
    }

    @EventHandler
    fun onPunch(event: PlayerInteractEvent) {
        if (event.action != Action.LEFT_CLICK_AIR && event.action != Action.LEFT_CLICK_BLOCK) return
        if (!isRoleBook(event.item)) return
        event.isCancelled = true
        open(event.player)
    }

    /** 人やモブを本で叩いたときも開く（攻撃はしない） */
    @EventHandler
    fun onPunchEntity(event: PrePlayerAttackEntityEvent) {
        if (!isRoleBook(event.player.inventory.itemInMainHand)) return
        event.isCancelled = true
        open(event.player)
    }

    fun open(player: Player) {
        if (!JinroGameManager.isGameRunning) return
        val gp = JinroGameManager.gamePlayers[player.uniqueId] ?: return
        val role = gp.jinin // 本人が思っている役職

        val first = Component.text()
            .append(Component.text("あなたの役職: ", NamedTextColor.DARK_GRAY))
            .append(Component.text(role.character, NamedTextColor.WHITE).font(sidebarFont))
            .append(Component.newline())
            .append(Component.text("▶ 説明を見る", NamedTextColor.DARK_GREEN).decoration(TextDecoration.UNDERLINED, true)
                .hoverEvent(HoverEvent.showText(Component.text("勝利条件・できること・職業の仕様の詳細をチャットに出します")))
                .clickEvent(ClickEvent.runCommand("/jinroguide ${role.name} full")))
            .append(Component.newline()).append(Component.newline())
            .append(Component.text("CO する（役職開示）", NamedTextColor.DARK_BLUE).decoration(TextDecoration.BOLD, true))
            .append(Component.newline())

        // 今の自分の CO
        val myClaim = ComingOutCommand.claimOf(player.uniqueId)
        first.append(Component.text("今の CO: ", NamedTextColor.DARK_GRAY))
        if (myClaim == null) first.append(Component.text("なし", NamedTextColor.GRAY))
        else first.append(Component.text(myClaim.character, NamedTextColor.WHITE).font(sidebarFont))
        first.append(Component.newline())

        // 役職アイコンをクリックすると、その役職で CO する（今回の試合に入っている役職だけ）
        val icons = ComingOutCommand.selectableRoles().map { r ->
            Component.text(r.character, NamedTextColor.WHITE).font(sidebarFont)
                .hoverEvent(HoverEvent.showText(Component.text("${r.roleName} を CO する（全員に知らされます）")))
                .clickEvent(ClickEvent.runCommand("/co ${r.roleName}"))
        }
        val rows = icons.chunked(ICONS_PER_ROW).map { Component.join(net.kyori.adventure.text.JoinConfiguration.separator(Component.text(" ")), it) }

        val pages = mutableListOf<Component>()
        val firstRows = ROWS_PER_PAGE - 6 // 1ページ目は見出しがあるので少なめ
        rows.take(firstRows).forEach { first.append(it).append(Component.newline()) }
        pages += first.build()
        rows.drop(firstRows).chunked(ROWS_PER_PAGE).forEach { chunk ->
            val page = Component.text().append(Component.text("CO する（続き）", NamedTextColor.DARK_BLUE)).append(Component.newline())
            chunk.forEach { page.append(it).append(Component.newline()) }
            pages += page.build()
        }

        player.openBook(Book.book(Component.text("試合の情報"), Component.text("Jinro"), pages))
    }
}
