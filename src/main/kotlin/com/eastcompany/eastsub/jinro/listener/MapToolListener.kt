package com.eastcompany.eastsub.jinro.listener

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.MapData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import kotlin.math.roundToInt

class MapToolListener(private val plugin: Jinro) : Listener {

    private fun getToolMapName(item: ItemStack?): String? {
        val key = NamespacedKey(plugin, "tool_map_name")
        return item?.itemMeta?.persistentDataContainer?.get(key, PersistentDataType.STRING)
    }

    private fun saveMapData(mapName: String, data: MapData, player: Player) {
        val currentDataMap = plugin.configManager.gameConfig.mapData.toMutableMap()
        currentDataMap[mapName] = data
        plugin.configManager.gameConfig.mapData = currentDataMap
        plugin.configManager.save()
        plugin.toolParticleTask.forceRefresh(player)
        com.eastcompany.eastsub.jinro.manager.DisplayManager.refreshSettingsDisplay() // クエストの地点が変わると「起きるクエスト」の数も変わる
        com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(player, "マップ「$mapName」の配置")
    }

    @EventHandler
    fun onInteract(event: PlayerInteractEvent) {
        val player = event.player
        val item = event.item ?: return
        val mapName = getToolMapName(item) ?: return

        // ロビーのディスプレイ設置ツール（マップに依存しない）
        DisplayTools.typeOf(item.type)?.let { type ->
            handleDisplayTool(event, player, type)
            return
        }

        val data = plugin.configManager.gameConfig.mapData[mapName] ?: MapData()

        // クエストの地点
        com.eastcompany.eastsub.jinro.game.quest.QuestPoint.byTool(item.type)?.let { point ->
            handleQuestPointTool(event, player, point, data, mapName)
            return
        }

        // マップギミック「クリスタル」：モード（本体・柱・デバフ地点）ごとに置く・見ている地点を消す
        if (item.type == Material.AMETHYST_SHARD) {
            if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
            val modeName = item.itemMeta?.persistentDataContainer?.get(com.eastcompany.eastsub.jinro.game.gimmick.Crystal.TOOL_MODE_KEY, org.bukkit.persistence.PersistentDataType.STRING) ?: return
            event.isCancelled = true
            val modes = com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.entries
            val mode = modes.firstOrNull { it.name == modeName } ?: modes.first()
            fun listOf(m: com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode) = when (m) {
                com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.CORE -> data.crystals
                com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.PILLAR -> data.crystalPillars
                com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.DEBUFF -> data.crystalDebuffs
            }
            fun setList(m: com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode, l: List<org.bukkit.Location>) = when (m) {
                com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.CORE -> data.crystals = l
                com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.PILLAR -> data.crystalPillars = l
                com.eastcompany.eastsub.jinro.game.gimmick.Crystal.Mode.DEBUFF -> data.crystalDebuffs = l
            }
            when (event.action) {
                Action.RIGHT_CLICK_AIR, Action.RIGHT_CLICK_BLOCK -> {
                    if (player.isSneaking) {
                        val next = modes[(mode.ordinal + 1) % modes.size]
                        item.editMeta {
                            it.persistentDataContainer.set(com.eastcompany.eastsub.jinro.game.gimmick.Crystal.TOOL_MODE_KEY, org.bukkit.persistence.PersistentDataType.STRING, next.name)
                            it.displayName(Component.text("クリスタルツール [${next.label}]", NamedTextColor.AQUA))
                        }
                        player.sendActionBar(Component.text("クリスタル：${next.label}（置いてある数 ${listOf(next).size}か所）", NamedTextColor.AQUA))
                        player.playSound(player.location, org.bukkit.Sound.UI_BUTTON_CLICK, 0.6f, 1.2f)
                        return
                    }
                    val block = event.clickedBlock
                    val spot = (if (block != null) block.getRelative(event.blockFace).location else player.location.block.location)
                        .add(0.5, 0.0, 0.5).apply { yaw = ((player.location.yaw + 180f) / 90f).roundToInt() * 90f; pitch = 0f }
                    val current = listOf(mode)
                    if (current.any { it.world == spot.world && it.blockX == spot.blockX && it.blockY == spot.blockY && it.blockZ == spot.blockZ }) {
                        player.sendActionBar(Component.text("そこにはもう${mode.label}があります", NamedTextColor.YELLOW))
                        return
                    }
                    setList(mode, current + spot)
                    player.sendActionBar(Component.text("${mode.label}を置きました（${current.size + 1}か所）", NamedTextColor.GREEN))
                }
                Action.LEFT_CLICK_AIR, Action.LEFT_CLICK_BLOCK -> {
                    // 見ている地点（どのモードでも）を1つ消す
                    val all = modes.flatMap { m -> listOf(m).map { m to it } }
                    val hit = raycastPoint(player, all.map { it.second })
                    val owner = all.firstOrNull { it.second == hit }?.first
                    if (hit == null || owner == null) {
                        player.sendActionBar(Component.text("見ている先にクリスタルの地点がありません", NamedTextColor.YELLOW))
                        return
                    }
                    setList(owner, listOf(owner) - hit)
                    player.sendActionBar(Component.text("${owner.label}を1か所消しました", NamedTextColor.YELLOW))
                }
                else -> return
            }
            saveMapData(mapName, data, player)
            return
        }

        // マップギミック「風車」：羽根の中心を置く・近くの風車を消す
        if (item.type == Material.WIND_CHARGE) {
            if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
            event.isCancelled = true
            when (event.action) {
                Action.RIGHT_CLICK_BLOCK, Action.RIGHT_CLICK_AIR -> {
                    // クリックしたブロックの面の手前（空中なら目の前 3 マス）に、羽根の中心を置く。羽根は自分の方を向く
                    val block = event.clickedBlock
                    val center = if (block != null) block.getRelative(event.blockFace).location.add(0.5, 0.5, 0.5)
                        else player.eyeLocation.add(player.eyeLocation.direction.multiply(3.0)).block.location.add(0.5, 0.5, 0.5)
                    center.yaw = (((player.location.yaw + 180f) / 90f).roundToInt() * 90f)
                    center.pitch = 0f
                    data.windmills = data.windmills + center
                    player.sendMessage(net.kyori.adventure.text.Component.text("風車を置きました（${center.blockX}, ${center.blockY}, ${center.blockZ}）。羽根は半径12マスほどあります。", net.kyori.adventure.text.format.NamedTextColor.GREEN))
                }
                Action.LEFT_CLICK_BLOCK, Action.LEFT_CLICK_AIR -> {
                    val near = data.windmills.filter { it.world == player.world && it.distance(player.location) <= 5.0 }
                    if (near.isEmpty()) {
                        player.sendMessage(net.kyori.adventure.text.Component.text("5マス以内に風車がありません（羽根の中心に近づいてください）。", net.kyori.adventure.text.format.NamedTextColor.YELLOW))
                        return
                    }
                    data.windmills = data.windmills - near.toSet()
                    player.sendMessage(net.kyori.adventure.text.Component.text("風車を消しました。", net.kyori.adventure.text.format.NamedTextColor.YELLOW))
                }
                else -> return
            }
            saveMapData(mapName, data, player)
            return
        }

        // マップギミック「転移の炎」：置く感覚で登録（onGimmickToolPlace）・見ている炎を消す
        if (item.type == Material.SOUL_TORCH) {
            if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
            val group = item.itemMeta?.persistentDataContainer?.get(com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.TOOL_GROUP_KEY, org.bukkit.persistence.PersistentDataType.INTEGER) ?: return
            // 前の「番号ごとの5本」のツールはもう使わない（名前が「[1]」のような形）→ 消す
            val plainName = item.itemMeta?.displayName()?.let { net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(it) } ?: ""
            if (!plainName.endsWith("番]")) {
                event.isCancelled = true
                player.inventory.setItemInMainHand(null)
                player.sendMessage(Component.text("古い転移の炎ツールを消しました。/jinroclick maptool gimmick で新しいツール（1本で番号を切り替え）をもらってください。", NamedTextColor.YELLOW))
                return
            }
            when (event.action) {
                Action.RIGHT_CLICK_AIR, Action.RIGHT_CLICK_BLOCK -> {
                    // スニーク＋右クリック：番号を切り替える（1→2→…→5→1）
                    if (player.isSneaking) {
                        event.isCancelled = true
                        val next = group % com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.GROUPS + 1
                        item.editMeta {
                            it.persistentDataContainer.set(com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.TOOL_GROUP_KEY, org.bukkit.persistence.PersistentDataType.INTEGER, next)
                            it.displayName(Component.text("転移の炎ツール [${next}番]", NamedTextColor.AQUA))
                        }
                        val count = data.warpFlames[next].orEmpty().size
                        player.sendActionBar(Component.text("転移の炎：${next}番（置いてある数 ${count}か所）", NamedTextColor.AQUA))
                        player.playSound(player.location, org.bukkit.Sound.UI_BUTTON_CLICK, 0.6f, 1.2f)
                        return
                    }
                    // ブロックに置いたときは onGimmickToolPlace で登録する（実際には置かれない）
                    if (event.action == Action.RIGHT_CLICK_AIR) {
                        player.sendActionBar(Component.text("炎を置きたい場所のブロックに、置くように右クリックしてください", NamedTextColor.YELLOW))
                    }
                    return
                }
                Action.LEFT_CLICK_AIR, Action.LEFT_CLICK_BLOCK -> {
                    event.isCancelled = true
                    val all = data.warpFlames.values.flatten()
                    val hit = raycastPoint(player, all)
                    if (hit == null) {
                        player.sendActionBar(Component.text("見ている先に転移の炎がありません", NamedTextColor.YELLOW))
                        return
                    }
                    data.warpFlames = data.warpFlames.mapValues { (_, l) -> l - hit }.filterValues { it.isNotEmpty() }
                    player.sendActionBar(Component.text("転移の炎を1か所消しました", NamedTextColor.YELLOW))
                }
                else -> return
            }
            saveMapData(mapName, data, player)
            return
        }

        // マップギミック「緊急裁判の呼び鈴」：置く感覚で登録（onGimmickToolPlace）・見ている呼び鈴を消す
        if (item.type == Material.BELL) {
            if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
            when (event.action) {
                Action.RIGHT_CLICK_BLOCK -> return
                Action.LEFT_CLICK_AIR, Action.LEFT_CLICK_BLOCK -> {
                    event.isCancelled = true
                    val hit = raycastPoint(player, data.trialButtons) ?: return
                    data.trialButtons = data.trialButtons - hit
                    player.sendActionBar(Component.text("呼び鈴を消しました（残り${data.trialButtons.size}か所）", NamedTextColor.YELLOW))
                    saveMapData(mapName, data, player)
                }
                else -> event.isCancelled = true
            }
            return
        }

        // マップギミック「石版」：置く感覚で登録（onGimmickToolPlace。モデルが出る）・見ている石版を消す
        if (item.type == Material.CHISELED_DEEPSLATE) {
            if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
            when (event.action) {
                Action.RIGHT_CLICK_BLOCK -> return // ブロックとして置く → onGimmickToolPlace
                Action.RIGHT_CLICK_AIR -> {
                    // 空中では自分のいるマスに置く
                    event.isCancelled = true
                    addTablet(player, data, mapName, player.location.block)
                }
                Action.LEFT_CLICK_AIR, Action.LEFT_CLICK_BLOCK -> {
                    event.isCancelled = true
                    val hit = raycastPoint(player, data.tablets)
                    if (hit == null) {
                        player.sendActionBar(Component.text("見ている先に石版がありません", NamedTextColor.YELLOW))
                        return
                    }
                    data.tablets = data.tablets - hit
                    player.sendActionBar(Component.text("石版を消しました（残り${data.tablets.size}か所）", NamedTextColor.YELLOW))
                    saveMapData(mapName, data, player)
                }
                else -> return
            }
            return
        }

        // マップの範囲・基準点（到達可能マップ用）
        if (item.type == Material.GOLDEN_AXE || item.type == Material.LODESTONE) {
            handleAreaTool(event, player, item.type, data, mapName)
            return
        }

        // 資源の地点（設置する感覚で登録・見ている地点を消す）
        if (item.type in RESOURCE_TOOLS) {
            handleResourceTool(event, player, item.type, data, mapName)
            return
        }

        val loc = player.location.block.location.clone().apply {
            x = blockX + 0.5
            z = blockZ + 0.5
            yaw = (player.yaw / 90.0F).roundToInt() * 90.0F
            pitch = 0f
        }

        // --- 右クリック処理（登録・追加） ---
        if (event.action == Action.RIGHT_CLICK_AIR || event.action == Action.RIGHT_CLICK_BLOCK) {
            event.isCancelled = true

            // 空中なら足元、ブロッククリックならそのブロックの座標を中心にスナップ
            val target = if (event.clickedBlock != null) {
                event.clickedBlock!!.location.clone().apply {
                    x = blockX + 0.5
                    z = blockZ + 0.5
                }
            } else loc

            when (item.type) {
                Material.WHITE_WOOL -> {
                    // ロビーは全マップ共通
                    plugin.configManager.gameConfig.lobby = loc
                    player.sendActionBar(Component.text("ロビーを登録しました（全マップ共通）", NamedTextColor.GREEN))
                }
                Material.BLAZE_ROD -> data.spawns += loc
                in com.eastcompany.eastsub.jinro.item.shop.ShopCategory.entries.map { it.toolMaterial } -> {
                    val category = com.eastcompany.eastsub.jinro.item.shop.ShopCategory.byTool(item.type)!!
                    com.eastcompany.eastsub.jinro.item.shop.ShopCategory.setLocations(data, category, com.eastcompany.eastsub.jinro.item.shop.ShopCategory.locationsOf(data, category) + loc)
                }
                Material.IRON_SWORD -> data.court = loc
                Material.BONE -> data.undergroundY = loc.blockY
                Material.NETHERITE_SWORD -> data.executionPlace = loc // ✨ 追加: 処刑場

                // 各資源アイテムタイプ
                Material.POPPY -> data.resourceFlowers += target
                Material.CHEST -> data.resourceChests += target
                Material.IRON_ORE -> data.resourceIrons += target
                Material.OAK_LOG -> data.resourceWoods += target
                Material.WHEAT -> data.resourceWheats += com.eastcompany.eastsub.jinro.manager.utils.wheatSpotOf(target) // 地面を指していたら1つ上に補正
                Material.RED_MUSHROOM -> data.resourceMushrooms += com.eastcompany.eastsub.jinro.manager.utils.wheatSpotOf(target) // 地面を指していたら1つ上に補正
                else -> return
            }

            saveMapData(mapName, data, player)
        }

        // --- 左クリック処理（周囲の削除） ---
        if (event.action == Action.LEFT_CLICK_AIR || event.action == Action.LEFT_CLICK_BLOCK) {
            event.isCancelled = true

            // 資源系ツールは一律で判定距離を 3.0 マスにする
            val isResourceTool = item.type == Material.POPPY || item.type == Material.CHEST ||
                    item.type == Material.IRON_ORE || item.type == Material.OAK_LOG ||
                    item.type == Material.WHEAT || item.type == Material.RED_MUSHROOM
            val limit = if (isResourceTool) 3.0 else 2.0

            when (item.type) {
                Material.BLAZE_ROD -> data.spawns = data.spawns.filter { it.distance(player.location) > limit }
                in com.eastcompany.eastsub.jinro.item.shop.ShopCategory.entries.map { it.toolMaterial } -> {
                    val category = com.eastcompany.eastsub.jinro.item.shop.ShopCategory.byTool(item.type)!!
                    com.eastcompany.eastsub.jinro.item.shop.ShopCategory.setLocations(data, category, com.eastcompany.eastsub.jinro.item.shop.ShopCategory.locationsOf(data, category).filter { it.world != player.world || it.distance(player.location) > limit })
                }

                // 各資源アイテムの削除フィルター
                Material.POPPY -> data.resourceFlowers = data.resourceFlowers.filter { it.distance(player.location) > limit }
                Material.CHEST -> data.resourceChests = data.resourceChests.filter { it.distance(player.location) > limit }
                Material.IRON_ORE -> data.resourceIrons = data.resourceIrons.filter { it.distance(player.location) > limit }
                Material.OAK_LOG -> data.resourceWoods = data.resourceWoods.filter { it.distance(player.location) > limit }
                Material.WHEAT -> data.resourceWheats = data.resourceWheats.filter { it.distance(player.location) > limit } // ✨ 追加: 小麦
                Material.RED_MUSHROOM -> data.resourceMushrooms = data.resourceMushrooms.filter { it.distance(player.location) > limit }
                else -> return
            }

            saveMapData(mapName, data, player)
        }
    }

    // ─── マップの範囲・基準点 ───

    /**
     * マップ範囲ツール（金の斧）：左クリックで角1、右クリックで角2（クリックしたブロック）。
     * 基準点ツール（ロードストーン）：右クリックで、今立っている場所を基準点にする。
     * 変えたら到達可能マップは作り直しが必要（チャットのボタンから作れる）。
     */
    private fun handleAreaTool(event: PlayerInteractEvent, player: Player, tool: Material, data: MapData, mapName: String) {
        if (event.hand != org.bukkit.inventory.EquipmentSlot.HAND) return
        // 範囲の角：ブロックをクリックしたらそのブロック、空中で振ったら自分のいるマス
        val target = event.clickedBlock?.location ?: player.location.block.location
        val what: String
        when {
            tool == Material.GOLDEN_AXE && (event.action == Action.LEFT_CLICK_BLOCK || event.action == Action.LEFT_CLICK_AIR) -> {
                event.isCancelled = true
                data.areaCorner1 = target; what = "範囲の角1"
            }
            tool == Material.GOLDEN_AXE && (event.action == Action.RIGHT_CLICK_BLOCK || event.action == Action.RIGHT_CLICK_AIR) -> {
                event.isCancelled = true
                data.areaCorner2 = target; what = "範囲の角2"
            }
            // 基準点は置く感覚で追加する（onGimmickToolPlace）。空中で右クリックしたときだけ自分のいるマス
            tool == Material.LODESTONE && event.action == Action.RIGHT_CLICK_AIR -> {
                event.isCancelled = true
                if (!addSeed(player, data, player.location.block.location)) return
                what = "基準点（${data.areaSeeds.size}か所目）"
            }
            // 左クリック：見ている基準点を消す
            tool == Material.LODESTONE && (event.action == Action.LEFT_CLICK_AIR || event.action == Action.LEFT_CLICK_BLOCK) -> {
                event.isCancelled = true
                val hit = raycastPoint(player, data.areaSeeds)
                if (hit == null) {
                    player.sendActionBar(Component.text("見ている先に基準点がありません", NamedTextColor.YELLOW))
                    return
                }
                data.areaSeeds = data.areaSeeds - hit
                what = "基準点の削除（残り${data.areaSeeds.size}か所）"
            }
            else -> return
        }
        finishAreaEdit(player, data, mapName, what)
    }

    /** 基準点を追加する。同じマスにはもう置かない */
    private fun addSeed(player: Player, data: MapData, loc: org.bukkit.Location): Boolean {
        if (data.areaSeeds.any { it.world == loc.world && it.blockX == loc.blockX && it.blockY == loc.blockY && it.blockZ == loc.blockZ }) {
            player.sendActionBar(Component.text("そこにはもう基準点があります", NamedTextColor.YELLOW))
            return false
        }
        data.areaSeeds = data.areaSeeds + loc
        return true
    }

    private fun finishAreaEdit(player: Player, data: MapData, mapName: String, what: String) {
        com.eastcompany.eastsub.jinro.manager.utils.WalkableArea.invalidate(mapName)
        saveMapData(mapName, data, player)
        val c1 = data.areaCorner1; val c2 = data.areaCorner2
        val size = if (c1 != null && c2 != null) "（範囲 ${kotlin.math.abs(c1.blockX - c2.blockX) + 1}×${kotlin.math.abs(c1.blockZ - c2.blockZ) + 1}）" else ""
        player.sendMessage(Component.text("${what}を登録しました$size", NamedTextColor.GREEN))
        if (c1 != null && c2 != null && data.areaSeeds.isNotEmpty()) {
            player.sendMessage(Component.text("[ 到達可能マップを作る ]", NamedTextColor.AQUA)
                .decoration(net.kyori.adventure.text.format.TextDecoration.UNDERLINED, true)
                .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/jinro area build"))
                .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(Component.text("範囲の中で、基準点から歩いて行ける場所を調べて保存します"))))
        } else {
            val missing = listOfNotNull(if (c1 == null) "角1" else null, if (c2 == null) "角2" else null, if (data.areaSeeds.isEmpty()) "基準点" else null)
            player.sendMessage(Component.text("あと ${missing.joinToString("・")} を登録すると、到達可能マップを作れます", NamedTextColor.GRAY))
        }
    }

    // ─── 資源の地点 ───

    /** 資源ツール → その資源として「そのまま登録してよい」ブロック（クリックしたブロックがこれならその場所を登録） */
    private val RESOURCE_TOOLS: Map<Material, Set<Material>> = mapOf(
        Material.POPPY to (org.bukkit.Tag.FLOWERS.values + Material.CORNFLOWER),
        Material.CHEST to setOf(Material.CHEST, Material.TRAPPED_CHEST),
        Material.IRON_ORE to setOf(Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, Material.COBBLESTONE),
        Material.OAK_LOG to (org.bukkit.Tag.LOGS.values + Material.STRIPPED_OAK_WOOD),
        Material.WHEAT to setOf(Material.WHEAT),
        Material.RED_MUSHROOM to setOf(Material.RED_MUSHROOM, Material.BROWN_MUSHROOM, Material.CRIMSON_FUNGUS, Material.WARPED_FUNGUS),
    )

    private fun resourcePoints(data: MapData, tool: Material): List<org.bukkit.Location> = when (tool) {
        Material.POPPY -> data.resourceFlowers
        Material.CHEST -> data.resourceChests
        Material.IRON_ORE -> data.resourceIrons
        Material.OAK_LOG -> data.resourceWoods
        Material.WHEAT -> data.resourceWheats
        Material.RED_MUSHROOM -> data.resourceMushrooms
        else -> emptyList()
    }

    private fun setResourcePoints(data: MapData, tool: Material, points: List<org.bukkit.Location>) {
        when (tool) {
            Material.POPPY -> data.resourceFlowers = points
            Material.CHEST -> data.resourceChests = points
            Material.IRON_ORE -> data.resourceIrons = points
            Material.OAK_LOG -> data.resourceWoods = points
            Material.WHEAT -> data.resourceWheats = points
            Material.RED_MUSHROOM -> data.resourceMushrooms = points
            else -> {}
        }
    }

    /**
     * 資源ツール。
     * 右クリック：ブロックを置く感覚で、クリックした面の手前のマスを登録する。
     *            ただし、クリックしたのがその資源のブロック（木ツールで原木など）なら、そのブロックの場所を登録する。
     * 左クリック：見ている地点（視線の先で最初に当たった登録地点）を1つだけ消す。
     */
    private fun handleResourceTool(event: PlayerInteractEvent, player: Player, tool: Material, data: MapData, mapName: String) {
        event.isCancelled = true
        val label = when (tool) {
            Material.POPPY -> "花"; Material.CHEST -> "チェスト"; Material.IRON_ORE -> "鉄鉱石"
            Material.OAK_LOG -> "木"; Material.WHEAT -> "小麦"; else -> "キノコ"
        }
        when (event.action) {
            Action.RIGHT_CLICK_BLOCK -> {
                val clicked = event.clickedBlock ?: return
                val block = if (clicked.type in RESOURCE_TOOLS.getValue(tool)) clicked else clicked.getRelative(event.blockFace)
                val loc = org.bukkit.Location(block.world, block.x + 0.5, block.y.toDouble(), block.z + 0.5)
                val points = resourcePoints(data, tool)
                if (points.any { it.world == loc.world && it.blockX == loc.blockX && it.blockY == loc.blockY && it.blockZ == loc.blockZ }) {
                    player.sendActionBar(Component.text("そこにはもう${label}の地点があります", NamedTextColor.YELLOW))
                    return
                }
                setResourcePoints(data, tool, points + loc)
                player.sendActionBar(Component.text("${label}の地点を追加しました（${points.size + 1}か所）", NamedTextColor.GREEN))
            }
            Action.LEFT_CLICK_BLOCK, Action.LEFT_CLICK_AIR -> {
                val points = resourcePoints(data, tool)
                val hit = raycastPoint(player, points)
                if (hit == null) {
                    player.sendActionBar(Component.text("見ている先に${label}の地点がありません", NamedTextColor.YELLOW))
                    return
                }
                setResourcePoints(data, tool, points - hit)
                player.sendActionBar(Component.text("${label}の地点を1か所消しました（残り${points.size - 1}か所）", NamedTextColor.YELLOW))
            }
            else -> return
        }
        saveMapData(mapName, data, player)
    }

    /**
     * 視線の先（6マス以内）で最初に当たった登録地点を返す。
     * 登録地点ではない普通のブロックに先に当たったら、その奥は見えないので null。
     */
    private fun raycastPoint(player: Player, points: List<org.bukkit.Location>): org.bukkit.Location? {
        val eye = player.eyeLocation
        val dir = eye.direction.normalize().multiply(0.05)
        val pos = eye.toVector()
        val byBlock = points.filter { it.world == player.world }.associateBy { Triple(it.blockX, it.blockY, it.blockZ) }
        var last: Triple<Int, Int, Int>? = null
        repeat((6.0 / 0.05).toInt()) {
            pos.add(dir)
            val key = Triple(pos.blockX, pos.blockY, pos.blockZ)
            if (key == last) return@repeat
            last = key
            byBlock[key]?.let { return it }
            val block = player.world.getBlockAt(key.first, key.second, key.third)
            if (block.type.isSolid && block.type.isOccluding) return null
        }
        return null
    }

    /**
     * クエスト地点。右クリック：追加（ブロックをクリックしたらその面の手前のマス、空中なら足元のマス）
     * 左クリック：3マス以内の地点を消す
     */
    private fun handleQuestPointTool(event: PlayerInteractEvent, player: Player, point: com.eastcompany.eastsub.jinro.game.quest.QuestPoint, data: MapData, mapName: String) {
        when (event.action) {
            Action.RIGHT_CLICK_BLOCK -> {
                val clicked = event.clickedBlock ?: return
                if (point.useClickedBlock) {
                    // 隠し扉：クリックした壁のブロックそのものを登録
                    event.isCancelled = true
                    addQuestPoint(player, point, data, clicked)
                    return
                } else {
                    // 設置式：ブロックを置いた場所を登録する（onQuestToolPlace。実際には置かれない）
                    return
                }
            }
            Action.RIGHT_CLICK_AIR -> {
                // 空中では、今立っている場所を登録（空の地点など、置く場所がないとき用）
                event.isCancelled = true
                addQuestPoint(player, point, data, player.location.block)
                return
            }
            Action.LEFT_CLICK_BLOCK, Action.LEFT_CLICK_AIR -> {
                event.isCancelled = true
                val before = point.of(data).size
                point.set(data, point.of(data).filter { it.world != player.world || it.distance(player.location) > 3.0 })
                player.sendActionBar(Component.text("${point.label}の地点を${before - point.of(data).size}か所消しました", NamedTextColor.YELLOW))
            }
            else -> return
        }
        saveMapData(mapName, data, player)
    }

    /**
     * 右クリック：自分の位置にディスプレイを設置（文字は自分が見ている方向を向く）
     * 左クリック：その種類のディスプレイの登録を消す
     */
    private fun handleDisplayTool(event: PlayerInteractEvent, player: Player, type: String) {
        event.isCancelled = true
        val label = com.eastcompany.eastsub.jinro.config.DisplayConfigManager.labelOf(type)
        val displayManager = plugin.displayManager
        val config = plugin.displayConfigManager

        when (event.action) {
            Action.RIGHT_CLICK_BLOCK, Action.RIGHT_CLICK_AIR -> {
                // 役職説明の画像だけ1マス上に置く（ほかの文字ディスプレイより大きいので）
                val lift = if (type.startsWith("setsumei")) 1.0 else 0.0
                val block = event.clickedBlock
                val face = event.blockFace
                val onWall = block != null && face in listOf(org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST)
                val loc = when {
                    // 壁（ブロックの横の面）：絵画のように、その面に貼り付けて面の外側を向ける
                    block != null && face in listOf(org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST) -> {
                        val out = 0.5 + 0.02 // 面から少しだけ浮かせて、壁とちらつかないようにする
                        org.bukkit.Location(
                            block.world,
                            block.x + 0.5 + face.modX * out,
                            block.y.toDouble() + lift,
                            block.z + 0.5 + face.modZ * out,
                            DisplayTools.yawFacing(face),
                            0f
                        )
                    }
                    // 地面（ブロックの上の面）：地面から2マス上に、置いた人の方を向けて置く
                    block != null && face == org.bukkit.block.BlockFace.UP -> org.bukkit.Location(
                        block.world,
                        block.x + 0.5,
                        block.y + 2.0 + lift, // 地面の1つ上のマスの、さらに1マス上
                        block.z + 0.5,
                        DisplayTools.yawTowardPlayer(player.yaw),
                        0f
                    )
                    // 空中：今までどおり自分の位置（マスの中央・足元の高さ）に、自分が見ている方向へ向けて置く
                    else -> {
                        val feet = player.location
                        org.bukkit.Location(
                            feet.world,
                            feet.blockX + 0.5,
                            feet.y + lift,
                            feet.blockZ + 0.5,
                            DisplayTools.yawLookingDirection(player.yaw),
                            0f
                        )
                    }
                }

                // 古い場所のディスプレイを消してから、新しい場所で出し直す
                displayManager.deleteAllEntities()
                config.saveLocation(type, loc)
                config.setOnWall(type, onWall)
                displayManager.spawnAll()
                com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(player, "ディスプレイ（$label）")
            }
            Action.LEFT_CLICK_BLOCK, Action.LEFT_CLICK_AIR -> {
                displayManager.deleteAllEntities()
                config.removeLocation(type)
                displayManager.spawnAll()
                com.eastcompany.eastsub.jinro.manager.SettingNotifier.notify(player, "ディスプレイ（$label）")
            }
            else -> return
        }
        plugin.toolParticleTask.forceRefresh(player)
    }

    /** クエスト地点を追加する（向き：置いた人の方を向く。納品BOXの飼い主など） */
    private fun addQuestPoint(player: Player, point: com.eastcompany.eastsub.jinro.game.quest.QuestPoint, data: MapData, block: org.bukkit.block.Block) {
        val mapName = getToolMapName(player.inventory.itemInMainHand) ?: return
        val yaw = ((player.yaw + 180f) / 90f).roundToInt() * 90f
        val loc = org.bukkit.Location(block.world, block.x + 0.5, block.y.toDouble(), block.z + 0.5, yaw, 0f)
        // 同じマスに2回登録しない
        if (point.of(data).any { it.world == loc.world && it.blockX == loc.blockX && it.blockY == loc.blockY && it.blockZ == loc.blockZ }) {
            player.sendActionBar(Component.text("そこにはもう${point.label}の地点があります", NamedTextColor.YELLOW))
            return
        }
        point.set(data, point.of(data) + loc)
        player.sendActionBar(Component.text("${point.label}の地点を追加しました（${point.of(data).size}か所）", NamedTextColor.GREEN))
        saveMapData(mapName, data, player)
    }

    /** クエスト地点のツール（ブロック）を置いたら、その場所を地点として登録する。ブロックは実際には置かない */
    @EventHandler(ignoreCancelled = true)
    fun onQuestToolPlace(event: org.bukkit.event.block.BlockPlaceEvent) {
        val item = event.itemInHand
        val mapName = getToolMapName(item) ?: return
        if (onGimmickToolPlace(event, item, mapName)) return
        val point = com.eastcompany.eastsub.jinro.game.quest.QuestPoint.byTool(item.type) ?: return
        event.isCancelled = true
        val data = plugin.configManager.gameConfig.mapData[mapName] ?: MapData()
        addQuestPoint(event.player, point, data, event.blockPlaced)
    }

    /** ギミックの設置式ツール（転移の炎・石版）。扱ったら true */
    private fun onGimmickToolPlace(event: org.bukkit.event.block.BlockPlaceEvent, item: org.bukkit.inventory.ItemStack, mapName: String): Boolean {
        val player = event.player
        val data = plugin.configManager.gameConfig.mapData[mapName] ?: MapData()
        when (item.type) {
            Material.LODESTONE -> {
                // 基準点：置いた場所（そのマス）を基準点に追加する。ブロックは実際には置かない
                event.isCancelled = true
                if (addSeed(player, data, event.blockPlaced.location)) {
                    finishAreaEdit(player, data, mapName, "基準点（${data.areaSeeds.size}か所目）")
                }
                return true
            }
            Material.BELL -> {
                // 緊急裁判の呼び鈴：置いた場所に鈴のモデルを出す（ブロックは置かない）
                event.isCancelled = true
                val loc = event.blockPlaced.location.apply { yaw = ((player.location.yaw + 180f) / 90f).roundToInt() * 90f }
                if (data.trialButtons.any { it.world == loc.world && it.blockX == loc.blockX && it.blockY == loc.blockY && it.blockZ == loc.blockZ }) {
                    player.sendActionBar(Component.text("そこにはもう呼び鈴があります", NamedTextColor.YELLOW))
                    return true
                }
                data.trialButtons = data.trialButtons + loc
                player.sendActionBar(Component.text("緊急裁判の呼び鈴を置きました（${data.trialButtons.size}か所）", NamedTextColor.GREEN))
                saveMapData(mapName, data, player)
                return true
            }
            Material.SOUL_TORCH -> {
                event.isCancelled = true // 松明は置かない（炎は粒で出る）
                val group = item.itemMeta?.persistentDataContainer?.get(com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.TOOL_GROUP_KEY, org.bukkit.persistence.PersistentDataType.INTEGER) ?: return true
                val spot = event.blockPlaced.location.add(0.5, 0.0, 0.5)
                val all = data.warpFlames.values.flatten()
                if (all.any { it.world == spot.world && it.blockX == spot.blockX && it.blockY == spot.blockY && it.blockZ == spot.blockZ }) {
                    player.sendActionBar(Component.text("そこにはもう転移の炎があります", NamedTextColor.YELLOW))
                    return true
                }
                data.warpFlames = data.warpFlames + (group to (data.warpFlames[group].orEmpty() + spot))
                val count = data.warpFlames[group]!!.size
                player.sendActionBar(Component.text("${group}番の転移の炎を置きました（${group}番は${count}か所）" + if (count < 2) "。ワープには2か所以上必要" else "", NamedTextColor.GREEN))
                saveMapData(mapName, data, player)
                return true
            }
            Material.CHISELED_DEEPSLATE -> {
                // 石版：置いた場所に石版のモデルを出す（ブロックは実際には置かない）
                event.isCancelled = true
                addTablet(player, data, mapName, event.blockPlaced)
                return true
            }
            else -> return false
        }
    }

    private fun addTablet(player: Player, data: MapData, mapName: String, block: org.bukkit.block.Block) {
        val loc = block.location.apply { yaw = ((player.location.yaw + 180f) / 90f).roundToInt() * 90f } // 置いた人の方を向く
        if (data.tablets.any { it.world == loc.world && it.blockX == loc.blockX && it.blockY == loc.blockY && it.blockZ == loc.blockZ }) {
            player.sendActionBar(Component.text("そこにはもう石版があります", NamedTextColor.YELLOW))
            return
        }
        data.tablets = data.tablets + loc
        player.sendActionBar(Component.text("石版を置きました（${data.tablets.size}か所）", NamedTextColor.GREEN))
        saveMapData(mapName, data, player)
    }

    /**
     * 石版ツールで石版（モデルのクリック範囲）を左クリックしたら、その石版を消す。
     * クリック範囲に当たると「攻撃」になり、PlayerInteractEvent の左クリックは来ないため、ここで受ける
     */
    @EventHandler
    fun onAttackTablet(event: io.papermc.paper.event.player.PrePlayerAttackEntityEvent) {
        val target = event.attacked
        // 緊急裁判の呼び鈴も同じく、ツールで叩いたら消す
        if (com.eastcompany.eastsub.jinro.game.gimmick.TrialButton.isButton(target)) {
            val item = event.player.inventory.itemInMainHand
            val mapName = getToolMapName(item) ?: return
            if (item.type != Material.BELL) return
            event.isCancelled = true
            val data = plugin.configManager.gameConfig.mapData[mapName] ?: return
            val b = target.location
            val before = data.trialButtons.size
            data.trialButtons = data.trialButtons.filterNot { it.world == b.world && it.blockX == b.blockX && it.blockY == b.blockY && it.blockZ == b.blockZ }
            if (data.trialButtons.size == before) return
            event.player.sendActionBar(Component.text("呼び鈴を消しました（残り${data.trialButtons.size}か所）", NamedTextColor.YELLOW))
            saveMapData(mapName, data, event.player)
            return
        }
        if (!com.eastcompany.eastsub.jinro.game.gimmick.StoneTablet.isTablet(target)) return
        val item = event.player.inventory.itemInMainHand
        val mapName = getToolMapName(item) ?: return
        if (item.type != Material.CHISELED_DEEPSLATE) return
        event.isCancelled = true
        val data = plugin.configManager.gameConfig.mapData[mapName] ?: return
        val b = target.location
        val before = data.tablets.size
        data.tablets = data.tablets.filterNot { it.world == b.world && it.blockX == b.blockX && it.blockY == b.blockY && it.blockZ == b.blockZ }
        if (data.tablets.size == before) return
        event.player.sendActionBar(Component.text("石版を消しました（残り${data.tablets.size}か所）", NamedTextColor.YELLOW))
        saveMapData(mapName, data, event.player)
    }

    /** マップツール（マップ・資源・クエスト・ディスプレイ）は、捨てたらその場で消える */
    @EventHandler(ignoreCancelled = true)
    fun onDropTool(event: org.bukkit.event.player.PlayerDropItemEvent) {
        if (getToolMapName(event.itemDrop.itemStack) == null) return
        event.itemDrop.remove()
        event.player.playSound(event.player.location, org.bukkit.Sound.ENTITY_ITEM_BREAK, 0.6f, 1.2f)
        plugin.toolParticleTask.forceRefresh(event.player) // 持っていたツールの目印を消す
    }

    @EventHandler
    fun onBlockBreak(event: BlockBreakEvent) {
        if (getToolMapName(event.player.inventory.itemInMainHand) != null) event.isCancelled = true
    }
}