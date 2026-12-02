package com.eastcompany.eastsub.jinro.manager.utils

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.game.GamePlayer
import com.eastcompany.eastsub.jinro.game.Role
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import java.util.UUID

object JinroRoleManager {
    private val plugin: Jinro get() = Jinro.instance

    /**
     * 現在のゲーム参加者に対して、設定に基づいた役職を配布する
     */
    fun distributeRoles(gamePlayers: MutableMap<UUID, GamePlayer>): Boolean {
        val config = plugin.configManager.gameConfig
        val totalPlayersForPreset = gamePlayers.size
        // 役職が1つも設定されていなければ、人数に合ったおすすめ構成で始める
        val registeredRoles = if (config.registeredRoles.values.all { it <= 0 }) {
            Bukkit.broadcast(Component.text("⚠ 役職が設定されていないため、おすすめ構成（${com.eastcompany.eastsub.jinro.game.RolePresets.describe(totalPlayersForPreset)}）で開始します。", NamedTextColor.YELLOW))
            com.eastcompany.eastsub.jinro.game.RolePresets.of(totalPlayersForPreset)
        } else config.registeredRoles
        val fixedWerewolfCount = config.fixedWerewolfCount // -1, 0, 1...
        val totalPlayers = gamePlayers.size

        // 1. 参加プレイヤーのリストを取得して完全にシャッフル
        val playerList = gamePlayers.values.toMutableList()
        playerList.shuffle()

        val assignedRolesMap = mutableMapOf<GamePlayer, Role>()
        var remainingPlayers = playerList.toList()

        // ─── 🔺 A. 【fixedWerewolfCount】人数固定・自動決定機能 ───
        // 人数固定は「1/3」か「なし」の2択（それ以外の値は「なし」扱い）
        val werewolfCount = if (fixedWerewolfCount == -1) (totalPlayers / 3).coerceAtLeast(1) else 0

        if (werewolfCount > 0 && playerList.isNotEmpty()) {
            // 💡 コンフィグの登録役職の中から「人狼陣営(Camp.JINRO)」のものだけをリストアップする
            // 人狼陣営の役職が1つも設定されていなければ、ふつうの人狼で埋める（止めずに始める）
            val registeredWerewolfRoles = registeredRoles.filter { it.key.camp == Camp.JINRO && it.value > 0 }.keys.toList()
                .ifEmpty {
                    Bukkit.broadcast(Component.text("⚠ 人狼陣営の役職が設定されていないため、人狼を入れて開始します。", NamedTextColor.YELLOW))
                    listOf(Role.JINRO)
                }

            // 人数がプレイヤー数を超える場合は全員人狼にならないよう制限
            val actualWerewolfCount = minOf(werewolfCount, playerList.size)
            val werewolfTargets = playerList.take(actualWerewolfCount)

            werewolfTargets.forEach { gamePlayer ->
                // 💡 登録されている人狼系役職（JINRO, ASSASSIN, SHUFFLER等）からランダムに1つ選択して配布
                val randomWerewolfRole = registeredWerewolfRoles.random()
                assignedRolesMap[gamePlayer] = randomWerewolfRole
            }
            remainingPlayers = playerList.drop(actualWerewolfCount)
        }

        // ─── 🎲 B. 抽選箱（リスト）の作成 ───
        val roleLotteryBox = mutableListOf<Role>()
        registeredRoles.forEach { (role, count) ->
            // 💡 既に人狼枠として配布した「人狼陣営」の役職は、重複して抽選箱に入れない
            if (werewolfCount > 0 && role.camp == Camp.JINRO) {
                return@forEach
            }
            repeat(count) {
                roleLotteryBox.add(role)
            }
        }

        roleLotteryBox.shuffle()
        val finalPickedRoles = roleLotteryBox.take(remainingPlayers.size).toMutableList()
        finalPickedRoles.shuffle()

        // ─── 🟢 C. 残りのプレイヤーへ配布 ───
        remainingPlayers.forEachIndexed { index, gamePlayer ->
            val assignedRole = finalPickedRoles.getOrNull(index) ?: Role.MURABITO
            assignedRolesMap[gamePlayer] = assignedRole
        }

        // ─── 🐺 人狼陣営が1人もいないと試合にならないので、村人陣営の誰か1人を人狼にする ───
        if (totalPlayers >= 2 && assignedRolesMap.values.none { it.camp == Camp.JINRO }) {
            val wolfRole = registeredRoles.filter { it.key.camp == Camp.JINRO && it.value > 0 }.keys.randomOrNull() ?: Role.JINRO
            // なるべく村人を、いなければ人狼陣営でも第三陣営でもない人を置きかえる
            val target = assignedRolesMap.entries.filter { it.value == Role.MURABITO }.randomOrNull()
                ?: assignedRolesMap.entries.filter { it.value.camp != Camp.JINRO }.randomOrNull()
            if (target != null) {
                target.setValue(wolfRole)
                Bukkit.broadcast(Component.text("⚠ 人狼陣営が1人もいなかったため、${wolfRole.roleName}を1人入れました。", NamedTextColor.YELLOW))
            }
        }

        // ─── 💾 D. 反映 ───
        assignedRolesMap.forEach { (gamePlayer, role) ->
            gamePlayer.role = role
            gamePlayer.jinin = role
            gamePlayer.camp = role.camp
            plugin.logManager.registerInitialRole(gamePlayer.name, role)
        }

        return true // 正常に配布完了
    }
}