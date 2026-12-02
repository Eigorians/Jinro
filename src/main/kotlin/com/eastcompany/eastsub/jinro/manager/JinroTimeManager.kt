package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.game.GameEndChecker
import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.config.SaibanConfig
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.item.shop.list.BreadOneItem
import com.eastcompany.eastsub.jinro.manager.JinroMatchManager.nonParticipants
import com.eastcompany.eastsub.jinro.manager.utils.JinroCourtManager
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
    private const val TIME_MORNING = 1000L

    fun startTimer() {
        stopTimer()
        resumeAfterCourt = null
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

                val config = plugin.configManager.gameConfig
                val y = config.mapData[config.selectedMap]?.undergroundY


                if (y != null) {
                    JinroGameManager.gamePlayers.values.forEach { gp ->
                        if (nonParticipants.contains(gp.uuid)) return@forEach
                        val player = gp.player ?: return@forEach
                        if (gp.isAlive && player.location.y < y) {
                            val glowEffect = org.bukkit.potion.PotionEffect(
                                org.bukkit.potion.PotionEffectType.GLOWING,
                                40,
                                0,
                                false,
                                false,
                                false
                            )
                            player.addPotionEffect(glowEffect)
                        }
                    }
                }

                    endChecker.checkGameEnd()

                if (!JinroGameManager.isGameRunning) {
                    stopTimer()
                    return
                }

                if (timeLeft > 0) {
                    timeLeft--
                    updateBossBarDisplay()
                    com.eastcompany.eastsub.jinro.game.quest.QuestManager.onSecond(timeLeft, maxTimeOfPhase)

                    // ─── 💡 フェーズ毎の時間制限フック ───
                    when (JinroGameManager.currentPhase) {
                        // ❌ COURTフェーズ中の「timeLeft == 10」でのフックは、終了時集計にするため削除しました
                        // 投票時間が残り少なくなったら、リアルタイムの投票表示を消す
                        JinroPhase.COURT -> JinroCourtManager.onCourtSecond(timeLeft)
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

                if(plugin.roleConfigManager.roleData.saiban.vanishGraveAfterTrial){
                    JinroGameManager.removeGrave()
                }

                if (JinroCourtManager.executionTarget != null) {
                    prepareExecutionPhase()
                } else {
                    afterCourt()
                }
            }
            JinroPhase.EXECUTION -> afterCourt()
            JinroPhase.DAY -> prepareNightPhase()
        }

        updateWorldTimeForPhase(JinroGameManager.currentPhase)
        com.eastcompany.eastsub.jinro.game.GameLog.write("PHASE", "${JinroGameManager.currentPhase.phaseName}になりました")
        com.eastcompany.eastsub.jinro.game.quest.QuestManager.onPhaseChanged(JinroGameManager.currentPhase)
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

        // 日付が進んで期限切れになったスキル（怪盗の2日目など）を使用不能にする
        JinroGameManager.gamePlayers.values.forEach { plugin.itemManager.expireItems(it) }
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

    /** 朝の裁判：裁判官か後任が生きていれば開かれる（datapack の regular_convening） */
    private fun isSaibanAvailable(): Boolean {
        val players = JinroGameManager.gamePlayers.values
        val judge = players.any { it.isAlive && it.role == Role.SAIBAN }
        val successor = players.any { it.isAlive && it.isSaiban }
        if (!judge && !successor) return false
        JinroCourtManager.nextConvener = if (judge) "裁判官" else "裁判官(後任)"
        return true
    }

    /** 全員が投票し終わったら、裁判の残り時間を飛ばす */
    fun endCourtSoon() {
        if (JinroGameManager.currentPhase == JinroPhase.COURT && timeLeft > 1) {
            timeLeft = 1
            updateBossBarDisplay()
        }
    }

    // ─── 緊急裁判（裁判官の後任のスキル） ───

    /** 緊急裁判で止めたフェーズと残り時間（裁判が終わったらここに戻る） */
    private var resumeAfterCourt: Triple<JinroPhase, Int, Int>? = null

    /** 裁判・処刑が終わったとき：緊急裁判なら止めていたフェーズの続きへ、いつもの裁判なら昼へ */
    private fun afterCourt() {
        val resume = resumeAfterCourt
        resumeAfterCourt = null
        if (resume == null) {
            prepareDayPhase(fromCourt = true)
            return
        }
        JinroGameManager.currentPhase = resume.first
        timeLeft = resume.second
        maxTimeOfPhase = resume.third
        JinroTeleportManager.teleportPlayersToGamePositions()
    }

    /**
     * 緊急裁判を開く。昼・夜のどちらでも開ける（裁判中・処刑中は不可）。
     * @return 開けたら true
     */
    fun startEmergencyCourt(caller: String): Boolean {
        val phase = JinroGameManager.currentPhase
        if (!JinroGameManager.isGameRunning || phase == JinroPhase.COURT || phase == JinroPhase.EXECUTION) return false
        resumeAfterCourt = Triple(phase, timeLeft, maxTimeOfPhase)
        JinroCourtManager.stopExecutionLockTask()
        JinroCourtManager.nextConvener = caller
        prepareCourtPhase()
        updateWorldTimeForPhase(JinroGameManager.currentPhase)
        com.eastcompany.eastsub.jinro.game.GameLog.write("PHASE", "緊急裁判（${caller}）")
        com.eastcompany.eastsub.jinro.game.quest.QuestManager.onPhaseChanged(JinroGameManager.currentPhase)
        bossBar?.color = JinroGameManager.currentPhase.barColor
        updateBossBarDisplay()
        return true
    }


    private fun updateWorldTimeForPhase(phase: JinroPhase) {
        val world = getGameWorld() ?: return
        if (world.getGameRuleValue(GameRules.ADVANCE_TIME) == true) {
            world.setGameRule(GameRules.ADVANCE_TIME, false)
        }
        world.setGameRule(GameRules.LOCATOR_BAR, false)
        world.setGameRule(GameRules.ADVANCE_TIME, false)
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
        val phase = JinroGameManager.currentPhase
        // 昼・夜は「昼時間[2日目]」のように日付も出す（裁判・処刑は時間帯名だけ）
        val title = when (phase) {
            JinroPhase.FIRST_DAY, JinroPhase.DAY, JinroPhase.NIGHT -> "${phase.phaseName}[${JinroGameManager.currentDayCount}日目]"
            else -> phase.phaseName
        }
        bar.setTitle("§f§l$title")
        bar.progress = if (maxTimeOfPhase > 0) (timeLeft.toDouble() / maxTimeOfPhase.toDouble()).coerceIn(0.0, 1.0) else 0.0
    }

    /** 試合終了・停止時に、ゲームワールドを朝に戻す */
    fun resetWorldToMorning() {
        getGameWorld()?.time = TIME_MORNING
    }

    /** デバッグ用：今の時間帯の残り秒数を変える（0 なら次の時間帯へ） */
    fun setTimeLeft(seconds: Int) {
        timeLeft = seconds.coerceAtLeast(0)
        updateBossBarDisplay()
    }

    fun stopTimer() {
        timerTask?.cancel()
        timerTask = null
        bossBar?.removeAll()
        bossBar = null

        JinroCourtManager.stopExecutionLockTask()
        JinroCourtManager.removeVoteDisplay()
    }

    fun getBossBar(): BossBar? {
        return bossBar
    }
}