package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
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
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

class AssasinItem : SpecialItem() {
    override val tag = "assassin_0"
    override val usage = "\uE501 対象を殺害し、10秒間透明になる"
    override val material = Material.STICK

    override val role = Role.ASSASSIN
    override val displayName = "暗殺"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.assassin.slashDays, roleData.assassin.slashMax)

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // 💡 冒頭のPDC判定はManager側で通過済みのため削除

        val targetFinder = TargetFinder(player, 4.0)
        val target = targetFinder.findTarget()

        if (target !is ClickTarget.GamePlayerTarget) return false

        val targetGamePlayer = target.gamePlayer
        val targetPlayer = targetGamePlayer.player ?: return false

        val location = targetPlayer.location.add(0.0, 1.0, 0.0)

        targetPlayer.world.spawnParticle(Particle.SWEEP_ATTACK, location, 15, 0.2, 0.2, 0.2, 0.1)
        targetPlayer.world.playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f)

        // 💡 共通化したメソッドで手持ちのアイテムをクールダウン表示に書き換える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        targetPlayer.world.spawnParticle(Particle.SWEEP_ATTACK, location, 15, 0.2, 0.2, 0.2, 0.1)
        targetPlayer.world.playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f)

        player.world.playSound(player.location, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f)

        Jinro.instance.logManager.addSkillUsage(player.name ,targetPlayer.name , role, displayName)
        // 条件判定とダメージ処理 (妖狐、騎士、または自身の役職が暗殺者でない場合は不発)
        if (targetGamePlayer.role == Role.FOX || targetGamePlayer.Kishi || gamePlayer.role != this.role) return true

        com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uniqueId, player.name, "暗殺")
        targetPlayer.health = 0.0

        // 暗殺成功時の透明化エフェクト付与 (10秒間 = 200 ticks)
        val invisibilityEffect = PotionEffect(PotionEffectType.INVISIBILITY, 10 * 20, 0, true, false)
        player.addPotionEffect(invisibilityEffect)

        player.sendMessage("あなたは透明化した。")
        return true
    }
}