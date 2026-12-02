package com.eastcompany.eastsub.jinro.game.quest

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/**
 * クエストで使うアイテム。どれも QuestManager.markItem で種類の印を付けて見分ける。
 */
object QuestItems : Listener {

    const val FRESH_APPLE = "fresh_apple"
    const val ROTTEN_APPLE = "rotten_apple"
    const val CRYSTAL = "crystal"
    const val SKY_SALMON = "sky_salmon"

    private fun named(material: Material, name: String, color: NamedTextColor, vararg lore: String, amount: Int = 1) =
        ItemStack(material, amount).apply {
            editMeta { meta ->
                meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false))
                meta.lore(listOf("[アイテム説明]", *lore).map { Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })
            }
        }

    fun freshApple() = QuestManager.markItem(QuestModels.apply(named(Material.APPLE, "新鮮なリンゴ", NamedTextColor.WHITE, "採れたてのリンゴ", "時間が経つと腐ってしまう"), QuestModels.FRESH_APPLE), FRESH_APPLE)
    fun rottenApple(amount: Int) = QuestManager.markItem(QuestModels.apply(named(Material.APPLE, "腐ったリンゴ", NamedTextColor.DARK_GREEN, "収穫期を過ぎたリンゴ", "食べるとお腹を壊すかもしれない", amount = amount), QuestModels.ROTTEN_APPLE), ROTTEN_APPLE)
    fun crystal() = QuestManager.markItem(QuestModels.apply(named(Material.AMETHYST_SHARD, "水晶の欠片", NamedTextColor.LIGHT_PURPLE, "淡く輝く水晶の欠片", "納品BOXに届けよう"), QuestModels.CRYSTAL), CRYSTAL)
    fun skySalmon() = QuestManager.markItem(QuestModels.apply(named(Material.COOKED_SALMON, "空から降ってきた鮭", NamedTextColor.WHITE, "なぜか焼けている", "食べると体調を崩すことがある"), QuestModels.SKY_SALMON), SKY_SALMON)

    /** 手持ちのリンゴをすべて腐らせる（収穫期の終わり） */
    fun rotAllApples(players: Collection<Player>) {
        players.forEach { p ->
            val inv = p.inventory
            for (i in 0 until inv.size) {
                val item = inv.getItem(i) ?: continue
                if (item.type == Material.APPLE && QuestManager.itemKind(item) != ROTTEN_APPLE) {
                    inv.setItem(i, rottenApple(item.amount))
                }
            }
        }
    }

    /** 試合の後：持ち物に残ったクエスト専用のアイテム（水晶など）を消す */
    fun removeLeftovers(players: Collection<Player>) {
        players.forEach { p ->
            val inv = p.inventory
            for (i in 0 until inv.size) {
                if (QuestManager.itemKind(inv.getItem(i)) == CRYSTAL) inv.setItem(i, null)
            }
        }
    }

    @EventHandler
    fun onConsume(event: PlayerItemConsumeEvent) {
        val player = event.player
        when (QuestManager.itemKind(event.item)) {
            ROTTEN_APPLE -> if ((0..9).random() >= 7) {
                player.addPotionEffect(PotionEffect(PotionEffectType.HUNGER, 200, 20))
                player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 100, 0))
                player.sendActionBar(Component.text("お腹を壊した…", NamedTextColor.DARK_GREEN))
            }
            SKY_SALMON -> when ((0..9).random()) {
                7 -> player.addPotionEffect(PotionEffect(PotionEffectType.HUNGER, 300, 2))
                8 -> player.addPotionEffect(PotionEffect(PotionEffectType.POISON, 300, 0))
                9 -> player.addPotionEffect(PotionEffect(PotionEffectType.NAUSEA, 300, 1))
            }
        }
    }
}

/** クエストのモブが倒されたときのドロップ（バニラのドロップは QuestManager で消している） */
object QuestDrops {
    /** エンティティ → 落とすもの（倒した時点で決める） */
    private val drops = mutableMapOf<java.util.UUID, () -> List<ItemStack>>()

    fun set(entity: org.bukkit.entity.Entity, drop: () -> List<ItemStack>) { drops[entity.uniqueId] = drop }

    fun onDeath(event: EntityDeathEvent) {
        val drop = drops.remove(event.entity.uniqueId) ?: return
        event.drops.addAll(drop())
    }

    fun clear() = drops.clear()
}

/** 試合が終わったときの、クエストの後片付け */
object QuestCleanup {
    fun afterGame() {
        QuestDrops.clear()
        QuestItems.removeLeftovers(Bukkit.getOnlinePlayers())
    }
}
