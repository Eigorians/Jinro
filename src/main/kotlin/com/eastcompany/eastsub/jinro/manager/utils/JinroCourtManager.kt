package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.JinroPhase
import com.eastcompany.eastsub.jinro.game.Role
import com.eastcompany.eastsub.jinro.manager.JinroGameEndManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager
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
import java.util.UUID

object JinroCourtManager {
    private val plugin: Jinro get() = Jinro.instance

/** 投票先 → 投票した人 */
    private val votes = mutableMapOf<UUID, MutableSet<UUID>>()
    /** 投票をスキップした人 */
    private val skipVotes = mutableSetOf<UUID>()

    var executionTarget: GamePlayer? = null
        private set

    private var executionLockTask: BukkitTask? = null

    /** 吊りスキップが有効か（裁判官の設定。datapack の must_hang:false） */
    private val skipEnabled: Boolean get() = plugin.roleConfigManager.roleData.saiban.skipHanging

    /** 次の裁判を招集した人（「裁判官」「裁判官(後任)」）。投票メニューに出す */
    var nextConvener: String = "裁判官"

    /**
     * 裁判開始時の初期化およびメニュー配信
     */
    fun setupCourt() {
        votes.clear()
        skipVotes.clear()
        executionTarget = null
        stopExecutionLockTask()
        sendVoteMenuToAll() // 💡 配信漏れを修正
        spawnVoteDisplay()
    }

    private fun aliveVoters() = JinroGameManager.gamePlayers.values.filter { it.isAlive }
    private fun hasVoted(uuid: UUID) = uuid in skipVotes || votes.values.any { uuid in it }

    // ─── リアルタイムの投票表示（裁判所の上のテキストディスプレイ） ───

    /** 投票時間の残りがこの秒数以下になったら、投票表示を消す（最後は誰に入っているか分からなくする） */
    private const val HIDE_VOTES_AT_SECONDS = 10

    private var voteDisplay: org.bukkit.entity.TextDisplay? = null

    private fun spawnVoteDisplay() {
        removeVoteDisplay()
        val config = plugin.configManager.gameConfig
        val court = config.mapData[config.selectedMap]?.court ?: return
        val loc = court.clone().add(0.0, 3.0, 0.0)
        voteDisplay = loc.world.spawn(loc, org.bukkit.entity.TextDisplay::class.java) { d ->
            d.isPersistent = false
            d.billboard = org.bukkit.entity.Display.Billboard.CENTER
            d.alignment = org.bukkit.entity.TextDisplay.TextAlignment.LEFT
            d.isShadowed = true
            d.backgroundColor = org.bukkit.Color.fromARGB(110, 0, 0, 0)
            d.lineWidth = 400
            d.viewRange = 2f
        }
        updateVoteDisplay()
    }

    /** 今の票数でテキストを書き直す */
    private fun updateVoteDisplay() {
        val display = voteDisplay ?: return
        if (!display.isValid) { voteDisplay = null; return }
        val alive = aliveVoters()
        val voted = alive.count { hasVoted(it.uuid) }
        val top = alive.maxOfOrNull { votes[it.uuid]?.size ?: 0 } ?: 0

        val text = Component.text()
            .append(Component.text("投票状況", NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.BOLD, true))
            .append(Component.text("  投票済み: ${voted}/${alive.size}人", NamedTextColor.GRAY))
        alive.map { it to (votes[it.uuid]?.size ?: 0) }
            .sortedWith(compareByDescending<Pair<GamePlayer, Int>> { it.second }.thenBy { it.first.name })
            .forEach { (gp, count) ->
                val color = when {
                    count > 0 && count == top -> NamedTextColor.RED
                    count > 0 -> NamedTextColor.YELLOW
                    else -> NamedTextColor.WHITE
                }
                text.append(Component.newline())
                    .append(Component.text(gp.name, color))
                    .append(Component.text(": ", NamedTextColor.GRAY))
                    .append(Component.text("${count}票 ", color))
                    .append(Component.text("■".repeat(count), color))
            }
        if (skipEnabled) {
            text.append(Component.newline())
                .append(Component.text("投票スキップ: ${skipVotes.size}票 ", NamedTextColor.GREEN))
                .append(Component.text("■".repeat(skipVotes.size), NamedTextColor.GREEN))
        }
        display.text(text.build())
    }

    /** 裁判中、毎秒呼ばれる。残り時間が少なくなったら投票表示を消す */
    fun onCourtSecond(timeLeft: Int) {
        if (timeLeft == HIDE_VOTES_AT_SECONDS && voteDisplay != null) {
            removeVoteDisplay()
        }
    }

    fun removeVoteDisplay() {
        voteDisplay?.remove()
        voteDisplay = null
    }

    /**
     * クリック可能な投票メニューを全プレイヤーのチャットに送信（datapack の vote_chat と同じ形）
     */
    private fun sendVoteMenuToAll() {
        JinroGameManager.gamePlayers.values.forEach { gp ->
            val player = gp.player ?: return@forEach
            repeat(14) { player.sendMessage(Component.text("")) }
        }

        val menu = Component.text()
            .append(Component.text("[緊急裁判]", NamedTextColor.WHITE)).append(Component.newline())
            .append(Component.text("${nextConvener}が招集", NamedTextColor.WHITE)).append(Component.newline())
            .append(Component.text("招集方法: 役職による能力", NamedTextColor.WHITE)).append(Component.newline())
            .append(Component.text("投票は1人1回（変えられない）。最も票を集めた人が処刑される", NamedTextColor.GRAY))

        aliveVoters().forEach { gp ->
            val pName = gp.name
            menu.append(Component.newline())
                .append(Component.text(pName, NamedTextColor.WHITE))
                .append(Component.text(" "))
                .append(Component.text(" <投票する> ", NamedTextColor.RED)
                    .clickEvent(ClickEvent.runCommand("/jinrovote $pName"))
                    .hoverEvent(HoverEvent.showText(Component.text("$pName に投票する", NamedTextColor.RED))))
        }
        if (skipEnabled) {
            menu.append(Component.newline())
                .append(Component.text(" <投票をスキップ> ", NamedTextColor.GREEN)
                    .clickEvent(ClickEvent.runCommand("/jinrovote skip"))
                    .hoverEvent(HoverEvent.showText(Component.text("誰にも投票しない", NamedTextColor.GREEN))))
        }

        val builtMenu = menu.build()
        JinroGameManager.gamePlayers.values.forEach { it.player?.sendMessage(builtMenu) }
        nextConvener = "裁判官"
    }

    /** 投票できるか（裁判中・生存・まだ投票していない） */
    private fun canVote(voter: Player): Boolean {
        if (JinroGameManager.currentPhase != JinroPhase.COURT) {
            voter.sendMessage(Component.text("❌ 裁判中以外は投票できません。", NamedTextColor.RED))
            return false
        }
        val voterGp = JinroGameManager.gamePlayers[voter.uniqueId] ?: return false
        if (!voterGp.isAlive) {
            voter.sendMessage(Component.text("❌ 死亡しているプレイヤーは投票権がありません。", NamedTextColor.RED))
            return false
        }
        if (hasVoted(voter.uniqueId)) {
            voter.sendMessage(Component.text("あなたは既に投票している", NamedTextColor.GRAY))
            return false
        }
        return true
    }

    /**
     * コマンド経由での投票処理（1人1回。datapack と同じく投票先は変えられない）
     */
    fun castVote(voter: Player, targetName: String) {
        if (!canVote(voter)) return
        val targetGp = JinroGameManager.gamePlayers.values.find { it.name.equals(targetName, ignoreCase = true) }
        if (targetGp == null || !targetGp.isAlive) {
            voter.sendMessage(Component.text("❌ 指定された生存プレイヤーが見つかりません。", NamedTextColor.RED))
            return
        }
        votes.computeIfAbsent(targetGp.uuid) { mutableSetOf() }.add(voter.uniqueId)
        voter.sendMessage(Component.text("${targetGp.name} に投票した", NamedTextColor.WHITE))
        afterVote()
    }

    /** 投票をスキップする（吊りスキップが有効なときだけ） */
    fun castSkip(voter: Player) {
        if (!skipEnabled) {
            voter.sendMessage(Component.text("❌ 今の設定では投票をスキップできません。", NamedTextColor.RED))
            return
        }
        if (!canVote(voter)) return
        skipVotes += voter.uniqueId
        voter.sendMessage(Component.text("投票をスキップした", NamedTextColor.WHITE))
        afterVote()
    }

    private fun afterVote() {
        updateVoteDisplay()
        // 全員が投票したら、残りの会議時間を飛ばす（datapack と同じ）
        if (aliveVoters().all { hasVoted(it.uuid) }) com.eastcompany.eastsub.jinro.manager.JinroTimeManager.endCourtSoon()
    }

    /**
     * 裁判の終わりの判定（datapack の vote_result / hang_check と同じ）。
     * ・投票しなかった人はスキップに入れたことにする
     * ・一番票の多い人が1人だけで、スキップの票より多ければ、その人を処刑する
     * ・そうでないとき：吊りスキップが有効なら誰も処刑しない／無効なら生存者からランダムに1人を処刑する
     */
    fun checkMajorityAndGlow() {
        removeVoteDisplay()
        val alivePlayers = aliveVoters()
        alivePlayers.filter { !hasVoted(it.uuid) }.forEach { skipVotes += it.uuid }

        // 画面クリア
        JinroGameManager.gamePlayers.values.forEach { gp ->
            gp.player?.let { p -> repeat(14) { p.sendMessage(Component.text("")) } }
        }

        // --- 投票結果の集計表示 ---
        val result = Component.text().append(Component.text("[投票結果]", NamedTextColor.WHITE))
        alivePlayers.forEach { gp ->
            result.append(Component.newline()).append(Component.text("${gp.name} ${votes[gp.uuid]?.size ?: 0}票", NamedTextColor.WHITE))
        }
        result.append(Component.newline()).append(Component.text("投票スキップ ${skipVotes.size}票", NamedTextColor.WHITE))
        broadcastMessage(result.build())

        // --- 処刑判定 ---
        val maxVotes = alivePlayers.maxOfOrNull { votes[it.uuid]?.size ?: 0 } ?: 0
        val top = alivePlayers.filter { (votes[it.uuid]?.size ?: 0) == maxVotes }
        val decided = top.size == 1 && maxVotes > skipVotes.size

        val target: GamePlayer? = when {
            decided -> top.first()
            skipEnabled -> null
            else -> alivePlayers.randomOrNull()
        }
        if (target == null) {
            broadcastMessage(Component.text("\n今回は誰も処刑されません", NamedTextColor.GREEN))
            return
        }
        executionTarget = target
        target.player?.addPotionEffect(PotionEffect(PotionEffectType.GLOWING, 200, 0, false, false, false))
        broadcastMessage(Component.text("\n${target.name} が処刑されます" + if (decided) "" else "(ランダム)", NamedTextColor.RED))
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

        if (target.isAlive) {
            if (player != null) {
                // 💡 先に isAlive = false にすると死亡リスナーが早期returnし、
                //    お墓・観戦化・恋人/背徳者の後追いが実行されないため、死亡処理はリスナーに任せる
                com.eastcompany.eastsub.jinro.game.GameLog.markKill(target.uuid, null, "処刑")
                player.health = 0.0
                target.isAlive = false
                broadcastMessage(Component.text("💀 ${target.name} が処刑されました。", NamedTextColor.DARK_RED))
            } else {
                // ログアウト中でも処刑する（死亡リスナーは動かないので、ここで死亡扱いにする）
                executeOffline(target)
                broadcastMessage(Component.text("💀 ${target.name} が処刑されました。（不在）", NamedTextColor.DARK_RED))
            }

            JinroGameManager.isCheckingEnabled = false
            if(target.role == Role.TERUTERU){
                JinroGameEndManager.endGame(Camp.TERUTERU)
            }
        }


        stopExecutionLockTask()


        executionTarget = null
    }

    /**
     * オフラインのプレイヤーを死亡扱いにする。
     * 死亡リスナーと同じく、恋人と背教者の後追いも行う（お墓は本人がいないので出さない）。
     */
    private fun executeOffline(target: GamePlayer) {
        target.isAlive = false
        JinroGameManager.activeSpectators.add(target.uuid)
        com.eastcompany.eastsub.jinro.game.GameLog.writeDeath(target.name, target.role, null, "処刑（不在）")

        fun kill(gp: GamePlayer) {
            val p = gp.player
            val cause = if (gp.isLovers) "恋人（${target.name}）の後追い" else "妖狐の全滅による背教者の後追い"
            if (p != null) {
                com.eastcompany.eastsub.jinro.game.GameLog.markKill(gp.uuid, null, cause)
                p.health = 0.0
            } else {
                gp.isAlive = false
                com.eastcompany.eastsub.jinro.game.GameLog.writeDeath(gp.name, gp.role, null, "$cause（不在）")
            }
        }

        val others = JinroGameManager.gamePlayers.values.filter { it.uuid != target.uuid && it.isAlive }

        // 恋人の片方が死んだら、もう片方も後を追う
        if (target.isLovers) others.filter { it.isLovers }.forEach { kill(it) }

        // 最後の妖狐が死んだら、背教者も後を追う
        if (target.role == Role.FOX && others.none { it.role == Role.FOX }) {
            others.filter { it.isHaitoku }.forEach { kill(it) }
        }
    }

    private fun broadcastMessage(component: Component) {
        JinroGameManager.gamePlayers.values.forEach {it.player?.sendMessage(component) }
    }
}