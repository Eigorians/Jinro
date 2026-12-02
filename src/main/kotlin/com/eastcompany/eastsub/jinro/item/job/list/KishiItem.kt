package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

class KishiItem : SpecialItem() {
    override val tag = "kishi_0"
    override val usage = "\uE501 対象を人狼の襲撃から守る"
    override val material = Material.STICK

    override val role = Role.KISHI
    override val displayName = "護衛"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.kishi.cooldownDays, roleData.kishi.maxUses)

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // 💡 冒頭のPDCを用いた手動判定はManager側で処理されるため削除しました。

        val targetFinder = TargetFinder(player, 4.0)
        val target = targetFinder.findTarget()

        if (target !is ClickTarget.GamePlayerTarget) return false

        val targetGamePlayer = target.gamePlayer
        val targetPlayer = targetGamePlayer.player ?: return false

        // 提示いただいた順序を完全に維持：共通化したメソッドでクールダウンアイテムに入れ替える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        player.sendMessage("あなたは ${targetPlayer.name} を護衛した。")

        Jinro.instance.logManager.addSkillUsage(player.name , targetPlayer.name ,role, displayName)

        if (gamePlayer.role != role) return true

        targetGamePlayer.Kishi = true
        return true
    }
}