package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Bukkit
import org.bukkit.ChunkSnapshot
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.World
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * 到達可能マップ。マップの範囲（2つの角）の中で、基準点から歩いて（ジャンプ・落下も含めて）行ける
 * 「立てるマス」をすべて調べて、マップごとにファイルに保存しておく。
 *
 * 試合のスポーン（全員がばらけるように選ぶ）と、クエストの「地上」の地点に使う。
 * 閉じた家の中・屋根の上・埋まった洞窟など、行けない場所は最初から入らない。
 *
 * 動きのルール：隣のマスへ
 *  ・同じ高さ ・1段上（ジャンプ。頭上が空いていること） ・3段下まで（落下）
 *  ・木・銅のドアとフェンスゲートは開けて通れる（そのマス自体は地点にしない）。鉄のドアは通れない
 *  ・はしご・ツタなど（Tag.CLIMBABLE）は上下に登り降りできる
 * 基準点は複数置ける。どれかの基準点から行ける場所を全部合わせる
 * 床：上面が平らで安定したブロックだけ（フェンス・板ガラス・トラップドア・植木鉢・ランタンなどの上は除く）
 */
object WalkableArea {

    private val plugin: Jinro get() = Jinro.instance

    class Area(val world: World, val cells: LongArray)

    /** マップ名 → 読み込んだ到達可能マップ（ファイルがなければ null を覚えておく） */
    private val cache = mutableMapOf<String, Area?>()

    /** 調べるマスの上限（大きすぎる範囲で止まらないように） */
    private const val MAX_CELLS = 400_000
    /** 範囲の広さの上限（ブロック） */
    private const val MAX_SIZE = 600

    // ─── 座標を Long 1つに詰める（x・z は 26bit、y は 12bit） ───
    private fun pack(x: Int, y: Int, z: Int): Long =
        ((x.toLong() and 0x3FFFFFF) shl 38) or ((z.toLong() and 0x3FFFFFF) shl 12) or ((y + 1024).toLong() and 0xFFF)
    private fun unpackX(v: Long) = ((v shr 38).toInt() shl 6) shr 6
    private fun unpackZ(v: Long) = (((v shr 12) and 0x3FFFFFF).toInt() shl 6) shr 6
    private fun unpackY(v: Long) = (v and 0xFFF).toInt() - 1024

    fun toLocation(world: World, v: Long) = Location(world, unpackX(v) + 0.5, unpackY(v).toDouble(), unpackZ(v) + 0.5)

    /** (x, z) を中心に、水平 radius・上下 dy 以内の歩ける場所（足を置くマスの座標） */
    fun cellsNear(area: Area, x: Int, y: Int, z: Int, radius: Int, dy: Int): List<Location> {
        val r2 = radius * radius
        val out = ArrayList<Location>()
        for (c in area.cells) {
            val cx = unpackX(c); val cz = unpackZ(c)
            val dx = cx - x; val dz = cz - z
            if (dx * dx + dz * dz > r2) continue
            val cy = unpackY(c)
            if (cy < y - dy || cy > y + dy) continue
            out += Location(area.world, cx + 0.5, cy.toDouble(), cz + 0.5)
        }
        return out
    }

    private fun file(mapName: String) =
        File(plugin.dataFolder, "walkable/" + mapName.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".bin")

    /** そのマップの到達可能マップ（まだ作っていなければ null） */
    fun get(mapName: String): Area? = cache.getOrPut(mapName) { load(mapName) }

    fun exists(mapName: String) = get(mapName) != null

    /** 範囲や基準点が変わったとき：作り直すまで古いものは使わない */
    fun invalidate(mapName: String) {
        cache[mapName] = null
        file(mapName).delete()
    }

    private fun load(mapName: String): Area? {
        val f = file(mapName)
        if (!f.exists()) return null
        return runCatching {
            DataInputStream(GZIPInputStream(f.inputStream().buffered())).use { input ->
                val world = Bukkit.getWorld(input.readUTF()) ?: return null
                val n = input.readInt()
                Area(world, LongArray(n) { input.readLong() })
            }
        }.getOrNull()
    }

    private fun save(mapName: String, area: Area) {
        val f = file(mapName)
        f.parentFile.mkdirs()
        DataOutputStream(GZIPOutputStream(f.outputStream().buffered())).use { out ->
            out.writeUTF(area.world.name)
            out.writeInt(area.cells.size)
            area.cells.forEach { out.writeLong(it) }
        }
    }

    // ─── 作る ───

    /**
     * 到達可能マップを作る。チャンクの写し（ChunkSnapshot）を取ってから、裏のスレッドで調べる。
     * @param done 終わったら（メインスレッドで）呼ばれる。成功ならマス数、失敗なら理由
     */
    fun build(mapName: String, corner1: Location, corner2: Location, seeds: List<Location>, warn: (String) -> Unit = {}, done: (Result<Int>) -> Unit) {
        val world = corner1.world
        if (world == null || corner2.world != world || seeds.any { it.world != world }) {
            done(Result.failure(IllegalStateException("範囲の角と基準点が同じワールドにありません"))); return
        }
        if (seeds.isEmpty()) { done(Result.failure(IllegalStateException("基準点がありません"))); return }
        val minX = minOf(corner1.blockX, corner2.blockX); val maxX = maxOf(corner1.blockX, corner2.blockX)
        val minZ = minOf(corner1.blockZ, corner2.blockZ); val maxZ = maxOf(corner1.blockZ, corner2.blockZ)
        var minY = minOf(corner1.blockY, corner2.blockY); var maxY = maxOf(corner1.blockY, corner2.blockY)
        // 2つの角の高さがほとんど同じなら、上下に余裕を持たせる
        if (maxY - minY < 8) { minY -= 16; maxY += 48 }
        minY = minY.coerceAtLeast(world.minHeight + 1); maxY = maxY.coerceAtMost(world.maxHeight - 3)
        if (maxX - minX > MAX_SIZE || maxZ - minZ > MAX_SIZE) {
            done(Result.failure(IllegalStateException("範囲が広すぎます（${MAX_SIZE}マスまで）"))); return
        }
        val inside = seeds.filter { it.blockX in minX..maxX && it.blockZ in minZ..maxZ }
        if (inside.size < seeds.size) warn("範囲の外にある基準点 ${seeds.size - inside.size}か所は使いません")
        if (inside.isEmpty()) {
            done(Result.failure(IllegalStateException("基準点が全部範囲の外にあります"))); return
        }

        // チャンクの写しはメインスレッドで取る（読み込まれていないチャンクは読み込む）
        val snapshots = HashMap<Long, ChunkSnapshot>()
        for (cx in (minX shr 4)..(maxX shr 4)) for (cz in (minZ shr 4)..(maxZ shr 4)) {
            snapshots[(cx.toLong() shl 32) or (cz.toLong() and 0xFFFFFFFFL)] = world.getChunkAt(cx, cz).getChunkSnapshot(false, false, false)
        }
        val seedPoints = inside.map { Triple(it.blockX, it.blockY, it.blockZ) }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, Runnable {
            val result = runCatching {
                fun type(x: Int, y: Int, z: Int): Material {
                    if (y < world.minHeight || y >= world.maxHeight) return Material.AIR
                    val snap = snapshots[((x shr 4).toLong() shl 32) or ((z shr 4).toLong() and 0xFFFFFFFFL)] ?: return Material.BARRIER
                    return snap.getBlockType(x and 15, y, z and 15)
                }
                fun clear(m: Material) = (!m.isSolid && m !in BLOCKING_NON_SOLID) || isOpenable(m) || Tag.CLIMBABLE.isTagged(m)
                fun inRange(x: Int, y: Int, z: Int) = x in minX..maxX && z in minZ..maxZ && y in minY..maxY
                fun standable(x: Int, y: Int, z: Int): Boolean {
                    if (!inRange(x, y, z)) return false
                    return isStableFloor(type(x, y - 1, z)) && clear(type(x, y, z)) && clear(type(x, y + 1, z))
                }
                /** はしご・ツタにつかまっていられるマス（床がなくても止まれる） */
                fun climbing(x: Int, y: Int, z: Int): Boolean {
                    if (!inRange(x, y, z)) return false
                    return Tag.CLIMBABLE.isTagged(type(x, y, z)) && clear(type(x, y + 1, z))
                }
                fun canBe(x: Int, y: Int, z: Int) = standable(x, y, z) || climbing(x, y, z)

                val visited = HashSet<Long>()
                val queue = ArrayDeque<Long>()
                // 基準点ごとに、近くで立てる高さを探して出発点にする（足元から上下に少し）
                var bad = 0
                for ((sx, sy, sz) in seedPoints) {
                    val startY = (0..6).flatMap { listOf(sy - it, sy + it) }.firstOrNull { canBe(sx, it, sz) }
                    if (startY == null) { bad++; continue }
                    val start = pack(sx, startY, sz)
                    if (visited.add(start)) queue += start
                }
                if (queue.isEmpty()) throw IllegalStateException("どの基準点にも立てる場所がありません（地面の上に置いてください）")
                if (bad > 0) Bukkit.getScheduler().runTask(plugin, Runnable { warn("立てる場所が見つからない基準点が ${bad}か所あります（地面の上に置き直してください）") })
                val dirs = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))
                while (queue.isNotEmpty() && visited.size < MAX_CELLS) {
                    val v = queue.removeFirst()
                    val x = unpackX(v); val y = unpackY(v); val z = unpackZ(v)
                    val headroom = clear(type(x, y + 2, z)) // ジャンプできるか
                    // はしご・ツタ：つかまっているマスから上下に登り降りできる
                    if (Tag.CLIMBABLE.isTagged(type(x, y, z)) || Tag.CLIMBABLE.isTagged(type(x, y + 1, z))) {
                        if (clear(type(x, y + 2, z)) && canBe(x, y + 1, z)) { val k = pack(x, y + 1, z); if (visited.add(k)) queue += k }
                    }
                    if (climbing(x, y - 1, z)) { val k = pack(x, y - 1, z); if (visited.add(k)) queue += k }
                    for (d in dirs) {
                        val nx = x + d[0]; val nz = z + d[1]
                        val candidates = ArrayList<Int>(5)
                        if (canBe(nx, y, nz)) candidates += y
                        if (headroom && canBe(nx, y + 1, nz)) candidates += y + 1
                        // 段差を降りる：隣のマスの今の高さが空いていれば、3段下まで落ちられる
                        if (clear(type(nx, y, nz)) && clear(type(nx, y + 1, nz))) {
                            for (drop in 1..3) {
                                val ny = y - drop
                                if (standable(nx, ny, nz)) { candidates += ny; break }
                                if (!clear(type(nx, ny, nz))) break
                            }
                        }
                        for (ny in candidates) {
                            val key = pack(nx, ny, nz)
                            if (visited.add(key)) queue += key
                        }
                    }
                }
                // ドア・フェンスゲート・はしごのマスは通り抜けるだけ。そこに立たせる（スポーン・クエストの地点にする）のはやめる
                visited.filter { v ->
                    val x = unpackX(v); val y = unpackY(v); val z = unpackZ(v)
                    standable(x, y, z) && !Tag.CLIMBABLE.isTagged(type(x, y, z)) &&
                        !isOpenable(type(x, y, z)) && !isOpenable(type(x, y + 1, z))
                }.toLongArray()
            }
            Bukkit.getScheduler().runTask(plugin, Runnable {
                result.onSuccess { cells ->
                    val area = Area(world, cells)
                    runCatching { save(mapName, area) }.onFailure { plugin.logger.warning("到達可能マップの保存に失敗: ${it.message}") }
                    cache[mapName] = area
                    done(Result.success(cells.size))
                }.onFailure { done(Result.failure(it)) }
            })
        })
    }

    /** 手で開けて通れるもの（木・銅のドア、フェンスゲート）。鉄のドアはレッドストーンがないと開かないので通れない */
    private fun isOpenable(m: Material): Boolean =
        (Tag.DOORS.isTagged(m) && m != Material.IRON_DOOR) || Tag.FENCE_GATES.isTagged(m)

    /**
     * 安心して立てる床か。
     * 固いブロックでも、上面が欠けている・細い・乗ると危ないものは床にしない
     * （フェンス・壁・ドア・トラップドア・板ガラス・鉄格子・植木鉢・ランタンなど）
     */
    private fun isStableFloor(m: Material): Boolean {
        if (!m.isSolid || m in BAD_FLOOR) return false
        if (Tag.FENCES.isTagged(m) || Tag.WALLS.isTagged(m) || Tag.FENCE_GATES.isTagged(m)) return false
        if (Tag.DOORS.isTagged(m) || Tag.TRAPDOORS.isTagged(m)) return false
        if (Tag.FLOWER_POTS.isTagged(m) || Tag.CANDLES.isTagged(m) || Tag.CANDLE_CAKES.isTagged(m)) return false
        if (m.name.endsWith("_PANE") || m.name.endsWith("CHAIN") || m.name.endsWith("_BARS") || m.name.endsWith("_HEAD") || m.name.endsWith("_SKULL") || m.name.endsWith("_BANNER")) return false
        return m !in THIN_FLOOR
    }

    /** 固いけれど細い・小さいもの（上に立つと落ちる・引っかかる） */
    private val THIN_FLOOR = setOf(Material.IRON_BARS, Material.LANTERN, Material.SOUL_LANTERN,
        Material.END_ROD, Material.LIGHTNING_ROD, Material.BELL, Material.CAKE, Material.SEA_PICKLE, Material.TURTLE_EGG,
        Material.AMETHYST_CLUSTER, Material.LARGE_AMETHYST_BUD, Material.MEDIUM_AMETHYST_BUD, Material.SMALL_AMETHYST_BUD,
        Material.BAMBOO, Material.SCAFFOLDING, Material.POINTED_DRIPSTONE, Material.HOPPER, Material.BREWING_STAND,
        Material.CONDUIT, Material.DRAGON_EGG, Material.DECORATED_POT, Material.POWDER_SNOW, Material.HONEY_BLOCK,
        Material.SLIME_BLOCK, Material.SOUL_SAND)

    /** 立てるけれど、床としては使わないもの（乗ると危ない・乗れない） */
    private val BAD_FLOOR = setOf(Material.MAGMA_BLOCK, Material.CACTUS, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
        Material.BARRIER, Material.LAVA, Material.WATER)

    /** 固くはないが、体が入れない・入ると危ないもの */
    private val BLOCKING_NON_SOLID = setOf(Material.WATER, Material.LAVA, Material.BUBBLE_COLUMN, Material.FIRE, Material.SOUL_FIRE,
        Material.SWEET_BERRY_BUSH, Material.POWDER_SNOW, Material.COBWEB, Material.NETHER_PORTAL, Material.END_PORTAL,
        Material.WITHER_ROSE, Material.POINTED_DRIPSTONE)

    // ─── 使う ───

    /** ランダムに n か所（重なってもよい） */
    fun randomLocations(mapName: String, n: Int): List<Location> {
        val area = get(mapName) ?: return emptyList()
        if (area.cells.isEmpty()) return emptyList()
        return List(n) { toLocation(area.world, area.cells.random()) }
    }

    /**
     * n 人分のスポーン地点を、ランダムかつお互いに離れるように選ぶ（ベストキャンディデート法）。
     * 1人ずつ、歩ける場所からランダムに何か所か候補を出し、その中で「すでに選んだ地点から一番遠い」候補を採用する。
     * 最遠点サンプリングと違って毎回マップの端（同じ角）に固まらず、試合ごとに違う場所にばらける。
     */
    fun spreadLocations(mapName: String, n: Int): List<Location> {
        val area = get(mapName) ?: return emptyList()
        if (area.cells.isEmpty() || n <= 0) return emptyList()
        val tries = 12 // 候補の数。多いほど離れるが、端に寄りやすくなる
        val chosen = ArrayList<Long>()
        repeat(n) {
            if (chosen.isEmpty()) { chosen += area.cells.random(); return@repeat }
            var best = area.cells.random(); var bestDist = -1.0
            repeat(tries) {
                val c = area.cells.random()
                val cx = unpackX(c); val cz = unpackZ(c)
                val d = chosen.minOf { o ->
                    val dx = (unpackX(o) - cx).toDouble(); val dz = (unpackZ(o) - cz).toDouble()
                    dx * dx + dz * dz
                }
                if (d > bestDist) { bestDist = d; best = c }
            }
            chosen += best
        }
        return chosen.map { toLocation(area.world, it).apply { yaw = (0..3).random() * 90f } }
    }
}
