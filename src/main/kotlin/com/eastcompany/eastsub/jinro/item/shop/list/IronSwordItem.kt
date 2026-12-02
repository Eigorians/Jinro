package com.eastcompany.eastsub.jinro.item.shop.list

import com.eastcompany.eastsub.jinro.item.shop.CustomItem
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack

/** 鉄の剣（datapack の「良い剣」）。lore の書き方は NormalSwordItem（ボロい剣）に合わせる */
object IronSwordItem : CustomItem() {
    override val id = "iron_sword"
    override val material = Material.IRON_SWORD
    override val displayName = "鉄の剣"

    // 最後の行のハート（）は datapack の strong_sword と同じく3つ
    override val description = listOf(
        "[アイテム説明]",
        "多くの者が愛用する鋭い剣",
        "壊れることはない",
        "‣ Attack: "
    )

    override val itemModel = null
    override val hasRightClickEffect = false
    override val amount = 1

    override fun create(amount: Int): ItemStack {
        val item = super.create(amount)
        val meta = item.itemMeta ?: return item

        meta.displayName(
            Component.text(displayName, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
        )

        meta.lore(listOf(
            Component.text("[アイテム説明]", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text("多くの者が愛用する鋭い剣", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text("壊れることはない", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
            Component.text("‣ Attack: ", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
                .append(Component.text("", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
        ))

        meta.addEnchant(Enchantment.VANISHING_CURSE, 1, true)
        meta.setEnchantmentGlintOverride(false)
        meta.addItemFlags(
            org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS,
            org.bukkit.inventory.ItemFlag.HIDE_UNBREAKABLE
        )

        item.itemMeta = meta
        return item
    }
}
