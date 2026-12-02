package com.eastcompany.eastsub.jinro.game

import com.eastcompany.eastsub.jinro.manager.JinroGameEndManager
import com.eastcompany.eastsub.jinro.manager.JinroGameManager

class GameEndChecker(private val gameManager: JinroGameManager) {

    companion object {
        /** デバッグモード中に最後に知らせた「本来の勝者」（同じ知らせを何度も出さないため） */
        private var lastDebugWinner: Camp? = null
    }

    /**
     * ゲーム終了を判定し、勝者（または継続null）を返す
     */
    fun calculateWinner(): Camp? {
        val everyoneAlive = gameManager.gamePlayers.values.filter { it.isAlive }
        if (everyoneAlive.isEmpty()) return Camp.DRAW

        // お嬢様・走れメロス（本物）は勝敗の判定に含めない（元のデータパックの no_judgment と同じ）。
        // 生き残っていれば、どの陣営が勝っても追加で勝利する（JinroGameEndManager）
        val alivePlayers = everyoneAlive.filter { it.role != Role.OJOSAMA && it.role != Role.MEROS }
        // 生き残りがお嬢様・走れメロスだけなら、村人陣営の勝利
        if (alivePlayers.isEmpty()) return Camp.VILLAGER
        val aliveCount = alivePlayers.size

        // 1. 死神陣営の勝利 (最優先: 生存者が死神陣営のみ)
        if (alivePlayers.all { it.camp == Camp.GRIM_REAPER }) return Camp.GRIM_REAPER

        // 2. 恋人陣営のみ生存
        if (alivePlayers.all { it.camp == Camp.LOVERS }) return Camp.LOVERS

        // 3. 狐陣営（背徳者）のみ生存し、本物の妖狐が死んでいる → 引き分け
        if (alivePlayers.all { it.camp == Camp.FOX } && alivePlayers.none { it.role == Role.FOX }) {
            return Camp.DRAW
        }

        // 4. 通常勝利条件の判定（死神陣営が生存している間はゲーム継続）
        val isVillagerAllDead = alivePlayers.none { it.camp == Camp.VILLAGER }
        val isJinroAllDead = alivePlayers.none { it.camp == Camp.JINRO }
        val isGrimReaperAllDead = alivePlayers.none { it.camp == Camp.GRIM_REAPER }

        val isGameOver = isGrimReaperAllDead && (isVillagerAllDead || isJinroAllDead)
        if (!isGameOver) return null

        // 5. 横取り判定
        // 恋人陣営の勝利 (狐より優先): 恋人が2人以上生存している場合のみ
        if (alivePlayers.count { it.isLovers } >= 2) return Camp.LOVERS

        // 狐陣営の勝利
        if (alivePlayers.any { it.role == Role.FOX }) return Camp.FOX

        return when {
            isVillagerAllDead && isJinroAllDead -> Camp.DRAW
            isVillagerAllDead -> Camp.JINRO
            else -> Camp.VILLAGER
        }
    }

    fun checkGameEnd() {
        if (JinroGameManager.debugMode) {
            notifyDebugWinner()
            return
        }
        if (!JinroGameManager.isCheckingEnabled) {
            JinroGameManager.isCheckingEnabled = true
            return
        }
        val winner = calculateWinner() ?: return
        JinroGameEndManager.endGame(winner)
    }

    /** デバッグモード中：本来なら試合が終わるタイミングで、一度だけ知らせる */
    private fun notifyDebugWinner() {
        val winner = calculateWinner()
        if (winner == lastDebugWinner) return
        lastDebugWinner = winner
        if (winner == null) return
        val result = if (winner == Camp.DRAW) "引き分け" else "${winner.campName}の勝利"
        val message = net.kyori.adventure.text.Component.text(
            "⚠ デバッグモードのため試合を続けます（本来はここで $result）。終えるときは /jinro stop、元に戻すときは /jinro debug off",
            net.kyori.adventure.text.format.NamedTextColor.YELLOW)
        org.bukkit.Bukkit.getOnlinePlayers().filter { it.hasPermission("jinro.admin") }.forEach { it.sendMessage(message) }
    }

    fun isInitialStateInvalid(): Boolean {
        return calculateWinner() != null
    }
}