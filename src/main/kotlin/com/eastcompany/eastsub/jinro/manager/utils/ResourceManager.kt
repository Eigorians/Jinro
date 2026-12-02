package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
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
import java.util.UUID
import kotlin.random.Random

// 💡 1で定義したデータクラス
data class ResourceData(
    val material: Material,
    val displayUuid: UUID?,
    val selectDisplayUuid: UUID?
)

/**
 * 小麦を置くマスを返す。地面（耕地などの固体ブロック）を指している場合は1つ上のマスにする。
 * 耕地は高さ15/16なので、その上に立つと足元の座標が耕地そのものになり、1マス下にずれるため。
 */
fun wheatSpotOf(loc: Location): Location =
    if (loc.block.type.isSolid) loc.clone().add(0.0, 1.0, 0.0) else loc

/** キノコの資源の見た目（ランダムに選ぶ） */
val MUSHROOM_LOOKS = listOf(Material.RED_MUSHROOM, Material.BROWN_MUSHROOM, Material.CRIMSON_FUNGUS, Material.WARPED_FUNGUS)

/** 壊す対象の本物のキノコ（ブロック） */
val REAL_MUSHROOMS = setOf(Material.RED_MUSHROOM, Material.BROWN_MUSHROOM, Material.CRIMSON_FUNGUS, Material.WARPED_FUNGUS)

class ResourceManager(private val plugin: Jinro) {

    private val spawnedEntities = mutableSetOf<UUID>()

    // 小麦の下に敷いた耕地の座標（乾燥・土化を止めるため）
    val farmlandLocations = HashSet<Location>()

    /** この試合で出したリソースエンティティかどうか */
    fun isActiveEntity(uuid: UUID): Boolean = uuid in spawnedEntities

    companion object {
        const val MANAGER_KEY_NAME = "resource_manager_spawned"
    }
    // 変更したブロックの「変更前」の状態（復元用）。最初に記録した値を元の状態として保持する
    private val originalBlocks = LinkedHashMap<Location, BlockData>()

    private fun rememberOriginal(block: Block) {
        originalBlocks.putIfAbsent(block.location, block.blockData.clone())
    }

    private fun rememberCandidate(candidate: ResourceCandidate) {
        val block = candidate.location.block
        rememberOriginal(block)
        if (candidate.type == ResourceType.WHEAT) {
            rememberOriginal(block.getRelative(BlockFace.DOWN))
        }
        if (candidate.type == ResourceType.MUSHROOM) clearRealMushrooms(block)
    }

    /**
     * キノコの場所に本物のキノコ（ブロック）が生えていたら壊す。
     * 見た目のキノコと重なったり、真下の本物のキノコの上に浮いて見えたりしないように、その場所と真下の両方を見る。
     * 壊す前の状態は覚えておき、試合が終わったら元に戻す
     */
    private fun clearRealMushrooms(block: Block) {
        for (b in listOf(block, block.getRelative(BlockFace.DOWN))) {
            if (b.type in REAL_MUSHROOMS) {
                rememberOriginal(b)
                b.setType(Material.AIR, false)
            }
        }
    }

    private val managerKey = NamespacedKey(plugin, MANAGER_KEY_NAME)

    // 💡 単純明快：ロケーションをキーに、すべてのリソースデータを一括管理するマップ
    val resourceRegistry = HashMap<Location, ResourceData>()

    private enum class ResourceType {
        FLOWER, IRON, WOOD, CHEST, WHEAT, MUSHROOM
    }

    private data class ResourceCandidate(val location: Location, val type: ResourceType)

    /** 資源ごとのクリック範囲（Interaction）。時間外で片付けるときに消す */
    private val interactionIds = HashMap<Location, UUID>()
    /** ハズレの小麦の見た目。当たりになったら消す */
    private val wheatDummies = HashMap<Location, UUID>()

    private fun keyOf(candidate: ResourceCandidate): Location = candidate.location.block.location

    /**
     * 資源を出す。
     * ・reset = true（試合開始）：いったん全部片付けてから amount 個出す
     * ・reset = false（昼夜の切り替え）：今ある資源は残したまま、空いている場所に amount 個を足す
     *   （時間帯で出せなくなった資源＝昼の青い花・夜の小麦だけは片付ける）
     */
    fun spawnRandomResources(amount: Int, reset: Boolean = false) {
        if (reset) clearAllResources()

        val currentMap = plugin.configManager.gameConfig.selectedMap
        val mapData = plugin.configManager.gameConfig.mapData[currentMap] ?: return

        val allCandidates = mutableListOf<ResourceCandidate>()
        mapData.resourceFlowers.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.FLOWER)) }
        mapData.resourceIrons.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.IRON)) }
        mapData.resourceWoods.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.WOOD)) }
        mapData.resourceChests.forEach { allCandidates.add(ResourceCandidate(it, ResourceType.CHEST)) }
        mapData.resourceWheats.forEach { allCandidates.add(ResourceCandidate(wheatSpotOf(it), ResourceType.WHEAT)) }
        mapData.resourceMushrooms.forEach { allCandidates.add(ResourceCandidate(wheatSpotOf(it), ResourceType.MUSHROOM)) }

        allCandidates.shuffle()

        // 時間帯で出せない資源は、必ずハズレ扱いにする
        //   青い花：夜だけ  ／  小麦：朝（昼）だけ
        val isNight = com.eastcompany.eastsub.jinro.manager.JinroGameManager.currentPhase == com.eastcompany.eastsub.jinro.game.JinroPhase.NIGHT
        val (allowed, outOfTime) = allCandidates.partition { candidate ->
            when (candidate.type) {
                ResourceType.FLOWER -> isNight
                ResourceType.WHEAT -> !isNight
                else -> true
            }
        }

        // 1. 時間帯で出せなくなった資源を片付ける
        outOfTime.forEach { deactivate(keyOf(it)) }

        // 2. 空いている場所（今資源がない場所）から amount 個を新しく出す
        allowed.filter { keyOf(it) !in resourceRegistry }.take(amount).forEach { activate(it) }

        // 3. 資源のない場所は、ハズレの見た目（丸石・原木など）にしておく
        allCandidates.filter { keyOf(it) !in resourceRegistry }.forEach { setInactive(it) }
    }

    /** 出ている資源を片付ける（エンティティを消す。見た目は setInactive で戻す） */
    private fun deactivate(key: Location) {
        val data = resourceRegistry.remove(key)
        data?.displayUuid?.let { plugin.server.getEntity(it)?.remove() }
        data?.selectDisplayUuid?.let { plugin.server.getEntity(it)?.remove() }
        interactionIds.remove(key)?.let { plugin.server.getEntity(it)?.remove() }
    }

    /** 当たり（エメラルドが取れる資源）を出す */
    private fun activate(candidate: ResourceCandidate) {
        val loc = candidate.location
        val block = loc.block
        val key = keyOf(candidate)
        rememberCandidate(candidate)
        wheatDummies.remove(key)?.let { plugin.server.getEntity(it)?.remove() }
        // 前に取られた資源のクリック範囲が残っていれば消す
        interactionIds.remove(key)?.let { plugin.server.getEntity(it)?.remove() }

        when (candidate.type) {
            ResourceType.FLOWER -> {
                block.type = Material.AIR
                val displayId = spawnDummyBlockDisplay(loc, Material.CORNFLOWER)
                spawnFlowerInteraction(loc)
                val markerId = spawnMarkerDisplay(loc, Material.CORNFLOWER, "minecraft:other/select_block_small")
                resourceRegistry[key] = ResourceData(Material.CORNFLOWER, displayId, markerId)
            }
            ResourceType.IRON -> {
                block.type = Material.IRON_ORE
                val displayId = spawnDummyBlockDisplay(loc, Material.IRON_ORE)
                val markerId = spawnMarkerDisplay(loc, Material.IRON_ORE, "minecraft:other/select_block")
                resourceRegistry[key] = ResourceData(Material.IRON_ORE, displayId, markerId)
            }
            ResourceType.WOOD -> {
                block.type = Material.STRIPPED_OAK_WOOD
                val displayId = spawnDummyBlockDisplay(loc, Material.OAK_LOG)
                val markerId = spawnMarkerDisplay(loc, Material.OAK_LOG, "minecraft:other/select_block")
                resourceRegistry[key] = ResourceData(Material.STRIPPED_OAK_WOOD, displayId, markerId)
            }
            ResourceType.CHEST -> {
                block.type = Material.AIR
                // 元のデータパックの宝箱（下の箱・ふた）。ふたの ID は selectDisplayUuid に入れておく
                val ids = TreasureChest.spawn(loc, Random.Default.nextInt(4) * 90f) { e ->
                    e.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
                    spawnedEntities.add(e.uniqueId)
                }
                spawnChestInteraction(loc)
                resourceRegistry[key] = ResourceData(Material.CHEST, ids?.first, ids?.second)
            }
            ResourceType.WHEAT -> {
                placeFarmland(block)
                block.type = Material.AIR
                val displayId = spawnDummyWheatDisplay(loc, true)
                spawnWheatInteraction(loc)
                val markerId = spawnMarkerDisplay(loc, Material.WHEAT, "minecraft:other/select_block")
                resourceRegistry[key] = ResourceData(Material.WHEAT, displayId, markerId)
            }
            ResourceType.MUSHROOM -> {
                // 本物のブロックは置かない（明るさや足場で壊れないように見た目だけ）
                block.type = Material.AIR
                // 見た目はキノコ（赤・茶色）とネザーのキノコ（真紅・歪んだ）からランダム。資源としてはどれも同じ
                val look = MUSHROOM_LOOKS.random()
                val displayId = spawnDummyBlockDisplay(loc, look)
                spawnFlowerInteraction(loc)
                val markerId = spawnMarkerDisplay(loc, Material.RED_MUSHROOM, "minecraft:other/select_block_small")
                resourceRegistry[key] = ResourceData(Material.RED_MUSHROOM, displayId, markerId)
            }
        }
    }

    /** ハズレ（資源のない場所）の見た目 */
    private fun setInactive(candidate: ResourceCandidate) {
        val block = candidate.location.block
        val key = keyOf(candidate)
        rememberCandidate(candidate)
        when (candidate.type) {
            ResourceType.IRON -> block.type = Material.COBBLESTONE
            ResourceType.WOOD -> block.type = Material.OAK_LOG
            ResourceType.FLOWER, ResourceType.MUSHROOM -> block.type = Material.AIR
            ResourceType.WHEAT -> {
                placeFarmland(block)
                block.type = Material.AIR
                // 見た目だけの小麦（まだ出していなければ）
                val existing = wheatDummies[key]?.let { plugin.server.getEntity(it) }
                if (existing == null || !existing.isValid) {
                    spawnDummyWheatDisplay(candidate.location, false)?.let { wheatDummies[key] = it }
                }
            }
            ResourceType.CHEST -> {}
        }
    }

    private fun placeFarmland(block: Block) {
        val underBlock = block.getRelative(BlockFace.DOWN)
        underBlock.type = Material.FARMLAND
        farmlandLocations.add(underBlock.location)
        val farmlandData = underBlock.blockData as? org.bukkit.block.data.type.Farmland
        farmlandData?.let {
            it.moisture = it.maximumMoisture
            underBlock.blockData = it
        }
    }

    // --- 各種生成メソッド（すべて生成したUUIDを返すように統一） ---

    private fun spawnDummyBlockDisplay(loc: Location, material: Material): UUID? {
        val world = loc.world ?: return null
        var id: UUID? = null
        val spawnLoc = loc.clone().apply { x = blockX + 0.5; y = blockY.toDouble(); z = blockZ + 0.5 }

        world.spawn(spawnLoc, BlockDisplay::class.java) { display ->
            display.block = material.createBlockData()
            display.viewRange = 40.0f
            // 鉄・木のようなフルブロックは、ブロックの中にいて暗く映るので、周りの明るさに合わせる。
            // 花・キノコは今までどおり常に明るく（目立たせる）
            display.brightness = if (material == Material.OAK_LOG || material == Material.IRON_ORE) {
                surroundingBrightness(loc)
            } else Display.Brightness(15, 15)

            if (material == Material.OAK_LOG || material == Material.IRON_ORE) {
                val scale = Vector3f(1.0005f, 1.0005f, 1.0005f)
                val translation = Vector3f(-0.50025f, -0.00025f, -0.50025f)
                display.transformation = Transformation(translation, Quaternionf(), scale, Quaternionf())
            } else if (material == Material.CORNFLOWER || material in MUSHROOM_LOOKS) {
                val translation = Vector3f(-0.5f, 0.0f, -0.5f)
                display.transformation = Transformation(translation, Quaternionf(), Vector3f(1.0f, 1.0f, 1.0f), Quaternionf())
            }
            display.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(display.uniqueId)
            id = display.uniqueId
        }
        return id
    }

    /**
     * ブロックの上下左右前後（6面）で、いちばん明るい所の明るさ（ブロックの光・空の光）。
     * 空の光は昼夜でクライアントが暗くするので、夜は夜らしく暗く見える
     */
    private fun surroundingBrightness(loc: Location): Display.Brightness {
        val block = loc.block
        var blockLight = 0
        var skyLight = 0
        for (face in listOf(org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN, org.bukkit.block.BlockFace.NORTH,
            org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST)) {
            val side = block.getRelative(face)
            if (side.type.isOccluding) continue
            blockLight = maxOf(blockLight, side.lightFromBlocks.toInt())
            skyLight = maxOf(skyLight, side.lightFromSky.toInt())
        }
        return Display.Brightness(blockLight, skyLight)
    }

    private fun spawnDummyWheatDisplay(loc: Location, isBrightness: Boolean): UUID? {
        val world = loc.world ?: return null
        var id: UUID? = null
        val spawnLoc = loc.clone().apply { x = blockX + 0.5; y = blockY.toDouble(); z = blockZ + 0.5 }

        world.spawn(spawnLoc, BlockDisplay::class.java) { display ->
            val wheatData = Material.WHEAT.createBlockData() as Ageable
            wheatData.age = wheatData.maximumAge
            display.block = wheatData
            display.viewRange = 40.0f
            if (isBrightness) display.brightness = Display.Brightness(15, 15)

            val translation = Vector3f(-0.5f, 0.0f, -0.5f)
            display.transformation = Transformation(translation, Quaternionf(), Vector3f(1.0f, 1.0f, 1.0f), Quaternionf())
            display.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(display.uniqueId)
            id = display.uniqueId
        }
        return id
    }

    private fun spawnMarkerDisplay(loc: Location, material: Material, model: String): UUID? {
        val world = loc.world ?: return null
        var id: UUID? = null
        val spawnLoc = loc.clone().apply { x = blockX + 0.5; y = blockY + 0.5; z = blockZ + 0.5 }

        world.spawn(spawnLoc, ItemDisplay::class.java) { display ->
            val item = ItemStack(material).apply {
                itemMeta = itemMeta?.apply {
                    NamespacedKey.fromString(model)?.let { modelKey -> this.itemModel = modelKey }
                }
            }
            display.setItemStack(item)
            display.viewRange = 10.0f
            display.brightness = Display.Brightness(15, 15)
            display.transformation = Transformation(Vector3f(0f, 0f, 0f), Quaternionf(), Vector3f(1.001f, 1.001f, 1.001f), Quaternionf())
            display.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(display.uniqueId)
            id = display.uniqueId
        }
        return id
    }

    private fun spawnActiveChestDisplay(loc: Location): UUID? {
        val world = loc.world ?: return null
        var id: UUID? = null
        val centerLoc = loc.clone().apply { x = blockX + 0.5; y = blockY + 0.7; z = blockZ + 0.5; yaw = Random.Default.nextFloat() * 360f }

        world.spawn(centerLoc, ItemDisplay::class.java) { display ->
            display.setItemStack(ItemStack(Material.CHEST))
            display.transformation = Transformation(Vector3f(0f, -0.3f, 0f), Quaternionf(), Vector3f(0.6001f, 0.6001f, 0.6001f), Quaternionf())
            display.brightness = Display.Brightness(15, 15)
            display.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(display.uniqueId)
            id = display.uniqueId
        }
        return id
    }

    private fun spawnFlowerInteraction(loc: Location) {
        val world = loc.world ?: return
        val centerLoc = loc.clone().apply { x = blockX + 0.5; y = blockY + 0.1; z = blockZ + 0.5 }
        world.spawn(centerLoc, Interaction::class.java) { interaction ->
            interaction.interactionWidth = 0.6f
            interaction.interactionHeight = 0.6f
            interaction.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(interaction.uniqueId)
            interactionIds[loc.block.location] = interaction.uniqueId
            interaction.isResponsive = true
        }
    }

    private fun spawnWheatInteraction(loc: Location) {
        val world = loc.world ?: return
        val centerLoc = loc.clone().apply { x = blockX + 0.5; y = blockY.toDouble(); z = blockZ + 0.5 }
        world.spawn(centerLoc, Interaction::class.java) { interaction ->
            interaction.interactionWidth = 1.0f
            interaction.interactionHeight = 1.0f
            interaction.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(interaction.uniqueId)
            interactionIds[loc.block.location] = interaction.uniqueId
            interaction.isResponsive = true
        }
    }

    private fun spawnChestInteraction(loc: Location) {
        val world = loc.world ?: return
        val centerLoc = loc.clone().apply { x = blockX + 0.5; y = blockY.toDouble(); z = blockZ + 0.5 }
        world.spawn(centerLoc, Interaction::class.java) { interaction ->
            interaction.interactionWidth = 0.6f
            interaction.interactionHeight = 0.6f
            interaction.persistentDataContainer.set(managerKey, PersistentDataType.BOOLEAN, true)
            spawnedEntities.add(interaction.uniqueId)
            interactionIds[loc.block.location] = interaction.uniqueId
            interaction.isResponsive = true
        }
    }

    /** 夜の間、咲いている花の周りにキラキラ光る粒を出す（JinroTimeManager などから定期的に呼ぶ） */
    fun sparkleFlowers() {
        resourceRegistry.forEach { (loc, data) ->
            if (data.material != Material.CORNFLOWER) return@forEach
            val world = loc.world ?: return@forEach
            val center = loc.clone().add(0.5, 0.4, 0.5)
            world.spawnParticle(org.bukkit.Particle.END_ROD, center, 1, 0.2, 0.25, 0.2, 0.005)
            world.spawnParticle(org.bukkit.Particle.WAX_OFF, center, 2, 0.25, 0.3, 0.25, 0.0)
        }
    }

    fun clearAllResources() {
        // 💡 リセット時にマップをクリア
        resourceRegistry.clear()
        farmlandLocations.clear()
        interactionIds.clear()
        wheatDummies.clear()

        // 💡 設置前に記録した元のブロックへ完全に復元する（地形を恒久的に変えない）
        originalBlocks.entries.reversed().forEach { (loc, data) ->
            loc.block.setBlockData(data, false)
        }
        originalBlocks.clear()

        spawnedEntities.forEach { uuid ->
            val entity = plugin.server.getEntity(uuid)
            entity?.remove()
        }
        spawnedEntities.clear()

        // バックアップ用の全エンティティ削除処理
        val currentMap = plugin.configManager.gameConfig.selectedMap
        val mapData = plugin.configManager.gameConfig.mapData[currentMap]
        val worlds = mutableSetOf<World>()
        mapData?.resourceChests?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceFlowers?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceIrons?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceWoods?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceWheats?.mapNotNull { it.world }?.let { worlds.addAll(it) }
        mapData?.resourceMushrooms?.mapNotNull { it.world }?.let { worlds.addAll(it) }

        worlds.forEach { world ->
            world.entities.forEach { entity ->
                if (entity.persistentDataContainer.has(managerKey, PersistentDataType.BOOLEAN)) {
                    entity.remove()
                }
            }
        }
    }
}