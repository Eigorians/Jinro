package com.eastcompany.eastsub.jinro.item.shop.list

import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/**
 * 効果を1つ持つポーション（飲む／投げる）。透明化のポーションと同じ作り。
 * 見た目はリソースパックの items/item/<itemModel>.json（手に持つとほかの人からは見えない）。
 *
 * スプラッシュポーションはバニラの仕組みで投げられ、当たった範囲の人に効果が付く
 * （中心から離れるほど効果時間は短くなる）。
 */
abstract class EffectPotionItem(
    final override val id: String,
    final override val displayName: String,
    private val explain: String,
    final override val itemModel: String,
    splash: Boolean,
    private val effectType: PotionEffectType,
    private val seconds: Int,
    private val color: Color,
) : CustomItem() {
    final override val material = if (splash) Material.SPLASH_POTION else Material.POTION
    final override val description = listOf("[アイテム説明]", explain)
    final override val hasRightClickEffect = false // バニラのポーションとして飲む・投げる
    final override val amount = 1

    override fun create(amount: Int): ItemStack {
        val item = super.create(amount)
        val meta = item.itemMeta as? PotionMeta ?: return item

        meta.displayName(Component.text(displayName, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
        meta.lore(description.map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })

        meta.color = color
        // パーティクルは出さず、画面右上のアイコンは出す（透明化のポーションと同じ）
        meta.addCustomEffect(PotionEffect(effectType, seconds * 20, 0, false, false, true), true)

        // バニラの効果の説明（"移動速度上昇 (0:10)" など）は消して、Lore の説明だけにする
        meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP, ItemFlag.HIDE_UNBREAKABLE)

        item.itemMeta = meta
        return item
    }
}

/** 俊敏のポーション（飲む・移動速度上昇 10秒） */
object SwiftnessPotionItem : EffectPotionItem(
    "swiftness", "俊敏のポーション", "飲むと10秒間足が速くなる",
    "swiftness_potion", splash = false, PotionEffectType.SPEED, 10, Color.fromRGB(0x33EBFF)
)

/** 毒のスプラッシュポーション（投げる・毒 10秒） */
object PoisonSplashPotionItem : EffectPotionItem(
    "poison", "毒のスプラッシュポーション", "投げて当たった人を10秒間毒にする",
    "poison_splash_potion", splash = true, PotionEffectType.POISON, 10, Color.fromRGB(0x87A363)
)

/** 鈍化のスプラッシュポーション（投げる・移動速度低下 10秒） */
object SlownessSplashPotionItem : EffectPotionItem(
    "slowness", "鈍化のスプラッシュポーション", "投げて当たった人の足を10秒間遅くする",
    "slowness_splash_potion", splash = true, PotionEffectType.SLOWNESS, 10, Color.fromRGB(0x8BAFE0)
)

/** 再生のスプラッシュポーション（投げる・再生 10秒） */
object RegenerationSplashPotionItem : EffectPotionItem(
    "regeneration", "再生のスプラッシュポーション", "投げて当たった人の体力を10秒間回復させる",
    "regeneration_splash_potion", splash = true, PotionEffectType.REGENERATION, 10, Color.fromRGB(0xCD5CAB)
)
