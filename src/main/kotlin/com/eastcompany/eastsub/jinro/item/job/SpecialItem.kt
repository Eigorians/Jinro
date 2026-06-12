package com.eastcompany.eastsub.jinro.item.job

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.AbilityStatus
import com.eastcompany.eastsub.jinro.config.AbilityValues
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

abstract class SpecialItem {
    abstract val tag: String
    abstract val displayName: String
    abstract val lore: List<String>
    abstract val role: Role
    abstract val model_key: String
    abstract val cooldown_model_key: String

    open val material: Material = Material.STICK
    private val plugin: Jinro get() = Jinro.instance
    open val syncedCooldownTags: List<String> = emptyList()

    fun getAbilityValues(): AbilityValues {
        val abilityValues = Jinro.instance.roleConfigManager.getAbilityValues(tag)

        if(abilityValues.maxUses == 0)abilityValues.denymaxUsess = true

        return Jinro.instance.roleConfigManager.getAbilityValues(tag) ?: AbilityValues()
    }

    fun create(): ItemStack {
        return ItemStack(material).apply {
            itemMeta = itemMeta?.apply {
                this.displayName(Component.text(this@SpecialItem.displayName))
                this.lore(this@SpecialItem.lore.map { Component.text(it) })
                this.persistentDataContainer.set(JinroKeys.ITEM_TAG, PersistentDataType.STRING, this@SpecialItem.tag)

                val fullModelString = if (this@SpecialItem.model_key.contains(":")) {
                    this@SpecialItem.model_key
                } else {
                    "minecraft:skill/${this@SpecialItem.model_key}"
                }

                NamespacedKey.fromString(fullModelString)?.let { modelKey ->
                    this.itemModel = modelKey
                }
            }
        }
    }

    fun createCooldownItem(): ItemStack {
        val cooltimeKey = NamespacedKey(plugin, this.cooldown_model_key)
        return ItemStack(material).apply {
            itemMeta = itemMeta?.apply {
                this.displayName(Component.text(this@SpecialItem.displayName + " -使用不能-"))
                this.lore(this@SpecialItem.lore.map { Component.text(it) })

                this.persistentDataContainer.set(JinroKeys.ITEM_TAG, PersistentDataType.STRING, this@SpecialItem.tag)
                this.persistentDataContainer.set(cooltimeKey, PersistentDataType.BYTE, 1.toByte())

                val fullModelString = if (this@SpecialItem.cooldown_model_key.contains(":")) {
                    this@SpecialItem.cooldown_model_key
                } else {
                    "minecraft:skill/${this@SpecialItem.cooldown_model_key}"
                }

                NamespacedKey.fromString(fullModelString)?.let { modelKey ->
                    this.itemModel = modelKey
                }
            }
        }
    }

    @EventHandler
    fun onPlayerDropItem(event: PlayerDropItemEvent) {
        if (!JinroGameManager.isGameRunning) return
        val itemStack = event.itemDrop.itemStack
        val meta = itemStack.itemMeta ?: return

        if (meta.persistentDataContainer.has(JinroKeys.ITEM_TAG, PersistentDataType.STRING)) {
            event.isCancelled = true
            event.player.sendMessage(Component.text("⚠️ 試合中に役職専用アイテムを捨てることはできません。", NamedTextColor.RED))
        }
    }

    /**
     * 💡 使用可能かどうかの条件チェック（回数制限・クールダウン日数）
     */
    fun canUse(status: AbilityStatus): Boolean {
        if (getAbilityValues().denymaxUsess && getAbilityValues().maxUses > 0) {
            if (status.useCount >= getAbilityValues().maxUses) return false
        }
        if (status.daysSinceLastUse < getAbilityValues().cooldownDays) {
            return false
        }
        return true
    }

    open fun onRightClick(player: Player, gamePlayer: GamePlayer, event: PlayerInteractEvent): Boolean {
        return false
    }


}