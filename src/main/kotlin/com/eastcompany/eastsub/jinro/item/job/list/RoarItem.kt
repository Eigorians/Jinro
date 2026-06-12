package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.JinroConfig
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable

class RoarItem : SpecialItem() {
    override val tag = "roar_0"
    override val lore = listOf("\uE501で咆哮スキルを発動します(射程20マス) \uE500 + \uE501でスキル切り替え")
    override val material = Material.BLAZE_ROD

    override val role = Role.JINRO
    override val displayName = role.roleName + "\uE501で咆哮 スキル(射程20マス) \uE500 + \uE501でスキル切り替え 夜のみ使用可能"
    override val model_key = "jinrou_0"
    override val cooldown_model_key = model_key + "_cooltime"
    private val plugin = Jinro.instance

    override val syncedCooldownTags = listOf("jinrou_0")

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // ─── 💡 固有処理: スニーク（シフト）右クリックによるスキル切り替え ───
        if (player.isSneaking) {
            // 次のスキルのタグを指定して取得する（ハードコードを排除）
            val nextTag = "jinrou_0"
            val nextItem = Jinro.instance.itemManager.getSpecialItemByTag(nextTag) ?: return false

            val status = Jinro.instance.itemManager.getAbilityStatus(player.uniqueId)[nextTag]
            val itemStack = if (status != null && nextItem.canUse(status)) {
                nextItem.create()
            } else {
                nextItem.createCooldownItem()
            }

            player.inventory.setItemInMainHand(itemStack)
            return false
        }

        // ─── 💡 固有のフェーズ制限チェック ───
        if (JinroGameManager.currentPhase != JinroPhase.NIGHT) {
            player.sendMessage(Component.text("夜にしか使用できません", NamedTextColor.RED))
            return false
        }

        // ✅ 共通化したメソッドで手持ちのアイテムをクールダウン表示に書き換える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        var chargeTick = 0

        if (player.hasCooldown(material)) return false

        player.world.playSound(player.location, Sound.ENTITY_WARDEN_ANGRY, 3.0f, 1.0f)

        player.setCooldown(material, (role.config as JinroConfig).roarSeconds * 20)

        object : BukkitRunnable() {
            override fun run() {
                if (!player.isOnline || !JinroGameManager.isGameRunning) {
                    cancel()
                    return
                }

                if (chargeTick == 1) {
                    player.world.playSound(player.location, Sound.ENTITY_PLAYER_BREATH, 1.0f, 0.5f)
                    player.addPotionEffect(PotionEffect(PotionEffectType.SLOWNESS, 20, 3, true, true))
                }

                if (chargeTick == 10) {
                    fireSonicBoom(player, gamePlayer)
                }

                chargeTick++

                if (chargeTick >= 15) {

                    cancel()
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)
        return true
    }

    /**
     * ソニックブーム弾丸のシミュレーション演算
     */
    private fun fireSonicBoom(launcher: Player, launcherGame: GamePlayer) {
        launcher.world.playSound(launcher.location, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.0f, 0.5f)

        val eyeLoc = launcher.eyeLocation.add(0.0, 0.25, 0.0)
        val direction = launcher.location.direction.normalize()

        var currentDistance = 0.0
        val maxDistance = 20.0
        val speedPerTick = 1.5

        object : BukkitRunnable() {
            var currentPos = eyeLoc.clone()

            override fun run() {
                if (!JinroGameManager.isGameRunning) {
                    cancel()
                    return
                }

                currentPos.add(direction.clone().multiply(speedPerTick))
                currentDistance += speedPerTick

                currentPos.world.spawnParticle(Particle.SONIC_BOOM, currentPos, 1, 0.0, 0.0, 0.0, 0.0)

                // 壁や障害物に当たったら消滅
                if (currentPos.block.type.isSolid) {
                    cancel()
                    return
                }

                // 周囲2マス以内のターゲット走査
                val targets = currentPos.world.getNearbyEntities(currentPos, 2.0, 2.0, 2.0)

                for (entity in targets) {
                    if (entity == launcher) continue
                    if (entity !is Player) continue

                    val targetGamePlayer = JinroGameManager.gamePlayers[entity.uniqueId] ?: continue
                    if (!targetGamePlayer.isAlive) continue

                    executeDamage(entity, targetGamePlayer, launcherGame)
                    cancel()
                    return
                }

                if (currentDistance >= maxDistance) {
                    cancel()
                }
            }
        }.runTaskTimer(plugin, 0L, 1L)
    }

    /**
     * ダメージ判定とエフェクト処理
     */
    private fun executeDamage(targetPlayer: Player, targetGamePlayer: GamePlayer, gamePlayer: GamePlayer) {
        val location = targetPlayer.location.add(0.0, 1.0, 0.0)

        targetPlayer.world.spawnParticle(Particle.EXPLOSION, location, 3, 1.0, 1.0, 1.0, 0.0)

        if (targetGamePlayer.role == Role.FOX || targetGamePlayer.Kishi || gamePlayer.role != this.role) return

        targetPlayer.damage(40.0)
    }
}