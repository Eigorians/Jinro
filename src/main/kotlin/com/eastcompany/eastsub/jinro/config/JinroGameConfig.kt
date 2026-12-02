package com.eastcompany.eastsub.jinro.config

import com.eastcompany.eastsub.jinro.game.Role

/**
 * 人狼ゲームの設定データを保持するデータクラス
 */
data class JinroGameConfig(
    var firstDayTime: Int = 60,
    var dayTime: Int = 180,
    var nightTime: Int = 60,
    var selectedMap: String = "ノーマル",
    var mapList: List<String> = listOf("ノーマル"),
    var fixedWerewolfCount: Int = 0,
    var registeredRoles: Map<Role, Int> = emptyMap(),
    var emeraldCount: Int = 3,
    /** ロビー（全マップ共通）。昔はマップごとに持っていた */
    var lobby: org.bukkit.Location? = null,
    /** 昼にランダムクエストを起こすか */
    var questFrequency: com.eastcompany.eastsub.jinro.game.quest.QuestFrequency = com.eastcompany.eastsub.jinro.game.quest.QuestFrequency.DEFAULT,
    //エメラルド個数追加

    // 💡 ユーザーが自由に変更できる現在の価格
    var shopPrices: Map<String, Int> = mapOf(
        "bread_1" to 1, "bread_5" to 2, "wood_sword" to 5, "iron_sword" to 5,
        "bow" to 5, "arrow" to 1, "axe" to 1, "pickaxe" to 1, "smoke" to 3,
        "bomb" to 5, "blind" to 5, "disguise" to 5, "glowing" to 5, "invisibility" to 5,
        "swiftness" to 3, "poison" to 3, "slowness" to 3, "regeneration" to 3,
        "fire_wand" to 8, "ice_wand" to 8, "thunder_wand" to 8, "heal_wand" to 8
    ),

    // ✨ 追加: 価格の変更判定に使うための「デフォルトの価格（初期値）」
    val defaultShopPrices: Map<String, Int> = mapOf(
        "bread_1" to 1, "bread_5" to 2, "wood_sword" to 5, "iron_sword" to 5,
        "bow" to 5, "arrow" to 1, "axe" to 1, "pickaxe" to 1, "smoke" to 3,
        "bomb" to 5, "blind" to 5, "disguise" to 5, "glowing" to 5, "invisibility" to 5,
        "swiftness" to 3, "poison" to 3, "slowness" to 3, "regeneration" to 3,
        "fire_wand" to 8, "ice_wand" to 8, "thunder_wand" to 8, "heal_wand" to 8
    ),

    // ⚠️ 追加: マップ名ごとの各座標データを管理する構造
    var mapData: Map<String, MapData> = emptyMap()
)

/**
 * 1つのマップ内に紐づくツール座標のデータ構造
 */
data class MapData(
    var spawns: List<org.bukkit.Location> = emptyList(),
    var shops: List<org.bukkit.Location> = emptyList(), // 全商品を売るショップ（種類分け前の登録）
    /** 種類ごとのショップ（ShopCategory.id → 設置場所） */
    var categoryShops: Map<String, List<org.bukkit.Location>> = emptyMap(),
    var court: org.bukkit.Location? = null,
    var undergroundY: Int? = null,
    var executionPlace: org.bukkit.Location? = null, // ✨ 追加: 処刑用座標

    // 💡 5つの資源ごとにリストを分離
    var resourceFlowers: List<org.bukkit.Location> = emptyList(),
    var resourceChests: List<org.bukkit.Location> = emptyList(),
    var resourceIrons: List<org.bukkit.Location> = emptyList(),
    var resourceWoods: List<org.bukkit.Location> = emptyList(),
    var resourceWheats: List<org.bukkit.Location> = emptyList(), // ✨ 追加: 小麦の資源
    var resourceMushrooms: List<org.bukkit.Location> = emptyList(), // キノコの資源
    /** クエストの地点（QuestPoint.id → 地点） */
    var questPoints: Map<String, List<org.bukkit.Location>> = emptyMap(),
    /** このマップで起こさないクエスト（Quest.id） */
    var disabledQuests: Set<String> = emptySet(),
    /** マップの範囲（2つの角）と基準点。到達可能マップ（WalkableArea）を作るのに使う */
    var areaCorner1: org.bukkit.Location? = null,
    var areaCorner2: org.bukkit.Location? = null,
    /** 基準点（複数）。どれかから歩いて行ける場所を全部合わせて到達可能マップにする */
    var areaSeeds: List<org.bukkit.Location> = emptyList(),
    /** マップギミック「石版」（右クリックで生存者がわかる）。ブロックの座標 */
    var tablets: List<org.bukkit.Location> = emptyList(),
    /** マップギミック「転移の炎」（番号 1〜5 → 炎の場所）。同じ番号の炎どうしでワープできる */
    var warpFlames: Map<Int, List<org.bukkit.Location>> = emptyMap(),
    /** マップギミック「風車」（羽根の中心の場所と向き） */
    var windmills: List<org.bukkit.Location> = emptyList(),
    /** マップギミック「クリスタル」：本体（モデル）・柱（夜に粒が流れる）・デバフ地点（夜に空腹） */
    var crystals: List<org.bukkit.Location> = emptyList(),
    var crystalPillars: List<org.bukkit.Location> = emptyList(),
    var crystalDebuffs: List<org.bukkit.Location> = emptyList(),
    /** マップギミック「緊急裁判の呼び鈴」（裁判官の後任が鳴らす） */
    var trialButtons: List<org.bukkit.Location> = emptyList()
) {
    /** ロビーは全マップ共通（JinroGameConfig.lobby）。どのマップから見ても同じ場所 */
    val lobby: org.bukkit.Location?
        get() = com.eastcompany.eastsub.jinro.Jinro.instance.configManager.gameConfig.lobby
}