package com.eastcompany.eastsub.jinro.item.job.list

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
    override val lore = listOf("対象を\uE501で占い、人狼か人間かを見分ける")
    override val material = Material.STICK

    override val role = Role.URANAI
    override val displayName = role.roleName + "スキル 占う 対象を\uE501"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"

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

        if (gamePlayer.role != this.role) {
            player.sendMessage("§d[占い結果] ${targetPlayer.name} は §b人狼ではない §dようだ。")
            return true
        }

        if (targetGamePlayer.role == Role.FOX) {
            player.sendMessage("§d[占い結果] ${targetPlayer.name} は §b人狼ではない §dようだ。")
            targetPlayer.damage(40.0 , player)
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