package com.eastcompany.eastsub.jinro.game.quest.list

import com.eastcompany.eastsub.jinro.game.quest.DeliveryBox
import com.eastcompany.eastsub.jinro.game.quest.Quest
import com.eastcompany.eastsub.jinro.game.quest.QuestItems
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.eastcompany.eastsub.jinro.game.quest.QuestModels
import com.eastcompany.eastsub.jinro.game.quest.QuestOutcome
import com.eastcompany.eastsub.jinro.game.quest.QuestPoint
import com.eastcompany.eastsub.jinro.game.quest.QuestType
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.Item
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import java.util.UUID

/**
 * 納品BOXを使うクエストの共通部分。
 * 目標数を納品したら達成、時間切れなら失敗。
 */
abstract class DeliveryQuest : Quest() {
    protected abstract fun createBox(): DeliveryBox
    protected abstract val clearMessage: String
    protected abstract val failMessage: String

    protected var box: DeliveryBox? = null

    override fun canStart() = QuestPoint.DELIVERY_BOX.current().isNotEmpty()

    override fun start() {
        box = createBox().also { it.spawn() }
    }

    override fun tick(elapsed: Int): Boolean {
        if (box?.isComplete == true) {
            clear()
            return false
        }
        return true
    }

    override fun finish(): String {
        if (outcome == QuestOutcome.CLEARED) {
            onCleared()
            return clearMessage
        }
        fail()
        onFailed()
        return failMessage
    }

    protected open fun onCleared() {}
    protected open fun onFailed() {}

    override fun cleanup() {
        box?.remove()
        box = null
    }

    override fun onClickEntity(player: Player, entity: Entity, attack: Boolean): Boolean =
        box?.onClick(player, entity) ?: false
}

/** 失敗の罰：今夜、人狼側以外がひどくお腹を空かせる（朝になると治る） */
private fun hungerTonight() {
    QuestManager.runAtNextNight {
        QuestManager.broadcast(Component.text("[システム] ペナルティ発生: お腹が空いた…", NamedTextColor.RED))
        QuestManager.alivePlayers().filter { !QuestManager.isWolfSide(it) }.forEach {
            it.addPotionEffect(PotionEffect(PotionEffectType.HUNGER, PotionEffect.INFINITE_DURATION, 200, true, false, true))
        }
        QuestManager.runAtNextMorning {
            JinroGameManager.gamePlayers.values.mapNotNull { it.player }.forEach { it.removePotionEffect(PotionEffectType.HUNGER) }
        }
    }
}

// ─────────────────────────────────────────────
// 食料不足（妨害）：パンを10個納品する。失敗すると今夜お腹が空く
// ─────────────────────────────────────────────
object BreadDeliveryQuest : DeliveryQuest() {
    override val id = "delivery_bread"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.DELIVERY_BOX)
    override val title = "食料不足"
    override val type = QuestType.DISRUPT
    override val goal = "パン10個の納品"
    override val reward = "-"
    override val failure = "今夜、空腹になる（村/第三陣営）"
    override val startMessage = "納品BOXにパンを10個納品しろ"
    override val durationTicks = 1000
    override val clearMessage = "食料は無事確保された"
    override val failMessage = "今夜はごはん抜きになりそうだ…"

    override fun createBox() = DeliveryBox("パン", Material.BREAD, QuestModels.BOX_BREAD, 10) { it.type == Material.BREAD }
    override fun onFailed() = hungerTonight()
}

// ─────────────────────────────────────────────
// 赤い果実の収穫期（妨害）：木になったリンゴを採って10個納品する。終わると手持ちのリンゴは腐る
// ─────────────────────────────────────────────
object AppleDeliveryQuest : DeliveryQuest() {
    override val id = "delivery_apple"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.DELIVERY_BOX, com.eastcompany.eastsub.jinro.game.quest.QuestPoint.FRUIT)
    override val title = "赤い果実の収穫期"
    override val type = QuestType.DISRUPT
    override val goal = "リンゴ10個の納品（木になっているリンゴを叩いて採る）"
    override val reward = "-"
    override val failure = "今夜、空腹になる（村/第三陣営）"
    override val startMessage = "納品BOXにリンゴを10個納品しろ"
    override val durationTicks = 1000
    override val clearMessage = "食料は無事確保された"
    override val failMessage = "収穫期は過ぎてしまった…"

    private const val FRUIT_COUNT = 15
    /** 果実の当たり判定 → 見た目 */
    private val fruits = mutableMapOf<UUID, ItemDisplay>()

    override fun canStart() = super.canStart() && QuestPoint.FRUIT.current().isNotEmpty()

    override fun createBox() = DeliveryBox("リンゴ", Material.APPLE, QuestModels.BOX_APPLE, 10) {
        it.type == Material.APPLE && QuestManager.itemKind(it) != QuestItems.ROTTEN_APPLE
    }

    override fun start() {
        super.start()
        fruits.clear()
        QuestPoint.FRUIT.current().shuffled().take(FRUIT_COUNT).forEach { loc ->
            val world = loc.world ?: return@forEach
            val center = loc.clone().add(0.0, 0.25, 0.0)
            val display = QuestManager.track(world.spawn(center.clone().add(0.0, 0.25, 0.0), ItemDisplay::class.java) { d ->
                d.setItemStack(QuestModels.apply(ItemStack(Material.APPLE), QuestModels.FRUIT_ON_TREE))
                d.isGlowing = true
                d.glowColorOverride = Color.RED
                d.billboard = Display.Billboard.VERTICAL
                d.transformation = Transformation(Vector3f(), Quaternionf(), Vector3f(0.6f, 0.6f, 0.6f), Quaternionf())
            })
            val hitbox = QuestManager.track(world.spawn(center, Interaction::class.java) { i ->
                i.interactionWidth = 0.5f
                i.interactionHeight = 0.5f
            })
            fruits[hitbox.uniqueId] = display
            world.spawnParticle(Particle.CLOUD, center, 5, 0.3, 0.3, 0.3, 0.0)
        }
    }

    override fun onClickEntity(player: Player, entity: Entity, attack: Boolean): Boolean {
        val display = fruits.remove(entity.uniqueId) ?: return super.onClickEntity(player, entity, attack)
        player.inventory.addItem(QuestItems.freshApple()).values.forEach { player.world.dropItem(player.location, it) }
        player.world.playSound(entity.location, Sound.BLOCK_AZALEA_LEAVES_BREAK, 1f, 1f)
        display.remove()
        entity.remove()
        return true
    }

    override fun finish(): String {
        val message = super.finish()
        QuestItems.rotAllApples(QuestManager.audience())
        return message
    }

    override fun onFailed() = hungerTonight()

    override fun cleanup() {
        super.cleanup()
        fruits.clear()
    }
}

// ─────────────────────────────────────────────
// 霊界の警報（通常）：エメラルドを20個納品すると、次に誰かが死んだとき全員に知らせる
// ─────────────────────────────────────────────
object SecurityUpQuest : DeliveryQuest() {
    override val id = "security_up"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.DELIVERY_BOX)
    override val title = "霊界の警報"
    override val type = QuestType.NORMAL
    override val goal = "エメラルド20個の納品"
    override val reward = "次に誰かが死んだとき、全員に知らせる"
    override val failure = "-"
    override val startMessage = "納品BOXにエメラルドを20個納品しろ"
    override val durationTicks = 1000
    override val clearMessage = "霊界からの協力が得られそうだ"
    override val failMessage = "霊界から連絡は途絶えた…"

    override fun createBox() = DeliveryBox("エメラルド", Material.EMERALD, QuestModels.BOX_EMERALD, 20) { it.type == Material.EMERALD }
    override fun onCleared() { QuestManager.announceNextDeath = true }
}

// ─────────────────────────────────────────────
// 水晶を守り切れ（妨害）：散らばった水晶の欠片を10個納品する。失敗すると人狼側の最大体力が増える
// ─────────────────────────────────────────────
object CrystalQuest : DeliveryQuest() {
    override val id = "crystal_collecting"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.DELIVERY_BOX, com.eastcompany.eastsub.jinro.game.quest.QuestPoint.CRYSTAL)
    override val title = "水晶を守り切れ"
    override val type = QuestType.DISRUPT
    override val goal = "水晶の欠片10個の納品"
    override val reward = "-"
    override val failure = "最大体力の増加（人狼側）"
    override val startMessage = "納品BOXに水晶の欠片を10個納品しろ"
    override val durationTicks = 1500
    override val clearMessage = "水晶は無事輝きを取り戻した"
    override val failMessage = "水晶の欠片の輝きは失われた…"

    private const val CRYSTAL_COUNT = 20

    override fun canStart() = super.canStart() && QuestPoint.CRYSTAL.current().isNotEmpty()

    override fun createBox() = DeliveryBox("水晶の欠片", Material.AMETHYST_SHARD, QuestModels.BOX_CRYSTAL, 10) { QuestManager.itemKind(it) == QuestItems.CRYSTAL }

    override fun start() {
        super.start()
        // 地点が20か所より少なければ、同じ地点に複数落とす
        val points = QuestPoint.CRYSTAL.current().shuffled()
        repeat(CRYSTAL_COUNT) { i ->
            val loc = points[i % points.size].clone().add(0.0, 0.5, 0.0)
            val world = loc.world ?: return@repeat
            QuestManager.track(world.dropItem(loc, QuestItems.crystal()) { item: Item ->
                item.setUnlimitedLifetime(true)
                item.velocity = item.velocity.zero()
                item.isGlowing = true
            })
        }
    }

    override fun onFailed() {
        QuestManager.alivePlayers().filter { QuestManager.isWolfSide(it) }.forEach {
            QuestManager.addAttributeBonus(it, Attribute.MAX_HEALTH, 6.0)
        }
    }

    override fun cleanup() {
        super.cleanup()
        // 拾われずに残った欠片・持ち物に残った欠片を消す
        QuestItems.removeLeftovers(QuestManager.audience())
    }
}
