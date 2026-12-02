package com.eastcompany.eastsub.jinro.game.quest.list

import com.eastcompany.eastsub.jinro.game.quest.Quest
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.eastcompany.eastsub.jinro.game.quest.QuestType
import com.eastcompany.eastsub.jinro.item.shop.ShopCategory
import com.eastcompany.eastsub.jinro.item.shop.list.IceSwordItem
import com.eastcompany.eastsub.jinro.manager.utils.ShopManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.HeightMap

/** 発生から3秒後に一度だけ起きる出来事 */
private const val INSTANT = 60

// ─────────────────────────────────────────────
// 酸性雨（妨害）：雨が降り、空の下にいる人は衰弱のダメージを受ける
// ─────────────────────────────────────────────
object AcidRainQuest : Quest() {
    override val id = "acid_rain"
    override val title = "酸性雨"
    override val type = QuestType.DISRUPT
    override val goal = "一定時間雨を耐え凌ぐ（屋根の下に隠れる）"
    override val reward = "-"
    override val failure = "-"
    override val startMessage = "大気が不安定だ… すぐに雨が降るだろう"
    override val durationTicks = 1000

    /** 雨が降り始める・止む時刻（発生からの経過tick） */
    private const val RAIN_START = 250
    private const val RAIN_END = 910

    override fun tick(elapsed: Int): Boolean {
        val world = QuestManager.alivePlayers().firstOrNull()?.world
        if (elapsed == RAIN_START) world?.let { it.setStorm(true); it.weatherDuration = 20 * 60 }
        if (elapsed == RAIN_END) clearWeather()

        // 雨に当たっている人は、0.5秒ごとに体力が半ハート減る（元のデータパックと同じくらいの速さ）。
        // 衰弱のエフェクトは付け直すたびにダメージの間隔がずれて減らなくなるので、ダメージは直接与える
        if (elapsed in RAIN_START until RAIN_END && elapsed % 10 == 0) {
            QuestManager.alivePlayers().filter { isUnderSky(it) }.forEach {
                com.eastcompany.eastsub.jinro.game.GameLog.markKill(it.uniqueId, null, "酸性雨")
                it.damage(1.0, org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.WITHER).build())
                it.world.spawnParticle(org.bukkit.Particle.SMOKE, it.location.add(0.0, 1.0, 0.0), 4, 0.3, 0.5, 0.3, 0.0)
            }
        }
        return true
    }

    /** 頭の上に雨をさえぎるブロックがない */
    private fun isUnderSky(player: Player): Boolean {
        // 足元ではなく目の高さで比べる。土の道・ハーフブロック・雪などの上に立つと、
        // 足の位置がそのブロックの中（同じ高さ）になり、屋根があると誤判定されていたため
        val eye = player.eyeLocation
        return player.world.getHighestBlockYAt(eye, HeightMap.MOTION_BLOCKING) < eye.blockY
    }

    private fun clearWeather() {
        QuestManager.alivePlayers().map { it.world }.distinct().forEach {
            it.setStorm(false)
            it.isThundering = false
            it.clearWeatherDuration = 20 * 60 * 20
        }
    }

    override fun finish(): String = "雨が降り止んだ"

    override fun cleanup() = clearWeather()
}

// ─────────────────────────────────────────────
// インベントリシャッフル（妨害）：ホットバーとオフハンドの持ち物が誰かのものと入れ替わる
// スキルアイテムは入れ替えない
// ─────────────────────────────────────────────
object InventoryExchangeQuest : Quest() {
    override val id = "inventory_exchange"
    override val title = "インベントリシャッフル"
    override val type = QuestType.DISRUPT
    override val goal = "-"
    override val reward = "-"
    override val failure = "-"
    override val startMessage = "皆の所持品が入れ替わる…"
    override val durationTicks = INSTANT

    private const val OFFHAND = 40
    private val SLOTS = (0..8) + OFFHAND
    private val skillKey by lazy { org.bukkit.NamespacedKey(com.eastcompany.eastsub.jinro.Jinro.instance, "jinro_custom_item_tag") }

    override fun canStart() = QuestManager.alivePlayers().size >= 2

    private fun isSkillItem(item: ItemStack?) =
        item != null && item.hasItemMeta() && item.itemMeta.persistentDataContainer.has(skillKey, PersistentDataType.STRING)

    override fun finish(): String {
        val players = QuestManager.alivePlayers().shuffled()
        if (players.size < 2) return "何も起きなかった"

        // それぞれの「入れ替える枠」（スキルアイテム以外）の中身を取り出す
        val taken = players.associateWith { p ->
            SLOTS.filter { !isSkillItem(p.inventory.getItem(it)) }
                .associateWith { slot -> p.inventory.getItem(slot)?.clone() }
                .also { it.keys.forEach { slot -> p.inventory.setItem(slot, null) } }
        }

        // 順番に、次の人の持ち物を受け取る（全員が誰か別の人の持ち物になる）
        players.forEachIndexed { i, receiver ->
            val donor = players[(i + 1) % players.size]
            val freeSlots = taken.getValue(receiver).keys
            taken.getValue(donor).forEach { (slot, item) ->
                if (item == null) return@forEach
                if (slot in freeSlots && receiver.inventory.getItem(slot) == null) {
                    receiver.inventory.setItem(slot, item)
                } else {
                    // 同じ場所に置けない（相手側のスキル枠）なら空いている場所へ。入らなければ足元に落とす
                    receiver.inventory.addItem(item).values.forEach { receiver.world.dropItem(receiver.location, it) }
                }
            }
            receiver.playSound(receiver.location, Sound.ENTITY_ITEM_PICKUP, 1f, 0.7f)
        }
        return "皆の所持品がすり替えられた…"
    }
}

// ─────────────────────────────────────────────
// 集団テレポート（妨害）：生きている人の位置がランダムに入れ替わる
// ─────────────────────────────────────────────
object RandomTeleportQuest : Quest() {
    override val id = "random_teleport"
    override val title = "集団テレポート"
    override val type = QuestType.DISRUPT
    override val goal = "-"
    override val reward = "-"
    override val failure = "-"
    override val startMessage = "皆の場所がランダムで入れ替わる…"
    override val durationTicks = INSTANT

    override fun canStart() = QuestManager.alivePlayers().size >= 2

    override fun finish(): String {
        val players = QuestManager.alivePlayers().shuffled()
        if (players.size < 2) return "何も起きなかった"
        val locations = players.map { it.location.clone() }
        // 順番に、次の人がいた場所へ（全員が必ず別の場所へ移る）
        players.forEachIndexed { i, p ->
            p.teleport(locations[(i + 1) % players.size])
            p.playSound(p.location, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f)
        }
        return "皆の位置が入れ替わった…"
    }
}

// ─────────────────────────────────────────────
// 村長のおふれ（妨害）：食料ショップのパンがジャガイモになる（この試合のあいだずっと）
// ─────────────────────────────────────────────
object LostBreadQuest : Quest() {
    override val id = "lost_bread"
    override val title = "村長のおふれ"
    override val type = QuestType.DISRUPT
    override val goal = "-"
    override val reward = "-"
    override val failure = "-"
    override val startMessage = "食料が底を尽きかけている… ジャガイモを食べましょう。"
    override val durationTicks = INSTANT
    override val oncePerGame = true

    override fun canStart() = ShopManager.tradersOf(ShopCategory.FOOD).isNotEmpty()

    private fun potato(amount: Int): ItemStack = com.eastcompany.eastsub.jinro.game.quest.QuestModels.apply(ItemStack(Material.POTATO, amount), com.eastcompany.eastsub.jinro.game.quest.QuestModels.POTATO).apply {
        editMeta { meta ->
            meta.displayName(Component.text("ジャガイモ", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
            meta.lore(listOf("[アイテム説明]", "よくあるジャガイモ").map {
                Component.text(it, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)
            })
        }
    }

    override fun finish(): String {
        ShopManager.replaceOffers(ShopCategory.FOOD) { result ->
            if (result.type == Material.BREAD) potato(result.amount) else null
        }
        return "ショップのパンがジャガイモに変わった…"
    }
}

// ─────────────────────────────────────────────
// まいどおおきに（通常）：武器ショップに氷の剣が1本だけ並ぶ
// ─────────────────────────────────────────────
object MaidoOokiniQuest : Quest() {
    override val id = "maido_ookini"
    override val title = "まいどおおきに"
    override val type = QuestType.NORMAL
    override val goal = "-"
    override val reward = "氷の剣のショップ取り扱い"
    override val failure = "-"
    override val startMessage = "ショップに新商品が並んだようだ"
    override val durationTicks = INSTANT
    override val oncePerGame = true

    private const val PRICE = 20

    override fun canStart() = ShopManager.tradersOf(ShopCategory.WEAPON).isNotEmpty()

    override fun finish(): String {
        ShopManager.addOffer(ShopCategory.WEAPON, IceSwordItem.create(1), PRICE, maxUses = 1)
        return "${ShopCategory.WEAPON.label}のショップに氷の剣（エメラルド${PRICE}個・1本限り）が並んだ"
    }
}

// ─────────────────────────────────────────────
// 村人の仕事探し（通常）：特殊アイテムのショップに就職案内書［村人専用］が1冊だけ並ぶ
// ─────────────────────────────────────────────
object JobHuntQuest : Quest() {
    override val id = "add_job_change_item_villager"
    override val title = "村人の仕事探し"
    override val type = QuestType.NORMAL
    override val goal = "-"
    override val reward = "就職案内書(村人専用)のショップ取り扱い"
    override val failure = "-"
    override val startMessage = "ショップに就職案内書が置かれたようだ"
    override val durationTicks = INSTANT
    override val oncePerGame = true

    private const val PRICE = 1

    /** 特殊アイテムのショップがあり、案内書を使える人（自分を村人だと思っている生存者）がいるときだけ起きる */
    override fun canStart() = ShopManager.tradersOf(ShopCategory.SPECIAL).isNotEmpty() &&
        com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers.values.any {
            it.isAlive && it.jinin == com.eastcompany.eastsub.jinro.game.Role.MURABITO
        }

    override fun finish(): String {
        ShopManager.addOffer(ShopCategory.SPECIAL, com.eastcompany.eastsub.jinro.item.shop.list.JobGuideItem.create(1), PRICE, maxUses = 1)
        return "${ShopCategory.SPECIAL.label}のショップに就職案内書（エメラルド${PRICE}個・1冊限り）が並んだ"
    }
}
