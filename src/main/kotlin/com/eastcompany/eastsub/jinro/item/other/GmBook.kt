package com.eastcompany.eastsub.jinro.item.other

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.BookMeta
import org.bukkit.persistence.PersistentDataType
import java.util.UUID

/**
 * GM（主催者・管理者）用の操作ブック。
 * ページの項目をクリックすると、募集・開始・強制開始・停止などのコマンドが実行される。
 */
object GmBook {

    private val bookKey: NamespacedKey by lazy { NamespacedKey(Jinro.instance, "gm_book") }

    fun create(): ItemStack {
        val item = ItemStack(Material.WRITTEN_BOOK)
        val meta = item.itemMeta as BookMeta

        meta.title(Component.text("人狼 GMブック"))
        meta.author(Component.text("Jinro"))
        meta.displayName(
            Component.text("人狼 GMブック", NamedTextColor.GOLD)
                .decoration(TextDecoration.BOLD, true)
                .decoration(TextDecoration.ITALIC, false)
        )

        meta.addPages(
            // 1ページ目：各種設定へ飛ぶ
            page(
                "設定",
                // 設定メニュー（/jinro）と同じボタン画像・同じ色
                imageButton("", 0x8FE3FF, "/jinro map", "マップの選択・編集"),
                imageButton("", 0x9DF29D, "/jinroclick job", "役職の人数・スキルの設定（おすすめ構成もここ）"),
                imageButton("", 0xFFE680, "/jinroclick shop", "商品の値段"),
                imageButton("", 0xDDDDDD, "/jinroclick other", "時間・人狼の人数固定・エメラルド・マップ・クエストの起きやすさ"),
                imageButton("", 0xFFC266, "/jinroclick quest", "今のマップで起こすクエスト"),
                imageButton("", 0xE0A8FF, "/jinro resourcepack", "自分にリソースパックを適用"),
                Component.empty(),
                button("設定メニュー", "/jinro setting", "設定メニューをチャットに出す", NamedTextColor.DARK_AQUA),
            ),
            page(
                "試合の進行",
                imageButton("", 0x7FD8FF, "/jinro recruit", "参加・観戦の募集をチャットで出す"),
                imageButton("", 0x7CEB7C, "/jinro start", "募集中のゲームをカウントダウン後に開始"),
                imageButton("", 0xFF8A8A, "/jinro stop", "募集・試合を強制終了する"),
                Component.empty(),
                note("デバッグ"),
                imageButton("", 0xC9A0FF, "/jinro forcestart", "同じワールドのスペクテーター以外の全員を参加させて即開始"),
                button("デバッグ", "/jinro debug", "勝敗判定なし・時間を進める・クエストを起こす", NamedTextColor.DARK_PURPLE),
            ),
            page(
                "試合中の確認",
                button("全員の役職", "/jinro roles", "今の役職・陣営・生死を一覧表示"),
                button("ログ", "/jinro showjob", "スキル使用や役職変化のログ"),
                button("CO一覧", "/co", "誰が何をCOしたか"),
            ),
        )

        meta.persistentDataContainer.set(bookKey, PersistentDataType.BYTE, 1.toByte())
        item.itemMeta = meta
        return item
    }

    fun isGmBook(item: ItemStack?): Boolean =
        item?.itemMeta?.persistentDataContainer?.has(bookKey, PersistentDataType.BYTE) == true

    /** GMブックを渡す（すでに持っていたら差し替えて1冊にする） */
    fun give(player: Player) {
        val inventory = player.inventory
        for (slot in 0 until inventory.size) {
            if (isGmBook(inventory.getItem(slot))) inventory.setItem(slot, null)
        }
        val leftover = inventory.addItem(create())
        leftover.values.forEach { player.world.dropItemNaturally(player.location, it) }
    }

    /**
     * 試合終了時に GM へ配る。
     * GM = 募集・強制開始をした主催者。主催者がいない・オフラインなら jinro.admin を持つ全員。
     */
    fun giveToGm(hostId: UUID?) {
        val host = hostId?.let { Bukkit.getPlayer(it) }
        if (host != null) {
            give(host)
            return
        }
        Bukkit.getOnlinePlayers().filter { it.hasPermission("jinro.admin") }.forEach { give(it) }
    }

    /** 今の主催者（なければ管理者）に配る */
    fun giveToCurrentGm() = giveToGm(JinroMatchManager.hostUniqueId)

    private fun page(title: String, vararg lines: Component): Component {
        val builder = Component.text()
            .append(Component.text(title, NamedTextColor.DARK_BLUE).decoration(TextDecoration.BOLD, true))
            .append(Component.newline())
            .append(Component.newline())
        lines.forEach { builder.append(it).append(Component.newline()) }
        return builder.build()
    }

    private fun button(
        label: String,
        command: String,
        hover: String,
        color: NamedTextColor = NamedTextColor.DARK_GREEN
    ): Component =
        Component.text("▶ $label", color)
            .clickEvent(ClickEvent.runCommand(command))
            .hoverEvent(HoverEvent.showText(Component.text(hover).append(Component.newline()).append(Component.text(command, NamedTextColor.GRAY))))

    /**
     * リソースパックのボタン画像（default フォントの文字）。色を付けると白い地がその色になる。
     */
    private fun imageButton(glyph: String, color: Int, command: String, hover: String): Component =
        Component.text(glyph, net.kyori.adventure.text.format.TextColor.color(color))
            .clickEvent(ClickEvent.runCommand(command))
            .hoverEvent(HoverEvent.showText(Component.text(hover).append(Component.newline()).append(Component.text(command, NamedTextColor.GRAY))))

    private fun note(text: String): Component = Component.text("― $text ―", NamedTextColor.GRAY)
}
