package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import net.kyori.adventure.key.Key
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.data.Ageable
import org.bukkit.entity.Interaction
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockFadeEvent
import org.bukkit.event.block.MoistureChangeEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.ItemStack

class ResourceListener(private val plugin: Jinro) : Listener {

    /**
     * 通常ブロック破壊（鉄鉱石・木）
     */
    @EventHandler
    fun onBlockBreak(event: BlockBreakEvent) {
        val block = event.block
        val loc = block.location // 💡 ブロックの座標（X, Y, Z の完全な整数マス座標）

        // 💡 マップからその場所のリソースデータを取得（なければ対象外）
        val manager = JinroGameManager.resourceManager ?: return
        val resourceData = manager.resourceRegistry.remove(loc) ?: return

        event.isDropItems = false
        val player = event.player
        player.inventory.addItem(ItemStack(Material.EMERALD, 1))

        // 💡 マップに登録されているDisplayエンティティをピンポイントで削除（巻き込みゼロ）
        resourceData.displayUuid?.let { plugin.server.getEntity(it)?.remove() }
        resourceData.selectDisplayUuid?.let { plugin.server.getEntity(it)?.remove() }

        player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 1.0F, 1.0F)
    }

    /**
     * 小麦の下の耕地は近くに水がないため、乾燥して土に戻らないように止める
     */
    @EventHandler(ignoreCancelled = true)
    fun onMoistureChange(event: MoistureChangeEvent) {
        val manager = JinroGameManager.resourceManager ?: return
        if (event.block.location in manager.farmlandLocations) event.isCancelled = true
    }

    /** 試合中、キノコが広がってキノコの資源の場所に本物のキノコが生えないようにする */
    @EventHandler(ignoreCancelled = true)
    fun onMushroomSpread(event: org.bukkit.event.block.BlockSpreadEvent) {
        if (!JinroGameManager.isGameRunning) return
        if (event.newState.type in com.eastcompany.eastsub.jinro.manager.utils.REAL_MUSHROOMS) event.isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun onBlockFade(event: BlockFadeEvent) {
        if (event.block.type != Material.FARMLAND) return
        val manager = JinroGameManager.resourceManager ?: return
        if (event.block.location in manager.farmlandLocations) event.isCancelled = true
    }

    /**
     * 右クリック（チェスト専用）
     */
    @EventHandler
    fun onPlayerInteractEntity(event: PlayerInteractEntityEvent) {
        val clickedEntity = event.rightClicked
        if (clickedEntity !is Interaction) return

        // 💡 Interactionの足元ブロックの座標を取得
        val loc = clickedEntity.location.block.location
        val manager = JinroGameManager.resourceManager ?: return
        val resourceData = manager.resourceRegistry[loc] ?: return

        // 💡 型の中身がCHESTの場合のみ右クリック回収を進行
        if (resourceData.material == Material.CHEST) {
            val processed = handleInteractionPickup(event.player, clickedEntity)
            if (processed) event.isCancelled = true
        } else {
            event.isCancelled = true
        }
    }

    /**
     * 左クリック（攻撃）
     */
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
     * インタラクション経由での回収（花、小麦、チェスト専用共通ロジック）
     */
    private fun handleInteractionPickup(player: Player, interaction: Interaction): Boolean {
        // 💡 Interactionの足元ブロックの座標をキーにする
        val loc = interaction.location.block.location
        val manager = JinroGameManager.resourceManager ?: return false

        // 💡 マップからデータを取り出し、同時にマップから消去
        val resourceData = manager.resourceRegistry.remove(loc) ?: return false

        val world = loc.world ?: return false
        val centerLoc = loc.clone().add(0.5, 0.5, 0.5)

        // 青い花・キノコ・小麦・宝箱は 50% の確率でしかエメラルドが出ない（ほかは必ず出る）
        val isHalfChance = resourceData.material in setOf(Material.CORNFLOWER, Material.RED_MUSHROOM, Material.WHEAT, Material.CHEST)
        if (!isHalfChance || kotlin.random.Random.nextBoolean()) {
            player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 1.0F, 1.0F)
            player.inventory.addItem(ItemStack(Material.EMERALD, 1))
        } else {
            player.sendActionBar(net.kyori.adventure.text.Component.text("はずれ…エメラルドは出なかった", net.kyori.adventure.text.format.NamedTextColor.GRAY))
        }

        // 💡 保持していたMaterialに応じてエフェクトを完全に確実な分岐で実行
        when (resourceData.material) {
            Material.CORNFLOWER, Material.RED_MUSHROOM -> {
                val data = resourceData.material.createBlockData()
                world.playSound(centerLoc, data.soundGroup.breakSound, 1.0F, 1.0F)
                world.spawnParticle(Particle.BLOCK, centerLoc, 20, 0.2, 0.2, 0.2, 0.0, data)
            }
            Material.WHEAT -> {
                val data = Material.WHEAT.createBlockData()
                if (data is Ageable) {
                    data.age = data.maximumAge
                }
                world.playSound(centerLoc, data.soundGroup.breakSound, 1.0F, 1.0F)
                world.spawnParticle(Particle.BLOCK, centerLoc, 20, 0.2, 0.2, 0.2, 0.0, data)
            }
            Material.CHEST -> {
                val sound = net.kyori.adventure.sound.Sound.sound(Key.key("minecraft:open_chest"), net.kyori.adventure.sound.Sound.Source.MASTER, 1.0f, 1.0f)
                world.playSound(sound, centerLoc.x, centerLoc.y, centerLoc.z) // 宝箱の場所で鳴らす（ワールド全体に聞こえないように）
                // ふたが開いてから消える（元のデータパックと同じアニメーション）
                com.eastcompany.eastsub.jinro.manager.utils.TreasureChest.open(world, resourceData.displayUuid, resourceData.selectDisplayUuid)
                interaction.remove()
                return true
            }
            else -> {}
        }

        // 💡 データ内に保持されている各Displayをピンポイントで消去（1ミリのはみ出しも関係なし）
        resourceData.displayUuid?.let { world.getEntity(it)?.remove() }
        resourceData.selectDisplayUuid?.let { world.getEntity(it)?.remove() }

        interaction.remove()
        return true
    }
}