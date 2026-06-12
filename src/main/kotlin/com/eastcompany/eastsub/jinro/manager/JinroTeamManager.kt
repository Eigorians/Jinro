package com.eastcompany.eastsub.jinro.manager

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.scoreboard.Team

object JinroTeamManager {
    private const val TEAM_PREFIX = "Jinroeast_"
    private const val SPECTATOR_TEAM_NAME = "Jinroeast_kansen"

    /**
     * メインスコアボードを取得
     */
    private fun getMainScoreboard() = Bukkit.getScoreboardManager().mainScoreboard

    /**
     * 参加プレイヤー用の個別チームを作成し、加入させる
     */
    fun createAndJoinPlayerTeam(player: Player) {
        val scoreboard = getMainScoreboard()
        val teamName = "$TEAM_PREFIX${player.uniqueId}"

        // 既存のチームがあれば取得、なければ新規作成
        val team = scoreboard.getTeam(teamName) ?: scoreboard.registerNewTeam(teamName)

        team.addEntry(player.name)
    }

    /**
     * 観戦者用チームを事前に作成
     */
    fun createSpectatorTeam() {
        val scoreboard = getMainScoreboard()
        val team = scoreboard.getTeam(SPECTATOR_TEAM_NAME) ?: scoreboard.registerNewTeam(SPECTATOR_TEAM_NAME)

        // 観戦者同士のフレンドリーファイアを無効化
        team.setAllowFriendlyFire(false)
        team.canSeeFriendlyInvisibles()
    }

    /**
     * プレイヤーを観戦者チーム（Jinroeast_kansen）に入れる
     */
    fun joinSpectatorTeam(player: Player) {
        val scoreboard = getMainScoreboard()

        getJinroTeamOfPlayer(player)?.removeEntry(player.name)

        val spectatorTeam = scoreboard.getTeam(SPECTATOR_TEAM_NAME) ?: scoreboard.registerNewTeam(SPECTATOR_TEAM_NAME)
        spectatorTeam.addEntry(player.name)
    }

    /**
     * プレイヤーが現在所属している「Jinro用のチーム」を取得する
     */
    fun getJinroTeamOfPlayer(player: Player): Team? {
        val scoreboard = getMainScoreboard()
        return scoreboard.getEntryTeam(player.name)?.let { team ->
            if (team.name.startsWith(TEAM_PREFIX)) team else null
        }
    }

    /**
     * メインスコアボードから「Jinroeast_」が含まれるすべてのチームを完全に削除する
     */
    fun removeAllJinroTeams() {
        val scoreboard = getMainScoreboard()
        // ConcurrentModificationException防止のためリストをコピーしてループ
        val teamsToDelete = scoreboard.teams.filter { it.name.contains(TEAM_PREFIX) }

        teamsToDelete.forEach { team ->
            try {
                team.unregister()
            } catch (e: IllegalStateException) {
            }
        }
    }
}