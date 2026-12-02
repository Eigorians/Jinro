package com.eastcompany.eastsub.jinro.manager

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * 設定が変わったことを、変更した人と同じワールドにいるプレイヤーにアクションバーで知らせる。
 * （役職の人数の変更は、サイドバーで見えるので知らせない）
 */
object SettingNotifier {

    /**
     * @param changer 変更した人（コンソールからの変更なら全員に知らせる）
     * @param what 変更した設定の名前（例：「ショップの値段」）
     */
    fun notify(changer: CommandSender, what: String) {
        val name = (changer as? Player)?.name ?: "管理者"
        val message = Component.text()
            .append(Component.text("⚙ ", NamedTextColor.GOLD))
            .append(Component.text(name, NamedTextColor.WHITE))
            .append(Component.text(" が ", NamedTextColor.GRAY))
            .append(Component.text(what, NamedTextColor.AQUA))
            .append(Component.text(" を変更しました", NamedTextColor.GRAY))
            .build()

        val targets = (changer as? Player)?.world?.players ?: Bukkit.getOnlinePlayers()
        targets.forEach { it.sendActionBar(message) }

        // マップの切り替え・値段・ショップの設置場所などが変わったかもしれないので、ショップを出し直す
        com.eastcompany.eastsub.jinro.manager.utils.ShopManager.refreshIfIdle()
    }
}
