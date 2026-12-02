package com.eastcompany.eastsub.jinro.game.gimmick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.joml.Matrix4f

/**
 * マップギミック「クリスタル」（datapack の洞窟フィールド：Animated Java モデル crystal と夜の演出）。
 * ・クリスタル本体：5 パーツのモデルを、datapack のアニメーション（481 フレーム）どおりに動かし続ける
 * ・夜だけ：柱からクリスタルへ向かってエンチャントの粒が流れ、クリスタルの周りに不吉な粒が出る
 * ・夜だけ：デバフ地点の 5 マス以内にいる参加者は空腹 III
 *
 * アニメーションのフレームは jar の anim/crystal.txt（1 行 = 1 フレーム、パーツごとに行優先 4×4）。
 */
object Crystal {
    private val plugin: Jinro get() = Jinro.instance

    /** マップツールのモード（核＝クリスタル本体・柱・デバフ地点） */
    enum class Mode(val label: String) { CORE("クリスタル本体"), PILLAR("柱"), DEBUFF("デバフ地点") }
    val TOOL_MODE_KEY = NamespacedKey(Jinro.instance, "crystal_tool_mode")
    const val TOOL_USAGE = "右クリック: 今のモードの地点を置く（ブロックをクリックしたらその手前、空中なら足元） / スニーク+右クリック: モード切り替え（クリスタル本体・柱・デバフ地点） / 左クリック: 見ている地点を消す"

    /** 何 tick ごとにフレームを進めるか（間は補間でなめらかにつなぐ） */
    private const val STEP = 2
    /** クリスタルの中心（粒が向かう先）は、置いた場所からこれだけ上 */
    private const val CORE_HEIGHT = 1.5
    private const val DEBUFF_RADIUS = 5.0

    private val boneNames: List<String>
    /** frames[フレーム][パーツ] */
    private val frames: List<List<Matrix4f>>

    init {
        val lines = Crystal::class.java.getResourceAsStream("/anim/crystal.txt")!!.bufferedReader(Charsets.UTF_8).readLines()
        boneNames = lines.first().removePrefix("#").trim().split(" ")
        frames = lines.drop(1).filter { it.isNotBlank() }.map { line ->
            val v = line.split(" ").map { it.toFloat() }
            boneNames.indices.map { b -> Matrix4f().setTransposed(v.subList(b * 16, b * 16 + 16).toFloatArray()) }
        }
    }

    private val spawned = LinkedHashMap<String, List<ItemDisplay>>()
    private var frame = 0

    private fun key(l: Location) = "${l.world?.name}:${l.x}:${l.y}:${l.z}:${l.yaw}"

    private fun mapData() = plugin.configManager.gameConfig.let { it.mapData[it.selectedMap] }

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 40L, STEP.toLong())
    }

    private fun tick() {
        val data = mapData()
        sync(data?.crystals.orEmpty())

        // アニメーション
        frame = (frame + STEP) % frames.size
        val f = frames[frame]
        for (parts in spawned.values) {
            parts.forEachIndexed { i, d ->
                if (!d.isValid) return@forEachIndexed
                d.interpolationDelay = 0
                d.interpolationDuration = STEP
                d.setTransformationMatrix(Matrix4f(f[i]))
            }
        }

        // 夜の演出とデバフ（試合中だけ）
        if (!JinroGameManager.isGameRunning || JinroGameManager.currentPhase != JinroPhase.NIGHT || data == null) return
        val cores = data.crystals.map { it.clone().add(0.0, CORE_HEIGHT, 0.0) }
        for (core in cores) {
            core.world.spawnParticle(Particle.OMINOUS_SPAWNING, core, 5, 4.0, 4.0, 4.0, 0.0, null, true)
        }
        for (pillar in data.crystalPillars) {
            val core = cores.filter { it.world == pillar.world }.minByOrNull { it.distanceSquared(pillar) } ?: continue
            pillarBeam(pillar.clone().add(0.0, 0.5, 0.0), core)
        }
        if (data.crystalDebuffs.isNotEmpty()) {
            for (gp in JinroGameManager.gamePlayers.values) {
                val p = gp.player ?: continue
                if (!gp.isAlive) continue
                if (data.crystalDebuffs.any { it.world == p.world && it.distance(p.location) <= DEBUFF_RADIUS }) {
                    p.addPotionEffect(PotionEffect(PotionEffectType.HUNGER, 20, 2, true, true, true))
                }
            }
        }
    }

    /** 柱からクリスタルへ、0.5 マスおきにエンチャントの粒を並べる（クリスタルの 3 マス手前まで） */
    private fun pillarBeam(from: Location, to: Location) {
        val dir = to.toVector().subtract(from.toVector())
        val length = dir.length()
        if (length < 3.0) return
        dir.normalize().multiply(0.5)
        val pos = from.clone()
        var walked = 0.0
        while (walked < length - 3.0 && walked < 64.0) {
            pos.world.spawnParticle(Particle.ENCHANT, pos, 1, 0.0, 0.0, 0.0, 0.3, null, true)
            pos.add(dir); walked += 0.5
        }
    }

    /** 登録と出しているモデルを合わせる（増えた・減った・消えたものを出し直す） */
    private fun sync(want: List<Location>) {
        val byKey = want.associateBy { key(it) }
        (spawned.keys - byKey.keys).forEach { k -> spawned.remove(k)?.forEach { it.remove() } }
        for ((k, loc) in byKey) {
            val parts = spawned[k]
            if (parts != null && parts.all { it.isValid }) continue
            parts?.forEach { it.remove() }
            spawned.remove(k)
            if (loc.world?.isChunkLoaded(loc.blockX shr 4, loc.blockZ shr 4) == true) spawned[k] = spawnAt(loc)
        }
    }

    private fun spawnAt(loc: Location): List<ItemDisplay> {
        val base = loc.clone().apply { pitch = 0f }
        return boneNames.mapIndexed { i, name ->
            base.world.spawn(base, ItemDisplay::class.java) { d ->
                d.isPersistent = false
                d.setItemStack(ItemStack(Material.WHITE_DYE).apply {
                    editMeta { it.itemModel = NamespacedKey.fromString("minecraft:crystal/$name") }
                })
                d.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.HEAD
                d.setTransformationMatrix(Matrix4f(frames[frame][i]))
                d.brightness = org.bukkit.entity.Display.Brightness(15, 15) // 洞窟の暗い所でも光って見える
                d.viewRange = 4f
            }
        }
    }

    fun removeAll() {
        spawned.values.flatten().forEach { it.remove() }
        spawned.clear()
    }
}
