package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Role
import io.papermc.paper.scoreboard.numbers.NumberFormat
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.scoreboard.Criteria
import org.bukkit.scoreboard.DisplaySlot
import org.bukkit.scoreboard.Objective

object JinroScoreboardManager : Listener {
    private val plugin: Jinro get() = Jinro.instance
    private val sidebarFont = Key.key("minecraft:role_sidebar")
    private const val OBJECTIVE_NAME = "jinro_recruit"

    /**
     * 右側のバニラ数字を消去し、Roleクラスの記載順のまま表示する
     */
    fun displayRecruitBoard() {
        showRoleBoard(plugin.configManager.gameConfig.registeredRoles)
    }

    /**
     * 試合中のサイドバー。実際に配られた役職（初期役職）の人数を表示する
     */
    fun displayGameBoard(assignedRoles: Collection<Role>) {
        showRoleBoard(assignedRoles.groupingBy { it }.eachCount())
    }

    /**
     * 人狼専用のスコアボード（メインスコアボードは使わない）。
     * 募集中・試合中のサイドバーと、ネームタグを隠すチームはすべてここに作る。
     * 募集・試合のあいだだけプレイヤーをこのスコアボードに切り替え、終わったらメインに戻す。
     */
    val board: org.bukkit.scoreboard.Scoreboard by lazy { Bukkit.getScoreboardManager().newScoreboard }

    /** 募集中・試合中で、人狼スコアボードを表示しているか */
    var isActive = false
        private set

    fun attach(player: Player) {
        if (player.scoreboard != board) player.scoreboard = board
    }

    fun attachAll() = Bukkit.getOnlinePlayers().forEach { attach(it) }

    /** 人狼スコアボードを見ている人をメインスコアボードに戻す */
    private fun detachAll() {
        val main = Bukkit.getScoreboardManager().mainScoreboard
        Bukkit.getOnlinePlayers().forEach { if (it.scoreboard == board) it.scoreboard = main }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(event: PlayerJoinEvent) {
        if (!isActive) return
        val player = event.player
        attach(player)
        // 参加直後に別のスコアボードを設定するプラグインもあるので、1tick後にも切り替える
        Bukkit.getScheduler().runTaskLater(plugin, Runnable {
            if (player.isOnline && isActive) attach(player)
        }, 1L)
    }

    /**
     * 以前のバージョンでメインスコアボードに作っていたもの（サイドバー・チーム）を消す。起動時に1回呼ぶ。
     */
    fun cleanupMainScoreboard() {
        val main = Bukkit.getScoreboardManager().mainScoreboard
        main.getObjective(OBJECTIVE_NAME)?.unregister()
        Role.entries.forEach { role -> main.getTeam(role.name)?.unregister() }
        main.teams.filter { it.name.startsWith("Jinroeast_") }.forEach { runCatching { it.unregister() } }
    }

    private fun showRoleBoard(registeredRoles: Map<Role, Int>) {
        // 表示を出し直すタイミングで、全員を人狼スコアボードに揃える
        isActive = true
        attachAll()

        // 重複エラー防止
        board.getObjective(OBJECTIVE_NAME)?.unregister()

        val objective: Objective = board.registerNewObjective(
            OBJECTIVE_NAME,
            Criteria.DUMMY,
            Component.text("\uE503", NamedTextColor.GOLD)
        )
        objective.displaySlot = DisplaySlot.SIDEBAR

        // ─── ✨ 修正：Role Enumの記載順（ordinal）にソート ───
        val activeRoles = Role.entries
            .filter { (registeredRoles[it] ?: 0) > 0 }
            .sortedBy { it.ordinal } // 💡 これでEnumの定義順（上から順）になります

        // Enumの上にある役職ほどスコアを高くして上に配置する
        var scoreIndex = activeRoles.size

        activeRoles.forEach { role ->
            val count = registeredRoles[role] ?: 0

            // 内部管理用のダミーエントリー名（重複防止）
            val entryName = "§r" + "§".ordering(scoreIndex)

            board.getTeam(role.name)?.unregister()

            val team = board.registerNewTeam(role.name).apply {
                addEntry(entryName)

                // プレフィックスに「役職アイコン + 陣営アイコン」をセット
                val icons = Component.text()
                    .append(Component.text(role.character).font(sidebarFont))
                    .append(Component.text(role.camp.icon))
                    .build()
                prefix(icons)

                // サフィックスに「 x人数」をセット
                suffix(Component.text(" x${count}", NamedTextColor.WHITE))
            }

            val score = objective.getScore(entryName)

            // 内部スコアを割り当てて並び順を固定
            score.score = scoreIndex

            // 右側のバニラ赤文字数字を完全消去
            score.numberFormat(NumberFormat.blank())

            scoreIndex-- // 下の行へ移動
        }
    }

    /**
     * メインスコアボードから人狼用の表示（Objective）とチームを完全に消去する
     */
    fun clearBoard() {
        // 全員をメインスコアボードに戻す
        isActive = false
        detachAll()

        board.getObjective(OBJECTIVE_NAME)?.unregister()

        Role.entries.forEach { role ->
            board.getTeam(role.name)?.unregister()
        }
    }

    private fun String.ordering(index: Int): String {
        return index.toString().map { "§$it" }.joinToString("")
    }
}