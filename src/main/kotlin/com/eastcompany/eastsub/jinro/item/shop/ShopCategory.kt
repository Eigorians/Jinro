package com.eastcompany.eastsub.jinro.item.shop

import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material

/**
 * ショップの種類。マップツールで種類ごとに設置場所を登録し、その種類の商品だけを売る。
 * @param id         config.yml に保存するときの名前
 * @param itemKeys   売る商品（ショップ設定の値段のキー）
 * @param toolMaterial 設置ツールのアイテム
 */
enum class ShopCategory(
    val id: String,
    val label: String,
    val color: NamedTextColor,
    val itemKeys: List<String>,
    val toolMaterial: Material,
) {
    SPECIAL("special", "特殊アイテム", NamedTextColor.LIGHT_PURPLE, listOf("smoke", "bomb", "blind", "disguise", "glowing"), Material.ENDER_EYE),
    FOOD("food", "食料", NamedTextColor.GOLD, listOf("bread_1", "bread_5"), Material.BREAD),
    POTION("potion", "ポーション", NamedTextColor.AQUA, listOf("invisibility", "swiftness", "poison", "slowness", "regeneration"), Material.BREWING_STAND),
    WEAPON("weapon", "武器/ツール", NamedTextColor.RED, listOf("wood_sword", "iron_sword", "bow", "arrow", "fire_wand", "ice_wand", "thunder_wand", "heal_wand", "axe", "pickaxe"), Material.EMERALD);

    companion object {
        fun byTool(material: Material): ShopCategory? = entries.firstOrNull { it.toolMaterial == material }

        /**
         * 武器/ツールのショップは、種類分けの前から使っている「shops」（エメラルドのツールで登録した場所）に保存する。
         * それ以外の種類は「shop-categories.<種類>」に保存する。
         */
        fun locationsOf(data: com.eastcompany.eastsub.jinro.config.MapData, category: ShopCategory): List<org.bukkit.Location> =
            if (category == WEAPON) data.shops + data.categoryShops[category.id].orEmpty()
            else data.categoryShops[category.id].orEmpty()

        fun setLocations(data: com.eastcompany.eastsub.jinro.config.MapData, category: ShopCategory, locations: List<org.bukkit.Location>) {
            if (category == WEAPON) {
                data.shops = locations
                data.categoryShops = data.categoryShops - category.id
            } else {
                data.categoryShops = data.categoryShops + (category.id to locations)
            }
        }
        fun byId(id: String): ShopCategory? = entries.firstOrNull { it.id == id }
    }
}
