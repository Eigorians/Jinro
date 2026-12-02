package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType

class SaibankanItem : SpecialItem() {
    override val tag = "saibankan_0"
    override val usage = "\uE501 対象を裁判官の後任にする"
    override val material = Material.STICK

    override val role = Role.SAIBAN
    override val displayName = "後任指名"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(1, 1) // 1回のみ
    // 初日の昼から使える
    override val usableFromStart = true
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

        val cooltimeItem = this.createCooldownItem()
        player.inventory.setItemInMainHand(cooltimeItem)

        player.sendMessage("あなたは ${targetPlayer.name} を後任に指名しました。")
        Jinro.instance.logManager.addSkillUsage(player.name , targetGamePlayer.name ,role, displayName)

        if(gamePlayer.role != role)return true

        targetGamePlayer.isSaiban = true

        // 相手（クリックされた人物）へのメッセージ
        // 修正案
        targetPlayer.sendMessage("あなたは${player.name}により裁判官の後任に選ばれました。")

        return true
    }
}