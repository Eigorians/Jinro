package com.eastcompany.eastsub.jinro.listener.task

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.quest.QuestModels
import com.eastcompany.eastsub.jinro.game.quest.QuestPoint
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Ageable
import org.bukkit.entity.*
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.*
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * マップツールを持っている間だけ、登録済みの場所に目印を出す（持っている本人にだけ見える）。
 *
 * ・マップ設定（ロビー・スポーン・ショップなど）とディスプレイ：防具立てにブロックをかぶせた目印
 * ・資源とクエスト：実際に置かれる物の見た目（花・チェスト・納品BOX・リンゴ・落盤の岩など）を光らせて出す
 */
class ToolParticleTask(private val plugin: Jinro) : BukkitRunnable(), Listener {

    // メモリリーク防止のため、Entityオブジェクトの直接保持によって確実に削除可能にする
    private val activeDisplays = mutableMapOf<UUID, MutableList<Entity>>()
    private val currentTrackingMaterial = mutableMapOf<UUID, Material>()

    /** 目印の種類 */
    private sealed interface Marker
    /** 防具立てにブロックをかぶせた目印 */
    private data class Stand(val loc: Location, val material: Material) : Marker
    /** ブロックの見た目（そのマスにぴったり） */
    private data class BlockMarker(val loc: Location, val data: BlockData) : Marker
    /** アイテムの見た目（モデルがあれば使う） */
    private data class ItemMarker(
        val loc: Location, val item: ItemStack, val yOffset: Double = 0.5,
        val scale: Float = 1f, val billboard: Display.Billboard = Display.Billboard.FIXED, val yaw: Float = 0f,
    ) : Marker

    init {
        // イベントリスナーを登録（ログアウト・ワールド変更対策）
        Bukkit.getPluginManager().registerEvents(this, plugin)
    }

    override fun run() {
        val config = plugin.configManager.gameConfig

        for (player in Bukkit.getOnlinePlayers()) {
            val pUuid = player.uniqueId
            val item = player.inventory.itemInMainHand
            val mapName = getToolMapName(item)

            // ツールを持っていない、または有効なマップデータがない場合
            if (mapName == null) {
                if (activeDisplays.containsKey(pUuid)) clearPlayerDisplays(player)
                continue
            }

            val mapData = config.mapData[mapName] ?: continue

            // アイテムタイプが変わっていない場合はスキップ（余計な計算をスキップ）
            if (currentTrackingMaterial[pUuid] == item.type) continue

            val markers = mutableListOf<Marker>()

            when (item.type) {
                Material.WHITE_WOOL -> mapData.lobby?.let { markers += Stand(it, Material.WHITE_WOOL) }
                Material.BLAZE_ROD -> mapData.spawns.forEach { markers += Stand(it, Material.ORANGE_WOOL) }
                in com.eastcompany.eastsub.jinro.item.shop.ShopCategory.entries.map { it.toolMaterial } -> {
                    val category = com.eastcompany.eastsub.jinro.item.shop.ShopCategory.byTool(item.type)!!
                    com.eastcompany.eastsub.jinro.item.shop.ShopCategory.locationsOf(mapData, category).forEach { markers += Stand(it, item.type) }
                }
                Material.IRON_SWORD -> mapData.court?.let { markers += Stand(it, Material.IRON_BLOCK) }
                Material.NETHERITE_SWORD -> mapData.executionPlace?.let { markers += Stand(it, Material.NETHERITE_BLOCK) }
                // マップ範囲：2つの角（ブロックを光らせる）
                Material.GOLDEN_AXE -> listOfNotNull(mapData.areaCorner1, mapData.areaCorner2).forEach { markers += BlockMarker(it, Material.GOLD_BLOCK.createBlockData()) }
                // 転移の炎：魂の焚き火の目印（番号に関係なく全部）
                Material.SOUL_TORCH -> mapData.warpFlames.values.flatten().forEach { markers += BlockMarker(it, Material.SOUL_CAMPFIRE.createBlockData()) }
                // クリスタル：柱はアメジストのブロック、デバフ地点は泣く黒曜石（本体はモデルがそのまま見える）
                Material.AMETHYST_SHARD -> {
                    mapData.crystalPillars.forEach { markers += BlockMarker(it, Material.AMETHYST_BLOCK.createBlockData()) }
                    mapData.crystalDebuffs.forEach { markers += BlockMarker(it, Material.CRYING_OBSIDIAN.createBlockData()) }
                    mapData.crystals.forEach { markers += BlockMarker(it, Material.BUDDING_AMETHYST.createBlockData()) }
                }
                // 石版：登録したブロックの上に目印
                // 石版：モデルがいつも出ているので、目印は足元を光らせるだけ
                Material.CHISELED_DEEPSLATE -> mapData.tablets.forEach { markers += BlockMarker(it.clone().add(0.0, -1.0, 0.0), it.clone().add(0.0, -1.0, 0.0).block.blockData) }
                Material.LODESTONE -> mapData.areaSeeds.forEach { markers += Stand(it.clone().add(0.5, 0.0, 0.5), Material.LODESTONE) }

                // ─── 資源：実際に出てくる物の見た目 ───
                Material.POPPY -> mapData.resourceFlowers.forEach { markers += BlockMarker(it, Material.CORNFLOWER.createBlockData()) }
                Material.CHEST -> mapData.resourceChests.forEach { markers += ItemMarker(it, ItemStack(Material.CHEST)) }
                Material.IRON_ORE -> mapData.resourceIrons.forEach { markers += BlockMarker(it, Material.IRON_ORE.createBlockData()) }
                Material.OAK_LOG -> mapData.resourceWoods.forEach { markers += BlockMarker(it, Material.OAK_LOG.createBlockData()) }
                Material.WHEAT -> mapData.resourceWheats.forEach {
                    val wheat = Material.WHEAT.createBlockData() as Ageable
                    wheat.age = wheat.maximumAge
                    markers += BlockMarker(it, wheat)
                }
                Material.RED_MUSHROOM -> mapData.resourceMushrooms.forEach { markers += BlockMarker(it, Material.RED_MUSHROOM.createBlockData()) }

                // ─── クエスト：実際に置かれる物の見た目 ───
                in QuestPoint.entries.map { it.tool } -> {
                    val point = QuestPoint.byTool(item.type)!!
                    point.of(mapData).forEach { markers += questMarkers(point, it) }
                }

                // ロビーのディスプレイ設置ツール：設置場所に目印を出す（隠れている参加ボタン・ログも場所がわかるように）
                in com.eastcompany.eastsub.jinro.listener.DisplayTools.byMaterial.keys -> {
                    val type = com.eastcompany.eastsub.jinro.listener.DisplayTools.typeOf(item.type)!!
                    plugin.displayConfigManager.getLocation(type)?.let { markers += Stand(it, item.type) }
                }
                else -> {
                    clearPlayerDisplays(player)
                    continue
                }
            }

            // 表示の更新が必要なため一度クリア
            clearPlayerDisplays(player)
            currentTrackingMaterial[pUuid] = item.type

            activeDisplays[pUuid] = markers
                .filter { markerLocation(it).world == player.world }
                .map { spawn(player, it) }
                .toMutableList()
        }
    }

    /** クエスト地点ごとの見た目 */
    private fun questMarkers(point: QuestPoint, loc: Location): List<Marker> = when (point) {
        // 納品BOX：空の箱（向きも本番と同じ）
        QuestPoint.DELIVERY_BOX -> listOf(ItemMarker(loc, model(Material.BARREL, QuestModels.BOX_BREAD?.firstOrNull()), 0.51, yaw = loc.yaw))
        // 地上：ここにモブ（鮭・オオカミなど）が出る
        QuestPoint.GROUND -> listOf(ItemMarker(loc, ItemStack(Material.WOLF_SPAWN_EGG), 0.5, 0.6f, Display.Billboard.CENTER))
        // 空：ファントムが飛ぶ
        QuestPoint.SKY -> listOf(ItemMarker(loc, ItemStack(Material.PHANTOM_SPAWN_EGG), 0.5, 0.8f, Display.Billboard.CENTER))
        // 果実：木になったリンゴ
        QuestPoint.FRUIT -> listOf(ItemMarker(loc, model(Material.APPLE, QuestModels.FRUIT_ON_TREE), 0.5, 0.6f, Display.Billboard.VERTICAL))
        // 水晶：落ちている水晶の欠片
        QuestPoint.CRYSTAL -> listOf(ItemMarker(loc, model(Material.AMETHYST_SHARD, QuestModels.CRYSTAL), 0.3, 0.7f))
        // 落盤：ふさがる 横3×高さ3 の岩
        QuestPoint.CAVE_IN -> caveInBlocks(loc).map { BlockMarker(it, Material.COBBLESTONE.createBlockData()) }
        // 隠し扉：開くと消える壁のブロック（今そこにあるブロックを光らせる）
        QuestPoint.HIDDEN_DOOR -> listOf(BlockMarker(loc, loc.block.blockData))
        // スイッチ：2人が乗る場所
        QuestPoint.SWITCH -> listOf(BlockMarker(loc, Material.STONE_PRESSURE_PLATE.createBlockData()))
        // 剣の台座：置かれる氷の剣
        QuestPoint.SWORD -> listOf(ItemMarker(loc, model(Material.DIAMOND_SWORD, QuestModels.ICE_SWORD_DISPLAY), 0.5, yaw = loc.yaw))
    }

    /** 落盤でふさがるマス（CaveInQuest と同じ形） */
    private fun caveInBlocks(spot: Location): List<Location> {
        val rad = Math.toRadians(spot.yaw.toDouble())
        val forwardX = (-sin(rad)).roundToInt()
        val forwardZ = cos(rad).roundToInt()
        val sideX = -forwardZ
        val sideZ = forwardX
        val base = spot.block
        return (0 until 3).flatMap { h -> (-1..1).map { w -> base.getRelative(sideX * w, h, sideZ * w).location } }
    }

    private fun model(material: Material, model: String?): ItemStack = QuestModels.apply(ItemStack(material), model)

    private fun markerLocation(marker: Marker): Location = when (marker) {
        is Stand -> marker.loc
        is BlockMarker -> marker.loc
        is ItemMarker -> marker.loc
    }

    /** 目印を出す（本人にだけ見える・光る・ワールドに保存しない） */
    private fun spawn(player: Player, marker: Marker): Entity {
        val entity: Entity = when (marker) {
            is Stand -> marker.loc.world.spawn(marker.loc, ArmorStand::class.java) { stand ->
                stand.setGravity(false)
                stand.isMarker = true
                stand.isGlowing = true
                stand.equipment.setHelmet(ItemStack(marker.material))
                stand.equipment.setItemInMainHand(ItemStack(marker.material))
                stand.isVisibleByDefault = false
            }
            is BlockMarker -> {
                val corner = marker.loc.block.location
                corner.world.spawn(corner, BlockDisplay::class.java) { d ->
                    d.block = marker.data
                    d.isGlowing = true
                    d.glowColorOverride = Color.AQUA
                    d.brightness = Display.Brightness(15, 15)
                    d.viewRange = 1.5f
                    // 実際のブロックと重なってちらつかないよう、ほんの少し大きくする
                    d.transformation = Transformation(Vector3f(-0.002f, -0.002f, -0.002f), Quaternionf(), Vector3f(1.004f, 1.004f, 1.004f), Quaternionf())
                    d.isVisibleByDefault = false
                }
            }
            is ItemMarker -> {
                val center = marker.loc.block.location.add(0.5, marker.yOffset, 0.5)
                center.world.spawn(center, ItemDisplay::class.java) { d ->
                    d.setItemStack(marker.item)
                    d.setRotation(marker.yaw, 0f)
                    d.billboard = marker.billboard
                    d.isGlowing = true
                    d.glowColorOverride = Color.AQUA
                    d.brightness = Display.Brightness(15, 15)
                    d.viewRange = 1.5f
                    d.transformation = Transformation(Vector3f(), Quaternionf(), Vector3f(marker.scale, marker.scale, marker.scale), Quaternionf())
                    d.isVisibleByDefault = false
                }
            }
        }
        entity.isPersistent = false
        player.showEntity(plugin, entity)
        return entity
    }

    private fun clearPlayerDisplays(player: Player) {
        val pUuid = player.uniqueId
        val entities = activeDisplays.remove(pUuid)
        entities?.forEach { if (it.isValid) it.remove() }
        currentTrackingMaterial.remove(pUuid)
    }

    /**
     * 特定のプレイヤーの表示キャッシュを強制クリアし、次回のタスク実行時に再描画を要求する
     */
    fun forceRefresh(player: Player) {
        clearPlayerDisplays(player)
        currentTrackingMaterial.remove(player.uniqueId)
    }

    private fun getToolMapName(item: ItemStack?): String? {
        if (item == null || !item.hasItemMeta()) return null
        val key = NamespacedKey(plugin, "tool_map_name")
        return item.itemMeta.persistentDataContainer.get(key, PersistentDataType.STRING)
    }

    fun clearAll() {
        for (entities in activeDisplays.values) {
            for (entity in entities) {
                if (entity.isValid) entity.remove()
            }
        }
        activeDisplays.clear()
        currentTrackingMaterial.clear()
    }

    @EventHandler
    fun onPlayerQuit(event: PlayerQuitEvent) {
        clearPlayerDisplays(event.player)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        clearPlayerDisplays(event.player)
    }
}
