package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.LogManager
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.JinroInventory
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroTimeManager
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType

class ShinigamiItem : SpecialItem() {
    override val tag = "shinigami_0"
    override val usage = "\uE501 対象を殺害し、役職を奪う"
    override val material = Material.STICK

    override val role = Role.GRIM_REAPER // 💡 必要に応じてプロジェクトのEnum名に合わせてください
    override val displayName = "魂の強奪"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(1, 1) // 1回のみ
    private val plugin = Jinro.instance

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // 冒頭：すでに使用不可フラグ（Byteの1）がPDCにあれば処理をキャンセルして終了
        val cooltimeKey = NamespacedKey(plugin, cooldown_model_key)
        val currentItem = player.inventory.itemInMainHand
        if (currentItem.hasItemMeta()) {
            val isCooltime = currentItem.itemMeta.persistentDataContainer.get(cooltimeKey, PersistentDataType.BYTE) ?: 0

            if (isCooltime == 1.toByte()) {
                return false
            }
        }

        val targetFinder = TargetFinder(player, 4.0)
        val target = targetFinder.findTarget()

        if (target !is ClickTarget.GamePlayerTarget) return false

        val targetGamePlayer = target.gamePlayer

        val targetPlayer = targetGamePlayer.player ?: return false

        val location = targetPlayer.location.add(0.0, 1.0, 0.0)

        // 演出（ターゲット側）
        targetPlayer.world.spawnParticle(Particle.SWEEP_ATTACK, location, 15, 0.2, 0.2, 0.2, 0.1)
        targetPlayer.world.playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f)

        // 提示いただいた順序を完全に維持：共通化したメソッドでクールダウンアイテムに入れ替える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        Jinro.instance.logManager.addSkillUsage(player.name , targetGamePlayer.name ,role, displayName)

        // 💡 ポンコツチェック（アサシンの役職一致チェックの順序を模倣）
        if (gamePlayer.role != this.role) return true

        // === 死神の固有処理（役職の強奪・貫通ダメージ処理） ===

        val stolenRole = targetGamePlayer.role
        val stolenCamp = stolenRole.camp

        gamePlayer.role = stolenRole
        gamePlayer.jinin = stolenRole
        if (gamePlayer.camp != Camp.LOVERS && gamePlayer.camp != Camp.FOX) {
            gamePlayer.camp = stolenCamp
        }

        if (!targetGamePlayer.isLovers && !targetGamePlayer.isHaitoku) {
            targetGamePlayer.role = Role.MURABITO
        }
        targetGamePlayer.camp = Camp.VILLAGER

        player.sendMessage("あなたは ${targetPlayer.name} の命を奪い、[${stolenRole.roleName}] になりました。")

        JinroInventory().setRoleItems(gamePlayer, player, gamePlayer.role)

        val roleLog = LogManager.RoleChangeLog(
            player = targetGamePlayer.name,
            reason = LogManager.Reason.SHINIGAMI,
            executor = player.name
        )
        Jinro.instance.logManager.addRoleChange(roleLog)

        com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uniqueId, player.name, "魂の強奪")
        targetPlayer.health = 0.0
        return true
    }
}