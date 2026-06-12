package com.eastcompany.eastsub.jinro.game

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.data.Ageable
import org.bukkit.entity.BlockDisplay
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.*
import kotlin.random.Random

class ResourceManager(private val plugin: Jinro) {

    private val spawnedEntities = mutableListOf<UUID>()
    private val placedBlockLocations = mutableListOf<Location>()

    private val managerKey = NamespacedKey(plugin, "resource_manager_spawned")
    private val resourceTypeKey = NamespacedKey(plugin, "resource_display_type")

    // 資源の種類を識別するための内部列挙型
    private enum class ResourceType {
        FLOWER, IRON, WOOD, CHEST, WHEAT
    }

    // 座標と資源タイプをセットで管理するデータクラス
    private data class ResourceCandidate(val location: Location, val type: ResourceType)

    /**
     * 💡 仕様変更: 全資源の合計が amount 個になるように生成
     */
    fun spawnRandomResources(amount: Int) {
        clearAllResources()

        val currentMap = plugin.configManager.gameConfig.selectedMap
        val mapData = plugin.configManager.gameConfig.mapData[currentMap] ?: return

        // 全ての資源候補地を1つのリストに集約する
        val allCandidates = mutableListOf<ResourceCandidate>()

        mapData.resourceFlowers.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.FLOWER)) }
        mapData.resourceIrons.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.IRON)) }
        mapData.resourceWoods.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.WOOD)) }
        mapData.resourceChests.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.CHEST)) }
        mapData.resourceWheats.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.WHEAT)) }

        // 全体をランダムにシャッフル
        allCandidates.shuffle()

        // 指定数（amount）だけ「当選」として切り分ける
        val luckyTargets = allCandidates.take(amount)
        val unluckyTargets = allCandidates.drop(amount) // 残りはすべて「落選」

        // --- 1. 当選（アクティブな資源）の生成処理 ---
        luckyTargets.forEach { candidate ->
            val loc = candidate.location
            val block = loc.block

            when (candidate.type) {
                ResourceType.FLOWER -> {
                    block.type = Material.AIR
                    placedBlockLocations.add(block.location)
                    spawnFlowerInteraction(loc)
                    spawnDummyBlockDisplay(loc, Material.CORNFLOWER, "FLOWER")
                    spawnMarkerDisplay(loc, Material.CORNFLOWER, "minecraft:other/select_block_small")
                }
                ResourceType.IRON -> {
                    block.type = Material.IRON_ORE
                    placedBlockLocations.add(block.location)
                    spawnDummyBlockDisplay(loc, Material.IRON_ORE, "IRON")
                    spawnMarkerDisplay(loc, Material.IRON_ORE, "minecraft:other/select_block")
                }
                ResourceType.WOOD -> {
                    block.type = Material.STRIPPED_OAK_WOOD
                    placedBlockLocations.add(block.location)
                    spawnDummyBlockDisplay(loc, Material.OAK_LOG, "WOOD")
                    spawnMarkerDisplay(loc, Material.OAK_LOG, "minecraft:other/select_block")
                }
                ResourceType.CHEST -> {
                    // チェストは土台ブロックを変更しない（AIRのまま）
                    spawnActiveChest(loc)
                }
                ResourceType.WHEAT -> {
                    block.type = Material.AIR
                    placedBlockLocations.add(block.location)
                    spawnWheatInteraction(loc)
                    spawnDummyWheatDisplay(loc)
                    spawnMarkerDisplay(loc, Material.WHEAT, "minecraft:other/select_block")
                }
            }
        }

        // --- 2. 💡 新設: 落選（ハズレ箇所）の代替ブロック配置処理 ---
        unluckyTargets.forEach { candidate ->
            val block = candidate.location.block

            when (candidate.type) {
                ResourceType.IRON -> {
                    block.type = Material.COBBLESTONE // 鉄の代わり：丸石
                    placedBlockLocations.add(block.location)
                }
                ResourceType.WOOD -> {
                    block.type = Material.OAK_LOG // 木の代わり：ただのオークの原木
                    placedBlockLocations.add(block.location)
                }
                ResourceType.FLOWER -> {
                    block.type = Material.AIR // 花の代わり：AIR
                    placedBlockLocations.add(block.location)
                }
                ResourceType.WHEAT -> {
                    block.type = Material.WHEAT // 小麦の代わり：ただの小麦ブロック
                    val blockData = block.blockData
                    if (blockData is Ageable) {
                        blockData.age = blockData.maximumAge // 成長度最大
                        block.blockData = blockData
                    }
                    placedBlockLocations.add(block.location)
                }
                ResourceType.CHEST -> {
                    // チェストの代わり：なにもしない
                }
            }
        }
    }

    private fun spawnDummyBlockDisplay(loc: Location, material: Material, typeName: String) {
        val world = loc.world ?: return
        val spawnLoc = loc.clone().apply {
            x = blockX.toDouble()
            y = blockY.toDouble()
            z = blockZ.toDouble()
            yaw = 0f
            pitch = 0f
        }

        world.spawn(spawnLoc, BlockDisplay::class.java) { blockDisplay ->
            blockDisplay.block = material.createBlockData()
            blockDisplay.viewRange = 40.0f
            blockDisplay.brightness = Display.Brightness(15, 15)

            if (material == Material.OAK_LOG || material == Material.IRON_ORE) {
                val scale = Vector3f(1.0005f, 1.0005f, 1.0005f)
                val translation = Vector3f(-0.00025f, -0.00025f, -0.00025f)
                blockDisplay.transformation = Transformation(translation, Quaternionf(), scale, Quaternionf())
            }

            blockDisplay.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            blockDisplay.persistentDataContainer.set(resourceTypeKey, PersistentDataType.STRING, typeName)
            spawnedEntities.add(blockDisplay.uniqueId)
        }
    }

    private fun spawnDummyWheatDisplay(loc: Location) {
        val world = loc.world ?: return
        val spawnLoc = loc.clone().apply {
            x = blockX.toDouble()
            y = blockY.toDouble()
            z = blockZ.toDouble()
            yaw = 0f
            pitch = 0f
        }
        world.spawn(spawnLoc, BlockDisplay::class.java) { blockDisplay ->
            val wheatData = Material.WHEAT.createBlockData() as Ageable
            wheatData.age = wheatData.maximumAge
            blockDisplay.block = wheatData

            blockDisplay.viewRange = 40.0f
            blockDisplay.brightness = Display.Brightness(15, 15)

            blockDisplay.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            blockDisplay.persistentDataContainer.set(resourceTypeKey, PersistentDataType.STRING, "WHEAT")
            spawnedEntities.add(blockDisplay.uniqueId)
        }
    }

    private fun spawnMarkerDisplay(loc: Location, material: Material, model: String) {
        val world = loc.world ?: return
        val spawnLoc = loc.clone().apply {
            x = blockX + 0.5
            y = blockY + 0.5
            z = blockZ + 0.5
            yaw = 0f
            pitch = 0f
        }

        world.spawn(spawnLoc, ItemDisplay::class.java) { itemDisplay ->
            val item = ItemStack(material).apply {
                itemMeta = itemMeta?.apply {
                    NamespacedKey.fromString(model)?.let { modelKey ->
                        this.itemModel = modelKey
                    }
                }
            }
            itemDisplay.setItemStack(item)
            itemDisplay.viewRange = 10.0f
            itemDisplay.brightness = Display.Brightness(15, 15)

            val translation = Vector3f(0.0f, 0.0f, 0.0f)
            val leftRotation = Quaternionf(0.0f, 0.0f, 0.0f, 1.0f)
            val rightRotation = Quaternionf(0.0f, 0.0f, 0.0f, 1.0f)
            val scale = Vector3f(1.001f, 1.001f, 1.001f)
            itemDisplay.transformation = Transformation(translation, leftRotation, scale, rightRotation)

            itemDisplay.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(itemDisplay.uniqueId)
        }
    }

    private fun spawnFlowerInteraction(loc: Location) {
        val world = loc.world ?: return
        val centerLoc = loc.clone().apply {
            x = blockX + 0.5
            y = blockY + 0.1
            z = blockZ + 0.5
        }
        world.spawn(centerLoc, Interaction::class.java) { interaction ->
            interaction.interactionWidth = 0.6f
            interaction.interactionHeight = 0.6f
            interaction.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(interaction.uniqueId)
            interaction.isResponsive = true
        }
    }

    private fun spawnWheatInteraction(loc: Location) {
        val world = loc.world ?: return
        val centerLoc = loc.clone().apply {
            x = blockX + 0.5
            y = blockY.toDouble()
            z = blockZ + 0.5
        }
        world.spawn(centerLoc, Interaction::class.java) { interaction ->
            interaction.interactionWidth = 1.0f
            interaction.interactionHeight = 1.0f
            interaction.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(interaction.uniqueId)
            interaction.isResponsive = true
        }
    }

    private fun spawnActiveChest(loc: Location) {
        val world = loc.world ?: return
        val centerLoc = loc.clone().apply {
            x = blockX + 0.5
            y = blockY + 0.5
            z = blockZ + 0.5
            yaw = Random.nextFloat() * 360f
            pitch = 0f
        }

        world.spawn(centerLoc, ItemDisplay::class.java) { display ->
            display.setItemStack(ItemStack(Material.CHEST))
            val scale = Vector3f(0.6001f, 0.6001f, 0.6001f)

            val translation = Vector3f(0f, -0.3f, 0f)
            display.transformation = Transformation(translation, Quaternionf(), scale, Quaternionf())
            display.brightness = Display.Brightness(15, 15)

            display.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(display.uniqueId)
        }

        val spawn = centerLoc.clone()
        spawn.y -= 0.5
        world.spawn(spawn, Interaction::class.java) { interaction ->
            interaction.interactionWidth = 0.6f
            interaction.interactionHeight = 0.6f
            interaction.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(interaction.uniqueId)
            interaction.isResponsive = true
        }
    }

    fun clearAllResources() {
        placedBlockLocations.forEach { loc ->
            val block = loc.block
            // 💡 ハズレ枠で生成される可能性のある COBBLESTONE と OAK_LOG も一斉消去の対象に含める
            if (block.type == Material.CORNFLOWER || block.type == Material.IRON_ORE ||
                block.type == Material.OAK_LOG || block.type == Material.STRIPPED_OAK_WOOD ||
                block.type == Material.WHEAT || block.type == Material.COBBLESTONE) {
                block.type = Material.AIR
            }
        }
        placedBlockLocations.clear()

        spawnedEntities.forEach { uuid ->
            val entity = plugin.server.getEntity(uuid)
            if (entity != null && entity.isValid) {
                entity.remove()
            }
        }
        spawnedEntities.clear()

        val currentMap = plugin.configManager.gameConfig.selectedMap
        val mapData = plugin.configManager.gameConfig.mapData[currentMap]

        val worlds = mutableSetOf<org.bukkit.World>()
        mapData?.resourceChests?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceFlowers?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceIrons?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceWoods?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceWheats?.mapNotNull { it.world }?.let { worlds.addAll(it) }

        worlds.forEach { world ->
            world.entities.forEach { entity ->
                if (entity.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) {
                    entity.remove()
                }
            }
        }
    }
}