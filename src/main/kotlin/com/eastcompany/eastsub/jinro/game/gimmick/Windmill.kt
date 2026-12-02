package com.eastcompany.eastsub.jinro.game.gimmick

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.entity.ItemDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.joml.Matrix4f

/**
 * マップギミック「風車」（datapack の Animated Java モデル windmill と同じ見た目・回転）。
 * ・マップツールで登録した場所に、羽根（41 パーツ）を出して回し続ける
 * ・回転は datapack と同じ：羽根の面の中心（-0.0625, 0）を軸に、64 秒で 1 回転
 * ・エンティティはワールドに保存しない。チャンクが読み込まれていて消えていたら出し直す
 */
object Windmill {
    private val plugin: Jinro get() = Jinro.instance
    private val PART_KEY = NamespacedKey(Jinro.instance, "windmill_part")

    /** 1 回転にかかる tick（datapack のアニメーション 0〜1280 フレーム） */
    private const val TICKS_PER_TURN = 1280.0
    /** 何 tick ごとに角度を送るか（間は補間でなめらかに回る） */
    private const val STEP = 5L
    /** 回転の軸（羽根の面の中心） */
    private const val PIVOT_X = -0.0625f

    /** 各パーツの最初の姿勢（datapack の 0 フレーム目。行優先の 4×4） */
    private val BONES: List<Pair<String, FloatArray>> = listOf(
        "main" to floatArrayOf(-2.666667f, 0f, 0f, -0.0625f, 0f, 2.666667f, 0f, 0f, 0f, 0f, -2.666667f, 0.265625f, 0f, 0f, 0f, 1f),
        "wools" to floatArrayOf(-8f, 0f, 0f, 3.4375f, 0f, 8f, 0f, -1f, 0f, 0f, -8f, 0f, 0f, 0f, 0f, 1f),
        "fences" to floatArrayOf(-11f, 0f, 0f, -0.5625f, 0f, 11f, 0f, -2.4375f, 0f, 0f, -11f, 0f, 0f, 0f, 0f, 1f),
        "boxs" to floatArrayOf(-6.666667f, 0f, 0f, 3.4375f, 0f, 6.666667f, 0f, -1f, 0f, 0f, -6.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone" to floatArrayOf(1f, 0f, 0f, 11.5625f, 0f, -1f, 0f, -7.5f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone2" to floatArrayOf(1f, 0f, 0f, 12.5625f, 0f, -1f, 0f, -6f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone3" to floatArrayOf(1.333333f, 0f, 0f, 12.5625f, 0f, -1.333333f, 0f, -6f, 0f, 0f, -1.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone4" to floatArrayOf(2f, 0f, 0f, 12.5625f, 0f, -2f, 0f, -6f, 0f, 0f, -2f, 0f, 0f, 0f, 0f, 1f),
        "bone5" to floatArrayOf(2.666667f, 0f, 0f, 12.5625f, 0f, -2.666667f, 0f, -6f, 0f, 0f, -2.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone6" to floatArrayOf(3.333333f, 0f, 0f, 12.5625f, 0f, -3.333333f, 0f, -6f, 0f, 0f, -3.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone7" to floatArrayOf(4f, 0f, 0f, 12.5625f, 0f, -4f, 0f, -6f, 0f, 0f, -4f, 0f, 0f, 0f, 0f, 1f),
        "wools2" to floatArrayOf(0f, 8f, 0f, -1.050481f, 8f, 0f, 0f, -3.508413f, 0f, 0f, -8f, 0f, 0f, 0f, 0f, 1f),
        "fences2" to floatArrayOf(0f, 11f, 0f, -2.487981f, 11f, 0f, 0f, 0.491587f, 0f, 0f, -11f, 0f, 0f, 0f, 0f, 1f),
        "boxs2" to floatArrayOf(0f, 6.666667f, 0f, -1.050481f, 6.666667f, 0f, 0f, -3.508413f, 0f, 0f, -6.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone8" to floatArrayOf(0f, -1f, 0f, -7.550481f, -1f, 0f, 0f, -11.633413f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone9" to floatArrayOf(0f, -1f, 0f, -6.050481f, -1f, 0f, 0f, -12.633413f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone10" to floatArrayOf(0f, -1.333333f, 0f, -6.050481f, -1.333333f, 0f, 0f, -12.633413f, 0f, 0f, -1.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone11" to floatArrayOf(0f, -2f, 0f, -6.050481f, -2f, 0f, 0f, -12.633413f, 0f, 0f, -2f, 0f, 0f, 0f, 0f, 1f),
        "bone12" to floatArrayOf(0f, -2.666667f, 0f, -6.050481f, -2.666667f, 0f, 0f, -12.633413f, 0f, 0f, -2.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone13" to floatArrayOf(0f, -3.333333f, 0f, -6.050481f, -3.333333f, 0f, 0f, -12.633413f, 0f, 0f, -3.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone14" to floatArrayOf(0f, -4f, 0f, -6.050481f, -4f, 0f, 0f, -12.633413f, 0f, 0f, -4f, 0f, 0f, 0f, 0f, 1f),
        "wools3" to floatArrayOf(8f, 0f, 0f, -3.558894f, 0f, -8f, 0f, 0.995192f, 0f, 0f, -8f, 0f, 0f, 0f, 0f, 1f),
        "fences3" to floatArrayOf(11f, 0f, 0f, 0.441106f, 0f, -11f, 0f, 2.432692f, 0f, 0f, -11f, 0f, 0f, 0f, 0f, 1f),
        "boxs3" to floatArrayOf(6.666667f, 0f, 0f, -3.558894f, 0f, -6.666667f, 0f, 0.995192f, 0f, 0f, -6.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone15" to floatArrayOf(-1f, 0f, 0f, -11.683894f, 0f, 1f, 0f, 7.495193f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone16" to floatArrayOf(-1f, 0f, 0f, -12.683894f, 0f, 1f, 0f, 5.995192f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone17" to floatArrayOf(-1.333333f, 0f, 0f, -12.683894f, 0f, 1.333333f, 0f, 5.995192f, 0f, 0f, -1.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone18" to floatArrayOf(-2f, 0f, 0f, -12.683894f, 0f, 2f, 0f, 5.995192f, 0f, 0f, -2f, 0f, 0f, 0f, 0f, 1f),
        "bone19" to floatArrayOf(-2.666667f, 0f, 0f, -12.683894f, 0f, 2.666667f, 0f, 5.995192f, 0f, 0f, -2.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone20" to floatArrayOf(-3.333333f, 0f, 0f, -12.683894f, 0f, 3.333333f, 0f, 5.995192f, 0f, 0f, -3.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone21" to floatArrayOf(-4f, 0f, 0f, -12.683894f, 0f, 4f, 0f, 5.995192f, 0f, 0f, -4f, 0f, 0f, 0f, 0f, 1f),
        "wools4" to floatArrayOf(0f, -8f, 0f, 0.929087f, -8f, 0f, 0f, 3.487981f, 0f, 0f, -8f, 0f, 0f, 0f, 0f, 1f),
        "fences4" to floatArrayOf(0f, -11.010417f, 0f, 2.366587f, -11.010417f, 0f, 0f, -0.512019f, 0f, 0f, -11.010417f, 0f, 0f, 0f, 0f, 1f),
        "boxs4" to floatArrayOf(0f, -6.666667f, 0f, 0.929087f, -6.666667f, 0f, 0f, 3.487981f, 0f, 0f, -6.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone22" to floatArrayOf(0f, 1f, 0f, 7.429087f, 1f, 0f, 0f, 11.612981f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone23" to floatArrayOf(0f, 1f, 0f, 5.929087f, 1f, 0f, 0f, 12.612981f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f),
        "bone24" to floatArrayOf(0f, 1.333333f, 0f, 5.929087f, 1.333333f, 0f, 0f, 12.612981f, 0f, 0f, -1.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone25" to floatArrayOf(0f, 2f, 0f, 5.929087f, 2f, 0f, 0f, 12.612981f, 0f, 0f, -2f, 0f, 0f, 0f, 0f, 1f),
        "bone26" to floatArrayOf(0f, 2.666667f, 0f, 5.929087f, 2.666667f, 0f, 0f, 12.612981f, 0f, 0f, -2.666667f, 0f, 0f, 0f, 0f, 1f),
        "bone27" to floatArrayOf(0f, 3.333333f, 0f, 5.929087f, 3.333333f, 0f, 0f, 12.612981f, 0f, 0f, -3.333333f, 0f, 0f, 0f, 0f, 1f),
        "bone28" to floatArrayOf(0f, 4f, 0f, 5.929087f, 4f, 0f, 0f, 12.612981f, 0f, 0f, -4f, 0f, 0f, 0f, 0f, 1f)
    )
    private val BASE: List<Pair<String, Matrix4f>> = BONES.map { (n, m) -> n to Matrix4f().setTransposed(m) }

    /** 出している風車（登録場所のキー → パーツ） */
    private val spawned = LinkedHashMap<String, List<ItemDisplay>>()
    private var tick = 0L

    private fun key(l: Location) = "${l.world?.name}:${l.x}:${l.y}:${l.z}:${l.yaw}"

    private fun desired(): List<Location> {
        val config = plugin.configManager.gameConfig
        return config.mapData[config.selectedMap]?.windmills.orEmpty()
    }

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            tick += STEP
            sync()
            val angle = -(tick / TICKS_PER_TURN * Math.PI * 2).toFloat()
            val rot = Matrix4f().translate(PIVOT_X, 0f, 0f).rotateZ(angle).translate(-PIVOT_X, 0f, 0f)
            for (parts in spawned.values) {
                parts.forEachIndexed { i, d ->
                    if (!d.isValid) return@forEachIndexed
                    d.interpolationDelay = 0
                    d.interpolationDuration = STEP.toInt()
                    d.setTransformationMatrix(Matrix4f(rot).mul(BASE[i].second))
                }
            }
        }, 40L, STEP)
    }

    /** 登録と出している物を合わせる（増えた・減った・消えた風車を出し直す） */
    private fun sync() {
        val want = desired().associateBy { key(it) }
        // 登録から消えた風車
        (spawned.keys - want.keys).forEach { k -> spawned.remove(k)?.forEach { it.remove() } }
        for ((k, loc) in want) {
            val parts = spawned[k]
            if (parts != null && parts.all { it.isValid }) continue
            parts?.forEach { it.remove() }
            spawned.remove(k)
            val loaded = loc.world?.isChunkLoaded(loc.blockX shr 4, loc.blockZ shr 4) == true
            if (loaded) spawned[k] = spawnAt(loc)
        }
    }

    private fun spawnAt(loc: Location): List<ItemDisplay> {
        val world = loc.world!!
        val base = loc.clone().apply { pitch = 0f }
        return BASE.map { (name, m) ->
            world.spawn(base, ItemDisplay::class.java) { d ->
                d.isPersistent = false
                d.setItemStack(ItemStack(Material.WHITE_DYE).apply {
                    editMeta { it.itemModel = NamespacedKey.fromString("minecraft:windmill/$name") }
                })
                d.itemDisplayTransform = ItemDisplay.ItemDisplayTransform.HEAD
                d.setTransformationMatrix(Matrix4f(m))
                d.viewRange = 4f
                d.persistentDataContainer.set(PART_KEY, PersistentDataType.BYTE, 1)
            }
        }
    }

    /** プラグインを止めるときに全部消す */
    fun removeAll() {
        spawned.values.flatten().forEach { it.remove() }
        spawned.clear()
    }
}
