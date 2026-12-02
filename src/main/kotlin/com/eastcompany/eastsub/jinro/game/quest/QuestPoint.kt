package com.eastcompany.eastsub.jinro.game.quest

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.MapData
import org.bukkit.Location
import org.bukkit.Material

/**
 * クエストで使う地点の種類。マップツール「クエスト設定」で種類ごとに登録する（マップごと）。
 *
 * @param id       config.yml の maps.<マップ>.quest-points.<id> に保存する名前
 * @param tool     登録ツールのアイテム
 * @param marker   ツールを持ったときに地点に出す目印
 */
enum class QuestPoint(
    val id: String,
    val label: String,
    val tool: Material,
    val marker: Material,
    val usage: String,
    /** true ならクリックしたブロックそのものを登録する（隠し扉など）。false なら面の手前のマス */
    val useClickedBlock: Boolean = false,
) {
    DELIVERY_BOX("delivery_box", "納品BOX", Material.BARREL, Material.BARREL,
        "納品クエストの納品場所・狼の飼い主が立つ場所（見ている方向の反対を向く）"),
    GROUND("ground", "地上", Material.GRASS_BLOCK, Material.LIME_WOOL,
        "ウーパールーパー・オオカミ・スケルトンが出る場所"),
    SKY("sky", "空", Material.LIGHT_BLUE_STAINED_GLASS, Material.LIGHT_BLUE_WOOL,
        "ファントムが飛ぶ場所（空中で右クリックすると、今いる場所を登録）"),
    FRUIT("fruit", "果実", Material.RED_CONCRETE, Material.APPLE,
        "リンゴがなる場所（木の葉の横などに置く）"),
    CRYSTAL("crystal", "水晶", Material.AMETHYST_BLOCK, Material.AMETHYST_CLUSTER,
        "水晶の欠片が落ちる場所"),
    CAVE_IN("cave_in", "落盤", Material.GRAVEL, Material.COBBLESTONE,
        "落盤でふさがる通路（通路の真ん中の床に、通路の奥を見ながら置く。横3×高さ3がふさがる）"),
    HIDDEN_DOOR("hidden_door", "隠し扉", Material.CHISELED_STONE_BRICKS, Material.CHISELED_STONE_BRICKS,
        "古代の潜窟で開く壁（壁のブロックを1つずつクリック。開くと消える）", useClickedBlock = true),
    SWITCH("switch", "スイッチ", Material.STONE_PRESSURE_PLATE, Material.STONE_PRESSURE_PLATE,
        "古代の潜窟で2人が同時に立つ場所（2か所以上。発生時に2か所選ぶ）"),
    SWORD("sword", "剣の台座", Material.DIAMOND_BLOCK, Material.DIAMOND_SWORD,
        "隠し部屋の中で氷の剣が置かれる場所");

    /** そのマップに登録された地点 */
    fun of(data: MapData): List<Location> = data.questPoints[id].orEmpty()

    /**
     * 今選ばれているマップの地点。
     * 「地上」は、登録した地点に加えて、到達可能マップ（マップ範囲の中の歩ける場所）からランダムに選んだ地点も使う。
     */
    fun current(): List<Location> {
        val config = Jinro.instance.configManager.gameConfig
        val registered = config.mapData[config.selectedMap]?.let { of(it) }.orEmpty()
        if (this == GROUND) return registered + com.eastcompany.eastsub.jinro.manager.utils.WalkableArea.randomLocations(config.selectedMap, 40)
        return registered
    }

    fun set(data: MapData, locations: List<Location>) {
        data.questPoints = data.questPoints + (id to locations)
    }

    companion object {
        fun byTool(material: Material): QuestPoint? = entries.firstOrNull { it.tool == material }
    }
}
