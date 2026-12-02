package com.eastcompany.eastsub.jinro.item.shop.list

import com.eastcompany.eastsub.jinro.game.GameLog
import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/**
 * 氷の剣（クエスト「まいどおおきに」でショップに並ぶ）。
 * 当てた相手を一撃で倒すが、一度当てると砕け散る。
 */
object IceSwordItem : CustomItem(), Listener {
    override val id = "ice_sword"
    override val material = Material.DIAMOND_SWORD
    override val displayName = "氷の剣"
    override val description = listOf("[アイテム説明]", "当てた相手を一撃で倒す", "一度当てると砕け散る")
    override val itemModel = null
    override val hasRightClickEffect = false
    override val amount = 1

    override fun create(amount: Int): ItemStack {
        val item = super.create(amount)
        val meta = item.itemMeta ?: return item
        meta.displayName(Component.text(displayName, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false))
        meta.lore(description.map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })
        meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES)
        item.itemMeta = meta
        return com.eastcompany.eastsub.jinro.game.quest.QuestModels.apply(item, com.eastcompany.eastsub.jinro.game.quest.QuestModels.ICE_SWORD)
    }

    private fun isIceSword(item: ItemStack?): Boolean =
        item != null && item.hasItemMeta() &&
            item.itemMeta.persistentDataContainer.get(ITEM_ID_KEY, PersistentDataType.STRING) == id

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun onHit(event: EntityDamageByEntityEvent) {
        val attacker = event.damager as? Player ?: return
        val target = event.entity as? LivingEntity ?: return
        val hand = attacker.inventory.itemInMainHand
        if (!isIceSword(hand)) return

        if (target is Player) GameLog.markKill(target.uniqueId, attacker.name, "氷の剣")
        event.damage = 1000.0

        // 一度当てたら砕ける
        hand.amount = hand.amount - 1
        attacker.world.playSound(attacker.location, Sound.BLOCK_GLASS_BREAK, 1f, 1.2f)
    }
}
