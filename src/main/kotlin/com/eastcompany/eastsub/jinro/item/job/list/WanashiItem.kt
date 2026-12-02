package com.eastcompany.eastsub.jinro.item.job.list

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.TrapperConfig
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.job.SpecialItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType

class WanashiItem : SpecialItem() {
    override val tag = "wanashi_2"
    override val usage = "地面に\uE501 罠を設置する"
    override val material = Material.BLAZE_ROD

    override val role = Role.TRAPPER
    override val displayName = "罠設置"
    override val model_key = tag
    override val cooldown_model_key = model_key + "_cooltime"
    override fun abilityValues() = ability(0, roleData.trapper.pitfallMax) // 日数のクールダウンなし（秒数は pitfallSeconds）
    private val plugin = Jinro.instance

    override fun onRightClick(
        player: Player,
        gamePlayer: GamePlayer,
        event: PlayerInteractEvent
    ): Boolean {
        if (player.hasCooldown(material)) return false

        val cooltimeKey = NamespacedKey(plugin, cooldown_model_key)
        val currentItem = player.inventory.itemInMainHand
        if (currentItem.hasItemMeta()) {
            val isCooltime = currentItem.itemMeta.persistentDataContainer.get(cooltimeKey, PersistentDataType.BYTE) ?: 0

            if (isCooltime == 1.toByte()) {
                return false
            }
        }

        if (event.action != Action.RIGHT_CLICK_BLOCK) return false
        val clickedBlock = event.clickedBlock ?: return false

        // クリックされたブロックの1つ上のブロックを取得
        val blockAbove = clickedBlock.getRelative(BlockFace.UP)

        // 条件チェック: 1つ上のブロック（罠を置く予定の場所）に何もない（空気である）か
        if (!blockAbove.type.isAir) {
            player.sendMessage("§cその場所には罠を設置できません（上が塞がっています）。")
            return false
        }

        // 💡 変更: 罠師（TRAPPER）でなければダミー罠（isDummyTrap = true）にする
        val isDummyTrap = gamePlayer.role != Role.TRAPPER
        val manager = JinroGameManager.trapManager ?: return false

        // 引数を `blockAbove`（1つ上のブロック）にして渡す
        val success = manager.deployTrap(player, blockAbove, isDummyTrap)
        if (!success) return false

        Jinro.instance.logManager.addSkillUsage(player.name , "罠設置" ,role, displayName)

        player.setCooldown(material, (role.config as TrapperConfig).pitfallSeconds * 20)
        return true
    }
}