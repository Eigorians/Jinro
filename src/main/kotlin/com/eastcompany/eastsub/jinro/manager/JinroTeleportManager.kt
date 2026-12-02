package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import org.bukkit.Bukkit

object JinroTeleportManager {
    private val plugin = Jinro.instance

    fun teleportPlayersToGamePositions() {
        val config = plugin.configManager.gameConfig
        val selectedMapName = config.selectedMap
        val mapData = config.mapData[selectedMapName] ?: return

        // ─── 🟡 1. 観戦者をロビー位置へテレポート ───
        val lobbyLoc = mapData.lobby
        if (lobbyLoc != null) {
            // GameManager側で確定した観戦者リストをテレポート
            JinroGameManager.activeSpectators.forEach { uuid ->
                Bukkit.getPlayer(uuid)?.teleport(lobbyLoc)
            }
        }

        // ─── 🟢 2. 参加者をスポーン位置へなるべくばらつくようにテレポート ───
        // 到達可能マップがあれば、その中から全員がなるべく離れるように選ぶ
        val aliveCount = JinroGameManager.gamePlayers.values.count { it.isAlive && it.player != null }
        val spread = com.eastcompany.eastsub.jinro.manager.utils.WalkableArea.spreadLocations(selectedMapName, aliveCount)
        val spawnLocations = (if (spread.isNotEmpty()) spread else mapData.spawns).toMutableList()
        if (spawnLocations.isEmpty()) return

        // GameManagerが保持する本番参加者のPlayer実体を取得
        // 死んで観戦中の人は動かさない（裁判のあとに呼ばれたときのため）
        val activePlayers = JinroGameManager.gamePlayers.values
            .filter { it.isAlive }
            .mapNotNull { gPlayer -> gPlayer.player }
            .toMutableList()

        if (activePlayers.isEmpty()) return

        // プレイヤーとスポーン座標をシャッフルしてばらつきを最大化
        activePlayers.shuffle()
        spawnLocations.shuffle()

        activePlayers.forEachIndexed { index, player ->
            val targetLocation = spawnLocations[index % spawnLocations.size]
            player.teleport(targetLocation)
        }
    }

}