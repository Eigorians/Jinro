package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import net.kyori.adventure.key.Key
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.data.Ageable
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

class ResourceListener(private val plugin: Jinro) : Listener {

    private val managerKey = NamespacedKey(plugin, "resource_manager_spawned")
    private val resourceTypeKey = NamespacedKey(plugin, "resource_display_type")

    /**
     * 💡 復元: 鉄鉱石と木ブロックが通常破壊（長押し）された時の回収処理
     */
    @EventHandler
    fun onBlockBreak(event: BlockBreakEvent) {
        val block = event.block
        val material = block.type

        if (material != Material.IRON_ORE && material != Material.STRIPPED_OAK_WOOD) return

        event.isDropItems = false
        val player = event.player

        player.inventory.addItem(ItemStack(Material.EMERALD, 1))

        val centerLoc = block.location.clone().add(0.5, 0.5, 0.5)

        // 被せていたBlockDisplayやマーカー(ItemDisplay)をまとめて撤去
        block.world.getNearbyEntities(centerLoc, 0.6, 0.6, 0.6) { it is ItemDisplay || it is BlockDisplay }.forEach { entity ->
            if (entity.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) {
                entity.remove()
            }
        }
        player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 1.0F, 1.0F)
    }

    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        val clickedEntity = event.rightClicked
        if (clickedEntity !is Interaction) return
        if (!clickedEntity.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) return

        val block = clickedEntity.location.block
        val world = clickedEntity.world

        val hasResourceDisplay = world.getNearbyEntities(clickedEntity.location, 0.6, 0.6, 0.6) { it is BlockDisplay }
            .any { it.persistentDataContainer.has(resourceTypeKey, PersistentDataType.STRING) }

        // チェスト（土台ブロックがAIRかつ、周りに花や小麦の偽装Displayがない）のみ右クリックを許可
        if (block.type == Material.AIR && !hasResourceDisplay) {
            val processed = handleInteractionPickup(event.player, clickedEntity)
            if (processed) event.isCancelled = true
        } else {
            event.isCancelled = true
        }
    }

    @EventHandler
    fun onPlayerAttackEntity(event: PrePlayerAttackEntityEvent) {
        val clickedEntity = event.attacked
        if (clickedEntity !is Interaction) return

        val processed = handleInteractionPickup(event.player, clickedEntity)
        if (processed) {
            event.isCancelled = true
        }
    }

    /**
     * インタラクション経由での回収（花、小麦、チェスト専用）
     */
    private fun handleInteractionPickup(player: Player, interaction: Interaction): Boolean {
        if (!interaction.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) return false
        if (!interaction.isValid) return false

        val loc = interaction.location
        val world = loc.world ?: return false

        val centerLoc = loc.clone().add(0.0, 0.5, 0.0)

        val nearbyBlockDisplays = world.getNearbyEntities(loc, 0.6, 0.6, 0.6) { it is BlockDisplay }
            .mapNotNull { it.persistentDataContainer.get(resourceTypeKey, PersistentDataType.STRING) }

        player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 1.0F, 1.0F)
        player.inventory.addItem(ItemStack(Material.EMERALD, 1))

        when {
            nearbyBlockDisplays.contains("FLOWER") -> {
                val data = Material.CORNFLOWER.createBlockData()
                world.playSound(centerLoc, data.soundGroup.breakSound, 1.0F, 1.0F)
                world.spawnParticle(Particle.BLOCK, centerLoc, 20, 0.2, 0.2, 0.2, 0.0, data)
            }
            nearbyBlockDisplays.contains("WHEAT") -> {
                val data = Material.WHEAT.createBlockData()
                if (data is Ageable) {
                    data.age = data.maximumAge
                }
                world.playSound(centerLoc, data.soundGroup.breakSound, 1.0F, 1.0F)
                world.spawnParticle(Particle.BLOCK, centerLoc, 20, 0.2, 0.2, 0.2, 0.0, data)
            }
            else -> {
                // チェスト
                val sound = net.kyori.adventure.sound.Sound.sound(Key.key("minecraft:open_chest"), net.kyori.adventure.sound.Sound.Source.MASTER, 1.0f, 1.0f)
                world.playSound(sound)
            }
        }

        interaction.remove()

        world.getNearbyEntities(loc, 0.6, 0.6, 0.6) { it is ItemDisplay || it is BlockDisplay }.forEach { entity ->
            if (entity.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) {
                entity.remove()
            }
        }

        return true
    }
}