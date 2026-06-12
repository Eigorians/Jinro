package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.JinroInventory
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.util.ClickTarget
import com.eastcompany.eastsub.jinro.util.TargetFinder
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType

class KaitouItem : SpecialItem() {
    override val tag = "kaitou_0"
    override val lore = listOf("対象の役職を盗む")
    override val material = Material.STICK

    override val role = Role.KAITOU
    override val displayName = role.roleName + "スキル 役職強奪"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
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

        //ポンコツだった場合
        if (gamePlayer.role != this.role) {
            val randomRole = Role.entries.filter { it != this.role }.random()
            player.sendMessage("あなたは ${targetPlayer.name} の役職を盗み、[${randomRole.roleName}] になりました。")
            JinroInventory().setRoleItems(gamePlayer,player,randomRole)
            return true
        }

        val stolenRole = targetGamePlayer.role
        val stolenCamp = stolenRole.camp

        gamePlayer.role = stolenRole
        if (gamePlayer.camp != Camp.LOVERS && gamePlayer.camp != Camp.FOX) {
            gamePlayer.camp = stolenCamp
        }

        if (!targetGamePlayer.isLovers && !targetGamePlayer.isHaitoku) {
            targetGamePlayer.role = Role.MURABITO
        }
        targetGamePlayer.camp = Camp.VILLAGER

        player.sendMessage("あなたは ${targetPlayer.name} の役職を盗み、[${stolenRole.roleName}] になりました。")
        JinroInventory().setRoleItems(gamePlayer, player, gamePlayer.role)

        JinroGameManager.isCheckingEnabled = true
        return true
    }
}