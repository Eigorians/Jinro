package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.JinroPhase
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffect
import org.bukkit.potion.PotionEffectType
import org.bukkit.scheduler.BukkitRunnable
import org.bukkit.scheduler.BukkitTask
import java.util.*

object JinroCourtManager {
    private val plugin: Jinro get() = Jinro.instance

    private val votes = mutableMapOf<UUID, MutableSet<UUID>>()

    var executionTarget: GamePlayer? = null
        private set

    private var executionLockTask: BukkitTask? = null

    /**
     * 裁判開始時の初期化およびメニュー配信
     */
    fun setupCourt() {
        votes.clear()
        executionTarget = null
        stopExecutionLockTask()
        sendVoteMenuToAll() // 💡 配信漏れを修正
    }

    /**
     * クリック可能な投票メニューを全プレイヤーのチャットに送信
     */
    private fun sendVoteMenuToAll() {
        val aliveCount = JinroGameManager.gamePlayers.values.count { it.isAlive }
        val majorityNeeded = (aliveCount / 2) + 1

        JinroGameManager.gamePlayers.values.forEach { gp ->
            val player = gp.player ?: return@forEach
            repeat(20) { player.sendMessage(Component.text("")) }
        }

        val menu = Component.text()
            .append(Component.text("--- 投票する相手の名前をクリックしてください (処刑必要数: ${majorityNeeded}票) ---\n", NamedTextColor.WHITE))

        val alivePlayers = JinroGameManager.gamePlayers.values.filter { it.isAlive }

        alivePlayers.forEachIndexed { index, gp ->
            val pName = gp.name

            val voteButton = Component.text("[$pName]", NamedTextColor.WHITE)
                .clickEvent(ClickEvent.runCommand("/jinro:vote $pName"))
                .hoverEvent(HoverEvent.showText(Component.text("$pName に投票する", NamedTextColor.GREEN)))

            menu.append(voteButton)

            if ((index + 1) % 3 == 0) {
                menu.append(Component.text("\n"))
            } else {
                menu.append(Component.text("   "))
            }
        }

        val builtMenu = menu.build()
        JinroGameManager.gamePlayers.values.forEach {it.player?.sendMessage(builtMenu)
        }
    }

    /**
     * コマンド経由での投票処理
     */
    fun castVote(voter: Player, targetName: String) {
        if (JinroGameManager.currentPhase != JinroPhase.COURT) {
            voter.sendMessage(Component.text("❌ 裁判中以外は投票できません。", NamedTextColor.RED))
            return
        }

        val voterGp = JinroGameManager.gamePlayers[voter.uniqueId] ?: return
        if (!voterGp.isAlive) {
            voter.sendMessage(Component.text("❌ 死亡しているプレイヤーは投票権がありません。", NamedTextColor.RED))
            return
        }

        val targetGp = JinroGameManager.gamePlayers.values.find { it.name.equals(targetName, ignoreCase = true) }
        if (targetGp == null || !targetGp.isAlive) {
            voter.sendMessage(Component.text("❌ 指定された生存プレイヤーが見つかりません。", NamedTextColor.RED))
            return
        }

        votes.values.forEach { it.remove(voter.uniqueId) }
        votes.computeIfAbsent(targetGp.uuid) { mutableSetOf() }.add(voter.uniqueId)
    }

    /**
     * 残り10秒時点の判定: 過半数を超えていれば発光エフェクト
     */
    fun checkMajorityAndGlow() {
        val aliveCount = JinroGameManager.gamePlayers.values.count { it.isAlive }
        val majorityNeeded = (aliveCount / 2) + 1
        val topEntry = votes.maxByOrNull { it.value.size }

        JinroGameManager.gamePlayers.values.forEach { gp ->
            val player = gp.player ?: return@forEach
            repeat(20) { player.sendMessage(Component.text("")) }
        }

        // 💡 ログに必要票数と獲得票数を明記
        if (topEntry != null && topEntry.value.size >= majorityNeeded) {
            val targetGp = JinroGameManager.gamePlayers[topEntry.key]
            val player = targetGp?.player

            if (targetGp != null && player != null && targetGp.isAlive) {
                executionTarget = targetGp

                player.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, 200, 0, false, false, false))

                broadcastMessage(
                    Component.text("多数決成立: ${player.name} の処刑が確定しました (${topEntry.value.size} / 必要数: ${majorityNeeded}票)", NamedTextColor.RED)
                )
                return
            }
        }

        broadcastMessage(Component.text("投票数が過半数に達さなかったため、処刑は行われません (必要数: ${majorityNeeded}票)", NamedTextColor.YELLOW))
    }

    /**
     * 処刑確定プレイヤーを処刑座標に毎Tickテレポートさせて拘束する
     */
    fun startExecutionLockTask() {
        stopExecutionLockTask()

        val target = executionTarget ?: return
        val player = target.player ?: return

        val config = plugin.configManager.gameConfig
        val execLoc = config.mapData[config.selectedMap]?.executionPlace ?: player.location

        executionLockTask = object : BukkitRunnable() {
            override fun run() {
                if (!player.isOnline || !target.isAlive || JinroGameManager.currentPhase != JinroPhase.EXECUTION) {
                    cancel()
                    return
                }
                player.teleport(execLoc)
            }
        }.runTaskTimer(plugin, 0L, 1L)
    }

    fun stopExecutionLockTask() {
        executionLockTask?.cancel()
        executionLockTask = null
    }

    /**
     * 残り5秒時点の判定: キャッシュされた処刑ターゲットを抹殺
     */
    fun executeTarget() {
        val target = executionTarget ?: return
        val player = target.player

        if (player != null && target.isAlive) {
            target.isAlive = false
            player.damage(40.0)

            broadcastMessage(
                Component.text("💀 ${player.name} が処刑されました。", NamedTextColor.DARK_RED)
            )
            JinroGameManager.isCheckingEnabled = true
        }

        stopExecutionLockTask()
        executionTarget = null
    }

    private fun broadcastMessage(component: Component) {
        Bukkit.getOnlinePlayers().forEach { it.sendMessage(component) }
    }
}