package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent

class SoujiyaItem : SpecialItem() {
    override val tag = "soujiya_0"
    override val usage = "\uE501 対象が人狼なら殺害する"
    override val material = Material.STICK

    override val role = Role.SOUJIYA
    override val displayName = "悪の掃除"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.soujiya.cooldownDays, roleData.soujiya.maxUses)

    // 初日の朝から使える
    override val usableFromStart = true

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // 💡 冒頭のPDC判定はManager側で通過済みのため、不要になったので削除しています。

        val targetFinder = TargetFinder(player, 4.0)
        val target = targetFinder.findTarget()

        if (target !is ClickTarget.GamePlayerTarget) return false

        val targetGamePlayer = target.gamePlayer
        val targetPlayer = targetGamePlayer.player ?: return false

        val location = targetPlayer.location.add(0.0, 1.0, 0.0)

        targetPlayer.world.spawnParticle(Particle.SWEEP_ATTACK, location, 15, 0.2, 0.2, 0.2, 0.1)
        targetPlayer.world.playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f)

        // 提示いただいた順序を完全に維持：共通化したメソッドでクールダウンアイテムに入れ替える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        targetPlayer.world.spawnParticle(Particle.SWEEP_ATTACK, location, 15, 0.2, 0.2, 0.2, 0.1)
        targetPlayer.world.playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f)

        player.world.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)

        Jinro.instance.logManager.addSkillUsage(player.name , targetPlayer.name ,role, displayName)

        if (gamePlayer.role != Role.SOUJIYA) return true

        // 条件判定とダメージ処理
        val isWerewolfSide = targetGamePlayer.role.camp == Camp.JINRO

        if (isWerewolfSide) {
            com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uniqueId, player.name, "悪の掃除")
            targetPlayer.health = 0.0
        } else {
            com.eastcompany.eastsub.jinro.game.GameLog.markKill(player.uniqueId, null, "悪の掃除の失敗（${targetPlayer.name} は人狼陣営ではなかった）")
            player.health = 0.0
        }
        return true
    }
}