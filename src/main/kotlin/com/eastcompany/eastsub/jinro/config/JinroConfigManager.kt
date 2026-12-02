package com.eastcompany.eastsub.jinro.config

import com.eastcompany.eastsub.jinro.game.Role
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.plugin.java.JavaPlugin

class JinroConfigManager(private val plugin: JavaPlugin) {

    var gameConfig: JinroGameConfig = JinroGameConfig()
        private set

    init {
        plugin.saveDefaultConfig()
        load()
    }

    fun load() {
        plugin.reloadConfig()
        val config = plugin.config

        // --- 役職設定の読み込み ---
        val rolesMap = mutableMapOf<Role, Int>()
        val rolesSection = config.getConfigurationSection("settings.registered-roles")
        if (rolesSection != null) {
            for (key in rolesSection.getKeys(false)) {
                val role = runCatching { Role.valueOf(key.uppercase()) }.getOrNull()
                if (role != null) {
                    val count = rolesSection.getInt(key, 0)
                    if (count > 0) rolesMap[role] = count
                }
            }
        }

        // --- ショップ価格設定の読み込み ---
        val defaultPrices = JinroGameConfig().shopPrices
        val pricesMap = defaultPrices.toMutableMap()
        val shopSection = config.getConfigurationSection("settings.shop-prices")
        if (shopSection != null) {
            for (key in shopSection.getKeys(false)) {
                pricesMap[key] = shopSection.getInt(key, defaultPrices[key] ?: 0)
            }
        }

        // --- マップリスト設定の読み込み ---
        val loadedMapList = config.getStringList("settings.map-list").ifEmpty { listOf("ノーマル") }
        val loadedSelectedMap = config.getString("settings.selected-map", "ノーマル") ?: "ノーマル"

        // --- マップ詳細データ(座標リスト)の読み込み処理 ---
        val loadedMapData = mutableMapOf<String, MapData>()
        val mapsSection = config.getConfigurationSection("maps")

        for (mapName in loadedMapList) {
            val section = mapsSection?.getConfigurationSection(mapName)

            // 単一座標の読み込み
            val lobby = section?.getString("lobby")?.let { parseLocation(it) }
            val court = section?.getString("court")?.let { parseLocation(it) }
            val executionPlace = section?.getString("execution-place")?.let { parseLocation(it) } // ✨ 追加

            // 複数座標（リスト）の読み込み
            val spawns = section?.getStringList("spawns")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val shops = section?.getStringList("shops")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val categoryShops = com.eastcompany.eastsub.jinro.item.shop.ShopCategory.entries.associate { category ->
                category.id to (section?.getStringList("shop-categories.${category.id}")?.mapNotNull { parseLocation(it) } ?: emptyList())
            }

            // 各資源の読み込み
            val flowers = section?.getStringList("resources.flowers")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val chests = section?.getStringList("resources.chests")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val irons = section?.getStringList("resources.irons")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val woods = section?.getStringList("resources.woods")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val wheats = section?.getStringList("resources.wheats")?.mapNotNull { parseLocation(it) } ?: emptyList() // ✨ 追加
            val mushrooms = section?.getStringList("resources.mushrooms")?.mapNotNull { parseLocation(it) } ?: emptyList()
            val questPoints = com.eastcompany.eastsub.jinro.game.quest.QuestPoint.entries.associate { point ->
                point.id to (section?.getStringList("quest-points.${point.id}")?.mapNotNull { parseLocation(it) } ?: emptyList())
            }

            val data = MapData(
                spawns = spawns,
                shops = shops,
                categoryShops = categoryShops,
                court = court,
                undergroundY = if (section?.contains("underground-y") == true) section.getInt("underground-y") else null,
                executionPlace = executionPlace, // ✨ 反映
                resourceFlowers = flowers,
                resourceChests = chests,
                resourceIrons = irons,
                resourceWoods = woods,
                resourceWheats = wheats, // ✨ 反映
                resourceMushrooms = mushrooms,
                questPoints = questPoints,
                disabledQuests = section?.getStringList("disabled-quests")?.toSet() ?: emptySet(),
                areaCorner1 = section?.getString("area.corner1")?.let { parseLocation(it) },
                areaCorner2 = section?.getString("area.corner2")?.let { parseLocation(it) },
                // 基準点は複数。古い設定（area.seed の1つだけ）も読む
                areaSeeds = (section?.getStringList("area.seeds")?.mapNotNull { parseLocation(it) }.orEmpty()
                    + listOfNotNull(section?.getString("area.seed")?.let { parseLocation(it) })).distinctBy { Triple(it.blockX, it.blockY, it.blockZ) },
                tablets = section?.getStringList("gimmicks.tablets")?.mapNotNull { parseLocation(it) } ?: emptyList(),
                warpFlames = (1..com.eastcompany.eastsub.jinro.game.gimmick.WarpFlame.GROUPS).associateWith { n ->
                    section?.getStringList("gimmicks.warp-flames.$n")?.mapNotNull { parseLocation(it) } ?: emptyList()
                }.filterValues { it.isNotEmpty() },
                windmills = section?.getStringList("gimmicks.windmills")?.mapNotNull { parseLocation(it) } ?: emptyList(),
                crystals = section?.getStringList("gimmicks.crystal.cores")?.mapNotNull { parseLocation(it) } ?: emptyList(),
                crystalPillars = section?.getStringList("gimmicks.crystal.pillars")?.mapNotNull { parseLocation(it) } ?: emptyList(),
                crystalDebuffs = section?.getStringList("gimmicks.crystal.debuffs")?.mapNotNull { parseLocation(it) } ?: emptyList(),
                trialButtons = section?.getStringList("gimmicks.trial-buttons")?.mapNotNull { parseLocation(it) } ?: emptyList()
            )
            loadedMapData[mapName] = data
        }

        // ロビー（全マップ共通）。古い設定ならマップごとのロビー（選んでいるマップ → ほかのマップ）から引き継ぐ
        val globalLobby = config.getString("settings.lobby")?.let { parseLocation(it) }
            ?: mapsSection?.getConfigurationSection(loadedSelectedMap)?.getString("lobby")?.let { parseLocation(it) }
            ?: loadedMapList.firstNotNullOfOrNull { mapsSection?.getConfigurationSection(it)?.getString("lobby")?.let { s -> parseLocation(s) } }

        gameConfig = JinroGameConfig(
            firstDayTime = config.getInt("settings.first-day-time", 60),
            dayTime = config.getInt("settings.day-time", 180),
            nightTime = config.getInt("settings.night-time", 60),
            selectedMap = loadedSelectedMap,
            mapList = loadedMapList,
            // 人狼の人数固定は「1/3（-1）」か「なし（0）」の2択。それ以外の値は「なし」扱い
            fixedWerewolfCount = if (config.getInt("settings.fixed-werewolf-count", 0) == -1) -1 else 0,
            registeredRoles = rolesMap,
            emeraldCount = config.getInt("settings.emerald-count", 3), // ✨ エメラルド個数の読み込みを追加（デフォルト3）
            // 起きやすさ。古い設定（quest-enabled: false）なら「なし」にする
            questFrequency = com.eastcompany.eastsub.jinro.game.quest.QuestFrequency.byName(config.getString("settings.quest-frequency"))
                ?: if (config.getBoolean("settings.quest-enabled", true)) com.eastcompany.eastsub.jinro.game.quest.QuestFrequency.DEFAULT else com.eastcompany.eastsub.jinro.game.quest.QuestFrequency.NONE,
            shopPrices = pricesMap,
            mapData = loadedMapData,
            lobby = globalLobby
        )
    }

    fun parseLocation(locStr: String): Location? {
        if (locStr.isBlank()) return null
        return runCatching {
            val parts = locStr.split(",")
            val world = Bukkit.getWorld(parts[0]) ?: return null
            Location(
                world,
                parts[1].toDouble(),
                parts[2].toDouble(),
                parts[3].toDouble(),
                parts.getOrNull(4)?.toFloat() ?: 0f,
                parts.getOrNull(5)?.toFloat() ?: 0f
            )
        }.getOrNull()
    }

    fun save() {
        val config = plugin.config

        config.set("settings.first-day-time", gameConfig.firstDayTime)
        config.set("settings.day-time", gameConfig.dayTime)
        config.set("settings.night-time", gameConfig.nightTime)
        config.set("settings.fixed-werewolf-count", gameConfig.fixedWerewolfCount)
        config.set("settings.selected-map", gameConfig.selectedMap)
        config.set("settings.lobby", serializeLocation(gameConfig.lobby))
        config.set("settings.map-list", gameConfig.mapList)
        config.set("settings.emerald-count", gameConfig.emeraldCount) // ✨ エメラルド個数の保存を追加
        config.set("settings.quest-enabled", null)
        config.set("settings.quest-frequency", gameConfig.questFrequency.name)

        // --- 役職設定の保存 ---
        config.set("settings.registered-roles", null)
        gameConfig.registeredRoles.forEach { (role, count) ->
            if (count > 0) config.set("settings.registered-roles.${role.name}", count)
        }

        // --- ショップ価格の保存 ---
        config.set("settings.shop-prices", null)
        gameConfig.shopPrices.forEach { (itemKey, price) ->
            config.set("settings.shop-prices.$itemKey", price)
        }

        // --- マップ詳細データ(座標リスト)の保存処理 ---
        config.set("maps", null)
        gameConfig.mapData.forEach { (mapName, data) ->
            val path = "maps.$mapName"

            config.set("$path.spawns", data.spawns.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.shops", data.shops.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            data.categoryShops.forEach { (categoryId, locations) ->
                config.set("$path.shop-categories.$categoryId", locations.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            }
            config.set("$path.court", serializeLocation(data.court))
            config.set("$path.underground-y", data.undergroundY)
            config.set("$path.execution-place", serializeLocation(data.executionPlace)) // ✨ 追加

            // 💡 種類ごとにコンフィグの階層を分けて保存
            config.set("$path.resources.flowers", data.resourceFlowers.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.resources.chests", data.resourceChests.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.resources.irons", data.resourceIrons.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.resources.woods", data.resourceWoods.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.resources.wheats", data.resourceWheats.mapNotNull { serializeLocation(it) }.ifEmpty { null }) // ✨ 追加
            config.set("$path.resources.mushrooms", data.resourceMushrooms.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.disabled-quests", data.disabledQuests.toList().ifEmpty { null })
            config.set("$path.area.corner1", serializeLocation(data.areaCorner1))
            config.set("$path.area.corner2", serializeLocation(data.areaCorner2))
            config.set("$path.area.seed", null)
            config.set("$path.area.seeds", data.areaSeeds.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.gimmicks.tablets", data.tablets.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.gimmicks.windmills", data.windmills.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.gimmicks.crystal.cores", data.crystals.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.gimmicks.crystal.pillars", data.crystalPillars.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.gimmicks.crystal.debuffs", data.crystalDebuffs.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            config.set("$path.gimmicks.trial-buttons", data.trialButtons.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            data.warpFlames.forEach { (n, locs) ->
                config.set("$path.gimmicks.warp-flames.$n", locs.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            }
            data.questPoints.forEach { (pointId, locations) ->
                config.set("$path.quest-points.$pointId", locations.mapNotNull { serializeLocation(it) }.ifEmpty { null })
            }
        }

        plugin.saveConfig()
    }

    private fun serializeLocation(loc: Location?): String? {
        if (loc == null) return null
        return "${loc.world?.name},${loc.x},${loc.y},${loc.z},${loc.yaw},${loc.pitch}"
    }
}