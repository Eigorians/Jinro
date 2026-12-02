package com.eastcompany.eastsub.jinro.game

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.item.shop.list.IceSwordItem
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Sound
import org.bukkit.scheduler.BukkitTask
import java.util.UUID

/**
 * 走れメロス（元のデータパックの role/meros と同じ動き）。
 *
 * ・最初の夜から、一定時間（停止許容時間）立ち止まると死ぬ（「メロスは間に合わなかった。」）
 * ・走り続けて一定時間（報酬までの時間）たつと、氷の剣がもらえる（「メロスは間に合った。」）
 * ・裁判・処刑の間は数えない
 * ・本物の走れメロスだけ。ポンコツ・生き返る前の魔法少女が走れメロスだと思い込んでいても、死なず報酬もない
 */
object MerosManager {

    private val plugin: Jinro get() = Jinro.instance
    private var task: BukkitTask? = null

    /** 1tick にこれ以上動いていれば「動いている」（元のデータパックは 1cm） */
    private const val MOVE_THRESHOLD_SQ = 0.01 * 0.01

    private val lastLocation = mutableMapOf<UUID, Location>()
    /** 立ち止まっている tick 数 */
    private val stoppedTicks = mutableMapOf<UUID, Int>()
    /** 走っている（数えている）tick 数。報酬の判定に使う */
    private val runTicks = mutableMapOf<UUID, Int>()
    /** 報酬をもらった人 */
    private val rewarded = mutableSetOf<UUID>()

    fun start() {
        if (task != null) return
        task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 1L, 1L)
    }

    fun reset() {
        lastLocation.clear()
        stoppedTicks.clear()
        runTicks.clear()
        rewarded.clear()
    }

    /** 数える時間帯か（初日の昼・裁判・処刑の間は数えない） */
    private fun isCounting(): Boolean {
        if (!JinroGameManager.isGameRunning) return false
        return when (JinroGameManager.currentPhase) {
            JinroPhase.FIRST_DAY, JinroPhase.COURT, JinroPhase.EXECUTION -> false
            else -> true
        }
    }

    private fun tick() {
        if (!JinroGameManager.isGameRunning) {
            if (lastLocation.isNotEmpty() || rewarded.isNotEmpty()) reset()
            return
        }
        val counting = isCounting()
        val config = plugin.roleConfigManager.roleData.meros

        for (gp in JinroGameManager.gamePlayers.values) {
            if (gp.role != Role.MEROS || !gp.isAlive) continue
            val player = gp.player ?: continue
            if (!player.isOnline || player.isDead || player.gameMode == GameMode.SPECTATOR) continue
            val uuid = player.uniqueId

            val now = player.location
            val last = lastLocation.put(uuid, now.clone())
            if (!counting) {
                // 数えない間（裁判など）は止まっていた時間をリセットする
                stoppedTicks[uuid] = 0
                continue
            }

            val moved = last == null || last.world != now.world || last.distanceSquared(now) > MOVE_THRESHOLD_SQ
            val stopped = if (moved) 0 else (stoppedTicks[uuid] ?: 0) + 1
            stoppedTicks[uuid] = stopped

            // ─── 立ち止まると死ぬ ───
            val limit = config.stopSeconds * 20
            if (limit > 0) {
                if (stopped >= limit) {
                    player.sendMessage(Component.text("メロスは間に合わなかった。", NamedTextColor.RED))
                    GameLog.markKill(uuid, null, "走れメロス（立ち止まった）")
                    player.health = 0.0
                    stoppedTicks[uuid] = 0
                    continue
                }
                if (stopped >= 10) {
                    val left = (limit - stopped) / 20.0
                    player.sendActionBar(Component.text("止まるな、メロス！ あと %.1f 秒".format(left), NamedTextColor.RED))
                }
            }

            // ─── 走り続けると報酬 ───
            val rewardTicks = config.rewardMinutes * 60 * 20
            if (rewardTicks > 0 && uuid !in rewarded) {
                val ran = (runTicks[uuid] ?: 0) + 1
                runTicks[uuid] = ran
                if (ran >= rewardTicks) {
                    rewarded += uuid
                    player.inventory.addItem(IceSwordItem.create(1)).values.forEach { player.world.dropItem(player.location, it) }
                    player.playSound(player.location, Sound.ITEM_ARMOR_EQUIP_DIAMOND, 1f, 1.2f)
                    player.sendMessage(Component.text("メロスは間に合った。（報酬の氷の剣を受け取った）", NamedTextColor.GREEN))
                    GameLog.write("MEROS", "${player.name} が報酬（氷の剣）を受け取った")
                }
            }
        }
    }
}
