package com.eastcompany.eastsub.jinro.game.quest.list

import com.eastcompany.eastsub.jinro.game.quest.Quest
import com.eastcompany.eastsub.jinro.game.quest.QuestBlocks
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.eastcompany.eastsub.jinro.game.quest.QuestModels
import com.eastcompany.eastsub.jinro.game.quest.QuestOutcome
import com.eastcompany.eastsub.jinro.game.quest.QuestPoint
import com.eastcompany.eastsub.jinro.game.quest.QuestType
import com.eastcompany.eastsub.jinro.item.shop.list.IceSwordItem
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ─────────────────────────────────────────────
// 落盤（妨害）：どこかの通路が岩でふさがる（試合が終わるまで戻らない）
// ─────────────────────────────────────────────
object CaveInQuest : Quest() {
    override val id = "cave_in"
    override val title = "落盤"
    override val type = QuestType.DISRUPT
    override val goal = "-"
    override val reward = "-"
    override val failure = "-"
    override val startMessage = "どこかで嫌な音がする…"
    override val durationTicks = 60
    override val requiredPoints = listOf(QuestPoint.CAVE_IN)

    /** ふさがる大きさ（通路の横幅・高さ） */
    private const val WIDTH = 3
    private const val HEIGHT = 3
    /** 落ちてくる岩（混ぜて自然に見せる。重力で落ちるブロックは使わない） */
    private val ROCKS = listOf(Material.COBBLESTONE, Material.STONE, Material.ANDESITE, Material.TUFF, Material.MOSSY_COBBLESTONE)

    /** この試合ですでにふさがった通路 */
    private val collapsed = mutableSetOf<Location>()

    override fun canStart() = QuestPoint.CAVE_IN.current().any { it !in collapsed }

    override fun finish(): String {
        val spot = QuestPoint.CAVE_IN.current().filter { it !in collapsed }.randomOrNull()
            ?: return "何も起きなかった"
        collapsed += spot
        collapse(spot)
        return "落盤が起きたようだ…"
    }

    /** 試合の終わりに呼ぶ（ブロックは QuestBlocks が戻す） */
    /** 試合が終わるたびに1つ進める。遅れて動く岩の処理が、終わった試合の分なら何もしない */
    private var generation = 0

    fun resetCollapsed() {
        collapsed.clear()
        generation++
    }

    private fun collapse(spot: Location) {
        val world = spot.world ?: return
        // 通路の向き（登録したときの向き）と、それに直交する横方向
        val rad = Math.toRadians(spot.yaw.toDouble())
        val forwardX = (-sin(rad)).roundToInt()
        val forwardZ = cos(rad).roundToInt()
        val sideX = -forwardZ
        val sideZ = forwardX
        val base = spot.block

        val blocks = mutableListOf<Block>()
        for (h in 0 until HEIGHT) for (w in -(WIDTH / 2)..(WIDTH - 1 - WIDTH / 2)) {
            val b = base.getRelative(sideX * w, h, sideZ * w)
            if (b.isPassable) blocks += b
        }

        // ふさがる場所にいる人は、通路の手前か奥（近い方）へ押し出す
        QuestManager.alivePlayers().filter { p -> blocks.any { it.boundingBox.expand(0.3).overlaps(p.boundingBox) } }.forEach { p ->
            val dot = (p.location.x - spot.x) * forwardX + (p.location.z - spot.z) * forwardZ
            val dir = if (dot >= 0) 1.5 else -1.5
            p.teleport(p.location.clone().add(forwardX * dir, 0.0, forwardZ * dir))
        }

        world.playSound(spot, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f)
        world.playSound(spot, Sound.BLOCK_GRAVEL_BREAK, 2f, 0.5f)
        // 上の段から順に、岩が落ちてきて積もる
        blocks.sortedByDescending { it.y }.forEachIndexed { i, b ->
            val data = ROCKS.random().createBlockData()
            val gen = generation
            org.bukkit.Bukkit.getScheduler().runTaskLater(com.eastcompany.eastsub.jinro.Jinro.instance, Runnable {
                if (gen != generation) return@Runnable // 試合が終わった後なら岩を置かない
                QuestBlocks.animate(b, data, Vector3f(0f, 4f, 0f), Vector3f(0f, 0f, 0f), 8) {
                    if (gen != generation) return@animate
                    QuestBlocks.set(b, data)
                    world.spawnParticle(Particle.BLOCK, b.location.add(0.5, 0.5, 0.5), 20, 0.4, 0.4, 0.4, 0.0, data)
                    world.playSound(b.location, Sound.BLOCK_STONE_PLACE, 1f, 0.7f)
                }
            }, (i * 2).toLong())
        }
        world.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, spot.clone().add(0.0, 1.5, 0.0), 30, 1.0, 1.0, 1.0, 0.02)
    }
}

// ─────────────────────────────────────────────
// 古代の潜窟（通常）：2人が同時にスイッチに乗ると隠し扉が開き、中の氷の剣が取れるようになる
// ─────────────────────────────────────────────
object HiddenRoomQuest : Quest() {
    override val id = "ancient_hidden_room"
    override val title = "古代の潜窟"
    override val type = QuestType.NORMAL
    override val goal = "2人で同時にスイッチに乗り、隠された部屋を開ける"
    override val reward = "隠し部屋の氷の剣"
    override val failure = "-"
    override val startMessage = "どこからか不思議な力を感じる…"
    override val durationTicks = 1000
    override val requiredPoints = listOf(QuestPoint.HIDDEN_DOOR, QuestPoint.SWITCH, QuestPoint.SWITCH, QuestPoint.SWORD)

    private var switches: List<Location> = emptyList()
    private var swordGlow: ItemDisplay? = null
    /** この試合で扉が開いたか（開いた後は起きない） */
    private var opened = false

    override fun canStart() = !opened

    override fun start() {
        switches = pickSwitchPair()
        placeSword()
    }

    /** 台座に氷の剣を置く（取られるまで試合中ずっと残る。前の剣は置き直す） */
    private fun placeSword() {
        swordGlow?.remove()
        val spot = QuestPoint.SWORD.current().randomOrNull() ?: return
        val world = spot.world ?: return
        val display = QuestManager.track(world.spawn(spot.clone().add(0.0, if (QuestModels.ICE_SWORD_DISPLAY == null) 0.8 else 0.5, 0.0), ItemDisplay::class.java) { d ->
            d.setItemStack(QuestModels.apply(ItemStack(Material.DIAMOND_SWORD), QuestModels.ICE_SWORD_DISPLAY))
            d.isGlowing = true
            d.glowColorOverride = Color.AQUA
            d.setRotation(spot.yaw, 0f)
            // 専用モデル（台座に刺さった剣）がなければ、普通の剣を斜めに傾けて置く
            if (QuestModels.ICE_SWORD_DISPLAY == null) {
                d.transformation = Transformation(Vector3f(), Quaternionf().rotateZ(Math.toRadians(135.0).toFloat()), Vector3f(1f, 1f, 1f), Quaternionf())
            }
        }, untilGameEnd = true)
        val hitbox = QuestManager.track(world.spawn(spot, Interaction::class.java) { i ->
            i.interactionWidth = 0.6f
            i.interactionHeight = 1.5f
        }, untilGameEnd = true)
        swordGlow = display
        QuestManager.onClick(hitbox) { player ->
            player.inventory.addItem(IceSwordItem.create(1)).values.forEach { player.world.dropItem(player.location, it) }
            player.playSound(player.location, Sound.ITEM_ARMOR_EQUIP_DIAMOND, 1f, 1.2f)
            player.sendMessage(Component.text("氷の剣を手に入れた", NamedTextColor.AQUA))
            display.remove()
            hitbox.remove()
            swordGlow = null
        }
    }

    private fun isOn(switch: Location): Player? = QuestManager.alivePlayers().firstOrNull { p ->
        p.world == switch.world && p.location.distanceSquared(switch) < 0.8 * 0.8 + 0.25 && kotlin.math.abs(p.location.y - switch.y) < 1.0
    }

    override fun tick(elapsed: Int): Boolean {
        if (elapsed % 5 == 0) {
            // force = true：遠くからでも見えるようにする（普通は32マスまでしか見えない）
            switches.forEach { s -> s.world?.spawnParticle(Particle.CRIT, s.clone().add(0.0, 1.0, 0.0), 6, 0.2, 1.0, 0.2, 0.0, null, true) }
        }
        val on = switches.map { isOn(it) }
        // 2人が別々のスイッチに乗ったら開く
        if (on[0] != null && on[1] != null && on[0] != on[1]) {
            clear()
            return false
        }
        on.filterNotNull().forEach { it.sendActionBar(Component.text("その場で待機する（残り1人）", NamedTextColor.YELLOW)) }
        return true
    }

    override fun finish(): String {
        if (outcome == QuestOutcome.CLEARED) {
            openDoor()
            return "どこかの扉が開いたようだ…"
        }
        fail()
        swordGlow?.isGlowing = false
        return "不思議な力は消え去ったようだ…"
    }

    /** 隠し扉のブロックが地面に沈んで消える */
    private fun openDoor() {
        opened = true
        swordGlow?.isGlowing = false
        val air = Material.AIR.createBlockData()
        QuestPoint.HIDDEN_DOOR.current().map { it.block }.forEach { b ->
            val data = b.blockData.clone()
            QuestBlocks.set(b, air)
            QuestBlocks.animate(b, data, Vector3f(0f, 0f, 0f), Vector3f(0f, -1f, 0f), 30)
            b.world.playSound(b.location, Sound.BLOCK_GRINDSTONE_USE, 1f, 0.5f)
            b.world.playSound(b.location, Sound.BLOCK_PISTON_CONTRACT, 1f, 0.5f)
            b.world.spawnParticle(Particle.BLOCK, b.location.add(0.5, 0.2, 0.5), 15, 0.4, 0.1, 0.4, 0.0, data)
        }
    }

    /** 試合の終わりに呼ぶ */
    fun resetOpened() {
        opened = false
        swordGlow = null
    }

    override fun cleanup() { switches = emptyList() }

    /**
     * スイッチを2か所選ぶ。1か所目はランダム、2か所目は1か所目に一番近い別の場所。
     * （スイッチが3か所以上あるとき、遠く離れた2か所が選ばれて、片方しか見えないことがあったため。
     *   同じマスに重ねて登録されていても、別の場所を選ぶ）
     */
    private fun pickSwitchPair(): List<Location> {
        val all = QuestPoint.SWITCH.current().distinctBy { Triple(it.blockX, it.blockY, it.blockZ) }
        if (all.size < 2) return all
        val first = all.random()
        val second = all.filter { it != first && it.world == first.world }.minByOrNull { it.distanceSquared(first) }
            ?: all.first { it != first }
        return listOf(first, second)
    }
}
