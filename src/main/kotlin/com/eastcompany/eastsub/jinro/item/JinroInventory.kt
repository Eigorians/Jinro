package com.eastcompany.eastsub.jinro.item

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.other.RoleBookManager
import org.bukkit.entity.Player

class JinroInventory {

    fun setRoleItems(gamePlayer: GamePlayer, player: Player, role: Role) {

        val personalRoleBook = RoleBookManager.createRoleBook(gamePlayer.role)
        player.inventory.setItem(7, personalRoleBook)
        Jinro.instance.itemManager.setupAbility(gamePlayer)

    }
}