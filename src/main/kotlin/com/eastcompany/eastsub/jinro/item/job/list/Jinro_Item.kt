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

class Jinro_Item : SpecialItem() {
    override val tag = "jinrou_0"
    override val usage = "\uE501 対象を殺害 ／ \uE500+\uE501 咆哮に切り替え"
    override val material = Material.STICK

    override val role = Role.JINRO
    override val displayName = "切り裂く"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(roleData.jinro.slashDays, roleData.jinro.slashMax)
    // 切り裂きを使ったら咆哮もクールダウンにする（逆方向は RoarItem 側で連動）
    override val syncedCooldownTags = listOf("roar_0")

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        // ─── 💡 固有処理: スニーク（シフト）右クリックによるスキル切り替え ───
        if (player.isSneaking) {
            // 次のスキルのタグを指定して取得する（ハードコードを排除）
            val nextTag = "roar_0"
            val nextItem = Jinro.instance.itemManager.getSpecialItemByTag(nextTag) ?: return false

            // クールダウン管理を含めたアイテム取得
            val status = Jinro.instance.itemManager.getAbilityStatus(player.uniqueId)[nextTag]
            val itemStack = if (status != null && nextItem.canUse(status)) {
                nextItem.create()
            } else {
                nextItem.createCooldownItem()
            }

            player.inventory.setItemInMainHand(itemStack)
            return false
        }

        // ─── 💡 通常処理: 襲撃（切り裂く） ───
        val targetFinder = TargetFinder(player, 4.0)
        val target = targetFinder.findTarget()

        if (target !is ClickTarget.GamePlayerTarget) return false

        val targetGamePlayer = target.gamePlayer
        val targetPlayer = targetGamePlayer.player ?: return false

        val location = targetPlayer.location.add(0.0, 1.0, 0.0)

        targetPlayer.world.spawnParticle(Particle.SWEEP_ATTACK, location, 15, 0.2, 0.2, 0.2, 0.1)
        targetPlayer.world.playSound(location, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 1.0f)

        // 共通化したメソッドで手持ちのアイテムをクールダウン表示に書き換える
        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        Jinro.instance.logManager.addSkillUsage(player.name , targetPlayer.name ,role, displayName)

        val logger = Jinro.instance.logger
        if(Jinro.instance.debug){
            logger.info(player.name + "clicked role:" + gamePlayer.role + " jinin :" + gamePlayer.jinin)
        }

        // 条件判定とダメージ処理 (妖狐、騎士、または自身の役職が人狼でない場合は不発)
        if (targetGamePlayer.role == Role.FOX || targetGamePlayer.Kishi || gamePlayer.role != this.role) return true
        com.eastcompany.eastsub.jinro.game.GameLog.markKill(targetPlayer.uniqueId, player.name, "切り裂く")
        targetPlayer.health = 0.0
        return true
    }
}