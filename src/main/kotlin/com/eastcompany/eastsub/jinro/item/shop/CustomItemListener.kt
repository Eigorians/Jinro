package com.eastcompany.eastsub.jinro.item.shop

import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.persistence.PersistentDataType

class CustomItemListener : Listener {

    @EventHandler
    fun onPlayerInteract(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        val item = event.item ?: return
        val meta = item.itemMeta ?: return

        // 💡 PDCからアイテムIDを取得して判定する（より確実な方法）
        val itemId = meta.persistentDataContainer.get(CustomItem.ITEM_ID_KEY, PersistentDataType.STRING) ?: return
        val customItem = ItemRegistry.ITEMS[itemId] ?: return

        // メインハンドに杖を持っているときは、オフハンドの杖は撃たない（datapack と同じ）
        if (customItem is com.eastcompany.eastsub.jinro.item.shop.list.WandItem &&
            event.hand == org.bukkit.inventory.EquipmentSlot.OFF_HAND &&
            event.player.inventory.itemInMainHand.itemMeta?.persistentDataContainer
                ?.has(com.eastcompany.eastsub.jinro.item.shop.list.WandItem.USES_KEY) == true
        ) {
            event.isCancelled = true
            return
        }

        // 右クリック処理を実行
        val processed = customItem.handleRightClick(event.player, item)
        if (processed) {
            event.isCancelled = true
        }
    }
}