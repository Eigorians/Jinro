package com.eastcompany.eastsub.jinro.manager

import com.eastcompany.eastsub.jinro.Jinro
import com.eastcompany.eastsub.jinro.game.Camp
import com.eastcompany.eastsub.jinro.manager.JinroGameManager.gamePlayers
import com.eastcompany.eastsub.jinro.manager.utils.JinroScoreboardManager
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.scheduler.BukkitRunnable
import java.time.Duration

object JinroGameEndManager {

    private val role_view = Key.key("minecraft:role_view")
    private val resultview = Key.key("minecraft:result")

    /** 生き残れば追加で勝利する役職 → 勝ったときの帽子 */
    private val BONUS_HATS = mapOf(com.eastcompany.eastsub.jinro.game.Role.OJOSAMA to "ojousama_tiara", com.eastcompany.eastsub.jinro.game.Role.MEROS to "meros_hat")

    /**
     * ゲームを正式に終了処理する
     * @param winnerCamp 勝利した陣営。引き分けの場合は null
     */
    fun endGame(winnerCamp: Camp?) {
        // 追加勝利：生き残ったお嬢様・走れメロス（本物）は、どの陣営が勝っても一緒に勝利する
        val bonusWinners = gamePlayers.values.filter {
            it.role in BONUS_HATS.keys && it.isAlive && it.camp != winnerCamp
        }
        val bonusText = if (bonusWinners.isEmpty()) "" else "（追加勝利: ${bonusWinners.joinToString("・") { it.name }}）"
        com.eastcompany.eastsub.jinro.game.GameLog.end((if (winnerCamp == null || winnerCamp == Camp.DRAW) "引き分け" else "${winnerCamp.campName}の勝利") + bonusText)
        val resultChar = winnerCamp?.result ?: "Z"

        val blackScreenTitle = Title.title(Component.text("\uE000").font(role_view), Component.empty())

        // ─── 🎬 演出2: 勝敗結果（リザルトリソース）タイトルの構築 ───
        val resultTimes = Title.Times.times(
            Duration.ofMillis(1500), // ここを 0 から 1500(1.5秒) に変更
            Duration.ofMillis(5000), // 勝利画面を表示し続ける時間
            Duration.ofMillis(1000)  // ゆっくり消える時間
        )

        // 💡 変更点: resultChar（陣営画像）を「メインタイトル」に設定
        val victoryTitle = Title.title(
            Component.text(resultChar).font(resultview),
            Component.empty(),
            resultTimes
        )

        // ─── 🌍 ロビー位置の取得と安全策 ───
        val plugin = Jinro.instance
        val config = plugin.configManager.gameConfig
        val mapData = config.mapData[config.selectedMap]
        val lobbyLocation = mapData?.lobby

        if (lobbyLocation == null) {
            plugin.logger.warning("選択されたマップ [${config.selectedMap}] のロビー座標が設定されていません。")
        }

        val logManager = Jinro.instance.logManager
        val report = logManager.getStatusReport()
        // ロビーの「前回の結果」ディスプレイに残す
        DisplayManager.recordGameResult(winnerCamp, report, bonusWinners.map { it.name })

        // ─── 👥 全プレイヤーへの初期処理（暗転とテレポート） ───
        gamePlayers.values.forEach { gPlayer ->
            val player = gPlayer.player ?: return@forEach
                player.showTitle(blackScreenTitle)
                plugin.server.scheduler.runTaskLater(plugin, Runnable {
                    if (!player.isOnline) return@Runnable
                    if (lobbyLocation != null) {
                        player.teleport(lobbyLocation)
                    } else {
                        player.teleport(player.world.spawnLocation)
                    }
                    player.gameMode = GameMode.SURVIVAL
                    player.health = 20.0
                    player.foodLevel = 20
                    player.activePotionEffects.forEach { effect -> player.removePotionEffect(effect.type) }
                    player.inventory.clear()
                    // チャットを空行で流してから、試合の結果を出す
                    JinroGameManager.clearChat(player)
                    player.sendMessage(report)
                    // 元のデータパックと同じ書き方：「お嬢様 (名前)  他陣営の勝利時に自身が生存」
                    bonusWinners.groupBy { it.role }.forEach { (role, winners) ->
                        player.sendMessage(Component.text("追加勝利: ", net.kyori.adventure.text.format.NamedTextColor.WHITE)
                            .append(Component.text("${role.roleName} (" + winners.joinToString(", ") { it.name } + ")", net.kyori.adventure.text.format.NamedTextColor.GREEN))
                            .append(Component.text("  他陣営の勝利時に自身が生存", net.kyori.adventure.text.format.NamedTextColor.WHITE)))
                    }
                    if (gPlayer in bonusWinners) {
                        // 追加勝利の人には、その役職の帽子（お嬢様はティアラ、走れメロスはメロスの帽子）
                        val item = ItemStack(Material.STICK).apply {
                            itemMeta = itemMeta?.apply {
                                NamespacedKey.fromString("minecraft:hat/${BONUS_HATS[gPlayer.role]}")?.let { this.itemModel = it }
                            }
                        }
                        player.inventory.setHelmet(item)
                    } else if (gPlayer.camp == winnerCamp) { // Kotlinでは.equals()より == の方が推奨されます
                        val item = ItemStack(Material.STICK).apply {
                            itemMeta = itemMeta?.apply {
                                val fullModelString = "minecraft:hat/${winnerCamp.hat}"
                                NamespacedKey.fromString(fullModelString)?.let { modelKey ->
                                    this.itemModel = modelKey
                                }
                            }
                        }
                        gPlayer.player?.inventory?.setHelmet(item)
                    }
                }, 20L)
        }

        // ─── ⏱️ 遅延タスク: 暗転が完了したタイミングでリザルト文字を表示 ───
        // 10 ticks = 0.5秒後。暗転文字がしっかり表示されたタイミングで上書きします
        object : BukkitRunnable() {
            override fun run() {
                Bukkit.getOnlinePlayers().forEach { player ->
                    player.showTitle(victoryTitle)
                }
            }
        }.runTaskLater(plugin, 120L)

        // ─── 📕 GM にブックを配る（インベントリを空にする 20tick 後の処理より後に渡す） ───
        val gmId = JinroMatchManager.hostUniqueId
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            com.eastcompany.eastsub.jinro.item.other.GmBook.giveToGm(gmId)
        }, 25L)

        // ─── ⚙️ システム側のデータを一括リセット ───
        JinroMatchManager.reset()
        JinroGameManager.reset()

        // スコアボードの完全クリア
        JinroScoreboardManager.clearBoard()

        Jinro.instance.displayManager.deleteAllEntities()
        Jinro.instance.displayManager.spawnAll()
    }
}