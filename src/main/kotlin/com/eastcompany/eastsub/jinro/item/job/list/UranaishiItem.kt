package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

class UranaishiItem : SpecialItem() {
    override val tag = "uranai_0"
    override val usage = "\uE501 対象が人狼かどうかを占う"
    override val material = Material.STICK

    override val role = Role.URANAI
    override val displayName = "占い"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.uranai.cooldownDays, roleData.uranai.maxUses)

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // 💡 クールダウン判定やPDCチェックはManager側で通過済みのため、即座にロジックを開始できます。

        // 4マス以内のターゲットを検索
        val targetFinder = TargetFinder(player, 4.0)
        val target = targetFinder.findTarget()

        if (target !is ClickTarget.GamePlayerTarget) return false

        val targetGamePlayer = target.gamePlayer
        val targetPlayer = targetGamePlayer.player ?: return false

        // 使用成功したため、見た目をクールダウンアイテムに入れ替える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        Jinro.instance.logManager.addSkillUsage(player.name , targetPlayer.name ,role, displayName)

        if (gamePlayer.role != this.role) {
            player.sendMessage("§d[占い結果] ${targetPlayer.name} は §b人狼ではない §dようだ。")
            return true
        }

        if (targetGamePlayer.role == Role.FOX) {
            player.sendMessage("§d[占い結果] ${targetPlayer.name} は §b人狼ではない §dようだ。")
            com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uniqueId, player.name, "占いの呪殺")
            targetPlayer.health = 0.0
            targetPlayer.sendMessage("§cあなたは${player.name}に占われ、呪殺されてしまった…！")
            return true
        }

        if (targetGamePlayer.role.camp == Camp.JINRO) {
            player.sendMessage("§d[占い結果] ${targetPlayer.name} は §c人狼 §dのようだ。")
        } else {
            player.sendMessage("§d[占い結果] ${targetPlayer.name} は §b人狼ではない §dようだ。")
        }
        return true
    }
}