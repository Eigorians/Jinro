package com.eastcompany.eastsub.jinro.game.quest.list

import com.eastcompany.eastsub.jinro.game.quest.Quest
import com.eastcompany.eastsub.jinro.game.quest.QuestDrops
import com.eastcompany.eastsub.jinro.game.quest.QuestItems
import com.eastcompany.eastsub.jinro.game.quest.QuestManager
import com.eastcompany.eastsub.jinro.game.quest.QuestOutcome
import com.eastcompany.eastsub.jinro.game.quest.QuestPoint
import com.eastcompany.eastsub.jinro.game.quest.QuestType
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Axolotl
import org.bukkit.entity.Entity
import org.bukkit.entity.Phantom
import org.bukkit.entity.Player
import org.bukkit.entity.Salmon
import org.bukkit.entity.Skeleton
import org.bukkit.entity.Villager
import org.bukkit.entity.Wolf
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType

/** 地点を n か所選ぶ（足りなければ同じ地点を繰り返し使う） */
private fun pick(point: QuestPoint, n: Int): List<Location> {
    val points = point.current().shuffled()
    if (points.isEmpty()) return emptyList()
    return List(n) { points[it % points.size].clone() }
}

private fun puff(loc: Location) = loc.world?.spawnParticle(Particle.CLOUD, loc, 8, 0.5, 0.5, 0.5, 0.0)

/** 子どものオオカミ（無敵・攻撃しない・見た目はランダム） */
private fun spawnPup(loc: Location): Wolf = QuestManager.track(loc.world!!.spawn(loc.clone().add(0.0, 1.0, 0.0), Wolf::class.java) { w ->
    w.setBaby()
    w.ageLock = true
    w.isInvulnerable = true
    w.getAttribute(Attribute.ATTACK_DAMAGE)?.baseValue = 0.0
    w.variant = listOf(Wolf.Variant.ASHEN, Wolf.Variant.BLACK, Wolf.Variant.CHESTNUT, Wolf.Variant.PALE, Wolf.Variant.RUSTY,
        Wolf.Variant.SNOWY, Wolf.Variant.SPOTTED, Wolf.Variant.STRIPED, Wolf.Variant.WOODS).random()
}).also { puff(it.location) }

// ─────────────────────────────────────────────
// 偵察部隊を撃墜せよ（妨害）：空のファントム8体を倒す。失敗すると今夜スケルトンが押し寄せる
// ─────────────────────────────────────────────
object PhantomQuest : Quest() {
    override val id = "hit_the_target"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.SKY, com.eastcompany.eastsub.jinro.game.quest.QuestPoint.GROUND)
    override val title = "偵察部隊を撃墜せよ"
    override val type = QuestType.DISRUPT
    override val goal = "全てのファントムを倒す"
    override val reward = "-"
    override val failure = "今夜、モンスターが襲来する"
    override val startMessage = "全てのファントムを倒せ"
    override val durationTicks = 2000

    private const val PHANTOMS = 8
    private const val SKELETONS = 15
    /** ファントム → 持ち場 */
    private val phantoms = mutableMapOf<Phantom, Location>()

    /** まだ倒されていないファントム（消えた・チャンクが読み込まれていないだけのものは倒した扱いにしない） */
    private val alive = mutableSetOf<java.util.UUID>()

    // ピースフルでは敵対モブがすぐ消えて達成・罰が成り立たないので起こさない
    override fun canStart() = QuestPoint.SKY.current().isNotEmpty() && QuestPoint.GROUND.current().isNotEmpty() &&
        QuestPoint.SKY.current().first().world?.difficulty != org.bukkit.Difficulty.PEACEFUL

    override fun onEntityDeath(entity: Entity) {
        alive.remove(entity.uniqueId)
    }

    override fun start() {
        phantoms.clear()
        alive.clear()
        pick(QuestPoint.SKY, PHANTOMS).forEach { home ->
            val phantom = QuestManager.track(home.world!!.spawn(home, Phantom::class.java) { p ->
                p.setShouldBurnInDay(false)
                p.anchorLocation = home
                // 元のデータパックと同じく体力1（矢1本・一撃で落ちる）
                p.getAttribute(Attribute.MAX_HEALTH)?.baseValue = 1.0
                p.health = 1.0
            })
            phantoms[phantom] = home
            alive += phantom.uniqueId
            puff(home)
        }
    }

    override fun tick(elapsed: Int): Boolean {
        // 倒された（死亡イベントが来た）ファントムがすべてになったら達成
        if (alive.isEmpty()) {
            clear()
            return false
        }
        // 持ち場から離れすぎたら戻す
        if (elapsed % 10 == 0) {
            // 元のデータパックと同じく、持ち場から4マス以上離れたら戻す
            phantoms.forEach { (p, home) -> if (p.isValid && p.location.distanceSquared(home) > 16) p.teleport(home) }
        }
        return true
    }

    override fun finish(): String {
        if (outcome == QuestOutcome.CLEARED) return "全ての偵察部隊を撃退した"
        fail()
        QuestManager.runAtNextNight { spawnSkeletons() }
        return "今夜のモンスター襲来に備えろ"
    }

    override fun cleanup() = phantoms.clear()

    private fun spawnSkeletons() {
        QuestManager.broadcast(Component.text("[システム] ペナルティ発生: モンスターの大群が押し寄せる…", NamedTextColor.RED))
        val skeletons = pick(QuestPoint.GROUND, SKELETONS).map { loc ->
            val roll = (0..10).random()
            // レベルが高いほど体力が多く、エメラルドを落としやすい
            val (level, hp, dropChance) = when {
                roll <= 6 -> Triple(1, 3.0, 0.25)
                roll <= 8 -> Triple(2, 4.0, 0.33)
                else -> Triple(3, 6.0, 0.5)
            }
            QuestManager.track(loc.world!!.spawn(loc, Skeleton::class.java) { s ->
                s.customName(Component.text("スケルトン Lv.$level", NamedTextColor.WHITE))
                s.isCustomNameVisible = true
                s.getAttribute(Attribute.MAX_HEALTH)?.baseValue = hp
                s.health = hp
                s.equipment.setHelmet(ItemStack(Material.LEATHER_HELMET)) // 昼になっても燃えないように
                s.equipment.helmetDropChance = 0f
            }, untilGameEnd = true).also { s ->
                QuestDrops.set(s) { if (Math.random() < dropChance) listOf(ItemStack(Material.EMERALD)) else emptyList() }
                puff(loc)
            }
        }
        // 朝になったら消える
        QuestManager.runAtNextMorning { skeletons.forEach { it.remove() } }
    }
}

// ─────────────────────────────────────────────
// 飛来する鮭（通常）：空から鮭が降ってくる。倒すと食料になるが、たまに体調を崩す
// ─────────────────────────────────────────────
object FallingSalmonQuest : Quest() {
    override val id = "falling_salmon"
    override val title = "飛来する鮭"
    override val type = QuestType.NORMAL
    override val goal = "-"
    override val reward = "鮭（食べるとたまに体調を崩す）"
    override val failure = "-"
    override val startMessage = "多数の鮭が空から降ってくる…"
    override val durationTicks = 1000

    /** 鮭が降る間隔（tick）と、そのたびに1人あたり鮭が降ってくる確率 */
    private const val INTERVAL = 40
    private const val CHANCE = 0.5
    /** プレイヤーからどれくらい離れた所に降るか（ブロック） */
    private const val RADIUS = 8.0
    /** 地面からどれくらいの高さから降るか（ブロック） */
    private const val HEIGHT = 15

    override fun tick(elapsed: Int): Boolean {
        // 最後の数秒は降らせない（地面に着く前にクエストが終わるため）
        if (elapsed % INTERVAL == 0 && elapsed < durationTicks - 100) {
            QuestManager.alivePlayers().filter { Math.random() < CHANCE }.forEach { dropNear(it) }
        }
        return true
    }

    /** プレイヤーの周りのランダムな場所の上空に鮭を出す */
    private fun dropNear(player: Player) {
        val world = player.world
        val angle = Math.random() * Math.PI * 2
        val distance = 2.0 + Math.random() * (RADIUS - 2.0)
        val x = player.location.x + kotlin.math.cos(angle) * distance
        val z = player.location.z + kotlin.math.sin(angle) * distance
        val ground = world.getHighestBlockYAt(x.toInt(), z.toInt(), org.bukkit.HeightMap.MOTION_BLOCKING)
        val sky = Location(world, x, (ground + HEIGHT).toDouble(), z)

        QuestManager.track(world.spawn(sky, Salmon::class.java) { s ->
            s.getAttribute(Attribute.MAX_HEALTH)?.baseValue = 1.0
            s.health = 1.0
            s.maximumAir = 1_000_000   // 陸の上でも窒息しない
            s.remainingAir = 1_000_000
            s.addPotionEffect(PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 30, 0, false, false))
        }).also { s ->
            QuestDrops.set(s) { listOf(QuestItems.skySalmon()) }
            puff(sky)
        }
    }

    override fun finish() = "鮭達は海へ帰っていった…"
}

// ─────────────────────────────────────────────
// 色が異なる水の妖精（通常）：毒をまくウーパールーパーの中から、青い1匹を見つけて右クリックする
// ─────────────────────────────────────────────
object AxolotlQuest : Quest() {
    override val id = "poison_axolotl"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.GROUND)
    override val title = "色が異なる水の妖精"
    override val type = QuestType.NORMAL
    override val goal = "青いウーパールーパーの保護（右クリック）"
    override val reward = "最大体力の増加（保護した人）"
    override val failure = "-"
    override val startMessage = "青色のウーパールーパーを保護せよ"
    override val durationTicks = 1000

    private const val OTHERS = 7
    private var blue: Axolotl? = null
    private val others = mutableListOf<Axolotl>()

    override fun canStart() = QuestPoint.GROUND.current().isNotEmpty()

    private fun spawn(loc: Location, variant: Axolotl.Variant) =
        QuestManager.track(loc.world!!.spawn(loc.clone().add(0.0, 1.0, 0.0), Axolotl::class.java) { a ->
            a.variant = variant
            a.isInvulnerable = true
            a.maximumAir = 1_000_000   // 陸の上でも干からびない
            a.remainingAir = 1_000_000
        }).also { puff(it.location) }

    override fun start() {
        others.clear()
        val points = QuestPoint.GROUND.current().shuffled()
        blue = spawn(points.first(), Axolotl.Variant.BLUE)
        val rest = if (points.size > 1) points.drop(1) else points
        val colors = Axolotl.Variant.entries.filter { it != Axolotl.Variant.BLUE }
        repeat(OTHERS) { i -> others += spawn(rest[i % rest.size], colors.random()) }
    }

    override fun tick(elapsed: Int): Boolean {
        if (elapsed % 10 != 0) return true
        blue?.let { it.world.spawnParticle(Particle.CRIT, it.location.add(0.0, 0.3, 0.0), 3, 0.4, 0.4, 0.4, 0.0) }
        // 青以外は周りに毒をまく
        others.filter { it.isValid }.forEach { a ->
            a.world.spawnParticle(Particle.WITCH, a.location, 6, 1.5, 0.2, 1.5, 0.0)
            a.getNearbyEntities(3.0, 3.0, 3.0).filterIsInstance<Player>()
                .filter { it in QuestManager.alivePlayers() && !it.hasPotionEffect(PotionEffectType.POISON) }
                .forEach { it.addPotionEffect(PotionEffect(PotionEffectType.POISON, 30, 3)) }
        }
        return outcome != QuestOutcome.CLEARED
    }

    override fun onClickEntity(player: Player, entity: Entity, attack: Boolean): Boolean {
        if (entity !is Axolotl) return false
        if (!attack && entity == blue && outcome != QuestOutcome.CLEARED && player in QuestManager.alivePlayers()) {
            QuestManager.addAttributeBonus(player, Attribute.MAX_HEALTH, 6.0)
            player.sendMessage(Component.text("青いウーパールーパーを保護した！ 最大体力が増えた", NamedTextColor.GREEN))
            player.playSound(player.location, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f)
            clear()
        }
        return true   // バケツで捕まえるなどはさせない
    }

    override fun finish() =
        if (outcome == QuestOutcome.CLEARED) "ウーパールーパー達は無事に住処へ帰っていった"
        else { fail(); "ウーパールーパー達はひっそりと居なくなった…" }

    override fun cleanup() { blue = null; others.clear() }
}

// ─────────────────────────────────────────────
// 迷いオオカミ（通常）：子どものオオカミを右クリックで手懐けると、移動速度が上がる
// 手懐けたオオカミは試合が終わるまで飼い主と一緒にいる
// ─────────────────────────────────────────────
object StrayWolfQuest : Quest() {
    override val id = "stray_wolf"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.GROUND)
    override val title = "迷いオオカミ"
    override val type = QuestType.NORMAL
    override val goal = "子供のオオカミの保護（右クリックで手懐ける）"
    override val reward = "移動速度の上昇（手懐けた人）／オオカミが、飼い主以外の人狼が近くにいると吠える"
    override val failure = "-"
    override val startMessage = "どこかに子供のオオカミが迷い込んでいる…"
    override val durationTicks = 1000

    private var pup: Wolf? = null

    /** 吠える範囲（ブロック）と、吠える間隔（tick） */
    private const val BARK_RANGE = 6.0
    private const val BARK_INTERVAL = 60L

    /** 手懐けられたオオカミ（試合が終わるまで） */
    private val tamedWolves = mutableListOf<Wolf>()
    private var barkTask: org.bukkit.scheduler.BukkitTask? = null

    override fun canStart() = QuestPoint.GROUND.current().isNotEmpty()

    override fun start() {
        pup = spawnPup(QuestPoint.GROUND.current().random())
    }

    override fun tick(elapsed: Int) = outcome != QuestOutcome.CLEARED

    override fun onClickEntity(player: Player, entity: Entity, attack: Boolean): Boolean {
        if (entity !is Wolf) return false
        if (!attack && entity == pup && !entity.isTamed && player in QuestManager.alivePlayers()) {
            entity.owner = player
            entity.isTamed = true
            entity.isSitting = false   // 飼い主について行く
            QuestManager.keepUntilGameEnd(entity)
            entity.world.spawnParticle(Particle.HEART, entity.location.add(0.0, 0.5, 0.0), 5, 0.3, 0.3, 0.3, 0.0)
            QuestManager.addAttributeBonus(player, Attribute.MOVEMENT_SPEED, 0.01)
            player.sendMessage(Component.text("オオカミを手懐けた！ 移動速度が上がった", NamedTextColor.GREEN))
            player.sendMessage(Component.text("このオオカミは、あなた以外の人狼が近く（${BARK_RANGE.toInt()}マス以内）にいると吠えます", NamedTextColor.YELLOW))
            tamedWolves += entity
            startBarking()
            clear()
            return true
        }
        // 手懐けた後は、飼い主が座らせたり立たせたりできる
        return entity.owner != player
    }

    /** 飼い主が死んだら、オオカミはその場に座って待つ */
    fun onOwnerDeath(player: Player) {
        player.world.getEntitiesByClass(Wolf::class.java)
            .filter { QuestManager.isQuestEntity(it) && it.owner?.uniqueId == player.uniqueId }
            .forEach { it.teleport(player.location); it.isSitting = true }
    }

    /**
     * 手懐けたオオカミは、飼い主以外の人狼（人狼陣営で生きている人）が近くにいると吠える。
     * 吠える音は周りの全員に聞こえる。
     */
    private fun startBarking() {
        if (barkTask != null) return
        barkTask = org.bukkit.Bukkit.getScheduler().runTaskTimer(com.eastcompany.eastsub.jinro.Jinro.instance, Runnable {
            tamedWolves.removeIf { !it.isValid }
            if (!com.eastcompany.eastsub.jinro.manager.JinroGameManager.isGameRunning || tamedWolves.isEmpty()) {
                stopBarking()
                return@Runnable
            }
            tamedWolves.forEach { wolf ->
                val ownerId = wolf.owner?.uniqueId
                val werewolfNearby = QuestManager.alivePlayers().any { p ->
                    p.uniqueId != ownerId && p.world == wolf.world &&
                        p.location.distanceSquared(wolf.location) <= BARK_RANGE * BARK_RANGE &&
                        com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers[p.uniqueId]?.camp == com.eastcompany.eastsub.jinro.game.Camp.JINRO
                }
                if (werewolfNearby) {
                    wolf.world.playSound(wolf.location, Sound.ENTITY_WOLF_AMBIENT, 1.5f, 1.3f)
                    wolf.world.playSound(wolf.location, Sound.ENTITY_WOLF_GROWL, 0.8f, 1.3f)
                    wolf.world.spawnParticle(Particle.ANGRY_VILLAGER, wolf.location.add(0.0, 0.8, 0.0), 2, 0.2, 0.2, 0.2, 0.0)
                }
            }
        }, BARK_INTERVAL, BARK_INTERVAL)
    }

    private fun stopBarking() {
        barkTask?.cancel()
        barkTask = null
    }

    /** 試合の終わりに呼ぶ */
    fun resetWolves() {
        stopBarking()
        tamedWolves.clear()
    }

    override fun finish() =
        if (outcome == QuestOutcome.CLEARED) "オオカミは誰かと行動を共にするようだ"
        else { fail(); "オオカミは一匹寂しく立ち去った…" }

    override fun cleanup() { pup = null }
}

// ─────────────────────────────────────────────
// うちの狼を知りませんか？（通常）：迷子のオオカミを右クリックで連れて、納品BOXの場所にいる飼い主へ届ける
// ─────────────────────────────────────────────
object WhereIsMyWolfQuest : Quest() {
    override val id = "where_is_my_wolf"
    override val requiredPoints = listOf(com.eastcompany.eastsub.jinro.game.quest.QuestPoint.GROUND, com.eastcompany.eastsub.jinro.game.quest.QuestPoint.DELIVERY_BOX)
    override val title = "うちの狼を知りませんか？"
    override val type = QuestType.NORMAL
    override val goal = "狼を飼い主に送り届ける（右クリックで連れていく）"
    override val reward = "エメラルド×7（届けた人）"
    override val failure = "-"
    override val startMessage = "狼は飼い主とはぐれてしまったようだ…"
    override val durationTicks = 1200

    private var pup: Wolf? = null
    private var owner: Villager? = null

    override fun canStart() = QuestPoint.GROUND.current().isNotEmpty() && QuestPoint.DELIVERY_BOX.current().isNotEmpty()

    override fun start() {
        pup = spawnPup(QuestPoint.GROUND.current().random())
        val spot = QuestPoint.DELIVERY_BOX.current().random()
        owner = QuestManager.track(spot.world!!.spawn(spot, Villager::class.java) { v ->
            v.setAI(false)
            v.isInvulnerable = true
            v.isGlowing = true
            v.isSilent = true
            v.customName(Component.text("飼い主", NamedTextColor.YELLOW))
            v.isCustomNameVisible = true
        }).also { puff(it.location) }
    }

    override fun tick(elapsed: Int): Boolean {
        val wolf = pup ?: return true
        val villager = owner ?: return true
        if (wolf.isTamed && wolf.world == villager.world && wolf.location.distanceSquared(villager.location) <= 16) {
            val deliverer = wolf.owner as? Player
            deliverer?.inventory?.addItem(ItemStack(Material.EMERALD, 7))?.values?.forEach { deliverer.world.dropItem(deliverer.location, it) }
            deliverer?.sendMessage(Component.text("狼を飼い主に届けた！ お礼にエメラルドを7個もらった", NamedTextColor.GREEN))
            villager.world.playSound(villager.location, Sound.ENTITY_VILLAGER_YES, 1f, 1f)
            clear()
            return false
        }
        return true
    }

    override fun onClickEntity(player: Player, entity: Entity, attack: Boolean): Boolean {
        if (entity is Villager) return true   // 飼い主とは取引できない
        if (entity !is Wolf) return false
        if (!attack && entity == pup && player in QuestManager.alivePlayers()) {
            // 連れていく人を変える（後から別の人が連れていくこともできる）
            entity.owner = player
            entity.isTamed = true
            entity.isSitting = false
            entity.world.spawnParticle(Particle.HEART, entity.location.add(0.0, 0.5, 0.0), 5, 0.3, 0.3, 0.3, 0.0)
            player.sendActionBar(Component.text("狼を連れている。飼い主（光っている村人）の所へ届けよう", NamedTextColor.YELLOW))
        }
        return true
    }

    override fun finish() =
        if (outcome == QuestOutcome.CLEARED) "狼は無事飼い主と合流できたようだ"
        else { fail(); "狼と飼い主は立ち去った…" }

    override fun cleanup() { pup = null; owner = null }
}
