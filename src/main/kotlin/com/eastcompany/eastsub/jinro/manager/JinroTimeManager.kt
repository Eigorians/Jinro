package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.SaibanConfig
import com.eastcompany.eastsub.jinro.game.GameEndChecker
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.shop.list.BreadOneItem
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager.nonParticipants
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameRules
import org.bukkit.World
import org.bukkit.boss.BarColor
import org.bukkit.boss.BarStyle
import org.bukkit.boss.BossBar
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask

object JinroTimeManager {
    private val plugin: Jinro get() = Jinro.instance

    private var timeLeft: Int = 0
    private var maxTimeOfPhase: Int = 0
    private var timerTask: BukkitTask? = null
    private var bossBar: BossBar? = null

    private val endChecker = GameEndChecker(JinroGameManager)
    private val announceFont = Key.key("minecraft:announce")

    private const val TIME_DAY = 6000L
    private const val TIME_COURT = 6000L
    private const val TIME_EXECUTION = 6000L
    private const val TIME_NIGHT = 18000L

    fun startTimer() {
        stopTimer()
        val config = plugin.configManager.gameConfig

        JinroGameManager.currentPhase = JinroPhase.FIRST_DAY
        JinroGameManager.currentDayCount = 1
        timeLeft = config.firstDayTime
        maxTimeOfPhase = config.firstDayTime

        updateWorldTimeForPhase(JinroGameManager.currentPhase)

        bossBar = Bukkit.createBossBar("", BarColor.WHITE, BarStyle.SOLID)
        JinroGameManager.gamePlayers.values.forEach { gplayer -> gplayer.player?.let { bossBar?.addPlayer(it) } }
        updateBossBarDisplay()

        timerTask = object : BukkitRunnable() {
            override fun run() {
                if (!JinroGameManager.isGameRunning) {
                    stopTimer()
                    return
                }

                if (JinroGameManager.isCheckingEnabled) {
                    endChecker.checkGameEnd()
                } else {
                    JinroGameManager.isCheckingEnabled = true
                }

                if (!JinroGameManager.isGameRunning) {
                    stopTimer()
                    return
                }

                if (timeLeft > 0) {
                    timeLeft--
                    updateBossBarDisplay()

                    // ─── 💡 フェーズ毎の時間制限フック ───
                    when (JinroGameManager.currentPhase) {
                        // ❌ COURTフェーズ中の「timeLeft == 10」でのフックは、終了時集計にするため削除しました
                        JinroPhase.EXECUTION -> {
                            if (timeLeft == 5) {
                                JinroCourtManager.executeTarget() // 10秒のちょうど真ん中(残り5秒)で処刑執行
                            }
                        }
                        else -> {}
                    }
                } else {
                    proceedToNextPhase()
                }
            }
        }.runTaskTimer(plugin, 0L, 20L)
    }

    private fun proceedToNextPhase() {
        // 次のフェーズに移る際、処刑固定タスクを確実に停止させる
        JinroCourtManager.stopExecutionLockTask()

        when (JinroGameManager.currentPhase) {
            JinroPhase.FIRST_DAY -> prepareNightPhase()
            JinroPhase.NIGHT -> {
                if (isSaibanAvailable()) {
                    prepareCourtPhase()
                } else {
                    prepareDayPhase(fromCourt = false)
                }
            }
            JinroPhase.COURT -> {
                JinroCourtManager.checkMajorityAndGlow()

                if (JinroCourtManager.executionTarget != null) {
                    prepareExecutionPhase()
                } else {
                    prepareDayPhase(fromCourt = true)
                }
            }
            JinroPhase.EXECUTION -> prepareDayPhase(fromCourt = true)
            JinroPhase.DAY -> prepareNightPhase()
        }

        updateWorldTimeForPhase(JinroGameManager.currentPhase)
        bossBar?.color = JinroGameManager.currentPhase.barColor
        updateBossBarDisplay()
    }

    private fun prepareNightPhase() {
        val config = plugin.configManager.gameConfig

        JinroGameManager.gamePlayers.values.forEach { gp ->
            gp.player?.let { plugin.itemManager.nextday(gp) }
        }

        if (JinroGameManager.currentPhase == JinroPhase.FIRST_DAY) {
            JinroGameManager.gamePlayers.values.forEach { gp ->
                if (nonParticipants.contains(gp.uuid)) return@forEach
                if (gp.isAlive) {
                    plugin.itemManager.resetAllCooldownsImmediately(gp.uuid, true)
                }
            }
        }

        JinroGameManager.currentPhase = JinroPhase.NIGHT
        timeLeft = config.nightTime
        maxTimeOfPhase = config.nightTime
        JinroGameManager.respawnResource()
    }

    private fun prepareDayPhase(fromCourt: Boolean = false) {
        val config = plugin.configManager.gameConfig

        JinroGameManager.currentDayCount++
        JinroGameManager.currentPhase = JinroPhase.DAY
        timeLeft = config.dayTime
        maxTimeOfPhase = config.dayTime

        giveBreadToSurvivors()

        // 💡 修正: COURTまたはEXECUTIONから来た場合、元の位置へ戻すテレポートを行う
        if (fromCourt) {
            JinroTeleportManager.teleportPlayersToGamePositions()
        }

        JinroGameManager.respawnResource()
    }

    private fun prepareCourtPhase() {
        val config = plugin.configManager.gameConfig

        JinroCourtManager.setupCourt()

        JinroGameManager.currentPhase = JinroPhase.COURT
        val saibanDuration = (Role.SAIBAN.config as SaibanConfig).durationSeconds
        timeLeft = saibanDuration
        maxTimeOfPhase = saibanDuration

        val title = Title.title(Component.text("\uE000").font(announceFont), Component.empty())
        val sound = Sound.sound(Key.key("minecraft:start_trial"), Sound.Source.MASTER, 1.0f, 1.0f)

        JinroGameManager.gamePlayers.forEach { (uuid, gp) ->
            if (nonParticipants.contains(uuid)) return@forEach
            val player = gp.player ?: return@forEach

            player.showTitle(title)
            player.playSound(sound)

            if (gp.isAlive) {
                config.mapData[config.selectedMap]?.court?.let { player.teleport(it) }
            }
        }
    }

    /**
     * 💡 新設: 処刑フェーズ（10秒固定）の準備
     */
    private fun prepareExecutionPhase() {
        JinroGameManager.currentPhase = JinroPhase.EXECUTION
        timeLeft = 10
        maxTimeOfPhase = 10

        JinroCourtManager.startExecutionLockTask()
    }

    private fun giveBreadToSurvivors() {
        val isPanyaAlive = JinroGameManager.gamePlayers.values.any { it.role == Role.PANYA && it.isAlive }
        if (!isPanyaAlive) return

        JinroGameManager.gamePlayers.values.forEach { gp ->
            if (nonParticipants.contains(gp.uuid)) return@forEach
            if (gp.isAlive) {
                gp.player?.inventory?.addItem(BreadOneItem.create())
            }
        }
    }

    private fun isSaibanAvailable(): Boolean {
        return JinroGameManager.gamePlayers.values.any { it.isAlive && (it.role == Role.SAIBAN || it.isSaiban) }
    }

    private fun updateWorldTimeForPhase(phase: JinroPhase) {
        val world = getGameWorld() ?: return
        if (world.getGameRuleValue(GameRules.ADVANCE_TIME) == true) {
            world.setGameRule(GameRules.ADVANCE_TIME, false)
        }
        world.time = when (phase) {
            JinroPhase.FIRST_DAY, JinroPhase.DAY -> TIME_DAY
            JinroPhase.COURT -> TIME_COURT
            JinroPhase.EXECUTION -> TIME_EXECUTION
            JinroPhase.NIGHT -> TIME_NIGHT
        }
    }

    private fun getGameWorld(): World? {
        val config = plugin.configManager.gameConfig
        val mapData = config.mapData[config.selectedMap] ?: return null
        return mapData.lobby?.world ?: mapData.spawns.firstOrNull()?.world
    }

    private fun updateBossBarDisplay() {
        val bar = bossBar ?: return
        val phaseName = if (JinroGameManager.currentPhase == JinroPhase.FIRST_DAY) "昼" else JinroGameManager.currentPhase.phaseName
        bar.setTitle("§f§l${JinroGameManager.currentDayCount}日目 $phaseName")
        bar.progress = if (maxTimeOfPhase > 0) (timeLeft.toDouble() / maxTimeOfPhase.toDouble()).coerceIn(0.0, 1.0) else 0.0
    }

    fun stopTimer() {
        timerTask?.cancel()
        timerTask = null
        bossBar?.removeAll()
        bossBar = null

        JinroCourtManager.stopExecutionLockTask()
    }

    fun getBossBar(): BossBar? {
        return bossBar
    }
}