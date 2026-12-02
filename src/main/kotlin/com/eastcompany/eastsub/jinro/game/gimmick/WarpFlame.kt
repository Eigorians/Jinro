package com.eastcompany.eastsub.jinro.game.gimmick

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.constant.JinroKeys
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import java.util.UUID

/**
 * マップギミック「転移の炎」（datapack の gimmic/warp_flame）。
 * ・人狼・アサシン・シャッフラーが、役職本を持って炎の上でスニークを長押し（1.5 秒）すると、
 *   同じ番号のほかの炎（3〜200 マス先）へランダムにワープする。長押しの間は透明、ワープ後は空腹
 * ・炎の上に立つとアクションバーで案内（使えない人には「あなたには使えない」）
 * ・自分を人狼だと思い込んでいる人（ポンコツなど）がいる試合では、炎は封印されて使えない
 */
object WarpFlame {
    private val plugin: Jinro get() = Jinro.instance

    /** 炎の番号の数（1〜5） */
    const val GROUPS = 5
    /** マップツールに入れる炎の番号 */
    val TOOL_GROUP_KEY = NamespacedKey(Jinro.instance, "warp_flame_group")
    const val TOOL_USAGE = "右クリック: 置く感覚で今の番号の炎を登録 / スニーク+右クリック: 番号を切り替え（1〜5） / 左クリック: 見ている炎を消す（人狼陣営が同じ番号の炎へワープできる）"

    private const val PERIOD = 2L
    /** 長押しで必要な tick 数（datapack の is_sneaking=30..） */
    private const val HOLD_TICKS = 30
    private const val NEAR = 1.0

    private val WOLF_ROLES = setOf(Role.JINRO, Role.ASSASSIN, Role.SHUFFLER)
    private val holding = HashMap<UUID, Int>()

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 20L, PERIOD)
    }

    private fun flames(): Map<Int, List<Location>> {
        val config = plugin.configManager.gameConfig
        return config.mapData[config.selectedMap]?.warpFlames.orEmpty()
    }

    /** 炎の上（1 マス以内）にいる炎の番号と場所 */
    private fun flameAt(player: Player, all: Map<Int, List<Location>> = flames()): Pair<Int, Location>? {
        for ((n, locs) in all) {
            val hit = locs.firstOrNull { it.world == player.world && it.distance(player.location) <= NEAR }
            if (hit != null) return n to hit
        }
        return null
    }

    fun isNearFlame(player: Player): Boolean = JinroGameManager.isGameRunning && flameAt(player) != null

    /** 自分を人狼陣営だと思い込んでいる偽物がいると、炎は封印される */
    private fun isLocked(): Boolean = JinroGameManager.gamePlayers.values.any {
        it.role != it.jinin && it.jinin.camp == Camp.JINRO
    }

    private fun isRoleBook(player: Player): Boolean =
        player.inventory.itemInMainHand.itemMeta?.persistentDataContainer
            ?.get(JinroKeys.ITEM_TAG, PersistentDataType.STRING) == "Book"

    private fun tick() {
        if (!JinroGameManager.isGameRunning) { holding.clear(); return }
        val all = flames()
        if (all.isEmpty()) return

        // 演出：炎の場所に不吉な青い炎の粒
        all.values.flatten().forEach {
            it.world.spawnParticle(Particle.TRIAL_SPAWNER_DETECTION_OMINOUS, it, 2, 0.25, 0.25, 0.25, 0.0, null, true)
        }

        val locked = isLocked()
        for (gp in JinroGameManager.gamePlayers.values) {
            val player = gp.player ?: continue
            val at = flameAt(player, all)
            if (at == null || !gp.isAlive) { holding.remove(gp.uuid); continue }

            if (locked) {
                player.sendActionBar(Component.text("転移の炎 (今は封印されている)"))
                holding.remove(gp.uuid)
                continue
            }
            val canUse = gp.role in WOLF_ROLES
            player.sendActionBar(Component.text(
                if (canUse) "転移の炎に入る (役職本を持って長押し)" else "転移の炎 (あなたには使えない)"))
            if (!canUse) continue

            if (!player.isSneaking || !isRoleBook(player)) { holding.remove(gp.uuid); continue }

            // 長押しの間は透明
            player.addPotionEffect(PotionEffect(PotionEffectType.INVISIBILITY, 4, 20, false, false, true))
            val held = (holding[gp.uuid] ?: 0) + PERIOD.toInt()
            if (held < HOLD_TICKS) { holding[gp.uuid] = held; continue }

            holding.remove(gp.uuid)
            val (group, here) = at
            val dest = all[group].orEmpty().filter {
                it.world == here.world && it.distance(here) in 3.0..200.0
            }.randomOrNull() ?: continue
            player.teleport(dest.clone().apply { yaw = player.location.yaw; pitch = player.location.pitch })
            // ワープ後は空腹（datapack：hunger 10 秒・強さ 31）
            player.addPotionEffect(PotionEffect(PotionEffectType.HUNGER, 200, 30, false, false, true))
        }
    }
}
