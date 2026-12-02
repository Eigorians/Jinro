package com.eastcompany.eastsub.jinro.game.quest

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Display
import org.bukkit.entity.Entity
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

/**
 * 納品BOX。登録された「納品BOX」の地点すべてに置き、どこに納品しても同じ数として数える。
 * 右クリックするたびに、持っている対象のアイテムを1個納品する。
 *
 * @param itemName 納品するもの（表示用）
 * @param icon     BOX の上に浮かべるアイテム
 * @param goal     必要な数
 * @param accepts  納品できるアイテムか
 */
class DeliveryBox(
    private val itemName: String,
    private val icon: Material,
    /** 箱の見た目（QuestModels.BOX_～。空→満タンの順）。null なら箱を出さずアイコンを浮かべる */
    private val stageModels: List<String>?,
    private val goal: Int,
    private val accepts: (ItemStack) -> Boolean,
) {
    var count = 0
        private set
    val isComplete get() = count >= goal

    private val boxes = mutableListOf<ItemDisplay>()
    private val interactions = mutableListOf<Interaction>()

    /**
     * 今の段階の見た目。元のパックと同じく、納品数が目標の 1割・3割・5割・8割 を超えるごとに1段階進む
     * （10個なら 1・3・5・8個目で変わる）
     */
    private fun stageModel(): String? {
        val models = stageModels ?: return null
        val passed = listOf(0.1, 0.3, 0.5, 0.8).count { count >= goal * it && count > 0 }
        return models[passed.coerceAtMost(models.size - 1)]
    }
    private val labels = mutableListOf<TextDisplay>()
    /** BOX を置く前のブロック（片付けで戻す） */
    private val originalBlocks = mutableListOf<Pair<org.bukkit.block.Block, BlockData>>()

    fun spawn() {
        QuestPoint.DELIVERY_BOX.current().forEach { loc ->
            val world = loc.world ?: return@forEach
            val block = loc.block
            originalBlocks += block to block.blockData.clone()
            block.type = Material.BARRIER

            val center = block.location.add(0.5, 0.0, 0.5)
            val model = stageModel()
            if (model != null) {
                // 箱の見た目（透明なブロックの位置に、登録したときの向きで置く。光らせて目立たせる）
                boxes += QuestManager.track(world.spawn(center.clone().add(0.0, 0.51, 0.0), ItemDisplay::class.java) { d ->
                    d.setItemStack(QuestModels.apply(ItemStack(Material.DIRT), model))
                    d.setRotation(loc.yaw, 0f)
                    d.isGlowing = true
                    d.glowColorOverride = Color.RED
                })
            } else {
                // 箱のモデルがなければ、納品するアイテムを浮かべる
                QuestManager.track(world.spawn(center.clone().add(0.0, 0.5, 0.0), ItemDisplay::class.java) { d ->
                    d.setItemStack(ItemStack(icon))
                    d.isGlowing = true
                    d.glowColorOverride = Color.ORANGE
                    d.billboard = Display.Billboard.VERTICAL
                    d.transformation = Transformation(Vector3f(), Quaternionf(), Vector3f(0.8f, 0.8f, 0.8f), Quaternionf())
                })
            }
            labels += QuestManager.track(world.spawn(center.clone().add(0.0, 1.3, 0.0), TextDisplay::class.java) { d ->
                d.billboard = Display.Billboard.VERTICAL
                d.text(labelText())
            })
            interactions += QuestManager.track(world.spawn(center, Interaction::class.java) { i ->
                i.interactionWidth = 1.01f
                i.interactionHeight = 1.01f
            })
            world.spawnParticle(Particle.CLOUD, center.clone().add(0.0, 0.5, 0.0), 10, 0.5, 0.5, 0.5, 0.0)
        }
    }

    private fun labelText(): Component = Component.text("納品BOX", NamedTextColor.GOLD)
        .append(Component.newline())
        .append(Component.text("$itemName $count/$goal", if (isComplete) NamedTextColor.GREEN else NamedTextColor.WHITE))

    /** BOX をクリックしたら1個納品する。BOX 以外なら false */
    fun onClick(player: Player, entity: Entity): Boolean {
        if (interactions.none { it.uniqueId == entity.uniqueId }) return false
        if (isComplete) return true

        val inv = player.inventory
        val slot = (0 until inv.size).firstOrNull { i -> inv.getItem(i)?.let(accepts) == true }
        if (slot == null) {
            player.sendActionBar(Component.text("納品するもの（$itemName）を持っていない", NamedTextColor.RED))
            return true
        }
        val stack = inv.getItem(slot)!!
        stack.amount -= 1
        inv.setItem(slot, if (stack.amount <= 0) null else stack)

        count++
        labels.forEach { it.text(labelText()) }
        // 箱の見た目を今の段階にする
        stageModel()?.let { model -> boxes.forEach { it.setItemStack(QuestModels.apply(ItemStack(Material.DIRT), model)) } }
        player.playSound(player.location, Sound.ENTITY_ITEM_PICKUP, 1f, 1.2f)
        player.sendActionBar(Component.text("$itemName を納品した（$count/$goal）", NamedTextColor.GREEN))
        return true
    }

    /** BOX を片付ける（エンティティは QuestManager が消す。ブロックを元に戻す） */
    fun remove() {
        originalBlocks.forEach { (block, data) ->
            block.blockData = data
            block.world.spawnParticle(Particle.CLOUD, block.location.add(0.5, 0.5, 0.5), 10, 0.5, 0.5, 0.5, 0.0)
        }
        originalBlocks.clear()
        interactions.clear()
        labels.clear()
        boxes.clear()
    }
}
