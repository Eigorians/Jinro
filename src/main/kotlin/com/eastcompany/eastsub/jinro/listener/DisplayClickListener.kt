package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.DisplayManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager
import com.eastcompany.eastsub.jinro.manager.TextDisplayManager
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.persistence.PersistentDataType

class DisplayClickListener(private val plugin: Jinro) : Listener {

    @EventHandler
    fun onPlayerInteract(event: PlayerInteractEntityEvent) {
        // オフハンド分のイベントで二重実行されないようにする
        if (event.hand != EquipmentSlot.HAND) return
        if (handleClick(event.player, event.rightClicked)) event.isCancelled = true
    }

    /** 左クリックでも押せるようにする */
    @EventHandler
    fun onPlayerAttack(event: PrePlayerAttackEntityEvent) {
        if (handleClick(event.player, event.attacked)) event.isCancelled = true
    }

    /** 前回の試合ログの本は、捨てたら（Q キーなど）その場で消える */
    @EventHandler(ignoreCancelled = true)
    fun onDropLogBook(event: org.bukkit.event.player.PlayerDropItemEvent) {
        if (!DisplayManager.isLogBook(event.itemDrop.itemStack)) return
        event.itemDrop.remove()
        event.player.playSound(event.player.location, org.bukkit.Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.8f)
    }

    /** @return ロビーのディスプレイのクリックだったら true */
    private fun handleClick(player: Player, entity: Entity): Boolean {
        val role = entity.persistentDataContainer.get(plugin.displayManager.displayRoleKey, PersistentDataType.STRING)
            ?: return false

        when (role) {
            TextDisplayManager.BUTTON_INTERACTION -> {
                // 試合前だけ反応する。募集中なら参加、まだ募集していなければ募集を始める
                if (!JinroGameManager.isGameRunning) {
                    if (JinroMatchManager.isRecruiting) player.performCommand(plugin.displayManager.joinCommand)
                    else player.performCommand("jinro recruit")
                }
            }
            TextDisplayManager.LOG_INTERACTION -> {
                // ログがないときは表示されていないので反応しない
                if (DisplayManager.hasLastResult()) DisplayManager.showLog(player)
            }
            else -> {
                // 説明画像の役職カード → その役職の説明を出す
                if (!role.startsWith(TextDisplayManager.SETSUMEI_CLICK_PREFIX)) return false
                val target = runCatching { com.eastcompany.eastsub.jinro.game.Role.valueOf(role.removePrefix(TextDisplayManager.SETSUMEI_CLICK_PREFIX)) }.getOrNull()
                    ?: return true
                com.eastcompany.eastsub.jinro.game.RoleGuide.send(player, target, title = "役職の説明: ")
            }
        }
        return true
    }
}
