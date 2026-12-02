package com.eastcompany.eastsub.jinro.item.shop.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.LogManager
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.game.RoleGuide
import com.eastcompany.eastsub.jinro.item.JinroInventory
import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * 就職案内書［村人専用］（クエスト「村人の仕事探し」でショップに並ぶ）。
 *
 * 自分を村人だと思っている人が右クリックすると、[JOBS] の中からランダムな役職に就く。
 * ・本物の村人：本当にその役職になる（陣営は村人のまま）
 * ・村人だと思い込んでいるポンコツ・魔法少女：就いたと思い込むだけ（偽物のスキルになる）
 * 村人以外の役職だと思っている人は使えない（なくならない）。
 */
object JobGuideItem : CustomItem() {
    override val id = "job_guide"
    override val material = Material.PAPER
    override val displayName = "就職案内書［村人専用］"
    override val description = listOf("[アイテム説明]", "右クリックで、村人がランダムな役職に就く", "村人以外は使えない")
    override val itemModel = null
    override val hasRightClickEffect = true
    override val amount = 1

    /** 就ける役職（村人陣営の、ひとりで使えるスキルを持つ役職） */
    val JOBS = listOf(Role.URANAI, Role.REINOU, Role.KISHI, Role.SOUJIYA, Role.SHAMAN, Role.SAIBAN, Role.PANYA)

    override fun create(amount: Int): ItemStack {
        val item = super.create(amount)
        val meta = item.itemMeta ?: return item
        meta.displayName(Component.text(displayName, NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false))
        meta.lore(description.map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })
        item.itemMeta = meta
        return com.eastcompany.eastsub.jinro.game.quest.QuestModels.apply(item, com.eastcompany.eastsub.jinro.game.quest.QuestModels.JOB_GUIDE)
    }

    override fun onRightClick(player: Player, itemStack: ItemStack): Boolean {
        if (!JinroGameManager.isGameRunning) return false
        val gamePlayer = JinroGameManager.gamePlayers[player.uniqueId] ?: return false
        if (!gamePlayer.isAlive) return false

        // 本人が「自分は村人だ」と思っていなければ使えない
        if (gamePlayer.jinin != Role.MURABITO) {
            player.sendMessage(Component.text("この案内書は村人しか使えません。", NamedTextColor.RED))
            return false
        }

        val newRole = JOBS.random()
        if (gamePlayer.role == Role.MURABITO) {
            // 本物の村人：本当に転職する
            gamePlayer.role = newRole
            gamePlayer.jinin = newRole
            Jinro.instance.logManager.addRoleChange(
                LogManager.RoleChangeLog(player = gamePlayer.name, reason = LogManager.Reason.JOB_GUIDE, executor = player.name)
            )
        } else {
            // ポンコツ・魔法少女：転職したと思い込むだけ
            gamePlayer.jinin = newRole
            com.eastcompany.eastsub.jinro.game.GameLog.write("ROLE",
                "${gamePlayer.name} が就職案内書で ${newRole.roleName} になったと思い込んだ（本当は ${gamePlayer.role.roleName}）")
        }

        player.sendMessage(Component.text("あなたは就職案内書を読み、[${newRole.roleName}] になりました。", NamedTextColor.GREEN))
        JinroInventory().setRoleItems(gamePlayer, player, newRole)
        JinroGameManager.isCheckingEnabled = true
        return true
    }
}
