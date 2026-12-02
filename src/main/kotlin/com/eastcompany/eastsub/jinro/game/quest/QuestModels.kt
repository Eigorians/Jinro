package com.eastcompany.eastsub.jinro.game.quest

import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack

/**
 * クエストで使うアイテム・飾りの見た目（item_model）。
 *
 * リソースパック（Jinro）の assets/minecraft/items/ にある定義の名前を書く。
 * 例: "minecraft:quest/rot_apple" → assets/minecraft/items/quest/rot_apple.json
 * null のままなら、バニラのアイテムの見た目を使う。
 */
object QuestModels {

    // ─── 手に入るアイテム ───
    /** 新鮮なリンゴ（赤い果実の収穫期）。元のパックにも専用の見た目はない */
    val FRESH_APPLE: String? = null
    /** 腐ったリンゴ（赤い果実の収穫期の後） */
    val ROTTEN_APPLE: String? = "minecraft:quest/rot_apple"
    /** 水晶の欠片（水晶を守り切れ） */
    val CRYSTAL: String? = "minecraft:quest/crystal"
    /** 空から降ってきた鮭（飛来する鮭）。元のパックにも専用の見た目はない */
    val SKY_SALMON: String? = null
    /** ジャガイモ（村長のおふれでパンの代わりに売られる）。元のパックにも専用の見た目はない */
    val POTATO: String? = null
    /** 氷の剣（手に持つ見た目） */
    val ICE_SWORD: String? = "minecraft:quest/ice_sword"
    /** 就職案内書（村人の仕事探し） */
    val JOB_GUIDE: String? = "minecraft:item/job_change_villager"

    // ─── 置かれる飾り ───
    /** 木になっているリンゴ（赤い果実の収穫期。叩くと採れる） */
    val FRUIT_ON_TREE: String? = "minecraft:quest/fruit"
    /** 隠し部屋の台座に置かれた氷の剣（古代の潜窟） */
    val ICE_SWORD_DISPLAY: String? = "minecraft:quest/ice_sword_display"

    /**
     * 納品BOX の見た目（納品が進むごとに変わる）。
     * 1つ目が空の箱、最後が満タンの箱。null なら箱は出さず、透明なブロックの上にアイコンだけ浮かべる。
     */
    val BOX_BREAD: List<String>? = (0..4).map { "minecraft:quest/bread_box_$it" }
    val BOX_APPLE: List<String>? = (0..4).map { "minecraft:quest/apple_box_$it" }
    val BOX_CRYSTAL: List<String>? = (0..4).map { "minecraft:quest/crystal_box_$it" }
    /** エメラルドの納品（霊界の警報）。元のパックでは1段階だけ */
    val BOX_EMERALD: List<String>? = listOf("minecraft:quest/collection_box")

    /** model が書かれていれば、アイテムの見た目を差し替える */
    fun apply(item: ItemStack, model: String?): ItemStack {
        val key = model?.let { NamespacedKey.fromString(it) } ?: return item
        item.editMeta { it.itemModel = key }
        return item
    }
}
